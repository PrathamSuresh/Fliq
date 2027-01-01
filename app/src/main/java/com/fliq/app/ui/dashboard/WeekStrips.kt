package com.fliq.app.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fliq.app.ui.theme.Fliq
import com.fliq.app.ui.theme.FliqType
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private val StripHeight = 150.dp
private val FrameStep = 3.5.dp   // one frame plus the gap above it

/** Height of the chart with a full-height strip: the strip plus the number above and the name below. */
@Composable
fun weekStripsHeight(): Dp =
    StripHeight + 24.dp + with(LocalDensity.current) { FliqType.tick.lineHeight.toDp() } * 2

/**
 * Seven days as strips of film standing on end: the same rings as the spool, seen
 * from the side. One frame is one Reel, or several on heavy weeks so the tallest day fits.
 * Tapping a day puts it on the spool.
 */
@Composable
fun WeekStrips(
    week: List<DayStat>,
    selected: LocalDate?,
    limit: Int,
    onSelect: (DayStat) -> Unit
) {
    val c = Fliq.colors
    val most = week.maxOf { it.reels }.coerceAtLeast(1)
    val framesThatFit = (StripHeight / FrameStep).toInt()
    val perFrame = ceil(most / framesThatFit.toFloat()).toInt().coerceAtLeast(1)
    // Quiet weeks get thicker frames instead of a mostly empty chart
    val step = (StripHeight / ceil(most / perFrame.toFloat())).coerceIn(FrameStep, 9.dp)

    Box {
        // Daily limit, when it falls inside the chart. Behind the strips and numbers
        val limitFrames = limit / perFrame.toFloat()
        if (limit in 1..most) {
            // Lines up with the foot of the strips: day name plus the space around it
            val labelHeight = with(LocalDensity.current) { FliqType.tick.lineHeight.toDp() } + 18.dp
            val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 8f))
            Canvas(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = labelHeight)
                    .fillMaxWidth()
                    .height(step * limitFrames)
            ) {
                drawLine(c.over, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx(), pathEffect = dash)
            }
        }

        Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.Bottom) {
            week.forEach { day ->
                val isSelected = day.date == selected
                val lit by animateFloatAsState(if (isSelected) 1f else 0f, label = "lit")
                val ink = lerp(c.inkMuted.copy(alpha = 0.55f), c.ink, lit)
                val name = if (day.isToday) "Today"
                    else day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .selectable(
                            selected = isSelected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(day) }
                        )
                        .semantics { contentDescription = "$name, ${day.reels} Reels, ${day.ads} ads" },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        day.reels.toString(),
                        style = FliqType.tick,
                        color = if (isSelected) c.ink else c.inkMuted,
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .background(c.page)     // breaks the limit line where it passes
                            .padding(horizontal = 3.dp)
                            .clearAndSetSemantics { }
                    )
                    Strip(day, perFrame, step.value, ink, adAlpha = 0.55f + 0.45f * lit)
                    Text(
                        name,
                        style = FliqType.tick,
                        color = if (isSelected) c.ink else c.inkMuted,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp).clearAndSetSemantics { }
                    )
                }
            }
        }
    }
}

@Composable
private fun Strip(day: DayStat, perFrame: Int, stepDp: Float, ink: Color, adAlpha: Float) {
    val ad = Fliq.colors.ad
    val frames = ceil(day.reels / perFrame.toFloat()).toInt()
    val adFrames = (day.ads / perFrame.toFloat()).roundToInt().coerceIn(if (day.ads > 0) 1 else 0, frames)

    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .height((stepDp * frames.coerceAtLeast(1)).dp)
    ) {
        val step = stepDp.dp.toPx()
        val gap = 1.dp.toPx()
        if (frames == 0) {
            drawRect(ink, Offset(0f, size.height - gap), Size(size.width, gap), alpha = 0.5f)
        }
        for (i in 0 until frames) {
            val isAd = i < adFrames          // ads stand at the bottom, so days can be compared
            drawRect(
                color = if (isAd) ad else ink,
                topLeft = Offset(0f, size.height - (i + 1) * step + gap),
                size = Size(size.width, step - gap),
                alpha = if (isAd) adAlpha else 1f
            )
        }
    }
}
