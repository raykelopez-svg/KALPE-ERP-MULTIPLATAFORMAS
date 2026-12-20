package com.kalpe.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.kalpeColors
import com.kalpe.app.viewmodel.ErpDestination
import kotlinx.coroutines.delay

/**
 * Spatial full-app interactive coach-mark tour:
 * - Glides an illuminated rounded spotlight cutout across real live UI elements
 * - Draws an animated curved pointer arrow connecting the coach-mark bubble to the target
 * - Auto-positions the bubble above or below the target so it never covers what it explains
 * - Offers a live "Probar aquí" practice mode with a floating resume pill so users can
 *   actually interact with every space and seamlessly walk through all permitted modules.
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
    var directoryInitialTab by remember { mutableIntStateOf(0) }
    var showCompletionCelebration by remember { mutableStateOf(false) }
    var stepIndex by remember(currentDestination) { mutableIntStateOf(0) }
    var isPracticing by remember { mutableStateOf(false) }
    var practicingMission by remember { mutableStateOf(false) }
    var settledDestination by remember { mutableStateOf(currentDestination) }

    // Wait briefly after screen navigation so new screen targets register their bounds smoothly
    LaunchedEffect(currentDestination) {
        stepIndex = 0
        if (settledDestination != currentDestination) {
            delay(140L)
            settledDestination = currentDestination
        }
    }

    LaunchedEffect(activeGuide) {
        if (stepIndex >= activeGuide.steps.size) stepIndex = 0
    }

    BackHandler {
        when {
            showCompletionCelebration -> {
                showCompletionCelebration = false
                onDismiss(true)
            }
            isPracticing -> {
                isPracticing = false
                practicingMission = false
            }
            showDirectory -> {
                showDirectory = false
            }
            else -> onDismiss(true)
        }
    }

    if (showCompletionCelebration) {
        val finalCompletedCount = (completedModules + currentDestination).count { dest ->
            orderedAllowedGuides.any { it.destination == dest }
        }
        val finalMissionsCount = orderedAllowedGuides.count { it.mission.targetKey in completedMissions }
        val rank = OnboardingHelpGuides.computeMasteryRank(
            completedModules = finalCompletedCount,
            totalModules = orderedAllowedGuides.size,
            completedMissions = finalMissionsCount
        )
        AlertDialog(
            onDismissRequest = {
                showCompletionCelebration = false
                onDismiss(true)
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = kalpeColors.warning,
                    modifier = Modifier.size(34.dp)
                )
            },
            title = {
                Text(
                    text = "¡Recorrido completado!",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = kalpeColors.successContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Nivel alcanzado: ${rank.title} (${rank.percent}%)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.success
                            )
                            Text(
                                text = "$finalCompletedCount de ${orderedAllowedGuides.size} espacios recorridos • $finalMissionsCount misiones logradas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Text(
                        text = "Ya conoces los espacios clave de tu rol (${activeRole.shortLabel}). Puedes volver al botón de ayuda (?) arriba en cualquier momento para buscar consejos o repetir cualquier guía.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCompletionCelebration = false
                        onDismiss(true)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tutorial_celebration_done_button")
                ) {
                    Text("Empezar a trabajar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCompletionCelebration = false
                        directoryInitialTab = 1
                        showDirectory = true
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Ver Consejos")
                }
            }
        )
        return
    }

    if (showDirectory) {
        ModuleTourDirectoryDialog(
            activeRole = activeRole,
            currentDestination = currentDestination,
            guides = orderedAllowedGuides,
            completedModules = completedModules,
            completedMissions = completedMissions,
            initialTab = directoryInitialTab,
            onStartFullAppTour = {
                val firstPending = orderedAllowedGuides.firstOrNull { it.destination !in completedModules }
                    ?: orderedAllowedGuides.firstOrNull()
                if (firstPending != null && firstPending.destination != currentDestination) {
                    onNavigateTo(firstPending.destination)
                }
                stepIndex = 0
                isPracticing = false
                practicingMission = false
                showDirectory = false
            },
            onStartCurrentModule = {
                stepIndex = 0
                isPracticing = false
                practicingMission = false
                showDirectory = false
            },
            onSelectModule = { dest ->
                if (dest != currentDestination) {
                    onNavigateTo(dest)
                }
                stepIndex = 0
                isPracticing = false
                practicingMission = false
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
    val prevGuide = if (currentGuideIndex > 0) orderedAllowedGuides[currentGuideIndex - 1] else null
    val nextGuide = if (currentGuideIndex >= 0 && currentGuideIndex + 1 < orderedAllowedGuides.size) {
        orderedAllowedGuides[currentGuideIndex + 1]
    } else null
    val isLastStepOfModule = safeStepIdx == totalSteps - 1
    val missionDone = activeGuide.mission.targetKey in completedMissions

    fun advanceTour() {
        isPracticing = false
        practicingMission = false
        if (safeStepIdx < totalSteps - 1) {
            stepIndex += 1
        } else if (nextGuide != null) {
            onMarkModuleCompleted(currentDestination)
            onNavigateTo(nextGuide.destination)
            stepIndex = 0
        } else {
            onMarkModuleCompleted(currentDestination)
            showCompletionCelebration = true
        }
    }

    fun stepBackTour() {
        isPracticing = false
        practicingMission = false
        if (safeStepIdx > 0) {
            stepIndex -= 1
        } else if (prevGuide != null) {
            onNavigateTo(prevGuide.destination)
            stepIndex = 0
        }
    }

    // LIVE PRACTICE MODE: No blocking backdrop — user interacts freely with the real app screen!
    if (isPracticing) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 86.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 10.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .testTag("tutorial_practice_pill")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (practicingMission) Icons.Rounded.Flag else Icons.Rounded.TouchApp,
                                contentDescription = null,
                                tint = if (practicingMission) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (practicingMission) activeGuide.mission.title else "Practicando: ${currentStep.title}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (practicingMission) activeGuide.mission.goal else "Interactúa libremente con la pantalla y vuelve cuando quieras.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDismiss(true) },
                            modifier = Modifier.testTag("practice_close_tour_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar tutorial",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (practicingMission && !missionDone) {
                            FilledTonalButton(
                                onClick = {
                                    onMarkMissionCompleted(activeGuide.mission.targetKey)
                                    advanceTour()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("practice_complete_mission_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Reto logrado")
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    isPracticing = false
                                    practicingMission = false
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("practice_back_to_spotlight_button")
                            ) {
                                Text("Ver foco")
                            }
                        }

                        Button(
                            onClick = { advanceTour() },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("practice_resume_next_button")
                        ) {
                            Text(
                                text = when {
                                    safeStepIdx < totalSteps - 1 -> "Siguiente paso"
                                    nextGuide != null -> "Ir a ${nextGuide.destination.label}"
                                    else -> "Finalizar tour"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        return
    }

    // SPATIAL SPOTLIGHT + CURVED ARROW COACH-MARK MODE
    val density = LocalDensity.current
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    var cardBoundsInRoot by remember { mutableStateOf<Rect?>(null) }

    val rawTargetRect = SpotlightTargetRegistry.findFirstVisible(currentStep.allTargetKeys(), targetBoundsMap)
    val localTargetRect: Rect? = remember(rawTargetRect, overlayOrigin, overlaySize) {
        if (rawTargetRect == null || overlaySize.width <= 0 || overlaySize.height <= 0) {
            null
        } else {
            val translated = rawTargetRect.translate(-overlayOrigin.x, -overlayOrigin.y)
            val clampedLeft = translated.left.coerceIn(0f, overlaySize.width.toFloat())
            val clampedTop = translated.top.coerceIn(0f, overlaySize.height.toFloat())
            val clampedRight = translated.right.coerceIn(0f, overlaySize.width.toFloat())
            val clampedBottom = translated.bottom.coerceIn(0f, overlaySize.height.toFloat())
            if (clampedRight - clampedLeft > 4f && clampedBottom - clampedTop > 4f) {
                Rect(clampedLeft, clampedTop, clampedRight, clampedBottom)
            } else null
        }
    }

    val hasTarget = localTargetRect != null
    val padPx = with(density) { 7.dp.toPx() }
    val targetLeft = ((localTargetRect?.left ?: 0f) - padPx).coerceAtLeast(4f)
    val targetTop = ((localTargetRect?.top ?: 0f) - padPx).coerceAtLeast(4f)
    val targetRight = ((localTargetRect?.right ?: 0f) + padPx).coerceAtMost((overlaySize.width - 4f).coerceAtLeast(4f))
    val targetBottom = ((localTargetRect?.bottom ?: 0f) + padPx).coerceAtMost((overlaySize.height - 4f).coerceAtLeast(4f))

    val glideSpec = spring<Float>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
    val animLeft by animateFloatAsState(targetValue = targetLeft, animationSpec = glideSpec, label = "spot_l")
    val animTop by animateFloatAsState(targetValue = targetTop, animationSpec = glideSpec, label = "spot_t")
    val animRight by animateFloatAsState(targetValue = targetRight, animationSpec = glideSpec, label = "spot_r")
    val animBottom by animateFloatAsState(targetValue = targetBottom, animationSpec = glideSpec, label = "spot_b")

    val infiniteTransition = rememberInfiniteTransition(label = "spotlight_motion")
    val pulseExpand by infiniteTransition.animateFloat(
        initialValue = 2f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(animation = tween(950), repeatMode = RepeatMode.Reverse),
        label = "pulse_expand"
    )
    val arrowBounce by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse),
        label = "arrow_bounce"
    )

    // Decide cleanly whether the coach-mark card docks at Bottom or Top so it NEVER hides the spotlighted control
    val placeCardAtTop = remember(localTargetRect, overlaySize, currentStep.placementHint) {
        if (localTargetRect != null && overlaySize.height > 0) {
            localTargetRect.center.y >= overlaySize.height * 0.50f
        } else {
            currentStep.placementHint == TourPlacementHint.BOTTOM_NAV ||
                currentStep.placementHint == TourPlacementHint.ACTION_FAB
        }
    }

    val primaryAccent = MaterialTheme.colorScheme.primary
    val spotlightRingColor = CyanSecondary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                overlayOrigin = coords.positionInRoot()
                overlaySize = coords.size
            }
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .pointerInput(localTargetRect, animLeft, animTop, animRight, animBottom) {
                detectTapGestures { tapOffset ->
                    // Tapping directly inside the illuminated target enters hands-on Practice Mode!
                    if (localTargetRect != null &&
                        tapOffset.x in animLeft..animRight &&
                        tapOffset.y in animTop..animBottom
                    ) {
                        isPracticing = true
                        practicingMission = false
                    }
                }
            }
            .testTag("interactive_tutorial_overlay")
    ) {
        // Spotlight cutout backdrop + animated pulsing ring + curved directional arrow (shared engine)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawSpotlightAndCurvedArrow(
                hasTarget = hasTarget,
                animLeft = animLeft,
                animTop = animTop,
                animRight = animRight,
                animBottom = animBottom,
                pulseExpand = pulseExpand,
                arrowBounce = arrowBounce,
                placeCardAtTop = placeCardAtTop,
                localCard = cardBoundsInRoot?.translate(-overlayOrigin.x, -overlayOrigin.y),
                spotlightRingColor = spotlightRingColor,
                primaryAccent = primaryAccent,
                backdropAlpha = 0.68f
            )
        }

        // Compact, auto-positioned Coach-Mark Bubble (never hides the illuminated space!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    start = 14.dp,
                    end = 14.dp,
                    top = if (placeCardAtTop) 14.dp else 16.dp,
                    bottom = if (placeCardAtTop) 16.dp else 18.dp
                ),
            contentAlignment = if (placeCardAtTop) Alignment.TopCenter else Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 10.dp,
                shadowElevation = 12.dp,
                border = BorderStroke(1.5.dp, spotlightRingColor.copy(alpha = 0.7f)),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            cardBoundsInRoot = coords.boundsInRoot()
                        }
                    }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Compact Top Strip: Module index, Step Dots, and Omitir
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = kalpeColors.navyContainer
                            ) {
                                Text(
                                    text = if (currentGuideIndex >= 0) {
                                        "Espacio ${currentGuideIndex + 1}/${orderedAllowedGuides.size}"
                                    } else {
                                        "Guía"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = kalpeColors.onNavyContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = activeGuide.moduleTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        TextButton(
                            onClick = { onDismiss(true) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tutorial_skip_button")
                        ) {
                            Text("Omitir", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    // Step Dots + Progress Indicator
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(totalSteps) { idx ->
                            val isActive = idx == safeStepIdx
                            val isPast = idx < safeStepIdx
                            Box(
                                modifier = Modifier
                                    .height(5.dp)
                                    .weight(if (isActive) 2.2f else 1f)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isActive -> spotlightRingColor
                                            isPast -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    )
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${safeStepIdx + 1}/$totalSteps",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Animated Step Content (clean, punchy, scannable in 2 seconds)
                    AnimatedContent(
                        targetState = Pair(currentDestination, safeStepIdx),
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "step_content"
                    ) { _ ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasTarget) Icons.Rounded.MyLocation else Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = spotlightRingColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (hasTarget) {
                                        currentStep.areaBadge
                                    } else {
                                        "${currentStep.areaBadge} • ${currentStep.placementHint.directionLabel}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = currentStep.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Text(
                                text = currentStep.whatItIsFor,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (currentStep.actionHint.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.TouchApp,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (hasTarget) {
                                                "Toca el espacio iluminado o pulsa Probar • ${currentStep.actionHint}"
                                            } else {
                                                currentStep.actionHint
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Inline Quick Practical Mission on last step of each module
                    if (isLastStepOfModule) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (missionDone) {
                                kalpeColors.successContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (missionDone) kalpeColors.success else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (missionDone) Icons.Rounded.CheckCircle else Icons.Rounded.Flag,
                                    contentDescription = null,
                                    tint = if (missionDone) kalpeColors.success else MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (missionDone) "Misión lograda ✓" else activeGuide.mission.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = activeGuide.mission.goal,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (missionDone) {
                                            isPracticing = true
                                            practicingMission = true
                                        } else {
                                            isPracticing = true
                                            practicingMission = true
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tutorial_mission_prompt_button")
                                ) {
                                    Text(if (missionDone) "Repetir" else "Hacer", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    // Bottom Action Bar: Ruta + Probar aquí + Anterior + Siguiente / Siguiente Espacio
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    directoryInitialTab = 0
                                    showDirectory = true
                                },
                                modifier = Modifier.testTag("tutorial_directory_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Explore,
                                    contentDescription = "Ver mapa de espacios",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    directoryInitialTab = 1
                                    showDirectory = true
                                },
                                modifier = Modifier.testTag("tutorial_playbooks_shortcut_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TipsAndUpdates,
                                    contentDescription = "Ver consejos y flujos clave",
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                            TextButton(
                                onClick = {
                                    isPracticing = true
                                    practicingMission = false
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tutorial_try_here_button")
                            ) {
                                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Probar", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (safeStepIdx > 0 || prevGuide != null) {
                                IconButton(
                                    onClick = { stepBackTour() },
                                    modifier = Modifier.testTag("tutorial_prev_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Paso anterior"
                                    )
                                }
                            }

                            if (!isLastStepOfModule) {
                                Button(
                                    onClick = { advanceTour() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tutorial_next_button")
                                ) {
                                    Text("Siguiente")
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            } else if (nextGuide != null) {
                                Button(
                                    onClick = { advanceTour() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tutorial_next_module_button")
                                ) {
                                    Text(
                                        text = nextGuide.destination.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            } else {
                                Button(
                                    onClick = { advanceTour() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tutorial_finish_button")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Finalizar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModuleTourDirectoryDialog(
    activeRole: ErpUserRole,
    currentDestination: ErpDestination,
    guides: List<ModuleTourGuide>,
    completedModules: Set<ErpDestination>,
    completedMissions: Set<String>,
    initialTab: Int = 0,
    onStartFullAppTour: () -> Unit,
    onStartCurrentModule: () -> Unit,
    onSelectModule: (ErpDestination) -> Unit,
    onResetProgress: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentGuide = remember(currentDestination) { ModuleTourCatalog.guideFor(currentDestination) }
    val completedCount = guides.count { it.destination in completedModules }
    val completedMissionsCount = guides.count { it.mission.targetKey in completedMissions }
    val progressRatio = if (guides.isNotEmpty()) completedCount.toFloat() / guides.size.toFloat() else 0f
    val masteryRank = remember(completedCount, guides.size, completedMissionsCount) {
        OnboardingHelpGuides.computeMasteryRank(completedCount, guides.size, completedMissionsCount)
    }

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var searchQuery by remember { mutableStateOf("") }

    val allowedSet = remember(guides) { guides.map { it.destination }.toSet() }
    val filteredGuides = remember(guides, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) guides
        else guides.filter { g ->
            g.moduleTitle.lowercase().contains(q) ||
                g.purposeSummary.lowercase().contains(q) ||
                g.steps.any { it.title.lowercase().contains(q) || it.whatItIsFor.lowercase().contains(q) } ||
                g.mission.title.lowercase().contains(q)
        }
    }
    val filteredPlaybooks = remember(allowedSet, searchQuery) {
        OnboardingHelpGuides.filterPlaybooks(searchQuery, allowedSet)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Explore, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Centro de Ayuda • ${activeRole.shortLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = kalpeColors.navyContainer
                    ) {
                        Text(
                            text = "${masteryRank.percent}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = kalpeColors.onNavyContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = kalpeColors.warning,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${masteryRank.title} • $completedCount/${guides.size} espacios • $completedMissionsCount misiones",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                LinearProgressIndicator(
                    progress = { progressRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar: factura, chofer, PIN, QR, cliente...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tutorial_help_search_input")
                )

                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Recorrido (${filteredGuides.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("tutorial_tab_tour")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Consejos (${filteredPlaybooks.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("tutorial_tab_playbooks")
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedTab == 0) {
                        Button(
                            onClick = onStartFullAppTour,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("tutorial_start_full_app_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (completedCount in 1 until guides.size) {
                                    "Continuar recorrido por la app"
                                } else {
                                    "Recorrer toda la app paso a paso"
                                }
                            )
                        }

                        OutlinedButton(
                            onClick = onStartCurrentModule,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("tutorial_start_current_button")
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ver espacios de ${currentGuide.moduleTitle}")
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                        if (filteredGuides.isEmpty()) {
                            Text(
                                text = "No encontramos un módulo con \"$searchQuery\". Prueba revisar la pestaña Consejos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            filteredGuides.forEachIndexed { idx, guide ->
                                val isDone = guide.destination in completedModules
                                val isCurrent = guide.destination == currentDestination
                                val missionDone = guide.mission.targetKey in completedMissions
                                Surface(
                                    onClick = { onSelectModule(guide.destination) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tour_module_item_${guide.destination.name.lowercase()}")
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
                                            if (isDone) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Completado",
                                                    tint = kalpeColors.success,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = kalpeColors.onNavyContainer
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = guide.moduleTitle,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (missionDone) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = kalpeColors.successContainer
                                                    ) {
                                                        Text(
                                                            text = "Reto ✓",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = kalpeColors.success,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "${guide.steps.size} espacios • ${guide.purposeSummary}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (completedCount > 0 || completedMissionsCount > 0) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                            TextButton(
                                onClick = onResetProgress,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("reset_tutorial_progress_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Reiniciar mi recorrido desde cero")
                            }
                        }
                    } else {
                        if (filteredPlaybooks.isEmpty()) {
                            Text(
                                text = "No encontramos consejos para \"$searchQuery\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            filteredPlaybooks.forEach { playbook ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("playbook_card_${playbook.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lightbulb,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = kalpeColors.navyContainer
                                            ) {
                                                Text(
                                                    text = playbook.badge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = kalpeColors.onNavyContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = playbook.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = playbook.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        playbook.steps.forEach { line ->
                                            Text(
                                                text = line,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { onSelectModule(playbook.targetDestination) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("playbook_go_${playbook.id}")
                                        ) {
                                            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Ir y mostrarme en ${playbook.targetDestination.label}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("directory_close_button")
            ) {
                Text("Cerrar")
            }
        }
    )
}
