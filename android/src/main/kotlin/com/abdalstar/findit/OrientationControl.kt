package com.abdalstar.findit

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.view.Gravity
import android.widget.TextView

/** One orientation choice shared by every screen, toggled from the same top corner. */
object OrientationControl {
    private fun prefs(activity: Activity) =
        activity.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)

    fun current(activity: Activity): String =
        prefs(activity).getString(MainActivity.KEY_PLAY_ORIENTATION, MainActivity.ORIENTATION_PORTRAIT)
            ?: MainActivity.ORIENTATION_PORTRAIT

    fun apply(activity: Activity) {
        activity.requestedOrientation = if (current(activity) == MainActivity.ORIENTATION_LANDSCAPE) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    private fun toggle(activity: Activity) {
        val next = if (current(activity) == MainActivity.ORIENTATION_LANDSCAPE) {
            MainActivity.ORIENTATION_PORTRAIT
        } else {
            MainActivity.ORIENTATION_LANDSCAPE
        }
        prefs(activity).edit().putString(MainActivity.KEY_PLAY_ORIENTATION, next).apply()
        apply(activity)
    }

    fun createButton(activity: Activity): TextView = TextView(activity).apply {
        text = "\u27F3"
        textSize = 22f
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(Color.rgb(255, 214, 78))
        contentDescription = activity.getString(R.string.rotate_screen)
        background = CartoonUi.cartoonBox(
            activity,
            fillColor = Color.rgb(24, 48, 82),
            lipColor = Color.rgb(12, 26, 48),
            strokeColor = Color.rgb(255, 205, 75),
            cornerDp = 14,
            lipDp = 3,
            strokeDp = 2
        )
        setOnClickListener { toggle(activity) }
    }
}
