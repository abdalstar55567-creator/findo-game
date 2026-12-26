package com.abdalstar.findit

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.content.pm.ActivityInfo
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Findo adventure hub featuring 4 themed chapters (Landmarks, Movies, Books, Classic Games),
 * each with its own Candy Crush-style winding adventure map, plus fixed orientation settings.
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySavedOrientation()
        renderLevelScreen()
    }

    override fun onResume() {
        super.onResume()
        renderLevelScreen()
        showPreviousCrashIfAny()
    }

    private fun stageTitleRes(stageId: Int): Int = when (stageId) {
        1 -> R.string.level_1
        2 -> R.string.level_4
        3 -> R.string.level_5
        4 -> R.string.level_2
        5 -> R.string.level_7
        6 -> R.string.level_10
        7 -> R.string.level_3
        8 -> R.string.level_6
        9 -> R.string.level_9
        10 -> R.string.level_8
        11 -> R.string.level_11
        12 -> R.string.level_12
        else -> R.string.level_1
    }

    private fun chapterTitleRes(chapter: WorldChapter): Int = when (chapter) {
        WorldChapter.LANDMARKS -> R.string.chapter_landmarks
        WorldChapter.MOVIES -> R.string.chapter_movies
        WorldChapter.BOOKS -> R.string.chapter_books
        WorldChapter.CLASSIC_GAMES -> R.string.chapter_games
    }

    private fun showSettingsDialog() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val current = prefs.getString(KEY_PLAY_ORIENTATION, ORIENTATION_LANDSCAPE)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(6))
        }

        val orientLabel = TextView(this).apply {
            text = getString(R.string.play_orientation_title)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(24, 42, 72))
        }
        container.addView(orientLabel)

        val radioGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            setPadding(0, dp(6), 0, dp(10))
        }
        val landscapeBtn = RadioButton(this).apply {
            id = View.generateViewId()
            text = getString(R.string.orientation_landscape)
            textSize = 14f
        }
        val portraitBtn = RadioButton(this).apply {
            id = View.generateViewId()
            text = getString(R.string.orientation_portrait)
            textSize = 14f
        }
        radioGroup.addView(landscapeBtn)
        radioGroup.addView(portraitBtn)
        radioGroup.check(if (current == ORIENTATION_PORTRAIT) portraitBtn.id else landscapeBtn.id)
        container.addView(radioGroup)

        val langNote = TextView(this).apply {
            text = getString(R.string.language_follows_system)
            textSize = 12.5f
            setTextColor(Color.rgb(92, 106, 126))
            setPadding(0, dp(6), 0, 0)
        }
        container.addView(langNote)

        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.settings)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val chosen = if (radioGroup.checkedRadioButtonId == portraitBtn.id) {
                    ORIENTATION_PORTRAIT
                } else {
                    ORIENTATION_LANDSCAPE
                }
                prefs.edit().putString(KEY_PLAY_ORIENTATION, chosen).apply()
                applySavedOrientation()
                if (chosen != current) {
                    Toast.makeText(this, R.string.orientation_saved, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showPreviousCrashIfAny() {
        val reportFile = File(filesDir, AndroidLauncher.CRASH_FILE)
        if (!reportFile.isFile || isFinishing || isDestroyed) return

        val details = try {
            reportFile.readText(Charsets.UTF_8).take(250_000)
        } catch (error: Throwable) {
            getString(R.string.crash_report_read_error, error.message ?: error.javaClass.simpleName)
        }

        val arabic = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val reportView = TextView(this).apply {
            text = details.ifBlank { getString(R.string.crash_report_empty) }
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
            .setTitle(R.string.crash_report_title)
            .setView(scroll)
            .setPositiveButton(R.string.copy_full_report, null)
            .setNegativeButton(R.string.close, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                try {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.crash_report_title), details))
                    reportFile.delete()
                    Toast.makeText(
                        this,
                        getString(R.string.crash_report_copied),
                        Toast.LENGTH_LONG
                    ).show()
                    dialog.dismiss()
                } catch (error: Throwable) {
                    Toast.makeText(
                        this,
                        getString(R.string.crash_report_copy_error, error.message ?: error.javaClass.simpleName),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        dialog.show()
    }

    private fun renderLevelScreen() {
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val unlocked = prefs.getInt("unlocked_level", 1).coerceIn(1, WorldCatalog.totalStages)

        var totalStars = 0
        var totalScore = 0
        WorldCatalog.stages.forEach { stage ->
            totalStars += prefs.getInt("best_stars_${stage.id}", 0).coerceIn(0, ScoringSystem.MAX_STARS)
            totalScore += prefs.getInt("best_score_${stage.id}", 0).coerceAtLeast(0)
        }
        val maxTotalStars = WorldCatalog.totalStages * ScoringSystem.MAX_STARS

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(10))
            setBackgroundColor(Color.rgb(9, 24, 48))
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }

        // Top header bar: Brand + Settings button (contains Landscape / Portrait option)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = getString(R.string.app_title)
            textSize = 28f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(4f, 0f, 3f, Color.rgb(4, 12, 26))
        }
        val settings = TextView(this).apply {
            text = "⚙"
            textSize = 22f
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
            setOnClickListener { showSettingsDialog() }
        }
        val rotate = TextView(this).apply {
            text = "⤾"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            contentDescription = getString(R.string.play_orientation_title)
            background = CartoonUi.cartoonBox(this@MainActivity, Color.rgb(35, 112, 174), Color.rgb(18, 70, 120), Color.rgb(120, 210, 255), 14, 3, 2)
            setOnClickListener { toggleOrientation() }
        }
        header.addView(brand, LinearLayout.LayoutParams(0, dp(44), 1f))
        header.addView(rotate, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(8) })
        header.addView(settings, LinearLayout.LayoutParams(dp(44), dp(44)))
        root.addView(header)

        // Cartoon totals pills (stars & score)
        val summaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val starsSummary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(12), dp(7))
            background = CartoonUi.cartoonBox(
                this@MainActivity,
                fillColor = Color.rgb(26, 52, 90),
                lipColor = Color.rgb(12, 26, 48),
                strokeColor = Color.rgb(255, 205, 75),
                cornerDp = 16,
                lipDp = 3,
                strokeDp = 2
            )
        }
        val summaryStarIcon = CartoonStarView(this).apply { filled = true }
        val summaryStarText = TextView(this).apply {
            text = getString(R.string.total_stars, totalStars, maxTotalStars)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(255, 232, 92))
        }
        starsSummary.addView(summaryStarIcon, LinearLayout.LayoutParams(dp(20), dp(20)).apply {
            marginEnd = dp(5)
        })
        starsSummary.addView(summaryStarText, LinearLayout.LayoutParams(-2, -2))

        val scoreSummary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(5), dp(12), dp(8))
            background = CartoonUi.cartoonBox(
                this@MainActivity,
                fillColor = Color.rgb(26, 52, 90),
                lipColor = Color.rgb(12, 26, 48),
                strokeColor = Color.rgb(75, 198, 255),
                cornerDp = 16,
                lipDp = 3,
                strokeDp = 2
            )
        }
        val summaryScoreText = TextView(this).apply {
            text = getString(R.string.total_score, totalScore)
            textSize = 13f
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

        // One continuous Candy Crush-style adventure map containing every chapter.
        val mapScroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
        }
        val mapView = AdventureMapView(
            context = this,
            stages = WorldCatalog.stages,
            unlockedLevel = unlocked,
            bestStarsProvider = { id -> prefs.getInt("best_stars_$id", 0).coerceIn(0, ScoringSystem.MAX_STARS) },
            bestScoreProvider = { id -> prefs.getInt("best_score_$id", 0).coerceAtLeast(0) },
            stageTitleProvider = { id -> getString(stageTitleRes(id)) },
            chapterTitleProvider = { chapter -> getString(chapterTitleRes(chapter)) },
            soonLabel = getString(R.string.stage_coming_soon),
            onStageClick = { stage, isUnlocked ->
                when {
                    !stage.playable -> {
                        android.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle(getString(stageTitleRes(stage.id)))
                            .setMessage(R.string.stage_coming_soon_msg)
                            .setPositiveButton(android.R.string.ok, null)
                            .show()
                    }
                    isUnlocked -> {
                        startActivity(
                            Intent(this@MainActivity, AndroidLauncher::class.java)
                                .putExtra("LEVEL_ID", stage.id)
                        )
                    }
                    else -> {
                        android.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle(R.string.level_locked)
                            .setMessage(R.string.complete_previous_level)
                            .setPositiveButton(android.R.string.ok, null)
                            .show()
                    }
                }
            }
        )
        mapScroll.addView(mapView, LinearLayout.LayoutParams(-1, -2))
        // Start scrolled near the bottom (Stage 1) just like Candy Crush!
        mapScroll.post { mapScroll.fullScroll(View.FOCUS_DOWN) }

        root.addView(mapScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun applySavedOrientation() {
        val value = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_PLAY_ORIENTATION, ORIENTATION_LANDSCAPE)
        requestedOrientation = if (value == ORIENTATION_PORTRAIT) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    }
    private fun toggleOrientation() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val current = prefs.getString(KEY_PLAY_ORIENTATION, ORIENTATION_LANDSCAPE)
        val next = if (current == ORIENTATION_PORTRAIT) ORIENTATION_LANDSCAPE else ORIENTATION_PORTRAIT
        prefs.edit().putString(KEY_PLAY_ORIENTATION, next).apply()
        applySavedOrientation()
    }
    private fun dp(value: Int): Int = CartoonUi.dp(this, value)

    companion object {
        const val PREFS_NAME = "findo_progress"
        const val KEY_PLAY_ORIENTATION = "play_orientation"
        const val ORIENTATION_LANDSCAPE = "landscape"
        const val ORIENTATION_PORTRAIT = "portrait"
    }
}
