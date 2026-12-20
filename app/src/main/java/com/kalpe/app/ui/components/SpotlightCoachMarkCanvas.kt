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
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.kalpeColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared Canvas painter that punches an illuminated rounded spotlight cutout
 * over a live Compose control, draws a pulsing halo, and draws an animated
 * quadratic-Bezier arrow with a filled arrowhead connecting the coach-mark bubble
 * to the highlighted element.
 */
internal fun DrawScope.drawSpotlightAndCurvedArrow(
    hasTarget: Boolean,
    animLeft: Float,
    animTop: Float,
    animRight: Float,
    animBottom: Float,
    pulseExpand: Float,
    arrowBounce: Float,
    placeCardAtTop: Boolean,
    localCard: Rect?,
    spotlightRingColor: Color,
    primaryAccent: Color,
    backdropAlpha: Float = 0.70f
) {
    drawRect(color = Color.Black.copy(alpha = backdropAlpha))

    if (!hasTarget || animRight <= animLeft + 2f || animBottom <= animTop + 2f) return

    val cutW = animRight - animLeft
    val cutH = animBottom - animTop
    val radiusPx = 14.dp.toPx()

    // 1. Clean transparent cutout over the real UI element
    drawRoundRect(
        color = Color.Transparent,
        topLeft = Offset(animLeft, animTop),
        size = Size(cutW, cutH),
        cornerRadius = CornerRadius(radiusPx, radiusPx),
        blendMode = BlendMode.Clear
    )

    // 2. Crisp inner highlight frame
    drawRoundRect(
        color = spotlightRingColor,
        topLeft = Offset(animLeft, animTop),
        size = Size(cutW, cutH),
        cornerRadius = CornerRadius(radiusPx, radiusPx),
        style = Stroke(width = 2.5.dp.toPx())
    )

    // 3. Soft pulsing outer halo
    val haloAlpha = (1f - (pulseExpand / 14f)).coerceIn(0.18f, 0.74f)
    drawRoundRect(
        color = spotlightRingColor.copy(alpha = haloAlpha),
        topLeft = Offset(animLeft - pulseExpand, animTop - pulseExpand),
        size = Size(cutW + pulseExpand * 2f, cutH + pulseExpand * 2f),
        cornerRadius = CornerRadius(radiusPx + 4.dp.toPx(), radiusPx + 4.dp.toPx()),
        style = Stroke(width = 2.dp.toPx())
    )

    // 4. Curved animated arrow from coach-mark card to the spotlighted element
    if (localCard == null) return

    val targetCenterX = (animLeft + animRight) / 2f
    val gapPx = 10.dp.toPx()
    val startPt: Offset
    val endPt: Offset
    val ctrlPt: Offset

    if (!placeCardAtTop && localCard.top > animBottom + 24.dp.toPx()) {
        startPt = Offset(
            x = localCard.center.x.coerceIn(localCard.left + 40f, localCard.right - 40f),
            y = localCard.top - 6.dp.toPx()
        )
        endPt = Offset(
            x = targetCenterX.coerceIn(24f, size.width - 24f),
            y = animBottom + gapPx + arrowBounce
        )
        val curveOffsetX = if (endPt.x >= startPt.x) -36.dp.toPx() else 36.dp.toPx()
        ctrlPt = Offset(
            x = ((startPt.x + endPt.x) / 2f + curveOffsetX).coerceIn(16f, size.width - 16f),
            y = (startPt.y + endPt.y) / 2f
        )
    } else if (placeCardAtTop && animTop > localCard.bottom + 24.dp.toPx()) {
        startPt = Offset(
            x = localCard.center.x.coerceIn(localCard.left + 40f, localCard.right - 40f),
            y = localCard.bottom + 6.dp.toPx()
        )
        endPt = Offset(
            x = targetCenterX.coerceIn(24f, size.width - 24f),
            y = animTop - gapPx - arrowBounce
        )
        val curveOffsetX = if (endPt.x >= startPt.x) -36.dp.toPx() else 36.dp.toPx()
        ctrlPt = Offset(
            x = ((startPt.x + endPt.x) / 2f + curveOffsetX).coerceIn(16f, size.width - 16f),
            y = (startPt.y + endPt.y) / 2f
        )
    } else {
        return
    }

    val arrowPath = Path().apply {
        moveTo(startPt.x, startPt.y)
        quadraticTo(ctrlPt.x, ctrlPt.y, endPt.x, endPt.y)
    }
    drawPath(
        path = arrowPath,
        color = spotlightRingColor,
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    )

    val angle = atan2((endPt.y - ctrlPt.y).toDouble(), (endPt.x - ctrlPt.x).toDouble())
    val headLen = 12.dp.toPx()
    val spread = Math.toRadians(28.0)
    val leftWing = Offset(
        x = (endPt.x - headLen * cos(angle - spread)).toFloat(),
        y = (endPt.y - headLen * sin(angle - spread)).toFloat()
    )
    val rightWing = Offset(
        x = (endPt.x - headLen * cos(angle + spread)).toFloat(),
        y = (endPt.y - headLen * sin(angle + spread)).toFloat()
    )
    val headPath = Path().apply {
        moveTo(endPt.x, endPt.y)
        lineTo(leftWing.x, leftWing.y)
        lineTo(rightWing.x, rightWing.y)
        close()
    }
    drawPath(path = headPath, color = spotlightRingColor)
    drawCircle(
        color = primaryAccent,
        radius = 4.dp.toPx(),
        center = startPt
    )
}

/**
 * Reusable Spatial Spotlight Tour + Practical Tips overlay for standalone screens
 * outside the main ERP shell (such as Sign-In and Corporate Project Selector).
 * Lets users both walk step-by-step with real cutouts/arrows AND open a rich
 * tips & FAQ guide at any moment.
 */
@Composable
fun StandaloneHelpTourOverlay(
    guideTitle: String,
    guideSubtitle: String,
    steps: List<OnboardingSpotlightStep>,
    tips: List<OnboardingHelpTip>,
    startInTipsMode: Boolean = false,
    onDismiss: () -> Unit,
    onActionTriggered: ((String) -> Unit)? = null
) {
    if (steps.isEmpty()) {
        onDismiss()
        return
    }

    val targetBoundsMap by SpotlightTargetRegistry.targetBounds.collectAsState()
    var showTipsDialog by remember { mutableStateOf(startInTipsMode) }
    var stepIndex by remember { mutableIntStateOf(0) }
    var isPracticing by remember { mutableStateOf(false) }

    BackHandler {
        when {
            isPracticing -> isPracticing = false
            showTipsDialog -> showTipsDialog = false
            else -> onDismiss()
        }
    }

    if (showTipsDialog) {
        StandaloneTipsSheetDialog(
            title = guideTitle,
            subtitle = guideSubtitle,
            tips = tips,
            stepsCount = steps.size,
            onStartVisualTour = {
                stepIndex = 0
                isPracticing = false
                showTipsDialog = false
            },
            onActionTriggered = { actionId ->
                showTipsDialog = false
                onDismiss()
                onActionTriggered?.invoke(actionId)
            },
            onDismiss = onDismiss
        )
        return
    }

    val safeIdx = stepIndex.coerceIn(0, steps.lastIndex)
    val step = steps[safeIdx]
    val totalSteps = steps.size

    if (isPracticing) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 18.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 10.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.5.dp, CyanSecondary),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .testTag("standalone_practice_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = CyanSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Probando: ${step.title}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Interactúa con la pantalla y vuelve cuando quieras.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            isPracticing = false
                            if (safeIdx < totalSteps - 1) stepIndex += 1 else onDismiss()
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("standalone_practice_next_button")
                    ) {
                        Text(if (safeIdx < totalSteps - 1) "Siguiente" else "Listo")
                    }
                }
            }
        }
        return
    }

    val density = LocalDensity.current
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    var cardBoundsInRoot by remember { mutableStateOf<Rect?>(null) }

    val rawTargetRect = SpotlightTargetRegistry.findFirstVisible(step.allTargetKeys(), targetBoundsMap)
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
    val animLeft by animateFloatAsState(targetValue = targetLeft, animationSpec = glideSpec, label = "onb_l")
    val animTop by animateFloatAsState(targetValue = targetTop, animationSpec = glideSpec, label = "onb_t")
    val animRight by animateFloatAsState(targetValue = targetRight, animationSpec = glideSpec, label = "onb_r")
    val animBottom by animateFloatAsState(targetValue = targetBottom, animationSpec = glideSpec, label = "onb_b")

    val infiniteTransition = rememberInfiniteTransition(label = "onb_motion")
    val pulseExpand by infiniteTransition.animateFloat(
        initialValue = 2f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(animation = tween(950), repeatMode = RepeatMode.Reverse),
        label = "onb_pulse"
    )
    val arrowBounce by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse),
        label = "onb_bounce"
    )

    val placeCardAtTop = remember(localTargetRect, overlaySize, step.preferTopCard) {
        if (localTargetRect != null && overlaySize.height > 0) {
            localTargetRect.center.y >= overlaySize.height * 0.48f
        } else {
            step.preferTopCard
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
                    if (localTargetRect != null &&
                        tapOffset.x in animLeft..animRight &&
                        tapOffset.y in animTop..animBottom
                    ) {
                        isPracticing = true
                    }
                }
            }
            .testTag("standalone_spotlight_overlay")
    ) {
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
                primaryAccent = primaryAccent
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            contentAlignment = if (placeCardAtTop) Alignment.TopCenter else Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 10.dp,
                shadowElevation = 12.dp,
                border = BorderStroke(1.5.dp, spotlightRingColor.copy(alpha = 0.72f)),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) cardBoundsInRoot = coords.boundsInRoot()
                    }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = kalpeColors.navyContainer
                            ) {
                                Text(
                                    text = "Paso ${safeIdx + 1}/$totalSteps",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = kalpeColors.onNavyContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = guideTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("standalone_tour_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar guía",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(totalSteps) { idx ->
                            Box(
                                modifier = Modifier
                                    .height(5.dp)
                                    .weight(if (idx == safeIdx) 2.2f else 1f)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            idx == safeIdx -> spotlightRingColor
                                            idx < safeIdx -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    )
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = safeIdx,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "onb_step_anim"
                    ) { idx ->
                        val active = steps[idx]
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
                                    text = active.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = active.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = active.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (active.proTip.isNotBlank()) {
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
                                            imageVector = Icons.Rounded.Lightbulb,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = active.proTip,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (tips.isNotEmpty()) {
                                TextButton(
                                    onClick = { showTipsDialog = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("standalone_open_tips_button")
                                ) {
                                    Icon(Icons.Rounded.TipsAndUpdates, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Consejos")
                                }
                            }
                            if (hasTarget) {
                                TextButton(
                                    onClick = { isPracticing = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("standalone_try_button")
                                ) {
                                    Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Probar")
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (safeIdx > 0) {
                                IconButton(
                                    onClick = { stepIndex -= 1 },
                                    modifier = Modifier.testTag("standalone_prev_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Paso anterior"
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    if (safeIdx < totalSteps - 1) stepIndex += 1 else onDismiss()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("standalone_next_button")
                            ) {
                                Text(if (safeIdx < totalSteps - 1) "Siguiente" else "Entendido")
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = if (safeIdx < totalSteps - 1) {
                                        Icons.AutoMirrored.Rounded.ArrowForward
                                    } else {
                                        Icons.Rounded.CheckCircle
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StandaloneTipsSheetDialog(
    title: String,
    subtitle: String,
    tips: List<OnboardingHelpTip>,
    stepsCount: Int,
    onStartVisualTour: () -> Unit,
    onActionTriggered: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.TipsAndUpdates,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, fontWeight = FontWeight.Bold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartVisualTour,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tips_start_visual_tour_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ver recorrido visual ($stepsCount espacios)")
                }

                HorizontalDivider()

                tips.forEach { tip ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = kalpeColors.navyContainer
                                ) {
                                    Text(
                                        text = tip.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = kalpeColors.onNavyContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = tip.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = tip.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (tip.actionLabel != null && tip.actionId != null) {
                                OutlinedButton(
                                    onClick = { onActionTriggered(tip.actionId) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("tip_action_${tip.actionId}")
                                ) {
                                    Text(tip.actionLabel)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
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
                    .testTag("tips_dialog_close_button")
            ) {
                Text("Cerrar")
            }
        }
    )
}
