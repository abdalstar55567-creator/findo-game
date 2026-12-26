package com.abdalstar.findit

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom cartoon-style 5-point star with chunky rounded corners,
 * thick outline, warm golden shading, glossy highlight, and spring pop animation.
 */
class CartoonStarView(
    context: Context,
    private val showGlow: Boolean = false
) : View(context) {

    var filled: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var tiltDegrees: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    private var starScale: Float = 1f
    private val starPath = Path()
    private val sparklePath = Path()

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(200, 255, 255, 255)
    }

    fun prepareForPop() {
        starScale = 0f
        alpha = 0f
        invalidate()
    }

    fun animatePop(delayMs: Long, targetAlpha: Float = 1f) {
        postDelayed({
            alpha = targetAlpha
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 520L
                interpolator = OvershootInterpolator(2.3f)
                addUpdateListener { anim ->
                    starScale = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }, delayMs)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || starScale <= 0.01f) return

        val cx = w * 0.5f
        val cy = h * 0.52f
        val maxR = minOf(w, h) * (if (showGlow) 0.38f else 0.42f)
        val cornerRadius = maxR * 0.22f
        val pathEffect = CornerPathEffect(cornerRadius)

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(tiltDegrees)
        canvas.scale(starScale, starScale)

        if (showGlow && filled) {
            glowPaint.shader = RadialGradient(
                0f, 0f, maxR * 1.45f,
                intArrayOf(Color.argb(145, 255, 232, 85), Color.argb(0, 255, 210, 40)),
                floatArrayOf(0.2f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(0f, 0f, maxR * 1.45f, glowPaint)
        }

        // Offset cartoon drop shadow beneath the star
        buildStarPath(starPath, 0f, maxR * 0.12f, maxR, maxR * 0.52f)
        fillPaint.shader = null
        fillPaint.pathEffect = pathEffect
        fillPaint.color = Color.argb(95, 16, 26, 46)
        canvas.drawPath(starPath, fillPaint)

        // Main star body
        buildStarPath(starPath, 0f, 0f, maxR, maxR * 0.52f)
        if (filled) {
            fillPaint.shader = LinearGradient(
                0f, -maxR, 0f, maxR,
                intArrayOf(Color.rgb(255, 245, 102), Color.rgb(255, 198, 26), Color.rgb(245, 138, 12)),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
            strokePaint.color = Color.rgb(92, 48, 8)
        } else {
            fillPaint.shader = LinearGradient(
                0f, -maxR, 0f, maxR,
                intArrayOf(Color.rgb(66, 88, 122), Color.rgb(40, 56, 82)),
                null,
                Shader.TileMode.CLAMP
            )
            strokePaint.color = Color.rgb(19, 31, 49)
        }
        fillPaint.pathEffect = pathEffect
        canvas.drawPath(starPath, fillPaint)

        // Chunky cartoon outline
        strokePaint.pathEffect = pathEffect
        strokePaint.strokeWidth = (maxR * 0.18f).coerceAtLeast(3f)
        canvas.drawPath(starPath, strokePaint)

        // Glossy top-left shine dot & subtle mini sparkle on earned stars
        if (filled) {
            canvas.save()
            canvas.rotate(-22f)
            canvas.drawOval(
                -maxR * 0.34f, -maxR * 0.44f,
                -maxR * 0.04f, -maxR * 0.22f,
                shinePaint
            )
            canvas.restore()

            if (maxR >= 22f) {
                buildSparklePath(sparklePath, maxR * 0.72f, -maxR * 0.52f, maxR * 0.26f)
                canvas.drawPath(sparklePath, shinePaint)
            }
        }

        canvas.restore()
    }

    private fun buildStarPath(path: Path, cx: Float, cy: Float, outerR: Float, innerR: Float) {
        path.reset()
        val startAngle = -PI / 2.0
        for (i in 0 until 10) {
            val angle = startAngle + i * (PI / 5.0)
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun buildSparklePath(path: Path, cx: Float, cy: Float, radius: Float) {
        path.reset()
        val inner = radius * 0.30f
        for (i in 0 until 8) {
            val angle = i * (PI / 4.0)
            val r = if (i % 2 == 0) radius else inner
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }
}

/** Row of 3 arched cartoon stars (center star larger & slightly elevated). */
class CartoonStarsRowView(
    context: Context,
    sideSizeDp: Int,
    centerSizeDp: Int,
    private val showGlow: Boolean = false
) : LinearLayout(context) {

    private val starViews: List<CartoonStarView>

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
        clipChildren = false
        clipToPadding = false
        layoutDirection = View.LAYOUT_DIRECTION_LTR

        val left = CartoonStarView(context, showGlow).apply { tiltDegrees = -14f }
        val center = CartoonStarView(context, showGlow).apply { tiltDegrees = 0f }
        val right = CartoonStarView(context, showGlow).apply { tiltDegrees = 14f }
        starViews = listOf(left, center, right)

        val sidePx = dp(sideSizeDp)
        val centerPx = dp(centerSizeDp)
        val overlapMargin = -dp(if (showGlow) 6 else 2)

        addView(left, LayoutParams(sidePx, sidePx).apply {
            setMargins(0, dp(if (showGlow) 14 else 6), overlapMargin, 0)
        })
        addView(center, LayoutParams(centerPx, centerPx).apply {
            setMargins(0, 0, 0, dp(if (showGlow) 8 else 4))
        })
        addView(right, LayoutParams(sidePx, sidePx).apply {
            setMargins(overlapMargin, dp(if (showGlow) 14 else 6), 0, 0)
        })
    }

    fun setStars(earnedCount: Int) {
        val clamped = earnedCount.coerceIn(0, ScoringSystem.MAX_STARS)
        starViews.forEachIndexed { index, view ->
            view.filled = index < clamped
        }
    }

    fun animateStars(earnedCount: Int, startDelayMs: Long = 120L) {
        val clamped = earnedCount.coerceIn(0, ScoringSystem.MAX_STARS)
        starViews.forEachIndexed { index, view ->
            view.filled = index < clamped
            view.prepareForPop()
            val delay = startDelayMs + index * 190L
            view.animatePop(delay, targetAlpha = if (view.filled) 1f else 0.9f)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

/** Shared cartoon 3D comic-style backgrounds and bouncy buttons. */
object CartoonUi {

    fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    /** Creates a chunky rounded card/pill with a solid 3D bottom lip, thick border, and top gloss. */
    fun cartoonBox(
        context: Context,
        fillColor: Int,
        lipColor: Int,
        strokeColor: Int,
        cornerDp: Int = 18,
        lipDp: Int = 5,
        strokeDp: Int = 3,
        glossy: Boolean = true
    ): Drawable {
        val radius = dp(context, cornerDp).toFloat()
        val lipPx = dp(context, lipDp)
        val strokePx = dp(context, strokeDp)

        val shadowLip = GradientDrawable().apply {
            setColor(lipColor)
            cornerRadius = radius
            setStroke(strokePx, strokeColor)
        }
        val body = GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = radius
            setStroke(strokePx, strokeColor)
        }
        val layers = mutableListOf<Drawable>(shadowLip, body)
        if (glossy) {
            val gloss = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(65, 255, 255, 255), Color.argb(0, 255, 255, 255))
            ).apply {
                cornerRadii = floatArrayOf(radius, radius, radius, radius, radius * 0.4f, radius * 0.4f, radius * 0.4f, radius * 0.4f)
            }
            layers += gloss
        }
        return LayerDrawable(layers.toTypedArray()).apply {
            setLayerInset(0, 0, lipPx, 0, 0)
            setLayerInset(1, 0, 0, 0, lipPx)
            if (glossy) {
                setLayerInset(2, strokePx + dp(context, 4), strokePx + dp(context, 2), strokePx + dp(context, 4), lipPx + dp(context, 18))
            }
        }
    }

    /** Creates a chunky 3D cartoon pill button with tactile spring press feedback. */
    @SuppressLint("ClickableViewAccessibility")
    fun createCartoonButton(
        context: Context,
        label: String,
        fillColor: Int,
        lipColor: Int,
        strokeColor: Int,
        textColor: Int = Color.WHITE,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(textColor)
        gravity = Gravity.CENTER
        setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 13))
        setShadowLayer(2f, 0f, 2f, Color.argb(120, 15, 25, 45))
        background = cartoonBox(context, fillColor, lipColor, strokeColor, cornerDp = 16, lipDp = 4, strokeDp = 2)
        setOnClickListener { onClick() }
        setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(140)
                        .setInterpolator(OvershootInterpolator(2.0f)).start()
                }
            }
            false
        }
    }
}
