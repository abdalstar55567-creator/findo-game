package com.abdalstar.findit

import android.animation.ValueAnimator
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class AndroidLauncher : AndroidApplication(), GameEventListener {

    private lateinit var game: FindItGame
    private var completionOverlay: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        val orientation = prefs.getString(MainActivity.KEY_PLAY_ORIENTATION, MainActivity.ORIENTATION_LANDSCAPE)
        requestedOrientation = if (orientation == MainActivity.ORIENTATION_PORTRAIT) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        installCrashLogger()
        try {
            // Preserve any earlier report until the user copies it from MainActivity.
            val levelId = intent.getIntExtra("LEVEL_ID", 1)
            val config = AndroidApplicationConfiguration().apply {
                useAccelerometer = false
                useCompass = false
            }
            game = FindItGame(levelId, this)
            initialize(game, config)
            window.decorView.post {
                if (isFinishing || isDestroyed) return@post
                val rotate = TextView(this).apply {
                    text = "⤾"
                    textSize = 27f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    contentDescription = getString(R.string.play_orientation_title)
                    background = CartoonUi.cartoonBox(this@AndroidLauncher, Color.rgb(35, 112, 174), Color.rgb(18, 70, 120), Color.rgb(120, 210, 255), 14, 3, 2)
                    elevation = dp(8).toFloat()
                    setOnClickListener { toggleOrientation() }
                }
                addContentView(rotate, FrameLayout.LayoutParams(dp(42), dp(42), Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(10)
                    marginEnd = dp(10)
                })
            }
        } catch (error: Throwable) {
            writeCrashLog(error)
            throw error
        }
    }

    private fun dp(value: Int): Int = CartoonUi.dp(this, value)
    private fun toggleOrientation() {
        val prefs = getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getString(MainActivity.KEY_PLAY_ORIENTATION, MainActivity.ORIENTATION_LANDSCAPE)
        val next = if (current == MainActivity.ORIENTATION_PORTRAIT) MainActivity.ORIENTATION_LANDSCAPE else MainActivity.ORIENTATION_PORTRAIT
        prefs.edit().putString(MainActivity.KEY_PLAY_ORIENTATION, next).apply()
        requestedOrientation = if (next == MainActivity.ORIENTATION_PORTRAIT) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    }
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val writer = StringWriter()
                error.printStackTrace(PrintWriter(writer))
                File(filesDir, CRASH_FILE).writeText("Thread: ${thread.name}\n\n$writer")
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun writeCrashLog(error: Throwable) {
        try {
            val writer = StringWriter()
            error.printStackTrace(PrintWriter(writer))
            File(filesDir, CRASH_FILE).writeText(writer.toString())
        } catch (_: Throwable) { }
    }

    override fun onLevelCompleted(levelId: Int, breakdown: ScoreBreakdown) {
        val prefs = getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        val bestScore = prefs.getInt("best_score_$levelId", 0)
        val bestStars = prefs.getInt("best_stars_$levelId", 0)
        val currentUnlocked = prefs.getInt("unlocked_level", 1)
        val isNewRecord = breakdown.finalScore > bestScore

        val editor = prefs.edit()
            .putInt("unlocked_level", maxOf(currentUnlocked, (levelId + 1).coerceAtMost(WorldCatalog.totalStages)))
            .putInt("best_score_$levelId", maxOf(bestScore, breakdown.finalScore))
            .putInt("best_stars_$levelId", maxOf(bestStars, breakdown.stars))
        if (isNewRecord) {
            editor.putInt("best_mistakes_$levelId", breakdown.mistakes)
            editor.putInt("best_hints_$levelId", breakdown.hintsUsed)
        }
        editor.apply()

        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                showCompletionOverlay(breakdown, isNewRecord && bestScore > 0)
            }
        }
    }

    private fun showCompletionOverlay(breakdown: ScoreBreakdown, showNewRecordBadge: Boolean) {
        dismissCompletionOverlay()

        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val dp = { v: Int -> CartoonUi.dp(this, v) }

        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(115, 6, 16, 34))
            isClickable = true
            isFocusable = true
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
        }

        val centerHolder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }

        // Card width tuned cleanly for landscape phones.
        val maxCardWidth = minOf(resources.displayMetrics.widthPixels - dp(40), dp(460))
        val cardStack = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(34), dp(18), dp(16))
            background = CartoonUi.cartoonBox(
                this@AndroidLauncher,
                fillColor = Color.rgb(255, 248, 226),
                lipColor = Color.rgb(225, 162, 42),
                strokeColor = Color.rgb(24, 42, 72),
                cornerDp = 24,
                lipDp = 6,
                strokeDp = 3,
                glossy = true
            )
        }

        val titleRes = when (breakdown.stars) {
            3 -> R.string.complete_title_3
            2 -> R.string.complete_title_2
            else -> R.string.complete_title_1
        }
        val titleView = TextView(this).apply {
            text = getString(titleRes)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(28, 46, 82))
            gravity = Gravity.CENTER
        }
        card.addView(titleView, LinearLayout.LayoutParams(-1, -2))

        if (showNewRecordBadge) {
            val badge = TextView(this).apply {
                text = getString(R.string.new_record)
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(3), dp(12), dp(5))
                background = CartoonUi.cartoonBox(
                    this@AndroidLauncher,
                    fillColor = Color.rgb(255, 86, 92),
                    lipColor = Color.rgb(176, 36, 46),
                    strokeColor = Color.rgb(60, 18, 24),
                    cornerDp = 12,
                    lipDp = 3,
                    strokeDp = 2,
                    glossy = true
                )
            }
            card.addView(badge, LinearLayout.LayoutParams(-2, -2).apply {
                topMargin = dp(4)
            })
        }

        // Big animated golden cartoon score pill.
        val scorePill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(6), dp(20), dp(9))
            background = CartoonUi.cartoonBox(
                this@AndroidLauncher,
                fillColor = Color.rgb(24, 48, 86),
                lipColor = Color.rgb(12, 24, 46),
                strokeColor = Color.rgb(255, 198, 26),
                cornerDp = 22,
                lipDp = 4,
                strokeDp = 3,
                glossy = true
            )
        }
        val miniStar = CartoonStarView(this, showGlow = false).apply { filled = true }
        val scoreNumber = TextView(this).apply {
            text = "0"
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(255, 230, 74))
            setShadowLayer(3f, 0f, 3f, Color.rgb(12, 22, 42))
            gravity = Gravity.CENTER
        }
        scorePill.addView(miniStar, LinearLayout.LayoutParams(dp(30), dp(30)).apply {
            marginEnd = dp(8)
        })
        scorePill.addView(scoreNumber, LinearLayout.LayoutParams(-2, -2))
        card.addView(scorePill, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(8)
            bottomMargin = dp(10)
        })

        // Compact 2-column cartoon bonus & penalty breakdown grid.
        val grid = GridLayout(this).apply {
            columnCount = 2
            alignmentMode = GridLayout.ALIGN_BOUNDS
        }

        fun addChip(label: String, value: String, fillColor: Int, lipColor: Int, strokeColor: Int, valueColor: Int, active: Boolean = true) {
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(5), dp(10), dp(8))
                alpha = if (active) 1f else 0.58f
                background = CartoonUi.cartoonBox(
                    this@AndroidLauncher,
                    fillColor = fillColor,
                    lipColor = lipColor,
                    strokeColor = strokeColor,
                    cornerDp = 12,
                    lipDp = 3,
                    strokeDp = 2,
                    glossy = active
                )
            }
            val labelView = TextView(this).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(26, 40, 68))
                maxLines = 1
            }
            val valueView = TextView(this).apply {
                text = value
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(valueColor)
                gravity = Gravity.END
            }
            chip.addView(labelView, LinearLayout.LayoutParams(0, -2, 1f))
            chip.addView(valueView, LinearLayout.LayoutParams(-2, -2).apply {
                marginStart = dp(6)
            })
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(4), dp(3), dp(4), dp(3))
            }
            grid.addView(chip, params)
        }

        addChip(
            label = getString(R.string.score_targets, breakdown.foundCount, breakdown.totalTargets),
            value = getString(R.string.score_points_plus, breakdown.basePoints),
            fillColor = Color.rgb(220, 240, 255),
            lipColor = Color.rgb(142, 190, 232),
            strokeColor = Color.rgb(42, 92, 148),
            valueColor = Color.rgb(22, 86, 168)
        )
        addChip(
            label = getString(R.string.score_completion),
            value = getString(R.string.score_points_plus, breakdown.completionBonus),
            fillColor = Color.rgb(218, 250, 228),
            lipColor = Color.rgb(122, 206, 152),
            strokeColor = Color.rgb(30, 122, 68),
            valueColor = Color.rgb(18, 122, 62)
        )
        val noHintEarned = breakdown.noHintBonus > 0
        addChip(
            label = getString(R.string.score_no_hint),
            value = if (noHintEarned) getString(R.string.score_points_plus, breakdown.noHintBonus) else getString(R.string.score_points_zero),
            fillColor = if (noHintEarned) Color.rgb(255, 242, 186) else Color.rgb(232, 235, 242),
            lipColor = if (noHintEarned) Color.rgb(226, 182, 68) else Color.rgb(190, 196, 208),
            strokeColor = if (noHintEarned) Color.rgb(168, 108, 14) else Color.rgb(120, 130, 148),
            valueColor = if (noHintEarned) Color.rgb(176, 98, 6) else Color.rgb(100, 110, 128),
            active = noHintEarned
        )
        val noMistakeEarned = breakdown.noMistakeBonus > 0
        addChip(
            label = getString(R.string.score_no_mistake),
            value = if (noMistakeEarned) getString(R.string.score_points_plus, breakdown.noMistakeBonus) else getString(R.string.score_points_zero),
            fillColor = if (noMistakeEarned) Color.rgb(208, 252, 236) else Color.rgb(232, 235, 242),
            lipColor = if (noMistakeEarned) Color.rgb(92, 206, 168) else Color.rgb(190, 196, 208),
            strokeColor = if (noMistakeEarned) Color.rgb(24, 128, 96) else Color.rgb(120, 130, 148),
            valueColor = if (noMistakeEarned) Color.rgb(16, 118, 86) else Color.rgb(100, 110, 128),
            active = noMistakeEarned
        )
        if (breakdown.mistakes > 0) {
            addChip(
                label = getString(R.string.score_mistakes, breakdown.mistakes),
                value = if (breakdown.mistakePenalty > 0) getString(R.string.score_points_minus, breakdown.mistakePenalty) else getString(R.string.score_points_zero),
                fillColor = Color.rgb(255, 224, 226),
                lipColor = Color.rgb(232, 148, 154),
                strokeColor = Color.rgb(172, 46, 56),
                valueColor = Color.rgb(186, 36, 48)
            )
        }
        if (breakdown.hintsUsed > 0) {
            addChip(
                label = getString(R.string.score_hints, breakdown.hintsUsed),
                value = if (breakdown.hintPenalty > 0) getString(R.string.score_points_minus, breakdown.hintPenalty) else getString(R.string.score_points_zero),
                fillColor = Color.rgb(238, 222, 255),
                lipColor = Color.rgb(184, 142, 232),
                strokeColor = Color.rgb(104, 46, 168),
                valueColor = Color.rgb(104, 38, 174)
            )
        }
        card.addView(grid, LinearLayout.LayoutParams(-1, -2))

        // Chunky cartoon action buttons.
        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val playAgainBtn = CartoonUi.createCartoonButton(
            context = this,
            label = getString(R.string.play_again),
            fillColor = Color.rgb(48, 162, 246),
            lipColor = Color.rgb(22, 96, 174),
            strokeColor = Color.rgb(18, 48, 92)
        ) {
            dismissCompletionOverlay()
            game.restartLevel()
        }
        val levelsBtn = CartoonUi.createCartoonButton(
            context = this,
            label = getString(R.string.back_to_levels),
            fillColor = Color.rgb(46, 204, 108),
            lipColor = Color.rgb(20, 128, 62),
            strokeColor = Color.rgb(14, 62, 34)
        ) {
            finish()
        }
        buttonRow.addView(playAgainBtn, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginEnd = dp(6)
        })
        buttonRow.addView(levelsBtn, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginStart = dp(6)
        })
        card.addView(buttonRow, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(12)
        })

        // Place card with room on top for the overlapping arched cartoon stars!
        cardStack.addView(card, FrameLayout.LayoutParams(maxCardWidth, -2).apply {
            topMargin = dp(40)
            gravity = Gravity.CENTER_HORIZONTAL
        })
        val starsRow = CartoonStarsRowView(this, sideSizeDp = 50, centerSizeDp = 64, showGlow = true)
        cardStack.addView(starsRow, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        })

        centerHolder.addView(cardStack, LinearLayout.LayoutParams(-2, -2))
        scroll.addView(centerHolder, FrameLayout.LayoutParams(-1, -2))
        backdrop.addView(scroll, FrameLayout.LayoutParams(-1, -1))

        addContentView(backdrop, ViewGroup.LayoutParams(-1, -1))
        completionOverlay = backdrop

        // Animate card bounce-in, staggered stars pop, and score count-up!
        cardStack.scaleX = 0.7f
        cardStack.scaleY = 0.7f
        cardStack.alpha = 0f
        cardStack.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(360L)
            .setInterpolator(OvershootInterpolator(1.6f))
            .start()

        starsRow.animateStars(breakdown.stars, startDelayMs = 200L)

        ValueAnimator.ofInt(0, breakdown.finalScore).apply {
            duration = 900L
            startDelay = 250L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                scoreNumber.text = "${anim.animatedValue}"
            }
            start()
        }
        scorePill.postDelayed({
            scorePill.animate().scaleX(1.12f).scaleY(1.12f).setDuration(140L).withEndAction {
                scorePill.animate().scaleX(1f).scaleY(1f).setDuration(180L)
                    .setInterpolator(OvershootInterpolator(2.0f)).start()
            }.start()
        }, 1150L)
    }

    private fun dismissCompletionOverlay() {
        val overlay = completionOverlay ?: return
        (overlay.parent as? ViewGroup)?.removeView(overlay)
        completionOverlay = null
    }

    override fun onExitRequested() {
        runOnUiThread { finish() }
    }

    override fun onDestroy() {
        dismissCompletionOverlay()
        super.onDestroy()
    }

    companion object {
        const val CRASH_FILE = "findo-android-crash.txt"
    }
}
