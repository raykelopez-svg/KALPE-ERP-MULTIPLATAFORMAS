package com.kalpe.app.ui.components

import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Registry to track screen target bounding boxes in real-time for live visual spotlighting.
 */
object SpotlightTargetRegistry {
    private val _targetBounds = MutableStateFlow<Map<String, Rect>>(emptyMap())
    val targetBounds: StateFlow<Map<String, Rect>> = _targetBounds.asStateFlow()

    fun updateTarget(key: String, rect: Rect) {
        val current = _targetBounds.value
        if (current[key] != rect) {
            _targetBounds.value = current + (key to rect)
        }
    }

    fun clearTarget(key: String) {
        val current = _targetBounds.value
        if (current.containsKey(key)) {
            _targetBounds.value = current - key
        }
    }
}
