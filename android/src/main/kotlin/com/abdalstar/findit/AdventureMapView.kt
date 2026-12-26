package com.abdalstar.findit

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Candy Crush-style winding vertical adventure map for a single Findo chapter.
 * Draws a themed cartoon landscape, glowing S-curve path, decorative props,
 * and interactive chunky 3D circular stage medallions flowing bottom -> top.
 */
class AdventureMapView(
    context: Context,
    private val chapter: WorldChapter,
    private val stages: List<StageDefinition>,
    private val unlockedLevel: Int,
    private val bestStarsProvider: (Int) -> Int,
    private val bestScoreProvider: (Int) -> Int,
    private val stageTitleProvider: (Int) -> String,
    private val soonLabel: String,
    private val onStageClick: (StageDefinition, Boolean) -> Unit
) : FrameLayout(context) {

    private val mapHeightDp = maxOf(520, stages.size * 190 + 130)
    private val nodePoints = mutableListOf<Pair<Float, Float>>() // normalized (xFrac, yFrac)

    init {
        clipChildren = false
        clipToPadding = false
        layoutDirection = View.LAYOUT_DIRECTION_LTR

        // Compute pleasing S-curve coordinates flowing from bottom to top.
        val xPattern = floatArrayOf(0.28f, 0.72f, 0.34f, 0.68f, 0.32f)
        val bottomFrac = 0.80f
        val topFrac = 0.20f
        val step = if (stages.size > 1) (bottomFrac - topFrac) / (stages.size - 1) else 0f
        stages.forEachIndexed { index, _ ->
            val xFrac = xPattern[index % xPattern.size]
            val yFrac = bottomFrac - index * step
            nodePoints += xFrac to yFrac
        }

        // Background painted scenery + winding trail
        val backdrop = MapSceneryView(context, chapter, nodePoints, stages, unlockedLevel)
        addView(backdrop, LayoutParams(LayoutParams.MATCH_PARENT, dp(mapHeightDp)))

        // Position stage medallions once width is known (or immediately on layout)
        addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
            val w = right - left
            if (w > 0 && childCount == 1) {
                post {
                    if (childCount == 1 && width > 0) {
                        populateNodes(width, dp(mapHeightDp))
                    }
                }
            }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val heightSpec = MeasureSpec.makeMeasureSpec(dp(mapHeightDp), MeasureSpec.EXACTLY)
        super.onMeasure(widthMeasureSpec, heightSpec)
    }

    private fun populateNodes(totalW: Int, totalH: Int) {
        val nodeBoxW = dp(154)
        val nodeBoxH = dp(148)
        val halfW = nodeBoxW / 2
        val halfH = nodeBoxH / 2

        stages.forEachIndexed { index, stage ->
            val (xFrac, yFrac) = nodePoints[index]
            val isUnlocked = stage.id <= unlockedLevel
            val isCurrent = stage.id == unlockedLevel && stage.playable
            val bestStars = bestStarsProvider(stage.id)
            val bestScore = bestScoreProvider(stage.id)
            val node = createStageMedallion(stage, isUnlocked, isCurrent, bestStars, bestScore)

            val cx = (totalW * xFrac).toInt()
            val cy = (totalH * yFrac).toInt()
            val lp = LayoutParams(nodeBoxW, nodeBoxH).apply {
                leftMargin = (cx - halfW).coerceIn(dp(6), (totalW - nodeBoxW - dp(6)).coerceAtLeast(dp(6)))
                topMargin = (cy - halfH).coerceIn(dp(8), (totalH - nodeBoxH - dp(8)).coerceAtLeast(dp(8)))
            }
            addView(node, lp)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createStageMedallion(
        stage: StageDefinition,
        unlocked: Boolean,
        isCurrent: Boolean,
        bestStars: Int,
        bestScore: Int
    ): View {
        val theme = chapterColors(chapter)
        val holder = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
            setOnClickListener { onStageClick(stage, unlocked) }
            setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.animate().scaleX(1f).scaleY(1f).setDuration(150)
                            .setInterpolator(OvershootInterpolator(2.2f)).start()
                    }
                }
                false
            }
        }

        // Stars arc perched above unlocked nodes
        if (unlocked && stage.playable) {
            val stars = CartoonStarsRowView(context, sideSizeDp = 20, centerSizeDp = 26, showGlow = bestStars == 3)
            stars.setStars(bestStars)
            holder.addView(stars, LinearLayout.LayoutParams(-2, -2).apply {
                bottomMargin = -dp(6)
            })
        } else {
            val spacer = View(context)
            holder.addView(spacer, LinearLayout.LayoutParams(dp(1), dp(18)))
        }

        // Chunky 3D circular medallion
        val circleFrame = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        val circleSize = dp(if (isCurrent) 80 else 72)

        if (isCurrent) {
            val pulseRing = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(125, 255, 232, 85))
                    setStroke(dp(3), Color.rgb(255, 214, 52))
                }
            }
            circleFrame.addView(pulseRing, LayoutParams(circleSize + dp(18), circleSize + dp(18), Gravity.CENTER))
            ObjectAnimator.ofFloat(pulseRing, View.SCALE_X, 0.94f, 1.18f).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
            ObjectAnimator.ofFloat(pulseRing, View.SCALE_Y, 0.94f, 1.18f).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
            ObjectAnimator.ofFloat(pulseRing, View.ALPHA, 0.85f, 0.25f).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
        }

        val medallion = FrameLayout(context).apply {
            background = createMedallionDrawable(
                fillColor = when {
                    unlocked && stage.playable -> theme.nodeFill
                    unlocked -> Color.rgb(74, 96, 128)
                    else -> Color.rgb(48, 62, 84)
                },
                lipColor = when {
                    unlocked && stage.playable -> theme.nodeLip
                    unlocked -> Color.rgb(42, 58, 82)
                    else -> Color.rgb(26, 36, 52)
                },
                strokeColor = if (unlocked && stage.playable) Color.rgb(255, 240, 175) else Color.rgb(20, 30, 48)
            )
            alpha = if (unlocked && stage.playable) 1f else if (unlocked) 0.88f else 0.72f
        }
        val iconView = TextView(context).apply {
            text = if (unlocked) stage.icon else "🔒"
            textSize = if (unlocked) 30f else 24f
            gravity = Gravity.CENTER
        }
        medallion.addView(iconView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            bottomMargin = dp(4)
        })
        circleFrame.addView(medallion, LayoutParams(circleSize, circleSize, Gravity.CENTER))

        // Stage number pill overlapping bottom edge of the medallion
        val numPill = TextView(context).apply {
            text = "${stage.id}"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(9), dp(1), dp(9), dp(2))
            background = CartoonUi.cartoonBox(
                context,
                fillColor = if (unlocked && stage.playable) Color.rgb(255, 112, 67) else Color.rgb(52, 68, 92),
                lipColor = if (unlocked && stage.playable) Color.rgb(176, 54, 20) else Color.rgb(28, 38, 54),
                strokeColor = Color.rgb(20, 32, 52),
                cornerDp = 10,
                lipDp = 2,
                strokeDp = 1,
                glossy = false
            )
        }
        circleFrame.addView(numPill, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = -dp(2)
        })

        holder.addView(circleFrame, LinearLayout.LayoutParams(circleSize + dp(20), circleSize + dp(12)))

        // Title pill beneath the medallion
        val titlePill = TextView(context).apply {
            text = stageTitleProvider(stage.id)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(dp(10), dp(3), dp(10), dp(5))
            background = CartoonUi.cartoonBox(
                context,
                fillColor = Color.argb(225, 16, 32, 58),
                lipColor = Color.argb(225, 8, 18, 36),
                strokeColor = if (unlocked && stage.playable) Color.rgb(255, 206, 62) else Color.rgb(92, 112, 140),
                cornerDp = 12,
                lipDp = 2,
                strokeDp = 1,
                glossy = false
            )
        }
        holder.addView(titlePill, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(2)
        })

        // Tiny score or "Soon" status badge
        if (bestScore > 0) {
            val scoreTag = TextView(context).apply {
                text = "★ $bestScore"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(255, 232, 86))
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(1), dp(8), dp(2))
                background = GradientDrawable().apply {
                    setColor(Color.argb(200, 12, 24, 46))
                    cornerRadius = dp(8).toFloat()
                    setStroke(dp(1), Color.rgb(255, 206, 62))
                }
            }
            holder.addView(scoreTag, LinearLayout.LayoutParams(-2, -2).apply {
                topMargin = dp(2)
            })
        } else if (!stage.playable) {
            val soonTag = TextView(context).apply {
                text = soonLabel
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(230, 240, 255))
                gravity = Gravity.CENTER
                setPadding(dp(7), dp(1), dp(7), dp(2))
                background = GradientDrawable().apply {
                    setColor(Color.argb(175, 22, 38, 62))
                    cornerRadius = dp(8).toFloat()
                }
            }
            holder.addView(soonTag, LinearLayout.LayoutParams(-2, -2).apply {
                topMargin = dp(2)
            })
        }

        return holder
    }

    private fun createMedallionDrawable(fillColor: Int, lipColor: Int, strokeColor: Int): LayerDrawable {
        val strokePx = dp(3)
        val lipPx = dp(6)
        val lip = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(lipColor)
            setStroke(strokePx, strokeColor)
        }
        val body = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            setStroke(strokePx, strokeColor)
        }
        val gloss = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.argb(95, 255, 255, 255), Color.argb(0, 255, 255, 255))
        ).apply {
            shape = GradientDrawable.OVAL
        }
        return LayerDrawable(arrayOf(lip, body, gloss)).apply {
            setLayerInset(0, 0, lipPx, 0, 0)
            setLayerInset(1, 0, 0, 0, lipPx)
            setLayerInset(2, dp(10), dp(6), dp(10), lipPx + dp(26))
        }
    }

    private fun dp(value: Int): Int = CartoonUi.dp(context, value)

    private data class ChapterTheme(
        val gradColors: IntArray,
        val pathOuter: Int,
        val pathFill: Int,
        val pathDash: Int,
        val hillColor: Int,
        val propTint: Int,
        val nodeFill: Int,
        val nodeLip: Int
    )

    private fun chapterColors(ch: WorldChapter): ChapterTheme = when (ch) {
        WorldChapter.LANDMARKS -> ChapterTheme(
            gradColors = intArrayOf(Color.rgb(66, 186, 245), Color.rgb(122, 214, 248), Color.rgb(92, 206, 134), Color.rgb(42, 152, 86)),
            pathOuter = Color.rgb(172, 118, 32),
            pathFill = Color.rgb(255, 239, 186),
            pathDash = Color.rgb(255, 255, 255),
            hillColor = Color.argb(75, 255, 255, 255),
            propTint = Color.argb(115, 255, 255, 255),
            nodeFill = Color.rgb(255, 198, 42),
            nodeLip = Color.rgb(196, 124, 14)
        )
        WorldChapter.MOVIES -> ChapterTheme(
            gradColors = intArrayOf(Color.rgb(36, 22, 82), Color.rgb(78, 42, 148), Color.rgb(122, 58, 178), Color.rgb(32, 18, 68)),
            pathOuter = Color.rgb(138, 86, 14),
            pathFill = Color.rgb(255, 214, 92),
            pathDash = Color.rgb(255, 248, 205),
            hillColor = Color.argb(42, 255, 215, 100),
            propTint = Color.argb(140, 255, 232, 125),
            nodeFill = Color.rgb(236, 78, 112),
            nodeLip = Color.rgb(154, 30, 62)
        )
        WorldChapter.BOOKS -> ChapterTheme(
            gradColors = intArrayOf(Color.rgb(24, 92, 74), Color.rgb(46, 138, 108), Color.rgb(198, 162, 96), Color.rgb(136, 98, 48)),
            pathOuter = Color.rgb(126, 84, 28),
            pathFill = Color.rgb(255, 240, 206),
            pathDash = Color.rgb(255, 252, 238),
            hillColor = Color.argb(55, 255, 242, 198),
            propTint = Color.argb(125, 255, 240, 170),
            nodeFill = Color.rgb(152, 108, 238),
            nodeLip = Color.rgb(86, 52, 164)
        )
        WorldChapter.CLASSIC_GAMES -> ChapterTheme(
            gradColors = intArrayOf(Color.rgb(18, 36, 88), Color.rgb(28, 82, 128), Color.rgb(28, 152, 156), Color.rgb(16, 48, 82)),
            pathOuter = Color.rgb(16, 92, 112),
            pathFill = Color.rgb(112, 238, 242),
            pathDash = Color.rgb(255, 245, 165),
            hillColor = Color.argb(42, 120, 240, 255),
            propTint = Color.argb(135, 255, 224, 92),
            nodeFill = Color.rgb(48, 196, 134),
            nodeLip = Color.rgb(20, 122, 78)
        )
    }

    /** Paints the chapter gradient, soft cartoon hills/clouds/stars, and winding S-curve road. */
    private inner class MapSceneryView(
        context: Context,
        private val chapter: WorldChapter,
        private val points: List<Pair<Float, Float>>,
        private val stages: List<StageDefinition>,
        private val unlockedLevel: Int
    ) : View(context) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val theme = chapterColors(chapter)

            // 1) Rich themed vertical sky-to-ground gradient
            paint.style = Paint.Style.FILL
            paint.pathEffect = null
            paint.shader = LinearGradient(0f, 0f, 0f, h, theme.gradColors, null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(0f, 0f, w, h, dp(24).toFloat(), dp(24).toFloat(), paint)
            paint.shader = null

            // 2) Soft cartoon background hills / clouds / sparkles
            drawDecorations(canvas, w, h, theme)

            // 3) Winding S-curve cobblestone / golden road connecting stages
            if (points.size >= 2) {
                path.reset()
                val firstX = w * points[0].first
                val firstY = h * points[0].second
                path.moveTo(firstX, firstY)
                for (i in 0 until points.size - 1) {
                    val x1 = w * points[i].first
                    val y1 = h * points[i].second
                    val x2 = w * points[i + 1].first
                    val y2 = h * points[i + 1].second
                    val midY = (y1 + y2) * 0.5f
                    path.cubicTo(x1, midY, x2, midY, x2, y2)
                }

                // Soft shadow under the road
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = Color.argb(65, 10, 18, 32)
                paint.strokeWidth = dp(40).toFloat()
                canvas.save()
                canvas.translate(0f, dp(6).toFloat())
                canvas.drawPath(path, paint)
                canvas.restore()

                // Outer road border
                paint.color = theme.pathOuter
                paint.strokeWidth = dp(36).toFloat()
                canvas.drawPath(path, paint)

                // Inner road fill
                paint.color = theme.pathFill
                paint.strokeWidth = dp(26).toFloat()
                canvas.drawPath(path, paint)

                // Center dashed guide line (Candy Crush style!)
                paint.color = theme.pathDash
                paint.strokeWidth = dp(4).toFloat()
                paint.pathEffect = DashPathEffect(floatArrayOf(dp(12).toFloat(), dp(12).toFloat()), 0f)
                canvas.drawPath(path, paint)
                paint.pathEffect = null

                // Subtle glow halo behind the first unlocked node position
                if (stages.isNotEmpty() && stages[0].id <= unlockedLevel) {
                    paint.style = Paint.Style.FILL
                    paint.shader = RadialGradient(
                        firstX, firstY, dp(90).toFloat(),
                        intArrayOf(Color.argb(95, 255, 236, 110), Color.argb(0, 255, 236, 110)),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(firstX, firstY, dp(90).toFloat(), paint)
                    paint.shader = null
                }
            }
        }

        private fun drawDecorations(canvas: Canvas, w: Float, h: Float, theme: ChapterTheme) {
            // Sweeping translucent hills
            paint.color = theme.hillColor
            canvas.drawOval(-w * 0.25f, h * 0.62f, w * 0.72f, h * 1.15f, paint)
            canvas.drawOval(w * 0.35f, h * 0.38f, w * 1.25f, h * 0.92f, paint)
            canvas.drawOval(-w * 0.22f, h * 0.08f, w * 0.65f, h * 0.50f, paint)

            // Fluffy cartoon clouds or glowing stars/fireflies depending on chapter
            paint.color = theme.propTint
            val spots = listOf(
                0.15f to 0.14f, 0.80f to 0.11f, 0.82f to 0.36f,
                0.14f to 0.44f, 0.78f to 0.72f, 0.18f to 0.90f
            )
            when (chapter) {
                WorldChapter.LANDMARKS -> {
                    spots.forEach { (xf, yf) ->
                        val cx = w * xf
                        val cy = h * yf
                        val r = dp(18).toFloat()
                        canvas.drawCircle(cx, cy, r, paint)
                        canvas.drawCircle(cx - r * 0.8f, cy + r * 0.25f, r * 0.72f, paint)
                        canvas.drawCircle(cx + r * 0.8f, cy + r * 0.25f, r * 0.72f, paint)
                    }
                }
                WorldChapter.MOVIES, WorldChapter.BOOKS -> {
                    spots.forEachIndexed { idx, (xf, yf) ->
                        val cx = w * xf
                        val cy = h * yf
                        val r = dp(if (idx % 2 == 0) 9 else 13).toFloat()
                        canvas.drawCircle(cx, cy, r * 0.55f, paint)
                        canvas.drawRect(cx - r, cy - r * 0.16f, cx + r, cy + r * 0.16f, paint)
                        canvas.drawRect(cx - r * 0.16f, cy - r, cx + r * 0.16f, cy + r, paint)
                    }
                }
                WorldChapter.CLASSIC_GAMES -> {
                    spots.forEachIndexed { idx, (xf, yf) ->
                        val cx = w * xf
                        val cy = h * yf
                        val s = dp(if (idx % 2 == 0) 14 else 18).toFloat()
                        canvas.drawRoundRect(cx - s, cy - s, cx + s, cy + s, dp(4).toFloat(), dp(4).toFloat(), paint)
                    }
                }
            }
        }
    }
}
