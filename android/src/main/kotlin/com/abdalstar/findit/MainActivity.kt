package com.abdalstar.findit

import android.app.Activity
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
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
        val color: Int
    )

    private val levels = listOf(
        Level(1, "🎡", R.string.level_1, R.string.difficulty_easy, Color.rgb(255, 205, 75)),
        Level(2, "🏴‍☠️", R.string.level_2, R.string.difficulty_hard, Color.rgb(239, 111, 108)),
        Level(3, "🪄", R.string.level_3, R.string.difficulty_medium, Color.rgb(157, 130, 235)),
        Level(4, "🏺", R.string.level_4, R.string.difficulty_hard, Color.rgb(224, 151, 92)),
        Level(5, "🌊", R.string.level_5, R.string.difficulty_medium, Color.rgb(75, 177, 218)),
        Level(6, "🦕", R.string.level_6, R.string.difficulty_easy, Color.rgb(112, 194, 132)),
        Level(7, "🚀", R.string.level_7, R.string.difficulty_hard, Color.rgb(105, 145, 220)),
        Level(8, "🧸", R.string.level_8, R.string.difficulty_medium, Color.rgb(232, 153, 185)),
        Level(9, "🦁", R.string.level_9, R.string.difficulty_easy, Color.rgb(225, 174, 91)),
        Level(10, "🏚️", R.string.level_10, R.string.difficulty_hard, Color.rgb(143, 150, 170))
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
        val unlocked = getSharedPreferences("findo_progress", MODE_PRIVATE)
            .getInt("unlocked_level", 1).coerceIn(1, levels.size)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(12))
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
        }
        val settings = TextView(this).apply {
            text = "⚙"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(255, 205, 75))
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle(R.string.settings)
                    .setMessage(R.string.language_follows_system)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }
        }
        header.addView(brand, LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(settings, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(header)

        val heading = TextView(this).apply {
            text = getString(R.string.choose_level)
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(heading, LinearLayout.LayoutParams(-1, dp(44)))

        val subheading = TextView(this).apply {
            text = getString(R.string.level_progress, unlocked, levels.size)
            textSize = 14f
            setTextColor(Color.rgb(190, 207, 229))
            gravity = Gravity.CENTER
        }
        root.addView(subheading, LinearLayout.LayoutParams(-1, dp(28)))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val grid = GridLayout(this).apply {
            columnCount = 2
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
            setPadding(0, dp(8), 0, dp(18))
        }

        levels.forEach { level ->
            val isUnlocked = level.id <= unlocked
            val card = createLevelCard(level, isUnlocked)
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = dp(142)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(5), dp(5), dp(5), dp(5))
            }
            grid.addView(card, params)
        }

        scroll.addView(grid)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun createLevelCard(level: Level, unlocked: Boolean): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(10))
            background = roundedBackground(
                if (unlocked) Color.rgb(24, 48, 78) else Color.rgb(19, 34, 55),
                if (unlocked) level.color else Color.rgb(70, 85, 105)
            )
            alpha = if (unlocked) 1f else 0.72f
            setOnClickListener {
                if (unlocked) {
                    startActivity(Intent(this@MainActivity, AndroidLauncher::class.java)
                        .putExtra("LEVEL_ID", level.id))
                } else {
                    android.app.AlertDialog.Builder(this@MainActivity)
                        .setTitle(R.string.level_locked)
                        .setMessage(R.string.complete_previous_level)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }
        }

        val top = TextView(this).apply {
            text = "${level.icon}   ${if (unlocked) "★" else "🔒"}"
            textSize = 25f
            gravity = Gravity.CENTER
        }
        val number = TextView(this).apply {
            text = getString(R.string.level_number, level.id)
            textSize = 12f
            setTextColor(Color.rgb(190, 207, 229))
            gravity = Gravity.CENTER
        }
        val title = TextView(this).apply {
            text = getString(level.titleRes)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 2
        }
        val difficulty = TextView(this).apply {
            text = getString(level.difficultyRes)
            textSize = 12f
            setTextColor(level.color)
            gravity = Gravity.CENTER
        }
        card.addView(top, matchWrap())
        card.addView(number, matchWrap())
        card.addView(title, LinearLayout.LayoutParams(-1, 0, 1f))
        card.addView(difficulty, matchWrap())
        return card
    }

    private fun roundedBackground(fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(18).toFloat()
        setStroke(dp(2), stroke)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
