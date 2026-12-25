package com.abdalstar.findit

import android.content.Context
import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class AndroidLauncher : AndroidApplication(), GameEventListener {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger()
        try {
            // Remove the previous report so MainActivity only displays a new crash.
            File(filesDir, CRASH_FILE).delete()
            val levelId = intent.getIntExtra("LEVEL_ID", 1)
            val config = AndroidApplicationConfiguration().apply {
                useAccelerometer = false
                useCompass = false
            }
            initialize(FindItGame(levelId, this), config)
        } catch (error: Throwable) {
            writeCrashLog(error)
            throw error
        }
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

    override fun onLevelCompleted(levelId: Int, score: Int, mistakes: Int, stars: Int) {
        val prefs = getSharedPreferences("findo_progress", Context.MODE_PRIVATE)
        val bestScore = prefs.getInt("best_score_$levelId", 0)
        val bestStars = prefs.getInt("best_stars_$levelId", 0)
        val currentUnlocked = prefs.getInt("unlocked_level", 1)
        prefs.edit()
            .putInt("unlocked_level", maxOf(currentUnlocked, (levelId + 1).coerceAtMost(10)))
            .putInt("best_score_$levelId", maxOf(bestScore, score))
            .putInt("best_stars_$levelId", maxOf(bestStars, stars))
            .apply()
    }

    override fun onExitRequested() {
        runOnUiThread { finish() }
    }

    companion object {
        const val CRASH_FILE = "findo-android-crash.txt"
    }
}
