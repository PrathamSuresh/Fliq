package com.fliq.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fliq.app.ui.theme.Fliq
import com.fliq.app.ui.theme.FliqType

/** Click that answers by sinking slightly under the finger instead of a ripple. */
fun Modifier.pressable(
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(
        if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 900f), label = "press"
    )
    graphicsLayer {
        scaleX = 1f - 0.04f * press
        scaleY = 1f - 0.04f * press
        alpha = 1f - 0.25f * press.coerceIn(0f, 1f)
    }.clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
}

/** Solid pill button. [quiet] = outlined-by-tone version for secondary actions. */
@Composable
fun FliqButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    quiet: Boolean = false,
    enabled: Boolean = true
) {
    val c = Fliq.colors
    Box(
        modifier = modifier
            .pressable(enabled, onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 4.dp)
            .background(
                when {
                    !enabled -> c.line
                    quiet -> c.line
                    else -> c.ink
                },
                CircleShape
            )
            .padding(horizontal = 20.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = FliqType.row,
            color = when {
                !enabled -> c.inkMuted
                quiet -> c.ink
                else -> c.page
            },
            maxLines = 1
        )
    }
}

/** Text-only button with a full-size touch area. */
@Composable
fun PlainButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Fliq.colors.ink) {
    Box(
        modifier = modifier
            .pressable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = FliqType.row, color = color, maxLines = 1)
    }
}

/** Drawn switch. Purely visual: the row around it handles the tap. */
@Composable
private fun SwitchFace(on: Boolean, pressed: Boolean) {
    val c = Fliq.colors
    // Animates the amount, not the colours, so a theme change can fade them at the same time
    val lit by animateFloatAsState(if (on) 1f else 0f, label = "lit")
    val track = lerp(c.line, c.ink, lit)
    val thumb = lerp(c.inkMuted, c.page, lit)
    // The thumb stretches while held, then snaps across
    val thumbWidth by animateDpAsState(if (pressed) 31.dp else 25.dp, spring(0.7f, 700f), label = "width")
    val x by animateDpAsState(
        if (on) 55.dp - 4.dp - thumbWidth else 4.dp, spring(0.75f, 600f), label = "x"
    )
    Box(Modifier.size(55.dp, 33.dp).background(track, CircleShape)) {
        Box(
            Modifier
                .offset(x = x, y = 4.dp)
                .size(thumbWidth, 25.dp)
                .background(thumb, CircleShape)
        )
    }
}

@Composable
fun SwitchRow(title: String, description: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    RowFrame(
        title = title,
        description = description,
        modifier = Modifier.toggleable(
            value = on, interactionSource = source, indication = null,
            role = Role.Switch, onValueChange = onChange
        )
    ) { SwitchFace(on, pressed) }
}

/** Title and description on the left, one control on the right. */
@Composable
fun RowFrame(
    title: String,
    description: String?,
    modifier: Modifier = Modifier,
    titleColor: Color = Fliq.colors.ink,
    control: @Composable () -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = FliqType.row, color = titleColor)
            if (description != null) {
                Text(description, style = FliqType.note, color = Fliq.colors.inkMuted)
            }
        }
        Spacer(Modifier.width(20.dp))
        control()
    }
}

@Composable
fun Hairline() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Fliq.colors.line))
}

/** Icons are drawn, so no icon library is needed. */
enum class Glyph { SETTINGS, CLOSE, BACK, FORWARD }

@Composable
fun GlyphIcon(glyph: Glyph, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(24.dp)) {
        val u = size.width / 24f
        val w = 2f * u
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), w, StrokeCap.Round)
        when (glyph) {
            // Two faders
            Glyph.SETTINGS -> {
                line(3f, 8f, 12f, 8f); line(20f, 8f, 21f, 8f)
                drawCircle(color, 3f * u, Offset(16f * u, 8f * u), style = Stroke(w))
                line(12f, 16f, 21f, 16f); line(3f, 16f, 4f, 16f)
                drawCircle(color, 3f * u, Offset(8f * u, 16f * u), style = Stroke(w))
            }
            Glyph.CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            Glyph.BACK -> { line(14.5f, 5f, 7.5f, 12f); line(7.5f, 12f, 14.5f, 19f) }
            Glyph.FORWARD -> { line(9.5f, 6f, 15.5f, 12f); line(15.5f, 12f, 9.5f, 18f) }
        }
    }
}

@Composable
fun GlyphButton(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .pressable(enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { GlyphIcon(glyph, if (enabled) Fliq.colors.ink else Fliq.colors.line) }
}
