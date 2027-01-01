package com.fliq.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.fliq.app.ui.theme.Fliq
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Where a sheet is. [hidden] runs from 1 (off screen) to 0 (fully up). The finger and
 * the springs both move this one number, so a sheet can be caught mid-flight.
 */
@Stable
class SheetState(private val scope: CoroutineScope) {
    val hidden = Animatable(1f)
    var isMounted by mutableStateOf(false)
        private set
    internal var heightPx by mutableFloatStateOf(1f)

    /** 0 = closed, 1 = open. The dashboard uses it to step back. */
    val openness: Float get() = (1f - hidden.value).coerceIn(0f, 1f)

    fun open() {
        isMounted = true
        scope.launch { hidden.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 320f)) }
    }

    fun close(velocity: Float = 0f) {
        scope.launch {
            hidden.animateTo(1f, spring(Spring.DampingRatioNoBouncy, 380f), velocity)
            isMounted = false
        }
    }

    internal fun dragBy(px: Float) {
        scope.launch { hidden.snapTo((hidden.value + px / heightPx).coerceIn(0f, 1f)) }
    }

    internal fun release(velocityPx: Float) {
        val v = velocityPx / heightPx
        if (v > 1.2f || (hidden.value > 0.3f && v > -0.5f)) close(v) else open()
    }
}

@Composable
fun rememberSheetState(): SheetState {
    val scope = rememberCoroutineScope()
    return remember { SheetState(scope) }
}

@Composable
fun BoxScope.FliqSheet(
    state: SheetState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    if (!state.isMounted) return
    BackHandler { state.close() }

    // Tapping the dimmed dashboard closes the sheet
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = state.openness * 0.5f }
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) { state.close() }
            .clearAndSetSemantics { }
    )

    // Pulling down when the list is already at the top drags the whole sheet
    val pull = remember(state) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0 && state.hidden.value > 0f && source == NestedScrollSource.UserInput) {
                    state.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0 && source == NestedScrollSource.UserInput) {
                    state.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (state.hidden.value > 0f) {
                    state.release(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .widthIn(max = 620.dp)
            .fillMaxWidth()
            .onSizeChanged { state.heightPx = it.height.toFloat().coerceAtLeast(1f) }
            .graphicsLayer { translationY = state.hidden.value * size.height }
            .clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp))
            .background(Fliq.colors.sheet)
            .pointerInput(Unit) { detectTapGestures { } }   // taps on the sheet don't reach the scrim
            .nestedScroll(pull)
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { state.dragBy(it) },
                onDragStopped = { state.release(it) }
            ),
        content = content
    )
}
