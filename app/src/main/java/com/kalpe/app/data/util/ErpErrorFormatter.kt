package com.kalpe.app.data.util

import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.TimeoutCancellationException
import java.net.UnknownHostException

/**
 * Translates technical Firestore, network, authentication, and validation failures
 * into clear, executive Spanish messages with concrete cause and recommended solution.
 */
object ErpErrorFormatter {

    fun format(
        error: Throwable?,
        contextLabel: String = "ejecutar esta operación"
    ): String {
        if (error == null) {
            return "No se pudo $contextLabel.\nCausa: Error desconocido del sistema.\nSolución: Intenta nuevamente en unos segundos."
        }

        val causes = generateSequence(error) { it.cause }.toList()
        val fsError = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        val rawMsg = (fsError?.message ?: error.localizedMessage ?: error.message ?: "").trim()

        // Already a clear Spanish business explanation with Cause/Solution (e.g., transport diagnostic)
        val ownMsg = error.message?.trim().orEmpty()
        if ((error is IllegalStateException || error is IllegalArgumentException) &&
            (ownMsg.contains("Causa:", ignoreCase = true) || ownMsg.contains("Solución:", ignoreCase = true))
        ) {
            return ownMsg
        }
        if (fsError == null && (error is IllegalStateException || error is IllegalArgumentException)) {
            if (rawMsg.isNotBlank() && !looksTechnicalEnglish(rawMsg)) {
                return "No se pudo $contextLabel.\nCausa: $rawMsg\nSolución: Revisa los datos indicados e intenta nuevamente."
            }
        }

        // Firestore status codes
        when (fsError?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                val hint = when {
                    rawMsg.contains("nota", ignoreCase = true) || contextLabel.contains("nota", ignoreCase = true) ->
                        "Una nota vinculada o tu rol no cumplen las reglas de edición de despacho. Verifica que la nota esté emitida y que tu sesión siga activa en la empresa."
                    contextLabel.contains("viaje", ignoreCase = true) || contextLabel.contains("ruta", ignoreCase = true) || contextLabel.contains("transporte", ignoreCase = true) ->
                        "Tu usuario no tiene permisos vigentes en este espacio de trabajo, o el registro tiene datos antiguos incompatibles (como fecha de creación faltante o propietario distinto)."
                    contextLabel.contains("recib", ignoreCase = true) || contextLabel.contains("recepci", ignoreCase = true) || contextLabel.contains("kardex", ignoreCase = true) ->
                        "Solo Propietario, Gerencia, Almacén o Administración (o un rol personalizado con Recibir Mercancía) pueden recibir órdenes aprobadas e ingresarlas al Kardex."
                    contextLabel.contains("pago", ignoreCase = true) || contextLabel.contains("reintegro", ignoreCase = true) ->
                        "Solo Propietario, Gerencia, Administración o Compras (o un rol personalizado con Registrar Pagos) pueden registrar pagos o reintegros en órdenes de compra."
                    contextLabel.contains("compra", ignoreCase = true) || contextLabel.contains("decisión", ignoreCase = true) || contextLabel.contains("decision", ignoreCase = true) ->
                        "No solo puede deberse al rol: también ocurre si la orden ya no está PENDIENTE, tiene campos antiguos incompletos (como createdAt/userId), excede el límite de caracteres, o las reglas de Firestore desplegadas están desactualizadas."
                    contextLabel.contains("auditor", ignoreCase = true) || contextLabel.contains("restaur", ignoreCase = true) ->
                        "Solo el Propietario, Gerencia o Administración pueden restaurar registros respaldados en Auditoría."
                    else ->
                        "Tu rol actual (o los módulos/acciones permitidos de tu rol personalizado) no autoriza esta operación en este proyecto."
                }
                return "No se pudo $contextLabel (permiso denegado).\n" +
                    "Causa: $hint\n" +
                    "Solución: Confirma que estés dentro del proyecto correcto, revisa los módulos y acciones de tu rol en Equipo y Auditoría, o cierra y vuelve a iniciar sesión con Google."
            }

            FirebaseFirestoreException.Code.UNAUTHENTICATED -> {
                return "No se pudo $contextLabel.\n" +
                    "Causa: Tu sesión de Google expiró o no está activa.\n" +
                    "Solución: Vuelve a iniciar sesión con Google e intenta nuevamente."
            }

            FirebaseFirestoreException.Code.UNAVAILABLE -> {
                return "No se pudo $contextLabel.\n" +
                    "Causa: Sin conexión con el servidor en la nube en este momento.\n" +
                    "Solución: Revisa tu conexión a internet (Wi-Fi o datos móviles) y vuelve a intentarlo."
            }

            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> {
                return "No se pudo $contextLabel.\n" +
                    "Causa: El servidor tardó demasiado en responder.\n" +
                    "Solución: Espera unos segundos, verifica la señal de internet y repite la operación."
            }

            FirebaseFirestoreException.Code.NOT_FOUND -> {
                return "No se pudo $contextLabel.\n" +
                    "Causa: El registro ya fue eliminado o movido por otro usuario.\n" +
                    "Solución: Recarga la lista para ver el estado más reciente."
            }

            FirebaseFirestoreException.Code.ALREADY_EXISTS -> {
                return "No se pudo $contextLabel.\n" +
                    "Causa: Ya existe un registro con el mismo código o identificador.\n" +
                    "Solución: Usa un código diferente o edita el registro existente."
            }

            FirebaseFirestoreException.Code.FAILED_PRECONDITION -> {
                return "No se pudo $contextLabel.\n" +
                    "Causa: El estado actual del registro no permite esta acción (por ejemplo, una validación previa o índice pendiente).\n" +
                    "Solución: Verifica los requisitos del registro, actualiza la pantalla e intenta nuevamente."
            }

            FirebaseFirestoreException.Code.INVALID_ARGUMENT -> {
                return "No se pudo $contextLabel.\n" +
                    "Causa: Uno o más campos tienen un formato no válido o exceden la longitud permitida.\n" +
                    "Solución: Revisa textos muy largos, montos o fechas del formulario y vuelve a guardar."
            }

            FirebaseFirestoreException.Code.ABORTED -> {
                return "No se pudo $contextLabel.\n" +
                    "Causa: Otro usuario modificó el mismo registro simultáneamente.\n" +
                    "Solución: Espera un momento y vuelve a aplicar tu cambio."
            }

            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> {
                return "No se pudo $contextLabel.\n" +
                    "Causa: Se alcanzó temporalmente el límite de solicitudes al servidor.\n" +
                    "Solución: Espera un minuto e intenta nuevamente."
            }

            else -> Unit
        }

        // Network & timeout fallbacks
        if (causes.any { it is UnknownHostException } || rawMsg.contains("Unable to resolve host", ignoreCase = true)) {
            return "No se pudo $contextLabel.\n" +
                "Causa: El dispositivo no tiene acceso a internet.\n" +
                "Solución: Activa Wi-Fi o datos móviles y vuelve a intentarlo."
        }
        if (causes.any { it is TimeoutCancellationException } || rawMsg.contains("timeout", ignoreCase = true)) {
            return "No se pudo $contextLabel.\n" +
                "Causa: Se agotó el tiempo de espera con el servidor.\n" +
                "Solución: Verifica tu conexión e intenta nuevamente."
        }

        // Catch raw English permission errors wrapped inside non-Firestore exceptions
        if (rawMsg.contains("PERMISSION_DENIED", ignoreCase = true) ||
            rawMsg.contains("Missing or insufficient permissions", ignoreCase = true)
        ) {
            return "No se pudo $contextLabel (permiso denegado).\n" +
                "Causa: El servidor rechazó la escritura por permisos de usuario, rol o compatibilidad del documento.\n" +
                "Solución: Verifica tu rol en Equipo y Auditoría, revisa si el registro tiene datos completos (por ejemplo chofer y destino) o solicita acceso al Propietario."
        }

        if (rawMsg.isNotBlank() && !looksTechnicalEnglish(rawMsg)) {
            return "No se pudo $contextLabel.\nCausa: $rawMsg\nSolución: Revisa los datos e intenta nuevamente."
        }

        return "No se pudo $contextLabel.\n" +
            "Causa: Ocurrió un inconveniente al comunicarse con el servidor.\n" +
            "Solución: Verifica tu conexión y vuelve a intentarlo. Si persiste, revisa tu rol en Equipo y Auditoría."
    }

    private fun looksTechnicalEnglish(text: String): Boolean {
        val lower = text.lowercase()
        val tokens = listOf(
            "permission_denied",
            "missing or insufficient permissions",
            "nullpointerexception",
            "firebasefirestoreexception",
            "failed_precondition",
            "unavailable",
            "deadline_exceeded",
            "unauthenticated",
            "cannot be cast",
            "indexoutofbounds"
        )
        return tokens.any { lower.contains(it) }
    }
}
