package com.fliq.app.ui.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fliq.app.ui.components.FliqButton
import com.fliq.app.ui.components.Glyph
import com.fliq.app.ui.components.GlyphButton
import com.fliq.app.ui.components.PlainButton
import com.fliq.app.ui.components.tickHaptic
import com.fliq.app.ui.theme.Fliq
import com.fliq.app.ui.theme.FliqType
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private const val MAX_LIMIT = 9999
private const val START_LIMIT = 50   // where the ruler rests when no limit is set yet

/** Contents of the daily limit sheet: slide the ruler, or tap the number and type. */
@Composable
fun LimitEditor(current: Int, onSave: (Int) -> Unit, onClose: () -> Unit) {
    val c = Fliq.colors
    val focus = LocalFocusManager.current
    val start = if (current > 0) current else START_LIMIT
    var field by remember { mutableStateOf(TextFieldValue(start.toString())) }
    val value = field.text.toIntOrNull()
    val valid = value != null && value in 1..MAX_LIMIT

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Daily limit", style = FliqType.title, modifier = Modifier.weight(1f))
            GlyphButton(Glyph.CLOSE, "Cancel", onClose)
        }
        Text(
            "When you reach this many Reels in a day, the floating counter turns red and " +
                "FLIQ reminds you each time you open Instagram.",
            style = FliqType.body,
            color = c.inkMuted,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp)
        )

        Spacer(Modifier.height(20.dp))
        BasicTextField(
            value = field,
            onValueChange = { new ->
                field = new.copy(text = new.text.filter(Char::isDigit).take(4))
            },
            singleLine = true,
            textStyle = FliqType.number.copy(
                fontSize = 104.sp, lineHeight = 112.sp, color = c.ink, textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(c.ink),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Reels per day" }
        )
        Text("Reels a day", style = FliqType.note, color = c.inkMuted)

        Spacer(Modifier.height(20.dp))
        Ruler(
            value = (value ?: 1).coerceIn(1, MAX_LIMIT),
            onChange = {
                focus.clearFocus()
                val text = it.toString()
                field = TextFieldValue(text, TextRange(text.length))
            }
        )

        Spacer(Modifier.height(24.dp))
        FliqButton(
            label = "Save",
            onClick = { value?.let(onSave) },
            enabled = valid,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
        )
        if (current > 0) {
            PlainButton("Remove limit", onClick = { onSave(0) }, color = c.over)
        }
    }
}

/** A tape measure that slides under a fixed pointer, one notch per Reel. */
@Composable
private fun Ruler(value: Int, onChange: (Int) -> Unit) {
    val c = Fliq.colors
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val notchPx = with(LocalDensity.current) { 11.dp.toPx() }
    val position = remember { Animatable(value.toFloat()).apply { updateBounds(1f, MAX_LIMIT.toFloat()) } }
    val latest by rememberUpdatedState(value)
    var sliding by remember { mutableStateOf(false) }

    // Follow the typed number
    LaunchedEffect(value) {
        if (!sliding && position.value.roundToInt() != value) {
            position.animateTo(value.toFloat(), spring(1f, 300f))
        }
    }

    fun report() {
        val now = position.value.roundToInt().coerceIn(1, MAX_LIMIT)
        if (now != latest) {
            haptics.performHapticFeedback(tickHaptic)
            onChange(now)
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .semantics {
                contentDescription = "Daily limit ruler"
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 1f..300f, 298)
                setProgress { target ->
                    onChange(target.roundToInt().coerceIn(1, MAX_LIMIT))
                    true
                }
            }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { dx ->
                    scope.launch {
                        position.snapTo(position.value - dx / notchPx)
                        report()
                    }
                },
                onDragStarted = { sliding = true },
                onDragStopped = { velocity ->
                    scope.launch {
                        position.animateDecay(-velocity / notchPx, exponentialDecay(1.6f)) { report() }
                        position.animateTo(position.value.roundToInt().toFloat(), spring(0.8f, 500f))
                        report()
                        sliding = false
                    }
                }
            )
    ) {
        val notch = notchPx
        val middle = size.width / 2f
        val reach = middle / notch
        val first = floor(position.value - reach).toInt().coerceAtLeast(1)
        val last = ceil(position.value + reach).toInt().coerceAtMost(MAX_LIMIT)
        for (n in first..last) {
            val x = middle + (n - position.value) * notch
            val fade = 1f - (abs(x - middle) / middle).coerceIn(0f, 1f).let { it * it }
            val length = when { n % 10 == 0 -> 34.dp; n % 5 == 0 -> 24.dp; else -> 15.dp }.toPx()
            drawLine(
                if (n % 10 == 0) c.ink else c.inkMuted,
                Offset(x, 0f), Offset(x, length), 1.5.dp.toPx(), StrokeCap.Round, alpha = fade
            )
            if (n % 10 == 0) {
                val text = measurer.measure(n.toString(), FliqType.tick)
                drawText(text, c.inkMuted, Offset(x - text.size.width / 2f, 54.dp.toPx()), alpha = fade)
            }
        }
        drawLine(c.over, Offset(middle, -8.dp.toPx()), Offset(middle, 46.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
    }
}
