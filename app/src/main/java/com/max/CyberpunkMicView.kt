package com.max

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.animation.ValueAnimator
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

class CyberpunkMicView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var isListening = false
    private var pulseProgress = 0f
    private var rotationAngle = 0f

    // সাইবারপাংক রঙ (নিয়ন সবুজ এবং লাল)
    private val neonGreen = Color.parseColor("#00FF41")
    private val neonRed = Color.parseColor("#FF003C")
    private val darkBg = Color.parseColor("#0D0D0D")

    private val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 8f
    }
    
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    private val rectF = RectF()

    private val pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1500
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            pulseProgress = it.animatedValue as Float
            invalidate()
        }
    }

    private val rotateAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            rotationAngle = it.animatedValue as Float
            invalidate()
        }
    }

    fun setListening(listening: Boolean) {
        if (isListening == listening) return
        isListening = listening
        if (listening) {
            pulseAnimator.start()
            rotateAnimator.start()
        } else {
            pulseAnimator.cancel()
            rotateAnimator.cancel()
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = (width.coerceAtMost(height) / 2f) - 20f

        if (isListening) {
            // ১. ঘুরন্ত আর্কস (Rotating Arcs)
            canvas.save()
            canvas.rotate(rotationAngle, cx, cy)
            mainPaint.color = neonGreen
            rectF.set(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawArc(rectF, 0f, 90f, false, mainPaint)
            canvas.drawArc(rectF, 180f, 90f, false, mainPaint)
            canvas.restore()

            canvas.save()
            canvas.rotate(-rotationAngle * 1.5f, cx, cy) // উল্টো দিকে ঘুরবে
            mainPaint.color = neonRed
            canvas.drawArc(rectF, 45f, 60f, false, mainPaint)
            canvas.drawArc(rectF, 225f, 60f, false, mainPaint)
            canvas.restore()

            // ২. ছোট থেকে বড় হয়ে মিলিয়ে যাওয়া বৃত্ত (Expanding Fading Circles)
            val expandRadius = radius + (pulseProgress * 30f)
            glowPaint.color = neonGreen
            glowPaint.alpha = ((1f - pulseProgress) * 255).toInt() // ফেড আউট হবে
            canvas.drawCircle(cx, cy, expandRadius, glowPaint)

            val expandRadius2 = radius + ((pulseProgress + 0.5f) % 1f * 30f)
            glowPaint.color = neonRed
            glowPaint.alpha = (((pulseProgress + 0.5f) % 1f * 255).toInt())
            // অ্যালফা উল্টো হবে
            glowPaint.alpha = (255 - ((pulseProgress + 0.5f) % 1f * 255)).toInt()
            canvas.drawCircle(cx, cy, expandRadius2, glowPaint)

        } else {
            // মাইক অফ থাকলে স্থির বৃত্ত (Static)
            mainPaint.color = Color.parseColor("#333333")
            canvas.drawCircle(cx, cy, radius, mainPaint)
        }
    }
}
