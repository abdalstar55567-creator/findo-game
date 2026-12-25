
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
        installCrashLogger()
        super.onCreate(savedInstanceState)

        try {
            val levelId = intent.getIntExtra("LEVEL_ID", 1)

            val config = AndroidApplicationConfiguration().apply {
                useAccelerometer = false
                useCompass = false
            }

            initialize(FindItGame(levelId, this), config)

        } catch (error: Throwable) {
            saveCrashLog(error)
            throw error
        }
    }

    private fun installCrashLogger() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val writer = StringWriter()
                error.printStackTrace(PrintWriter(writer))

                File(filesDir, "findo-android-crash.txt").writeText(
                    "Thread: ${thread.name}\n\n${writer}"
                )
            } catch (_: Throwable) {
                // Keep the original crash handler running.
            }

            previousHandler?.uncaughtException(thread, error)
        }
    }

    private fun saveCrashLog(error: Throwable) {
        try {
            val writer = StringWriter()
            error.printStackTrace(PrintWriter(writer))

            File(filesDir, "findo-android-crash.txt").writeText(
                writer.toString()
            )
        } catch (_: Throwable) {
            // Ignore logging failures.
        }
    }

    override fun onLevelCompleted(
        levelId: Int,
        score: Int,
        mistakes: Int,
        stars: Int
    ) {
        val prefs = getSharedPreferences("findo_progress", Context.MODE_PRIVATE)

        val currentUnlocked = prefs.getInt("unlocked_level", 1)
        val bestScore = prefs.getInt("best_score_$levelId", 0)
        val bestStars = prefs.getInt("best_stars_$levelId", 0)

        prefs.edit()
            .putInt(
                "unlocked_level",
                maxOf(currentUnlocked, (levelId + 1).coerceAtMost(10))
            )
            .putInt("best_score_$levelId", maxOf(bestScore, score))
            .putInt("best_stars_$levelId", maxOf(bestStars, stars))
            .apply()
    }

    override fun onExitRequested() {
        runOnUiThread { finish() }
    }
}
