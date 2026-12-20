package com.kalpe.app.ui.components

import com.kalpe.app.ui.theme.kalpeColors
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.viewmodel.ErpDestination

/**
 * In-context Guided Module Walkthrough rendered cleanly over the active live screen.
 * Explains every area/button of the current module step-by-step and lets the user Skip ("Omitir")
 * anytime, advance to the next permitted module, or pick any module tour from the directory.
 */
@Composable
fun InteractiveTutorialOverlay(
    currentDestination: ErpDestination,
    allowedDestinations: Set<ErpDestination>,
    completedModules: Set<ErpDestination>,
    openDirectoryInitially: Boolean = false,
    onMarkModuleCompleted: (ErpDestination) -> Unit,
    onNavigateTo: (ErpDestination) -> Unit,
    onDismiss: (markAllCompleted: Boolean) -> Unit
) {
    val orderedAllowedGuides = remember(allowedDestinations) {
        ModuleTourCatalog.allGuides.filter { it.destination in allowedDestinations }
    }
    val activeGuide = remember(currentDestination) {
        ModuleTourCatalog.guideFor(currentDestination)
    }

    var showDirectory by remember { mutableStateOf(openDirectoryInitially) }
    var stepIndex by remember(currentDestination) { mutableIntStateOf(0) }

    LaunchedEffect(activeGuide) {
        if (stepIndex >= activeGuide.steps.size) stepIndex = 0
    }

    BackHandler {
        if (showDirectory) {
            showDirectory = false
        } else {
            onDismiss(true)
        }
    }

    if (showDirectory) {
        ModuleTourDirectoryDialog(
            currentDestination = currentDestination,
            guides = orderedAllowedGuides,
            completedModules = completedModules,
            onStartCurrentModule = {
                stepIndex = 0
                showDirectory = false
            },
            onSelectModule = { dest ->
                onNavigateTo(dest)
                stepIndex = 0
                showDirectory = false
            },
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

    // Semi-transparent backdrop keeping the actual module screen faintly visible behind it
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 16.dp)
            .testTag("interactive_tutorial_overlay"),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.5.dp, CyanSecondary.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header + Always-accessible Skip ("Omitir")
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
                            text = "Tour ${activeGuide.moduleTitle} • Paso ${safeStepIdx + 1}/$totalSteps",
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

                // Area spotlight badge + step title
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.navyContainer.copy(alpha = 0.7f)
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

                // "Para qué sirve" box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "¿PARA QUÉ SIRVE ESTA ÁREA?",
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

                // "Cómo usarla" concrete bullets
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            text = "BOTONES Y FLUJO EN ESTA PANTALLA",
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
                    }
                }

                // Action controls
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
                        Text("Ver módulos")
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
                                Text("Ir a ${nextGuide.destination.label}")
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

@Composable
private fun ModuleTourDirectoryDialog(
    currentDestination: ErpDestination,
    guides: List<ModuleTourGuide>,
    completedModules: Set<ErpDestination>,
    onStartCurrentModule: () -> Unit,
    onSelectModule: (ErpDestination) -> Unit,
    onDismiss: () -> Unit
) {
    val currentGuide = remember(currentDestination) { ModuleTourCatalog.guideFor(currentDestination) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.HelpOutline, contentDescription = null, tint = kalpeColors.slate) },
        title = { Text("Guía Interactiva por Módulo", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Elige si deseas recorrer la pantalla actual o saltar al tour guiado de cualquier departamento habilitado para tu cargo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onStartCurrentModule,
                    modifier = Modifier.fillMaxWidth().testTag("tutorial_start_current_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Recorrer esta pantalla (${currentGuide.moduleTitle})")
                }
                HorizontalDivider()
                guides.forEach { guide ->
                    val isDone = guide.destination in completedModules
                    val isCurrent = guide.destination == currentDestination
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
                                    .size(28.dp)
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
                                Text(guide.moduleTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${guide.steps.size} pasos • ${guide.purposeSummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}
