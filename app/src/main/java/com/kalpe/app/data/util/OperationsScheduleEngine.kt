package com.kalpe.app.data.util

import com.kalpe.app.data.model.CleaningActivityType
import com.kalpe.app.data.model.CleaningCoverageStatus
import com.kalpe.app.data.model.CleaningFrequency
import com.kalpe.app.data.model.CleaningScheduleItem
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.LeaderVisitTransportMode
import com.kalpe.app.data.model.Worker
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

data class GeneratedLeaderCalendarPlan(
    val items: List<CleaningScheduleItem>,
    val capacityWarnings: List<String>
)

/**
 * Generates conflict-aware monthly operational schedules for a leader/operations coordinator:
 * considers Inspección, Seguimiento, Entrega de Productos, and Administrativo blocks,
 * client work patterns (including Interdiario and selected weekdays), weekly/monthly frequency counts,
 * leader shift window (e.g. 07:00-16:00 or 08:00-17:00), and GeoDistanceHelper road ETA.
 */
object OperationsScheduleEngine {

    private val SPANISH_DAY_NAMES = mapOf(
        1 to "Lunes",
        2 to "Martes",
        3 to "Miércoles",
        4 to "Jueves",
        5 to "Viernes",
        6 to "Sábado",
        7 to "Domingo"
    )

    fun parseMinutesFromHhMm(raw: String, fallbackMinutes: Int): Int {
        val clean = raw.trim()
        val match = Regex("(\\d{1,2})\\s*:\\s*(\\d{2})").find(clean) ?: return fallbackMinutes
        val h = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return fallbackMinutes
        val m = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: return fallbackMinutes
        return h * 60 + m
    }

    fun formatMinutesToHhMm(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
        val h = clamped / 60
        val m = clamped % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun isoWeekdayFromCalendar(cal: Calendar): Int = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }

    fun generateMonthlyPlan(
        company: Company?,
        yearMonth: String,
        leader: Worker?,
        leaderNameFallback: String,
        assignedClients: List<ClientSite>,
        selectedActivities: Set<CleaningActivityType>,
        selectedWeekdays: List<Int>,
        frequency: CleaningFrequency,
        visitsPerWeek: Int,
        visitsPerMonth: Int,
        includeAdminDays: Boolean,
        adminWeekdays: List<Int>,
        transportMode: LeaderVisitTransportMode,
        driverName: String,
        workWeekends: Boolean
    ): GeneratedLeaderCalendarPlan {
        val parts = yearMonth.trim().split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12)
        val cal = Calendar.getInstance(Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val leaderName = leader?.fullName?.takeIf { it.isNotBlank() } ?: leaderNameFallback.ifBlank { "Líder de Operaciones" }
        val shiftStartMin = parseMinutesFromHhMm(leader?.workStartTime ?: "07:00", 7 * 60)
        val shiftEndMin = parseMinutesFromHhMm(leader?.workEndTime ?: "16:00", 16 * 60)
            .let { if (it <= shiftStartMin) shiftStartMin + 480 else it }
        val shiftAvailableMin = (shiftEndMin - shiftStartMin - 45).coerceAtLeast(180) // deduct 45m lunch/buffer

        val allowedWeekdays = selectedWeekdays.filter { it in 1..7 }.distinct()
            .ifEmpty { if (workWeekends) listOf(1, 2, 3, 4, 5, 6, 7) else listOf(1, 2, 3, 4, 5) }
            .let { list ->
                if (workWeekends) list
                else list.filter { it <= 5 }.ifEmpty { listOf(1, 2, 3, 4, 5) }
            }

        val cleanAdminDays = adminWeekdays.filter { it in 1..7 }.distinct()
            .ifEmpty { listOf(5) } // default Friday admin if toggled on

        val activeFieldActivities = selectedActivities.filter { it != CleaningActivityType.ADMINISTRATIVO }
            .ifEmpty { listOf(CleaningActivityType.INSPECCION) }

        val originPt = GeoDistanceHelper.resolveCoordinates(
            explicitLat = company?.latitude ?: 0.0,
            explicitLng = company?.longitude ?: 0.0,
            mapsUrl = company?.mapsUrl.orEmpty(),
            address = company?.fiscalAddress.orEmpty(),
            name = company?.shortName ?: "Sede Principal"
        )

        val results = mutableListOf<CleaningScheduleItem>()
        val warnings = mutableListOf<String>()

        // Track daily used minutes & last coordinates so travel times chain logically
        val dailyMinutesUsed = mutableMapOf<String, Int>()
        val dailyLastPoint = mutableMapOf<String, GeoPoint>()
        val clientVisitsCountMonth = mutableMapOf<String, Int>()
        val clientVisitsPerWeek = mutableMapOf<Pair<String, Int>, Int>()

        val targetMonthlyPerClient = when (frequency) {
            CleaningFrequency.DIARIA -> daysInMonth
            CleaningFrequency.INTERDIARIA -> (daysInMonth + 1) / 2
            CleaningFrequency.SEMANAL -> (visitsPerWeek.coerceIn(1, 7) * 4).coerceAtLeast(visitsPerWeek)
            CleaningFrequency.QUINCENAL -> 2
            CleaningFrequency.MENSUAL -> visitsPerMonth.coerceIn(1, 31)
            CleaningFrequency.PROFUNDA -> visitsPerMonth.coerceIn(1, 12)
        }

        val targetWeeklyPerClient = when (frequency) {
            CleaningFrequency.DIARIA -> 7
            CleaningFrequency.INTERDIARIA -> 4
            CleaningFrequency.SEMANAL -> visitsPerWeek.coerceIn(1, 7)
            else -> 7
        }

        // Sort clients deterministically (closest first when coordinates exist)
        val sortedClients = assignedClients.sortedBy { site ->
            val pt = GeoDistanceHelper.resolveCoordinates(site.latitude, site.longitude, site.mapsUrl, site.address, site.name)
            if (originPt.hasValidCoords() && pt.hasValidCoords()) {
                GeoDistanceHelper.calculateRoute(originPt, pt).estimatedMinutes
            } else 999
        }

        var activityRotateIdx = 0
        var lastFieldDateKey: String? = null

        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            val isoDay = isoWeekdayFromCalendar(cal)
            if (!workWeekends && (isoDay == 6 || isoDay == 7)) continue
            val weekOfMonth = cal.get(Calendar.WEEK_OF_MONTH)
            val dateIso = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
            val dayLabel = SPANISH_DAY_NAMES[isoDay] ?: "Lunes"

            // 1) Administrative office block if requested on this weekday
            if (includeAdminDays && isoDay in cleanAdminDays) {
                val used = dailyMinutesUsed[dateIso] ?: 0
                val adminDur = 150
                val startMin = shiftStartMin + used
                val endMin = (startMin + adminDur).coerceAtMost(shiftEndMin)
                dailyMinutesUsed[dateIso] = used + adminDur
                results.add(
                    CleaningScheduleItem(
                        companyId = company?.id.orEmpty(),
                        clientId = company?.id ?: "admin_office",
                        clientName = "OFICINA PRINCIPAL (${company?.shortName ?: "SEDE"})",
                        leaderName = leaderName,
                        areaName = "Administración / Documentación",
                        taskDescription = "Gestión administrativa, reportes operativos, recaudos y actas",
                        activityType = CleaningActivityType.ADMINISTRATIVO.code,
                        frequency = frequency.code,
                        dayOfWeek = dayLabel,
                        selectedWeekdays = cleanAdminDays,
                        weeklyFrequencyCount = cleanAdminDays.size.coerceAtLeast(1),
                        monthlyFrequencyCount = cleanAdminDays.size * 4,
                        shift = leader?.formattedShift() ?: "07:00 - 16:00",
                        assignedOperatorNames = leaderName,
                        coverageStatus = CleaningCoverageStatus.ASIGNADO.code,
                        workWeekends = workWeekends,
                        leaderVisitMode = transportMode.code,
                        leaderDriverName = if (transportMode == LeaderVisitTransportMode.CHOFER_ASIGNADO) driverName else "",
                        scheduledVisitDate = dateIso,
                        scheduledTimeRange = "${formatMinutesToHhMm(startMin)} - ${formatMinutesToHhMm(endMin)}",
                        estimatedTransitMinutes = 0,
                        notes = "Bloque administrativo en sede"
                    )
                )
            }

            if (isoDay !in allowedWeekdays) continue
            if (sortedClients.isEmpty()) continue

            // Respect global interdiario cadence if frequency == INTERDIARIA (skip alternating eligible days)
            if (frequency == CleaningFrequency.INTERDIARIA && lastFieldDateKey != null && (day % 2 == 0)) {
                continue
            }

            var scheduledAnyToday = false
            for (site in sortedClients) {
                // Skip if client explicitly works interdiario and this is an alternating off-day
                if (site.isInterdiario && (day % 2 == 0)) continue

                val totalSoFar = clientVisitsCountMonth[site.id] ?: 0
                if (totalSoFar >= targetMonthlyPerClient) continue

                val weekCountSoFar = clientVisitsPerWeek[site.id to weekOfMonth] ?: 0
                if (weekCountSoFar >= targetWeeklyPerClient) continue

                // For QUINCENAL, space into first half (day 1..14) and second half (day 15..31)
                if (frequency == CleaningFrequency.QUINCENAL) {
                    if (totalSoFar == 0 && day > 14) continue
                    if (totalSoFar == 1 && day < 15) continue
                }

                // Check leader shift time + transit time
                val usedSoFar = dailyMinutesUsed[dateIso] ?: 0
                val sitePt = GeoDistanceHelper.resolveCoordinates(site.latitude, site.longitude, site.mapsUrl, site.address, site.name)
                val prevPt = dailyLastPoint[dateIso] ?: originPt
                val route = GeoDistanceHelper.calculateRoute(prevPt, sitePt)
                val transitMin = when {
                    route.hasDistanceEstimate() -> {
                        val rawEta = route.estimatedMinutes
                        if (transportMode == LeaderVisitTransportMode.TRANSPORTE_PUBLICO) {
                            (rawEta * 1.45).roundToInt().coerceAtLeast(15)
                        } else rawEta
                    }
                    else -> if (transportMode == LeaderVisitTransportMode.TRANSPORTE_PUBLICO) 30 else 20
                }
                val visitDuration = site.visitDurationMinutes.coerceIn(30, 240)

                // Check if fits within leader's shift window AND client site operating window
                val proposedStartMin = shiftStartMin + usedSoFar + transitMin
                val proposedEndMin = proposedStartMin + visitDuration
                val siteEndMin = parseMinutesFromHhMm(site.workEndTime, 17 * 60)

                if (usedSoFar + transitMin + visitDuration > shiftAvailableMin) {
                    val warn = "Día $dateIso: Capacidad del turno de $leaderName excedida antes de cubrir ${site.name}."
                    if (warn !in warnings) warnings.add(warn)
                    continue
                }
                if (proposedEndMin > siteEndMin) {
                    val warn = "Día $dateIso: ${site.name} cierra a las ${site.workEndTime}; visita no cabe en horario."
                    if (warn !in warnings) warnings.add(warn)
                    continue
                }

                val activity = activeFieldActivities[activityRotateIdx % activeFieldActivities.size]
                activityRotateIdx++

                val timeWindow = "${formatMinutesToHhMm(proposedStartMin)} - ${formatMinutesToHhMm(proposedEndMin)}"
                val taskDesc = when (activity) {
                    CleaningActivityType.INSPECCION -> "Inspección de calidad, asistencia y checklist de servicio (${site.name})"
                    CleaningActivityType.SEGUIMIENTO -> "Seguimiento operativo, incidencias y control de personal"
                    CleaningActivityType.ENTREGA_PRODUCTOS -> "Entrega y verificación de productos / dotación en sede"
                    CleaningActivityType.ADMINISTRATIVO -> "Gestión administrativa en sede"
                }

                results.add(
                    CleaningScheduleItem(
                        companyId = company?.id.orEmpty(),
                        clientId = site.id,
                        clientName = site.name,
                        leaderName = leaderName,
                        areaName = "${activity.label} • ${site.workDaysPattern}",
                        taskDescription = taskDesc,
                        activityType = activity.code,
                        frequency = frequency.code,
                        dayOfWeek = dayLabel,
                        selectedWeekdays = allowedWeekdays,
                        weeklyFrequencyCount = visitsPerWeek.coerceIn(1, 7),
                        monthlyFrequencyCount = targetMonthlyPerClient,
                        shift = leader?.formattedShift() ?: "${site.workStartTime}-${site.workEndTime}",
                        assignedOperatorNames = "${site.totalStaffCount()} emp.",
                        coverageStatus = CleaningCoverageStatus.ASIGNADO.code,
                        workWeekends = workWeekends,
                        leaderVisitMode = transportMode.code,
                        leaderDriverName = if (transportMode == LeaderVisitTransportMode.CHOFER_ASIGNADO) driverName else "",
                        scheduledVisitDate = dateIso,
                        scheduledTimeRange = timeWindow,
                        estimatedTransitMinutes = transitMin,
                        notes = if (route.hasDistanceEstimate()) {
                            "Traslado ~${route.distanceKm} km ($transitMin min) • Horario ${site.workStartTime}-${site.workEndTime}"
                        } else {
                            "Traslado est. $transitMin min • Horario ${site.workStartTime}-${site.workEndTime}"
                        }
                    )
                )

                dailyMinutesUsed[dateIso] = usedSoFar + transitMin + visitDuration
                if (sitePt.hasValidCoords()) {
                    dailyLastPoint[dateIso] = sitePt
                }
                clientVisitsCountMonth[site.id] = totalSoFar + 1
                clientVisitsPerWeek[site.id to weekOfMonth] = weekCountSoFar + 1
                scheduledAnyToday = true
            }
            if (scheduledAnyToday) {
                lastFieldDateKey = dateIso
            }
        }

        return GeneratedLeaderCalendarPlan(
            items = results,
            capacityWarnings = warnings.distinct().take(12)
        )
    }
}
