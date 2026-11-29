package com.fliq.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether Instagram is the app on screen right now.
 * Set by ScrollDetectionService, watched by OverlayService to show or hide the counter.
 */
object InstagramState {
    private val _isOpen = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> = _isOpen.asStateFlow()

    fun set(open: Boolean) {
        _isOpen.value = open
    }
}
