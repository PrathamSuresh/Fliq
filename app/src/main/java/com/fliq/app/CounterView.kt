package com.fliq.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.res.ResourcesCompat
import kotlin.math.ceil

/**
 * The floating counter: a small black pill with a tiny spool and today's count.
 * The spool fills as you approach the daily limit and turns a notch for every Reel.
 * At the limit the whole pill goes red and grows a little, so it gets in the way a bit.
 *
 * A plain View, not Compose: Compose needs a lifecycle owner that a Service doesn't have.
 */
class CounterView(context: Context) : View(context) {

    private var count = 0
    private var limit = 0
    private val overLimit get() = limit > 0 && count >= limit

    private var turn = 0f
    private var spin: ValueAnimator? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ResourcesCompat.getFont(context, R.font.hanken_grotesk_semibold)
        color = Color.WHITE
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val label get() = "$count ${if (count == 1) "Reel" else "Reels"}"
    private val discSize get() = text.textSize * 1.55f
    private val edge get() = dp(if (overLimit) 9f else 7f)

    init { show(0, 0) }

    fun show(newCount: Int, newLimit: Int) {
        val added = newCount - count
        count = newCount
        limit = newLimit
        text.textSize = sp(if (overLimit) 17f else 14f)
        contentDescription = "FLIQ, $label today"
        requestLayout()
        invalidate()
        if (added == 1 && isAttachedToWindow) turnOneNotch()
    }

    private fun turnOneNotch() {
        spin?.cancel()
        spin = ValueAnimator.ofFloat(-90f, 0f).apply {
            duration = 420
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener { turn = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        spin?.cancel()
        turn = 0f
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = edge + discSize + dp(7f) + text.measureText(label) + edge * 1.9f
        setMeasuredDimension(ceil(w).toInt(), ceil(discSize + edge * 2).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()

        // Pill, with a faint edge so it stays visible over dark Reels
        paint.style = Paint.Style.FILL
        paint.color = if (overLimit) Color.rgb(200, 34, 24) else Color.BLACK
        canvas.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, paint)
        val line = dp(1f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = line
        paint.color = Color.argb(if (overLimit) 90 else 56, 255, 255, 255)
        canvas.drawRoundRect(
            line / 2, line / 2, width - line / 2, h - line / 2, h / 2, h / 2, paint
        )

        drawDisc(canvas, edge + discSize / 2, h / 2, discSize / 2)

        val baseline = h / 2 - (text.ascent() + text.descent()) / 2
        canvas.drawText(label, edge + discSize + dp(7f), baseline, text)
    }

    private fun drawDisc(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        // Plate
        paint.style = Paint.Style.FILL
        paint.color = if (overLimit) Color.WHITE else Color.rgb(58, 59, 64)
        canvas.drawCircle(cx, cy, r, paint)

        // Film wound so far: hub to rim as the count goes from 0 to the limit
        val hub = r * 0.36f
        if (!overLimit) {
            val filled = if (limit > 0) count / limit.toFloat() else 1f
            paint.color = Color.rgb(236, 237, 240)
            canvas.drawCircle(cx, cy, hub + (r - hub) * filled.coerceIn(0f, 1f), paint)
        }

        // Hub, and the loose end of the film: one slit, so the turn is visible
        paint.color = if (overLimit) Color.rgb(200, 34, 24) else Color.BLACK
        canvas.drawCircle(cx, cy, hub, paint)
        canvas.save()
        canvas.rotate(turn, cx, cy)
        paint.strokeWidth = r * 0.16f
        canvas.drawLine(cx, cy, cx + r * 0.8f, cy - r * 0.8f, paint)
        canvas.restore()
    }
}
