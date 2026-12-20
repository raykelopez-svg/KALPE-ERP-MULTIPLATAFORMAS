package com.kalpe.app.ui.components

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live registry tracking visible screen bounding boxes (in root coordinates)
 * so the interactive coach-mark tour can cut out, illuminate, and point directly
 * at real buttons, tabs, bars, and spaces across the entire application.
 */
object SpotlightTargetRegistry {
    private val _targetBounds = MutableStateFlow<Map<String, Rect>>(emptyMap())
    val targetBounds: StateFlow<Map<String, Rect>> = _targetBounds.asStateFlow()

    fun updateTarget(key: String, rect: Rect) {
        if (key.isBlank()) return
        if (rect.width <= 1f || rect.height <= 1f) {
            clearTarget(key)
            return
        }
        val current = _targetBounds.value
        val prev = current[key]
        // Avoid spamming state updates for sub-pixel layout jitter
        if (prev == null ||
            kotlin.math.abs(prev.left - rect.left) > 1f ||
            kotlin.math.abs(prev.top - rect.top) > 1f ||
            kotlin.math.abs(prev.right - rect.right) > 1f ||
            kotlin.math.abs(prev.bottom - rect.bottom) > 1f
        ) {
            _targetBounds.value = current + (key to rect)
        }
    }

    fun clearTarget(key: String) {
        val current = _targetBounds.value
        if (current.containsKey(key)) {
            _targetBounds.value = current - key
        }
    }

    fun findFirstVisible(keys: List<String>, boundsMap: Map<String, Rect>): Rect? {
        for (k in keys) {
            if (k.isBlank()) continue
            val r = boundsMap[k]
            if (r != null && r.width > 1f && r.height > 1f) return r
        }
        return null
    }
}

/**
 * Registers this composable's live screen bounds in [SpotlightTargetRegistry] while attached,
 * and cleans up automatically when leaving composition so stale rects never linger.
 */
fun Modifier.spotlightTarget(key: String): Modifier = composed {
    DisposableEffect(key) {
        onDispose {
            SpotlightTargetRegistry.clearTarget(key)
        }
    }
    this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            SpotlightTargetRegistry.updateTarget(key, coords.boundsInRoot())
        }
    }
}
