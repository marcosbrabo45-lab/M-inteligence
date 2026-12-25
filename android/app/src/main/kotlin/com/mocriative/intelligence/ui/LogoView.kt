package com.mocriative.intelligence.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import com.mocriative.intelligence.R

/** O "M" da marca. Em Performance recebe um único reflexo prateado ao abrir a Central. */
class LogoView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val gold = context.getColor(R.color.mo_gold)
    private val silver = context.getColor(R.color.mo_silver_light)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        typeface = Typeface.SERIF
        textAlign = Paint.Align.CENTER
    }
    private val shaderMatrix = Matrix()
    private var shader: LinearGradient? = null
    private var animator: ValueAnimator? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        paint.textSize = h * 0.95f
        shader = null
    }

    override fun onDraw(canvas: Canvas) {
        val baseline = height / 2f - (paint.ascent() + paint.descent()) / 2f
        canvas.drawText("M", width / 2f, baseline, paint)
    }

    fun shine() {
        if (width == 0) {
            post { if (isAttachedToWindow && width > 0) shine() }
            return
        }
        stop()
        val span = height.toFloat()
        val gradient = shader ?: LinearGradient(
            0f, 0f, span, span * 0.4f,
            intArrayOf(gold, silver, gold), floatArrayOf(0.3f, 0.5f, 0.7f), Shader.TileMode.CLAMP,
        ).also { shader = it }
        paint.shader = gradient
        val center = (width - span) / 2f
        animator = ValueAnimator.ofFloat(center - span, center + span).apply {
            duration = 1_100
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                shaderMatrix.setTranslate(it.animatedValue as Float, 0f)
                gradient.setLocalMatrix(shaderMatrix)
                invalidate()
            }
            start()
        }
    }

    fun stop() {
        animator?.cancel()
        animator = null
        paint.shader = null
        invalidate()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }
}
