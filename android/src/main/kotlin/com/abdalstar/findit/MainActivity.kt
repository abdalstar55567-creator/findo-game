package com.abdalstar.findit

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/** Findo level browser. Level progress is stored locally on this device. */
class MainActivity : Activity() {

    private data class Level(
        val id: Int,
        val icon: String,
        val titleRes: Int,
        val difficultyRes: Int,
        val color: Int,
        val lipColor: Int
    )

    private val levels = listOf(
        Level(1, "🎡", R.string.level_1, R.string.difficulty_easy, Color.rgb(255, 205, 75), Color.rgb(176, 122, 16)),
        Level(2, "🏴‍☠️", R.string.level_2, R.string.difficulty_hard, Color.rgb(239, 111, 108), Color.rgb(148, 42, 42)),
        Level(3, "🪄", R.string.level_3, R.string.difficulty_medium, Color.rgb(157, 130, 235), Color.rgb(86, 56, 160)),
        Level(4, "🏺", R.string.level_4, R.string.difficulty_hard, Color.rgb(224, 151, 92), Color.rgb(146, 78, 28)),
        Level(5, "🌊", R.string.level_5, R.string.difficulty_medium, Color.rgb(75, 177, 218), Color.rgb(28, 104, 148)),
        Level(6, "🦕", R.string.level_6, R.string.difficulty_easy, Color.rgb(112, 194, 132), Color.rgb(42, 124, 66)),
        Level(7, "🚀", R.string.level_7, R.string.difficulty_hard, Color.rgb(105, 145, 220), Color.rgb(42, 74, 144)),
        Level(8, "🧸", R.string.level_8, R.string.difficulty_medium, Color.rgb(232, 153, 185), Color.rgb(154, 72, 108)),
        Level(9, "🦁", R.string.level_9, R.string.difficulty_easy, Color.rgb(225, 174, 91), Color.rgb(148, 98, 24)),
        Level(10, "🏚️", R.string.level_10, R.string.difficulty_hard, Color.rgb(143, 150, 170), Color.rgb(72, 78, 98))
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderLevelScreen()
    }

    override fun onResume() {
        super.onResume()
        if (levels.isNotEmpty()) renderLevelScreen()
        showPreviousCrashIfAny()
    }

    private fun showPreviousCrashIfAny() {
        val reportFile = File(filesDir, AndroidLauncher.CRASH_FILE)
        if (!reportFile.isFile || isFinishing || isDestroyed) return

        val details = try {
            // Read the complete report, with a safety limit for exceptionally large logs.
            reportFile.readText(Charsets.UTF_8).take(250_000)
        } catch (error: Throwable) {
            "Unable to read crash report: ${error.message ?: error.javaClass.simpleName}"
        }

        val arabic = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val reportView = TextView(this).apply {
            text = details.ifBlank { "Crash report is empty." }
            textSize = 12f
            setTextIsSelectable(true)
            setTextColor(Color.rgb(25, 35, 48))
            setPadding(dp(16), dp(14), dp(16), dp(14))
            textDirection = View.TEXT_DIRECTION_LTR
            gravity = Gravity.START
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(reportView, android.view.ViewGroup.LayoutParams(-1, -2))
        }

        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle(if (arabic) "تقرير خطأ فايندو" else "Findo crash report")
            .setView(scroll)
            .setPositiveButton(if (arabic) "نسخ التقرير بالكامل" else "Copy full report", null)
            .setNegativeButton(if (arabic) "إغلاق" else "Close", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                try {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Findo crash report", details))
                    // Keep the report until the user has successfully copied it.
                    reportFile.delete()
                    android.widget.Toast.makeText(
                        this,
                        if (arabic) "تم نسخ التقرير بالكامل" else "Crash report copied",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                    dialog.dismiss()
                } catch (error: Throwable) {
                    android.widget.Toast.makeText(
                        this,
                        if (arabic) "تعذر نسخ التقرير: ${error.message}" else "Could not copy report: ${error.message}",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        dialog.show()
    }

    private fun renderLevelScreen() {
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val prefs = getSharedPreferences("findo_progress", MODE_PRIVATE)
        val unlocked = prefs.getInt("unlocked_level", 1).coerceIn(1, levels.size)

        var totalStars = 0
        var totalScore = 0
        levels.forEach { level ->
            totalStars += prefs.getInt("best_stars_${level.id}", 0).coerceIn(0, ScoringSystem.MAX_STARS)
            totalScore += prefs.getInt("best_score_${level.id}", 0).coerceAtLeast(0)
        }
        val maxTotalStars = levels.size * ScoringSystem.MAX_STARS

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(10))
            setBackgroundColor(Color.rgb(9, 24, 48))
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = getString(R.string.app_title)
            textSize = 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(4f, 0f, 3f, Color.rgb(4, 12, 26))
        }
        val settings = TextView(this).apply {
            text = "⚙"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(255, 214, 78))
            background = CartoonUi.cartoonBox(
                this@MainActivity,
                fillColor = Color.rgb(24, 48, 82),
                lipColor = Color.rgb(12, 26, 48),
                strokeColor = Color.rgb(255, 205, 75),
                cornerDp = 14,
                lipDp = 3,
                strokeDp = 2
            )
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle(R.string.settings)
                    .setMessage(R.string.language_follows_system)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }
        }
        header.addView(brand, LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(settings, LinearLayout.LayoutParams(dp(46), dp(46)))
        root.addView(header)

        // Chunky cartoon totals bar (total earned stars + total best score).
        val summaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val starsSummary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(5), dp(12), dp(8))
            background = CartoonUi.cartoonBox(
                this@MainActivity,
                fillColor = Color.rgb(26, 52, 90),
                lipColor = Color.rgb(12, 26, 48),
                strokeColor = Color.rgb(255, 205, 75),
                cornerDp = 18,
                lipDp = 4,
                strokeDp = 2
            )
        }
        val summaryStarIcon = CartoonStarView(this).apply { filled = true }
        val summaryStarText = TextView(this).apply {
            text = getString(R.string.total_stars, totalStars, maxTotalStars)
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(255, 232, 92))
        }
        starsSummary.addView(summaryStarIcon, LinearLayout.LayoutParams(dp(22), dp(22)).apply {
            marginEnd = dp(6)
        })
        starsSummary.addView(summaryStarText, LinearLayout.LayoutParams(-2, -2))

        val scoreSummary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(9))
            background = CartoonUi.cartoonBox(
                this@MainActivity,
                fillColor = Color.rgb(26, 52, 90),
                lipColor = Color.rgb(12, 26, 48),
                strokeColor = Color.rgb(75, 198, 255),
                cornerDp = 18,
                lipDp = 4,
                strokeDp = 2
            )
        }
        val summaryScoreText = TextView(this).apply {
            text = getString(R.string.total_score, totalScore)
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(225, 245, 255))
        }
        scoreSummary.addView(summaryScoreText, LinearLayout.LayoutParams(-2, -2))

        summaryRow.addView(starsSummary, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginEnd = dp(5)
        })
        summaryRow.addView(scoreSummary, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginStart = dp(5)
        })
        root.addView(summaryRow, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        })

        val heading = TextView(this).apply {
            text = getString(R.string.choose_level)
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(heading, LinearLayout.LayoutParams(-1, dp(34)))

        val subheading = TextView(this).apply {
            text = getString(R.string.level_progress, unlocked, levels.size)
            textSize = 13f
            setTextColor(Color.rgb(190, 207, 229))
            gravity = Gravity.CENTER
        }
        root.addView(subheading, LinearLayout.LayoutParams(-1, dp(24)))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val grid = GridLayout(this).apply {
            columnCount = 2
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
            setPadding(0, dp(6), 0, dp(16))
        }

        levels.forEach { level ->
            val isUnlocked = level.id <= unlocked
            val bestStars = prefs.getInt("best_stars_${level.id}", 0).coerceIn(0, ScoringSystem.MAX_STARS)
            val bestScore = prefs.getInt("best_score_${level.id}", 0).coerceAtLeast(0)
            val card = createLevelCard(level, isUnlocked, bestStars, bestScore)
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = dp(170)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(5), dp(5), dp(5), dp(5))
            }
            grid.addView(card, params)
        }

        scroll.addView(grid)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createLevelCard(level: Level, unlocked: Boolean, bestStars: Int, bestScore: Int): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(8), dp(9), dp(8), dp(12))
            background = CartoonUi.cartoonBox(
                this@MainActivity,
                fillColor = if (unlocked) Color.rgb(24, 50, 84) else Color.rgb(18, 32, 52),
                lipColor = if (unlocked) Color.rgb(12, 24, 44) else Color.rgb(10, 18, 32),
                strokeColor = if (unlocked) level.color else Color.rgb(66, 82, 102),
                cornerDp = 18,
                lipDp = 5,
                strokeDp = if (unlocked) 3 else 2,
                glossy = unlocked
            )
            alpha = if (unlocked) 1f else 0.72f
            setOnClickListener {
                if (unlocked) {
                    startActivity(
                        Intent(this@MainActivity, AndroidLauncher::class.java)
                            .putExtra("LEVEL_ID", level.id)
                    )
                } else {
                    android.app.AlertDialog.Builder(this@MainActivity)
                        .setTitle(R.string.level_locked)
                        .setMessage(R.string.complete_previous_level)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }
            if (unlocked) {
                setOnTouchListener { view, event ->
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).start()
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            view.animate().scaleX(1f).scaleY(1f).setDuration(140)
                                .setInterpolator(OvershootInterpolator(2.0f)).start()
                        }
                    }
                    false
                }
            }
        }

        val iconText = TextView(this).apply {
            text = if (unlocked) level.icon else "${level.icon} 🔒"
            textSize = 26f
            gravity = Gravity.CENTER
        }
        val number = TextView(this).apply {
            text = getString(R.string.level_number, level.id)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(190, 207, 229))
            gravity = Gravity.CENTER
        }
        val title = TextView(this).apply {
            text = getString(level.titleRes)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 2
        }

        card.addView(iconText, matchWrap())
        card.addView(number, matchWrap())
        card.addView(title, LinearLayout.LayoutParams(-1, 0, 1f))

        if (unlocked) {
            val starsRow = CartoonStarsRowView(this, sideSizeDp = 22, centerSizeDp = 27, showGlow = false)
            starsRow.setStars(bestStars)
            card.addView(starsRow, LinearLayout.LayoutParams(-2, -2).apply {
                bottomMargin = dp(2)
            })

            val scoreBadge = TextView(this).apply {
                text = if (bestScore > 0) getString(R.string.best_score_label, bestScore) else getString(R.string.not_played_yet)
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (bestScore > 0) Color.rgb(255, 228, 86) else Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(2), dp(10), dp(4))
                background = CartoonUi.cartoonBox(
                    this@MainActivity,
                    fillColor = if (bestScore > 0) Color.rgb(14, 30, 54) else Color.rgb(46, 188, 98),
                    lipColor = if (bestScore > 0) Color.rgb(8, 18, 34) else Color.rgb(20, 118, 56),
                    strokeColor = if (bestScore > 0) level.color else Color.rgb(18, 66, 36),
                    cornerDp = 10,
                    lipDp = 2,
                    strokeDp = 1,
                    glossy = false
                )
            }
            card.addView(scoreBadge, LinearLayout.LayoutParams(-2, -2))
        } else {
            val difficulty = TextView(this).apply {
                text = getString(level.difficultyRes)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(level.color)
                gravity = Gravity.CENTER
            }
            card.addView(difficulty, matchWrap())
        }
        return card
    }

    private fun matchWrap() = LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
