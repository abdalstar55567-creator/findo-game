package com.abdalstar.findit

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Phase 2: native Android main menu.
 * Android selects values/strings.xml or values-ar/strings.xml from the device language.
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))
            setBackgroundColor(Color.rgb(9, 24, 48))
            layoutDirection = if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
                View.LAYOUT_DIRECTION_RTL
            } else {
                View.LAYOUT_DIRECTION_LTR
            }
        }

        val title = TextView(this).apply {
            text = getString(R.string.app_title)
            textSize = 38f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = getString(R.string.app_subtitle)
            textSize = 21f
            setTextColor(Color.rgb(255, 205, 75))
            gravity = Gravity.CENTER
        }

        val tagline = TextView(this).apply {
            text = getString(R.string.menu_tagline)
            textSize = 16f
            setTextColor(Color.rgb(205, 218, 235))
            gravity = Gravity.CENTER
        }

        val playButton = menuButton(getString(R.string.play))
        playButton.setOnClickListener {
            startActivity(Intent(this, AndroidLauncher::class.java))
        }

        val settingsButton = menuButton(getString(R.string.settings))
        settingsButton.setOnClickListener {
            android.app.AlertDialog.Builder(this)
                .setTitle(R.string.settings)
                .setMessage(R.string.language_follows_system)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }

        root.addView(title, matchWrap())
        root.addView(subtitle, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        root.addView(tagline, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(18); bottomMargin = dp(34) })
        root.addView(playButton, buttonParams())
        root.addView(settingsButton, buttonParams().apply { topMargin = dp(14) })

        setContentView(root)
    }

    private fun menuButton(label: String): Button = Button(this).apply {
        text = label
        textSize = 18f
        isAllCaps = false
        setTextColor(Color.rgb(16, 32, 54))
        setBackgroundColor(Color.rgb(255, 205, 75))
        minHeight = dp(54)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun buttonParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(58)
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
