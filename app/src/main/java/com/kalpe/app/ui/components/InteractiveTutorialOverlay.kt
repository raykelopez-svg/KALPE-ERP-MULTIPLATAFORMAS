package com.kalpe.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.kalpeColors
import com.kalpe.app.viewmodel.ErpDestination

/**
 * Advanced Interactive Tutorial Overlay featuring real live screen spotlight cutout,
 * pulsing ring animation, role-based module path, practical missions, and progress tracking.
 */
@Composable
fun InteractiveTutorialOverlay(
    currentDestination: ErpDestination,
    allowedDestinations: Set<ErpDestination>,
    activeRole: ErpUserRole,
    completedModules: Set<ErpDestination>,
    completedMissions: Set<String>,
    openDirectoryInitially: Boolean = false,
    onMarkModuleCompleted: (ErpDestination) -> Unit,
    onMarkMissionCompleted: (String) -> Unit,
    onResetTutorialProgress: () -> Unit,
    onNavigateTo: (ErpDestination) -> Unit,
    onDismiss: (markAllCompleted: Boolean) -> Unit
) {
    val orderedAllowedGuides = remember(allowedDestinations, activeRole) {
        ModuleTourCatalog.guidesForRole(activeRole, allowedDestinations)
    }
    val activeGuide = remember(currentDestination) {
        ModuleTourCatalog.guideFor(currentDestination)
    }
    val targetBoundsMap by SpotlightTargetRegistry.targetBounds.collectAsState()

    var showDirectory by remember { mutableStateOf(openDirectoryInitially) }
    var stepIndex by remember(currentDestination) { mutableIntStateOf(0) }
    var showMissionModal by remember(currentDestination) { mutableStateOf(false) }

    LaunchedEffect(activeGuide) {
        if (stepIndex >= activeGuide.steps.size) stepIndex = 0
    }

    BackHandler {
        if (showMissionModal) {
            showMissionModal = false
        } else if (showDirectory) {
            showDirectory = false
        } else {
            onDismiss(true)
        }
    }

    if (showDirectory) {
        ModuleTourDirectoryDialog(
            activeRole = activeRole,
            currentDestination = currentDestination,
            guides = orderedAllowedGuides,
            completedModules = completedModules,
            completedMissions = completedMissions,
            onStartCurrentModule = {
                stepIndex = 0
                showDirectory = false
            },
            onSelectModule = { dest ->
                onNavigateTo(dest)
                stepIndex = 0
                showDirectory = false
            },
            onResetProgress = onResetTutorialProgress,
            onDismiss = { onDismiss(false) }
        )
        return
    }

    val safeStepIdx = stepIndex.coerceIn(0, (activeGuide.steps.size - 1).coerceAtLeast(0))
    val currentStep = activeGuide.steps[safeStepIdx]
    val totalSteps = activeGuide.steps.size
    val currentGuideIndex = orderedAllowedGuides.indexOfFirst { it.destination == currentDestination }
    val nextGuide = if (currentGuideIndex >= 0 && currentGuideIndex + 1 < orderedAllowedGuides.size) {
        orderedAllowedGuides[currentGuideIndex + 1]
    } else null

    val targetRect = targetBoundsMap[currentStep.targetKey]

    // Pulsing animation for target ring
    val infiniteTransition = rememberInfiniteTransition(label = "spotlight_pulse")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 4f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_radius"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("interactive_tutorial_overlay")
    ) {
        // Spotlight cutout backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Draw dark translucent background
            drawRect(color = Color.Black.copy(alpha = 0.65f))

            if (targetRect != null && targetRect.width > 0f && targetRect.height > 0f) {
                val paddedRect = Rect(
                    left = targetRect.left - 8f,
                    top = targetRect.top - 8f,
                    right = targetRect.right + 8f,
                    bottom = targetRect.bottom + 8f
                )
                // Cutout transparent hole over target
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(paddedRect.left, paddedRect.top),
                    size = androidx.compose.ui.geometry.Size(paddedRect.width, paddedRect.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    blendMode = BlendMode.Clear
                )
                // Glowing border around cutout
                drawRoundRect(
                    color = CyanSecondary,
                    topLeft = Offset(paddedRect.left - pulseRadius, paddedRect.top - pulseRadius),
                    size = androidx.compose.ui.geometry.Size(paddedRect.width + pulseRadius * 2, paddedRect.height + pulseRadius * 2),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                    style = Stroke(width = 2.5f)
                )
            }
        }

        // Floating Card positioned cleanly at bottom
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 12.dp,
                border = BorderStroke(1.5.dp, CyanSecondary.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header row + Skip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = kalpeColors.slate,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${activeGuide.moduleTitle} • Paso ${safeStepIdx + 1}/$totalSteps",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.slate
                            )
                        }
                        TextButton(
                            onClick = { onDismiss(true) },
                            modifier = Modifier.testTag("tutorial_skip_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Omitir")
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (safeStepIdx + 1).toFloat() / totalSteps.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = kalpeColors.slate,
                        trackColor = CyanContainer
                    )

                    // Area badge & title
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = kalpeColors.navyContainer.copy(alpha = 0.75f)
                    ) {
                        Text(
                            text = currentStep.areaBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = kalpeColors.navy,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    Text(
                        text = currentStep.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )

                    // What it's for box
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "¿PARA QUÉ SIRVE?",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.slate
                            )
                            Text(
                                text = currentStep.whatItIsFor,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // How to use bullets
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(
                                text = "ACCIÓN RECOMENDADA",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            currentStep.howToUseIt.forEach { bullet ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = kalpeColors.success,
                                        modifier = Modifier.padding(top = 2.dp).size(15.dp)
                                    )
                                    Text(
                                        text = bullet,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            if (currentStep.actionHint.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CyanContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                                ) {
                                    Text(
                                        text = "💡 ${currentStep.actionHint}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = kalpeColors.navy,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Mission prompt button if last step
                    if (safeStepIdx == totalSteps - 1) {
                        val missionDone = activeGuide.mission.targetKey in completedMissions
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (missionDone) kalpeColors.successContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, if (missionDone) kalpeColors.success else MaterialTheme.colorScheme.tertiary),
                            modifier = Modifier.fillMaxWidth().clickable { showMissionModal = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Flag,
                                        contentDescription = null,
                                        tint = if (missionDone) kalpeColors.success else MaterialTheme.colorScheme.tertiary
                                    )
                                    Column {
                                        Text(
                                            text = if (missionDone) "¡Misión completada de este módulo!" else activeGuide.mission.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = activeGuide.mission.goal,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { showMissionModal = true },
                                    modifier = Modifier.testTag("tutorial_mission_prompt_button")
                                ) {
                                    Text(if (missionDone) "Ver" else "Reto")
                                }
                            }
                        }
                    }

                    // Navigation controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showDirectory = true },
                            modifier = Modifier.testTag("tutorial_directory_button")
                        ) {
                            Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Mi Ruta")
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (safeStepIdx > 0) {
                                OutlinedButton(
                                    onClick = { stepIndex -= 1 },
                                    modifier = Modifier.testTag("tutorial_prev_button")
                                ) {
                                    Text("Anterior")
                                }
                            }
                            if (safeStepIdx < totalSteps - 1) {
                                Button(
                                    onClick = { stepIndex += 1 },
                                    modifier = Modifier.testTag("tutorial_next_button")
                                ) {
                                    Text("Siguiente")
                                }
                            } else if (nextGuide != null) {
                                Button(
                                    onClick = {
                                        onMarkModuleCompleted(currentDestination)
                                        onNavigateTo(nextGuide.destination)
                                        stepIndex = 0
                                    },
                                    modifier = Modifier.testTag("tutorial_next_module_button")
                                ) {
                                    Text("Siguiente Módulo")
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            } else {
                                Button(
                                    onClick = {
                                        onMarkModuleCompleted(currentDestination)
                                        onDismiss(true)
                                    },
                                    modifier = Modifier.testTag("tutorial_finish_button")
                                ) {
                                    Text("Finalizar Tour")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Mission interactive modal dialog
    if (showMissionModal) {
        AlertDialog(
            onDismissRequest = { showMissionModal = false },
            icon = { Icon(Icons.Rounded.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
            title = { Text(activeGuide.mission.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = activeGuide.mission.goal,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CyanContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "💡 Consejo: Toca 'Ir a hacerlo' para cerrar la guía y practicar esta misión directo en la pantalla.",
                            style = MaterialTheme.typography.bodySmall,
                            color = kalpeColors.navy,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMarkMissionCompleted(activeGuide.mission.targetKey)
                        showMissionModal = false
                        onDismiss(false)
                    },
                    modifier = Modifier.testTag("complete_mission_button")
                ) {
                    Text("¡Misión Cumplida!")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showMissionModal = false },
                    modifier = Modifier.testTag("go_practice_mission_button")
                ) {
                    Text("Ir a hacerlo")
                }
            }
        )
    }
}

@Composable
private fun ModuleTourDirectoryDialog(
    activeRole: ErpUserRole,
    currentDestination: ErpDestination,
    guides: List<ModuleTourGuide>,
    completedModules: Set<ErpDestination>,
    completedMissions: Set<String>,
    onStartCurrentModule: () -> Unit,
    onSelectModule: (ErpDestination) -> Unit,
    onResetProgress: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentGuide = remember(currentDestination) { ModuleTourCatalog.guideFor(currentDestination) }
    val completedCount = guides.count { it.destination in completedModules }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.HelpOutline, contentDescription = null, tint = kalpeColors.slate) },
        title = {
            Column {
                Text("Mi Ruta de Rol • ${activeRole.shortLabel}", fontWeight = FontWeight.Bold)
                Text(
                    text = "$completedCount de ${guides.size} módulos recorridos",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Tu ruta está organizada según las prioridades de tu cargo. Recorre cada módulo o salta directo a la pantalla que necesites.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onStartCurrentModule,
                    modifier = Modifier.fillMaxWidth().testTag("tutorial_start_current_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Recorrer ${currentGuide.moduleTitle}")
                }
                HorizontalDivider()
                guides.forEach { guide ->
                    val isDone = guide.destination in completedModules
                    val isCurrent = guide.destination == currentDestination
                    val missionDone = guide.mission.targetKey in completedMissions
                    Surface(
                        onClick = { onSelectModule(guide.destination) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) CyanContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            1.dp,
                            if (isCurrent) CyanSecondary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(
                                        color = if (isDone) kalpeColors.successContainer else kalpeColors.navyContainer,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isDone) kalpeColors.success else kalpeColors.navy,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(guide.moduleTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (missionDone) {
                                        Surface(shape = RoundedCornerShape(6.dp), color = kalpeColors.successContainer) {
                                            Text("Reto ✓", style = MaterialTheme.typography.labelSmall, color = kalpeColors.success, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                        }
                                    }
                                }
                                Text(
                                    text = "${guide.steps.size} pasos • ${guide.purposeSummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
                HorizontalDivider()
                TextButton(
                    onClick = onResetProgress,
                    modifier = Modifier.fillMaxWidth().testTag("reset_tutorial_progress_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reiniciar mi progreso de tour")
                }
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = onDismiss, modifier = Modifier.testTag("directory_close_button")) { Text("Cerrar") }
        }
    )
}
