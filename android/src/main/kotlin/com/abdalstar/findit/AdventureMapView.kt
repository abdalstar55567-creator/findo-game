package com.abdalstar.findit

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
 * A single continuous Candy Crush-style adventure map for all Findo chapters.
 * Every chapter occupies its own illustrated landscape zone while one golden
 * winding road connects all stages from the first level to the final level.
 */
class AdventureMapView(
    context: Context,
    private val stages: List<StageDefinition>,
    private val unlockedLevel: Int,
    private val bestStarsProvider: (Int) -> Int,
    private val bestScoreProvider: (Int) -> Int,
    private val stageTitleProvider: (Int) -> String,
    private val chapterTitleProvider: (WorldChapter) -> String,
    private val soonLabel: String,
    private val onStageClick: (StageDefinition, Boolean) -> Unit
) : FrameLayout(context) {

    private val mapHeightDp = maxOf(1_100, stages.size * 205 + 180)
    private val nodePoints = mutableListOf<Pair<Float, Float>>()

    init {
        clipChildren = false
        clipToPadding = false
        layoutDirection = View.LAYOUT_DIRECTION_LTR

        // Stage 1 starts at the bottom; the path winds continuously upward.
        val xPattern = floatArrayOf(0.28f, 0.72f, 0.34f, 0.68f, 0.32f, 0.74f)
        val bottomFrac = 0.94f
        val topFrac = 0.06f
        val step = if (stages.size > 1) (bottomFrac - topFrac) / (stages.size - 1) else 0f
        stages.forEachIndexed { index, _ ->
            nodePoints += xPattern[index % xPattern.size] to (bottomFrac - index * step)
        }

        val backdrop = MapSceneryView(context, nodePoints, stages, chapterTitleProvider)
        addView(backdrop, LayoutParams(LayoutParams.MATCH_PARENT, dp(mapHeightDp)))

        addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
            if (right - left > 0 && childCount == 1) {
                post {
                    if (childCount == 1 && width > 0) populateNodes(width, dp(mapHeightDp))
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
        stages.forEachIndexed { index, stage ->
            val (xFrac, yFrac) = nodePoints[index]
            // A stage is available only when it is both unlocked and implemented.
            val isUnlocked = stage.id <= unlockedLevel && stage.playable
            val isCurrent = stage.id == unlockedLevel && isUnlocked
            val node = createStageMedallion(
                stage = stage,
                unlocked = isUnlocked,
                isCurrent = isCurrent,
                bestStars = bestStarsProvider(stage.id),
                bestScore = bestScoreProvider(stage.id)
            )
            val cx = (totalW * xFrac).toInt()
            val cy = (totalH * yFrac).toInt()
            val lp = LayoutParams(nodeBoxW, nodeBoxH).apply {
                leftMargin = (cx - nodeBoxW / 2).coerceIn(
                    dp(5), (totalW - nodeBoxW - dp(5)).coerceAtLeast(dp(5))
                )
                topMargin = (cy - nodeBoxH / 2).coerceIn(
                    dp(8), (totalH - nodeBoxH - dp(8)).coerceAtLeast(dp(8))
                )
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
        val theme = chapterColors(stage.chapter)
        val holder = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
            setOnClickListener { onStageClick(stage, unlocked) }
            setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        view.animate().scaleX(1f).scaleY(1f).setDuration(150)
                            .setInterpolator(OvershootInterpolator(2.2f)).start()
                }
                false
            }
        }

        if (unlocked) {
            val stars = CartoonStarsRowView(context, sideSizeDp = 20, centerSizeDp = 26, showGlow = bestStars == 3)
            stars.setStars(bestStars)
            holder.addView(stars, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = -dp(6) })
        } else {
            holder.addView(View(context), LinearLayout.LayoutParams(dp(1), dp(18)))
        }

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
            listOf(View.SCALE_X, View.SCALE_Y, View.ALPHA).forEach { property ->
                ObjectAnimator.ofFloat(
                    pulseRing, property,
                    if (property == View.ALPHA) 0.85f else 0.94f,
                    if (property == View.ALPHA) 0.25f else 1.18f
                ).apply {
                    duration = 950L
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    start()
                }
            }
        }

        val medallion = FrameLayout(context).apply {
            background = createMedallionDrawable(
                fillColor = when {
                    isCurrent -> theme.nodeFill
                    unlocked -> Color.rgb(86, 174, 204)
                    else -> Color.rgb(112, 126, 166)
                },
                lipColor = when {
                    isCurrent -> theme.nodeLip
                    unlocked -> Color.rgb(39, 112, 148)
                    else -> Color.rgb(70, 78, 122)
                },
                strokeColor = if (isCurrent) Color.rgb(255, 240, 175) else Color.rgb(20, 30, 48)
            )
            alpha = if (unlocked) 1f else 0.86f
        }
        val iconView = TextView(context).apply {
            text = if (unlocked) stage.icon else "🔒"
            textSize = if (unlocked) 30f else 25f
            gravity = Gravity.CENTER
        }
        medallion.addView(iconView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            bottomMargin = dp(4)
        })
        circleFrame.addView(medallion, LayoutParams(circleSize, circleSize, Gravity.CENTER))

        val numPill = TextView(context).apply {
            text = stage.id.toString()
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(9), dp(1), dp(9), dp(2))
            background = CartoonUi.cartoonBox(
                context,
                fillColor = if (isCurrent) Color.rgb(255, 126, 92) else Color.rgb(52, 68, 92),
                lipColor = if (isCurrent) Color.rgb(204, 76, 55) else Color.rgb(28, 38, 54),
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
                fillColor = Color.argb(235, 34, 65, 104),
                lipColor = Color.argb(235, 20, 43, 76),
                strokeColor = if (isCurrent) Color.rgb(255, 206, 62) else Color.rgb(92, 112, 140),
                cornerDp = 12,
                lipDp = 2,
                strokeDp = 1,
                glossy = false
            )
        }
        holder.addView(titlePill, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(2) })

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
            holder.addView(scoreTag, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(2) })
        } else if (!stage.playable) {
            val soonTag = TextView(context).apply {
                text = soonLabel
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(230, 240, 255))
                gravity = Gravity.CENTER
                setPadding(dp(7), dp(1), dp(7), dp(2))
                background = GradientDrawable().apply {
                    setColor(Color.argb(190, 22, 38, 62))
                    cornerRadius = dp(8).toFloat()
                }
            }
            holder.addView(soonTag, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(2) })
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
        ).apply { shape = GradientDrawable.OVAL }
        return LayerDrawable(arrayOf(lip, body, gloss)).apply {
            setLayerInset(0, 0, lipPx, 0, 0)
            setLayerInset(1, 0, 0, 0, lipPx)
            setLayerInset(2, dp(10), dp(6), dp(10), lipPx + dp(26))
        }
    }

    private fun dp(value: Int): Int = CartoonUi.dp(context, value)

    private data class ChapterTheme(
        val colors: IntArray,
        val pathOuter: Int,
        val pathFill: Int,
        val pathDash: Int,
        val hill: Int,
        val accent: Int,
        val nodeFill: Int,
        val nodeLip: Int
    )

    private fun chapterColors(chapter: WorldChapter): ChapterTheme = when (chapter) {
        WorldChapter.LANDMARKS -> ChapterTheme(
            intArrayOf(Color.rgb(54, 160, 225), Color.rgb(128, 220, 248), Color.rgb(105, 202, 126), Color.rgb(38, 132, 72)),
            Color.rgb(160, 104, 28), Color.rgb(255, 235, 176), Color.WHITE,
            Color.argb(80, 255, 255, 255), Color.argb(130, 255, 255, 255),
            Color.rgb(255, 198, 42), Color.rgb(196, 124, 14)
        )
        WorldChapter.MOVIES -> ChapterTheme(
            intArrayOf(Color.rgb(25, 16, 66), Color.rgb(77, 37, 132), Color.rgb(132, 55, 156), Color.rgb(35, 18, 72)),
            Color.rgb(138, 86, 14), Color.rgb(255, 214, 92), Color.rgb(255, 248, 205),
            Color.argb(48, 255, 215, 100), Color.argb(150, 255, 232, 125),
            Color.rgb(236, 78, 112), Color.rgb(154, 30, 62)
        )
        WorldChapter.BOOKS -> ChapterTheme(
            intArrayOf(Color.rgb(18, 76, 68), Color.rgb(42, 132, 102), Color.rgb(184, 146, 82), Color.rgb(105, 72, 38)),
            Color.rgb(126, 84, 28), Color.rgb(255, 240, 206), Color.rgb(255, 252, 238),
            Color.argb(55, 255, 242, 198), Color.argb(135, 255, 240, 170),
            Color.rgb(152, 108, 238), Color.rgb(86, 52, 164)
        )
        WorldChapter.CLASSIC_GAMES -> ChapterTheme(
            intArrayOf(Color.rgb(12, 28, 78), Color.rgb(22, 78, 128), Color.rgb(24, 148, 148), Color.rgb(10, 38, 70)),
            Color.rgb(16, 92, 112), Color.rgb(112, 238, 242), Color.rgb(255, 245, 165),
            Color.argb(45, 120, 240, 255), Color.argb(145, 255, 224, 92),
            Color.rgb(48, 196, 134), Color.rgb(20, 122, 78)
        )
    }

    /**
     * Four separately illustrated chapter landscapes are painted as distinct
     * background panels. The path itself is drawn once across all twelve nodes.
     */
    private inner class MapSceneryView(
        context: Context,
        private val points: List<Pair<Float, Float>>,
        private val allStages: List<StageDefinition>,
        private val chapterTitleProvider: (WorldChapter) -> String
    ) : View(context) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val levelOneArtwork: Bitmap? by lazy {
            runCatching { context.assets.open("amusement_park.png").use { BitmapFactory.decodeStream(it) } }.getOrNull()
        }
        private val road = Path()
        private var animationPhase = 0f
        private val ambienceAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 9_000L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                animationPhase = it.animatedValue as Float
                invalidate()
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            ambienceAnimator.start()
        }

        override fun onDetachedFromWindow() {
            ambienceAnimator.cancel()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f || allStages.isEmpty()) return

            drawChapterPanels(canvas, w, h)
            drawContinuousRoad(canvas, w, h)
        }

        private fun yForStage(index: Int, h: Float): Float =
            h * (0.94f - index * (0.88f / (allStages.size - 1).coerceAtLeast(1)))

        private fun drawChapterPanels(canvas: Canvas, w: Float, h: Float) {
            WorldChapter.values().forEach { chapter ->
                val indexes = allStages.indices.filter { allStages[it].chapter == chapter }
                if (indexes.isEmpty()) return@forEach

                val first = indexes.first()
                val last = indexes.last()
                val step = h * (0.88f / (allStages.size - 1).coerceAtLeast(1))
                val top = if (last == allStages.lastIndex) 0f else (yForStage(last, h) - step / 2f)
                val bottom = if (first == 0) h else (yForStage(first, h) + step / 2f)
                val theme = chapterColors(chapter)

                canvas.save()
                canvas.clipRect(0f, top, w, bottom)
                // Use a full illustrated vector scene for each chapter instead of abstract shapes.
                if (chapter == WorldChapter.LANDMARKS) {
                    levelOneArtwork?.let { bitmap ->
                        val drift = kotlin.math.sin(animationPhase * Math.PI * 2.0).toFloat() * dp(5)
                        val save = canvas.save()
                        canvas.translate(drift, 0f)
                        canvas.scale(1.035f, 1.025f, w / 2f, (top + bottom) / 2f)
                        paint.alpha = 255
                        paint.isFilterBitmap = true
                        canvas.drawBitmap(bitmap, null, android.graphics.Rect(0, top.toInt(), w.toInt(), bottom.toInt()), paint)
                        canvas.restoreToCount(save)
                    }
                } else {
                    val artworkRes = when (chapter) {
                        WorldChapter.MOVIES -> R.drawable.map_pirate_ship
                        WorldChapter.BOOKS -> R.drawable.map_market
                        WorldChapter.CLASSIC_GAMES -> R.drawable.map_water_city
                        else -> R.drawable.map_amusement_park
                    }
                    context.getDrawable(artworkRes)?.let { artwork ->
                        val drift = kotlin.math.sin(animationPhase * Math.PI * 2.0).toFloat() * dp(5)
                        val save = canvas.save()
                        canvas.translate(drift, 0f)
                        canvas.scale(1.035f, 1.025f, w / 2f, (top + bottom) / 2f)
                        artwork.alpha = 255
                        artwork.setBounds(0, top.toInt(), w.toInt(), bottom.toInt())
                        artwork.draw(canvas)
                        canvas.restoreToCount(save)
                    }
                }
                drawAmbientMotion(canvas, w, top, bottom, chapter)
                drawChapterLabel(canvas, w, top, chapter)

                // Soft separator makes each chapter's illustrated environment distinct.
                if (first > 0) {
                    paint.color = Color.argb(105, 255, 255, 255)
                    paint.strokeWidth = dp(3).toFloat()
                    canvas.drawLine(0f, bottom, w, bottom, paint)
                }
                canvas.restore()
            }
        }

        /**
         * Medium-speed ambience: drifting clouds/bubbles, floating sparkles and soft
         * moving light bands. These overlays are deliberately subtle so stage labels
         * and the road remain easy to read.
         */
        private fun drawAmbientMotion(canvas: Canvas, w: Float, top: Float, bottom: Float, chapter: WorldChapter) {
            val height = bottom - top
            val phase = animationPhase
            val drift = (phase * w * 0.22f) % (w + dp(70))
            val waveY = top + height * 0.70f

            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                0f, top + height * (0.18f + phase * 0.25f), w,
                top + height * (0.48f + phase * 0.25f),
                intArrayOf(Color.argb(0, 255, 255, 255), Color.argb(38, 255, 255, 255), Color.argb(0, 255, 255, 255)),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, top, w, bottom, paint)
            paint.shader = null

            when (chapter) {
                WorldChapter.LANDMARKS, WorldChapter.MOVIES -> {
                    for (i in 0..2) {
                        val baseX = i * w * 0.43f + drift * (if (i % 2 == 0) 1f else -0.72f)
                        val x = ((baseX % (w + dp(90))) + (w + dp(90))) % (w + dp(90)) - dp(45)
                        val y = top + height * (0.16f + i * 0.19f)
                        paint.color = Color.argb(72, 255, 255, 255)
                        canvas.drawOval(x, y, x + dp(48), y + dp(16), paint)
                        canvas.drawCircle(x + dp(15), y, dp(12).toFloat(), paint)
                        canvas.drawCircle(x + dp(30), y - dp(4), dp(15).toFloat(), paint)
                    }
                }
                WorldChapter.BOOKS -> {
                    for (i in 0..10) {
                        val x = w * ((i * 0.137f + phase * 0.11f) % 1f)
                        val y = top + height * ((i * 0.173f - phase * 0.34f + 1f) % 1f)
                        val alpha = (85 + 65 * kotlin.math.sin((phase * 6.28f + i).toDouble()).toFloat()).toInt().coerceIn(25, 150)
                        paint.color = Color.argb(alpha, 255, 232, 142)
                        canvas.drawCircle(x, y, dp(if (i % 3 == 0) 3 else 2).toFloat(), paint)
                    }
                }
                WorldChapter.CLASSIC_GAMES -> {
                    for (i in 0..8) {
                        val x = w * (0.08f + (i % 3) * 0.40f)
                        val y = top + height * (0.16f + (i / 3) * 0.28f)
                        val pulse = (0.5 + 0.5 * kotlin.math.sin(phase * Math.PI * 2.0 + i)).toFloat()
                        paint.color = Color.argb((35 + pulse * 75).toInt(), 110, 245, 235)
                        canvas.drawRoundRect(x, y, x + dp(8), y + dp(8), dp(3).toFloat(), dp(3).toFloat(), paint)
                    }
                }
            }

            for (i in 0..5) {
                val x = w * ((i * 0.197f + phase * (0.16f + (i % 2) * 0.05f)) % 1f)
                val y = top + height * (0.12f + ((i * 0.219f + phase * 0.31f) % 0.76f))
                val pulse = (0.35 + 0.65 * (0.5 + 0.5 * kotlin.math.sin(phase * Math.PI * 2.0 + i * 1.7))).toFloat()
                paint.color = Color.argb((pulse * 125).toInt(), 255, 250, 205)
                canvas.drawCircle(x, y, dp(2).toFloat() * pulse, paint)
                if (i % 2 == 0) {
                    paint.strokeWidth = dp(1).toFloat()
                    canvas.drawLine(x - dp(4), y, x + dp(4), y, paint)
                    canvas.drawLine(x, y - dp(4), x, y + dp(4), paint)
                }
            }

            if (chapter == WorldChapter.MOVIES || chapter == WorldChapter.CLASSIC_GAMES) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2).toFloat()
                paint.color = Color.argb(65, 220, 250, 255)
                val wave = Path()
                for (line in 0..2) {
                    wave.reset()
                    for (step in 0..12) {
                        val x = w * step / 12f
                        val y = waveY + line * dp(12) +
                            kotlin.math.sin((step * 0.72 + phase * Math.PI * 2.0 + line).toDouble()).toFloat() * dp(5)
                        if (step == 0) wave.moveTo(x, y) else wave.lineTo(x, y)
                    }
                    canvas.drawPath(wave, paint)
                }
                paint.style = Paint.Style.FILL
            }
        }

        private fun drawChapterLabel(canvas: Canvas, w: Float, top: Float, chapter: WorldChapter) {
            val lastIndex = allStages.indexOfLast { it.chapter == chapter }
            val nodeX = points.getOrNull(lastIndex)?.first ?: 0.5f
            val boxW = minOf(dp(190).toFloat(), w * 0.46f)
            val boxH = dp(36).toFloat()
            val left = if (nodeX > 0.5f) dp(9).toFloat() else w - boxW - dp(9)
            val boxTop = top + dp(10)
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(188, 8, 22, 42)
            canvas.drawRoundRect(left, boxTop, left + boxW, boxTop + boxH, dp(12).toFloat(), dp(12).toFloat(), paint)
            paint.color = Color.rgb(255, 232, 145)
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textSize = dp(12).toFloat()
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(
                "${chapter.icon}  ${chapterTitleProvider(chapter)}",
                left + boxW / 2f,
                boxTop + dp(23),
                paint
            )
            paint.textAlign = Paint.Align.LEFT
        }

        private fun drawLandmarks(canvas: Canvas, w: Float, top: Float, bottom: Float, theme: ChapterTheme) {
            val height = bottom - top
            paint.color = theme.hill
            canvas.drawOval(-w * 0.20f, top + height * 0.60f, w * 0.70f, bottom + height * 0.18f, paint)
            canvas.drawOval(w * 0.35f, top + height * 0.42f, w * 1.18f, bottom + height * 0.08f, paint)
            paint.color = theme.accent
            listOf(0.16f to 0.18f, 0.78f to 0.12f, 0.84f to 0.54f).forEach { (xf, yf) ->
                val cx = w * xf
                val cy = top + height * yf
                val r = dp(17).toFloat()
                canvas.drawCircle(cx, cy, r, paint)
                canvas.drawCircle(cx - r * 0.8f, cy + r * 0.2f, r * 0.7f, paint)
                canvas.drawCircle(cx + r * 0.8f, cy + r * 0.2f, r * 0.7f, paint)
            }
            // Distant mountain silhouettes.
            paint.color = Color.argb(65, 22, 100, 92)
            val mountain = Path().apply {
                moveTo(0f, top + height * 0.68f)
                lineTo(w * 0.22f, top + height * 0.32f)
                lineTo(w * 0.43f, top + height * 0.68f)
                lineTo(w * 0.66f, top + height * 0.38f)
                lineTo(w, top + height * 0.72f)
                close()
            }
            canvas.drawPath(mountain, paint)
        }

        private fun drawMovies(canvas: Canvas, w: Float, top: Float, bottom: Float, theme: ChapterTheme) {
            val height = bottom - top
            paint.color = theme.hill
            canvas.drawOval(-w * 0.2f, top + height * 0.62f, w * 0.65f, bottom + height * 0.1f, paint)
            canvas.drawOval(w * 0.48f, top + height * 0.18f, w * 1.2f, top + height * 0.9f, paint)
            // Oversized translucent film reels.
            listOf(0.16f to 0.24f, 0.83f to 0.68f).forEach { (xf, yf) ->
                val cx = w * xf
                val cy = top + height * yf
                paint.color = Color.argb(90, 255, 214, 92)
                canvas.drawCircle(cx, cy, dp(34).toFloat(), paint)
                paint.color = Color.argb(115, 40, 20, 82)
                canvas.drawCircle(cx, cy, dp(22).toFloat(), paint)
                repeat(5) { index ->
                    val angle = Math.toRadians(index * 72.0)
                    canvas.drawCircle(
                        cx + kotlin.math.cos(angle).toFloat() * dp(22),
                        cy + kotlin.math.sin(angle).toFloat() * dp(22),
                        dp(5).toFloat(), paint
                    )
                }
            }
            // Film-strip perforations.
            paint.color = theme.accent
            for (i in 0..7) {
                val x = w * (0.08f + i * 0.12f)
                canvas.drawRoundRect(x, top + height * 0.88f, x + dp(10), top + height * 0.92f, dp(3).toFloat(), dp(3).toFloat(), paint)
            }
        }

        private fun drawBooks(canvas: Canvas, w: Float, top: Float, bottom: Float, theme: ChapterTheme) {
            val height = bottom - top
            paint.color = theme.hill
            canvas.drawOval(-w * 0.18f, top + height * 0.64f, w * 0.75f, bottom + height * 0.12f, paint)
            // Stylized library shelves and colorful book spines.
            val shelfY = floatArrayOf(0.25f, 0.72f)
            shelfY.forEachIndexed { row, yf ->
                val y = top + height * yf
                paint.color = Color.argb(80, 30, 34, 22)
                canvas.drawRect(w * 0.06f, y + dp(34), w * 0.94f, y + dp(43), paint)
                for (i in 0..7) {
                    val x = w * (0.10f + i * 0.105f)
                    val bookTop = y + dp((i % 3) * 5)
                    paint.color = intArrayOf(
                        Color.argb(145, 242, 180, 80),
                        Color.argb(145, 120, 210, 160),
                        Color.argb(145, 180, 150, 238),
                        Color.argb(145, 235, 120, 120)
                    )[i % 4]
                    canvas.drawRoundRect(x, bookTop, x + dp(15), y + dp(33), dp(3).toFloat(), dp(3).toFloat(), paint)
                }
            }
            paint.color = theme.accent
            repeat(9) { i ->
                val x = w * (0.12f + (i % 3) * 0.37f)
                val y = top + height * (0.10f + (i / 3) * 0.35f)
                canvas.drawCircle(x, y, dp(3).toFloat(), paint)
            }
        }

        private fun drawClassicGames(canvas: Canvas, w: Float, top: Float, bottom: Float, theme: ChapterTheme) {
            val height = bottom - top
            paint.color = theme.hill
            canvas.drawOval(-w * 0.2f, top + height * 0.60f, w * 0.7f, bottom + height * 0.12f, paint)
            // Pixel blocks and neon arcade-grid motifs.
            for (row in 0..7) {
                for (col in 0..5) {
                    if ((row + col) % 2 == 0) {
                        val x = w * (0.08f + col * 0.16f)
                        val y = top + height * (0.08f + row * 0.105f)
                        paint.color = if ((row + col) % 4 == 0) {
                            Color.argb(95, 255, 224, 92)
                        } else {
                            Color.argb(75, 95, 240, 220)
                        }
                        canvas.drawRoundRect(
                            x, y, x + dp(13), y + dp(13),
                            dp(2).toFloat(), dp(2).toFloat(), paint
                        )
                    }
                }
            }
            paint.color = theme.accent
            for (i in 0..4) {
                val x = w * (0.12f + i * 0.19f)
                canvas.drawRect(x, top + height * 0.86f, x + dp(5), top + height * 0.91f, paint)
            }
        }

        private fun drawContinuousRoad(canvas: Canvas, w: Float, h: Float) {
            if (points.size < 2) return
            road.reset()
            road.moveTo(w * points[0].first, h * points[0].second)
            for (i in 0 until points.size - 1) {
                val x1 = w * points[i].first
                val y1 = h * points[i].second
                val x2 = w * points[i + 1].first
                val y2 = h * points[i + 1].second
                val midY = (y1 + y2) * 0.5f
                road.cubicTo(x1, midY, x2, midY, x2, y2)
            }

            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = Color.argb(75, 8, 16, 30)
            paint.strokeWidth = dp(42).toFloat()
            canvas.save()
            canvas.translate(0f, dp(6).toFloat())
            canvas.drawPath(road, paint)
            canvas.restore()

            paint.color = Color.rgb(153, 101, 26)
            paint.strokeWidth = dp(36).toFloat()
            canvas.drawPath(road, paint)
            paint.color = Color.rgb(255, 226, 150)
            paint.strokeWidth = dp(27).toFloat()
            canvas.drawPath(road, paint)
            paint.color = Color.WHITE
            paint.strokeWidth = dp(3).toFloat()
            paint.pathEffect = DashPathEffect(floatArrayOf(dp(11).toFloat(), dp(13).toFloat()), dp(24).toFloat() * animationPhase)
            canvas.drawPath(road, paint)
            paint.pathEffect = null
            paint.style = Paint.Style.FILL

            // Glow around the first playable stage.
            val first = points.first()
            paint.shader = RadialGradient(
                w * first.first, h * first.second, dp(105).toFloat(),
                intArrayOf(Color.argb(105, 255, 236, 110), Color.argb(0, 255, 236, 110)),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * first.first, h * first.second, dp(105).toFloat(), paint)
            paint.shader = null
        }
    }
}
