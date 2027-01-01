package com.fliq.app.ui.components

import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.fliq.app.R
import com.fliq.app.ui.theme.FliqType
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The spool: one day of Reels drawn as film wound on a reel.
 *
 * Every Reel is one ring, first of the day at the centre. Ads are yellow. The rim is the
 * daily limit, and rings wound past it are red. The spool is always black, whatever the
 * theme, and the only thing lighting it is a pair of highlights that follow the phone's tilt.
 */

/** How the rings are laid out for a given day. All radii are fractions of the spool's radius. */
class Winding(count: Int, target: Int) {
    /** Thickness of one Reel. Shrinks once the day runs so far past the limit that it wouldn't fit. */
    val perReel: Float = minOf(
        (RIM - HUB) / target.coerceAtLeast(1),
        (1f - HUB) / count.coerceAtLeast(1)
    )
    val plateRadius: Float = maxOf(HUB + perReel * maxOf(count, target), RIM)

    companion object {
        const val HUB = 0.40f       // centre, holds the number
        const val RIM = 0.90f       // where the limit sits on a normal day
    }
}

// Light falling on fine grooves: two opposite highlights, cool on one edge, warm on the other
private val filmLight = arrayOf(
    0.00f to Color(0xFF111114),
    0.16f to Color(0xFF0C0C0E),
    0.235f to Color(0xFF1C1F24),
    0.295f to Color(0xFF59616C),
    0.333f to Color(0xFFC9CDD2),
    0.368f to Color(0xFF6E6762),
    0.42f to Color(0xFF1F1D1D),
    0.52f to Color(0xFF0C0C0E),
    0.66f to Color(0xFF0E0E11),
    0.735f to Color(0xFF23272E),
    0.795f to Color(0xFF7F8A99),
    0.833f to Color(0xFFFFFFFF),
    0.868f to Color(0xFFA09489),
    0.925f to Color(0xFF242122),
    1.00f to Color(0xFF111114)
)

/** Same light on coloured film. */
private fun tintedLight(base: Color): Array<Pair<Float, Color>> {
    val shade = lerp(base, Color.Black, 0.42f)
    val shine = lerp(base, Color.White, 0.75f)
    return arrayOf(
        0.00f to shade, 0.22f to shade, 0.333f to lerp(base, shine, 0.6f), 0.44f to shade,
        0.70f to shade, 0.79f to base, 0.833f to shine, 0.88f to base, 0.95f to shade, 1.00f to shade
    )
}

val FilmYellow = Color(0xFFFFC233)
val FilmRed = Color(0xFFFF4336)

/** Repeatable "random" number from 0 to 1, so each ring catches the light a little differently. */
private fun grain(i: Int): Float {
    val x = sin(i * 127.1f + 11.7f) * 43758.547f
    return x - floor(x)
}

/**
 * Back plate and film, with the light at a fixed angle. Rotating the finished picture moves
 * the light, so this only has to be redrawn when the number of rings changes.
 *
 * @param shown rings wound so far; fractional while winding
 */
fun DrawScope.drawFilm(ads: List<Boolean>, shown: Float, winding: Winding, limit: Int) {
    val r = size.minDimension / 2f
    val hub = Winding.HUB * r
    val hair = 1.dp.toPx()

    val film = Brush.sweepGradient(*filmLight, center = center)
    val yellow = Brush.sweepGradient(*tintedLight(FilmYellow), center = center)
    val red = Brush.sweepGradient(*tintedLight(FilmRed), center = center)

    val plate = winding.plateRadius * r
    drawCircle(Color(0xFF0B0B0D), plate)
    drawCircle(film, plate, alpha = 0.16f)
    drawCircle(film, plate - hair / 2, style = Stroke(hair), alpha = 0.75f)

    // Film, inside out. When one Reel would be thinner than two pixels, a ring stands for several.
    val perReelPx = winding.perReel * r
    val group = ceil(2.4f / perReelPx).toInt().coerceAtLeast(1)
    val rings = ceil(shown / group).toInt()
    var adsSoFar = 0
    var adRingsDrawn = 0
    for (i in 0 until rings) {
        val from = i * group
        val to = minOf(from + group, ceil(shown).toInt())
        for (k in from until to) if (ads.getOrElse(k) { false }) adsSoFar++
        val isAd = adsSoFar > adRingsDrawn * group
        if (isAd) adRingsDrawn++
        val isOver = limit > 0 && from >= limit

        // With a very small limit one Reel is a wide band, so give it several fine grooves
        val width = perReelPx * minOf(group.toFloat(), shown - from)
        val grooves = (width / 4.dp.toPx()).toInt().coerceAtLeast(1)
        val fine = width / grooves
        for (j in 0 until grooves) {
            val g = grain(i * 31 + j)
            rotate((g - 0.5f) * 9f) {
                drawCircle(
                    brush = when { isOver -> red; isAd -> yellow; else -> film },
                    radius = hub + perReelPx * from + fine * (j + 0.5f),
                    style = Stroke(fine),
                    alpha = if (isAd || isOver) 0.86f + 0.14f * g else 0.62f + 0.38f * g
                )
            }
        }
        // Groove between this ring and the next
        drawCircle(
            Color.Black, hub + perReelPx * from + width,
            style = Stroke(minOf(hair * 0.5f, perReelPx * group * 0.3f)), alpha = 0.6f
        )
    }
}

/**
 * The parts that visibly turn: the limit engraved on the rim, and the hub.
 * @param spin degrees the spool is turned
 */
fun DrawScope.drawHub(
    shown: Float,
    winding: Winding,
    spin: Float,
    rimText: String? = null,
    rimPaint: Paint? = null
) {
    val r = size.minDimension / 2f
    val hub = Winding.HUB * r
    val hair = 1.dp.toPx()

    // Engraved limit
    if (rimText != null && rimPaint != null) {
        val radius = winding.plateRadius * r - rimPaint.textSize * 1.35f
        val filmEdge = (Winding.HUB + winding.perReel * shown) * r
        if (radius > filmEdge + hair * 2) {
            val path = Path().apply {
                addArc(
                    center.x - radius, center.y - radius, center.x + radius, center.y + radius,
                    -180f + spin, 180f
                )
            }
            drawContext.canvas.nativeCanvas.drawTextOnPath(rimText, path, 0f, 0f, rimPaint)
        }
    }

    // Hub: polished edge, three drive slots, flat centre
    drawCircle(Color.Black, hub)
    val edge = Brush.linearGradient(
        0f to Color(0xFFE9EBEE), 0.38f to Color(0xFF4A4B50), 0.62f to Color(0xFF1B1B1E), 1f to Color(0xFF8B8D93),
        start = Offset(center.x - hub * 0.7f, center.y - hub),
        end = Offset(center.x + hub * 0.7f, center.y + hub)
    )
    drawCircle(edge, hub, style = Stroke(hair * 1.5f))
    drawCircle(Color(0xFF1D1D20), hub * 0.93f, style = Stroke(hair))
    rotate(spin) {
        repeat(3) { i ->
            rotate(60f + i * 120f) {
                drawRoundRect(
                    Color(0xFF3A3B40),
                    topLeft = Offset(center.x - 1.5.dp.toPx(), center.y - hub * 0.93f - 2.5.dp.toPx()),
                    size = Size(3.dp.toPx(), 9.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx())
                )
            }
        }
    }
}

/**
 * The interactive spool on the dashboard. Winds itself up when the day changes, spins when
 * flicked sideways, and settles upright again.
 *
 * @param dayKey changes when a different day is shown
 * @param target Reels that fill the spool to the rim: the limit, or a stand-in when there is none
 */
@Composable
fun Spool(
    dayKey: Any,
    count: Int,
    ads: List<Boolean>,
    limit: Int,
    target: Int,
    caption: String,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val light = rememberTiltLight()

    // Winding: runs 0 to 1, carrying the ring count from what was shown to the new count
    val wind = remember { Animatable(1f) }
    var windFrom by remember { mutableFloatStateOf(0f) }
    var windTo by remember { mutableIntStateOf(0) }
    val shown by remember { derivedStateOf { windFrom + (windTo - windFrom) * wind.value } }
    var windTurns by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(dayKey, count) {
        val change = count - shown
        if (change == 0f) return@LaunchedEffect
        val from = shown
        wind.snapTo(0f)
        windFrom = from
        windTo = count
        windTurns = change.coerceIn(-30f, 30f) / 30f * 540f
        wind.animateTo(
            1f,
            tween(
                durationMillis = (500 + abs(change) * 18f).toInt().coerceAtMost(1700),
                easing = CubicBezierEasing(0.16f, 0.9f, 0.24f, 1f)
            )
        )
    }

    // Flicking
    val turn = remember { Animatable(0f) }
    var lastNotch by remember { mutableIntStateOf(0) }
    fun feelNotch() {
        val notch = (turn.value / 20f).toInt()
        if (notch != lastNotch) {
            lastNotch = notch
            haptics.performHapticFeedback(tickHaptic)
        }
    }

    val rimPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(context, R.font.hanken_grotesk_medium)
            textSize = with(density) { 11.dp.toPx() }
            color = Color(0xFF8E9097).toArgb()
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.02f
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clearAndSetSemantics { contentDescription = "$count $caption" }
            .pointerInput(Unit) {
                val velocity = VelocityTracker()
                var direction = 1f
                detectHorizontalDragGestures(
                    onDragStart = { at ->
                        // Below the centre, dragging right turns the spool the other way
                        direction = if (at.y > size.height / 2f) -1f else 1f
                        velocity.resetTracking()
                    },
                    onDragEnd = {
                        val degrees = velocity.calculateVelocity().x * direction * 0.28f
                        scope.launch {
                            turn.animateDecay(degrees, exponentialDecay(frictionMultiplier = 0.45f)) { feelNotch() }
                            val upright = (turn.value / 360f).roundToInt() * 360f
                            turn.animateTo(upright, spring(dampingRatio = 0.72f, stiffness = 40f))
                            turn.snapTo(0f)
                        }
                    },
                    onHorizontalDrag = { change, dx ->
                        velocity.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                        scope.launch {
                            turn.snapTo(turn.value + dx * direction * 0.28f)
                            feelNotch()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        fun spin() = turn.value - (1f - wind.value) * windTurns
        fun winding() = Winding(maxOf(count, ceil(shown).toInt()), target)

        // Drawn once into its own layer, then only rotated, so tilting and flicking stay smooth
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // The highlights stay put while the spool turns, but a real disc wobbles a little
                    rotationZ = light.floatValue + 2.5f * sin(spin() * PI.toFloat() / 180f)
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawBehind { drawFilm(ads, shown, winding(), limit) }
        )
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawHub(shown, winding(), spin(), if (limit > 0) "Limit $limit" else null, rimPaint)
            }
        )

        // Number in the hub, sized to fit however many digits there are
        val hubWidth = maxWidth * Winding.HUB
        val digits = maxOf(count, 0).toString().length
        val numberSize = with(density) {
            (hubWidth * when (digits) { 1, 2 -> 0.56f; 3 -> 0.47f; else -> 0.36f }).toSp()
        }
        val captionSize = with(density) { (hubWidth * 0.092f).coerceIn(11.dp, 16.dp).toSp() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = shown.roundToInt().toString(),
                style = FliqType.number.copy(fontSize = numberSize, lineHeight = numberSize * 1.02f),
                color = Color.White,
                maxLines = 1
            )
            Text(
                text = caption,
                style = FliqType.tick.copy(fontSize = captionSize),
                color = Color(0xFFA6A7AD),
                maxLines = 1
            )
        }
    }
}

/** Light tick for each notch; the finer one exists from Android 14. */
internal val tickHaptic: HapticFeedbackType
    get() = if (Build.VERSION.SDK_INT >= 34) HapticFeedbackType.SegmentFrequentTick
            else HapticFeedbackType.TextHandleMove

/**
 * Angle of the light, driven by how the phone is held. Uses the gravity sensor (no
 * permission needed) and only while the dashboard is on screen.
 */
@Composable
private fun rememberTiltLight(): FloatState {
    val angle = remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // x: tilt left/right. y: tilt towards or away, 6 = a comfortable reading angle
                val goal = event.values[0] * -9f + (event.values[1] - 6f) * 4f
                angle.floatValue += (goal - angle.floatValue) * 0.12f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager?.unregisterListener(listener) }
    }
    return angle
}
