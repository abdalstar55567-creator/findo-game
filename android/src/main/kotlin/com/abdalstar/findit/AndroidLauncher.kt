package com.abdalstar.findit

import android.content.Context
import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration

class AndroidLauncher : AndroidApplication(), GameEventListener {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val levelId = intent.getIntExtra("LEVEL_ID", 1)
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
        }
        initialize(FindItGame(levelId, this), config)
    }

    override fun onLevelCompleted(levelId: Int, score: Int, mistakes: Int, stars: Int) {
        val prefs = getSharedPreferences("findo_progress", Context.MODE_PRIVATE)
        val currentUnlocked = prefs.getInt("unlocked_level", 1)
        val bestScore = prefs.getInt("best_score_$levelId", 0)
        val bestStars = prefs.getInt("best_stars_$levelId", 0)

        prefs.edit()
            .putInt("unlocked_level", maxOf(currentUnlocked, (levelId + 1).coerceAtMost(10)))
            .putInt("best_score_$levelId", maxOf(bestScore, score))
            .putInt("best_stars_$levelId", maxOf(bestStars, stars))
            .apply()
    }

    override fun onExitRequested() {
        runOnUiThread { finish() }
    }
}
