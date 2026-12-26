package com.abdalstar.findit

/**
 * Pure Kotlin catalog organizing Findo's journey into 4 themed chapters (worlds),
 * each rendered as its own Candy Crush-style winding adventure map.
 */
enum class WorldChapter(
    val id: Int,
    val icon: String,
    val themeKey: String
) {
    LANDMARKS(1, "🗺️", "landmarks"),
    MOVIES(2, "🎬", "movies"),
    BOOKS(3, "📚", "books"),
    CLASSIC_GAMES(4, "🕹️", "games")
}

data class StageDefinition(
    val id: Int,
    val chapter: WorldChapter,
    val icon: String,
    val difficulty: String,
    val playable: Boolean
)

object WorldCatalog {
    val stages: List<StageDefinition> = listOf(
        // Chapter 1 — World Landmarks & Wonders
        StageDefinition(1, WorldChapter.LANDMARKS, "🎡", "easy", playable = true),
        StageDefinition(2, WorldChapter.LANDMARKS, "🏺", "medium", playable = false),
        StageDefinition(3, WorldChapter.LANDMARKS, "🌊", "hard", playable = false),

        // Chapter 2 — Movies & Cinema
        StageDefinition(4, WorldChapter.MOVIES, "🏴‍☠️", "medium", playable = false),
        StageDefinition(5, WorldChapter.MOVIES, "🚀", "hard", playable = false),
        StageDefinition(6, WorldChapter.MOVIES, "🏚️", "hard", playable = false),

        // Chapter 3 — Books & Novels
        StageDefinition(7, WorldChapter.BOOKS, "🪄", "medium", playable = false),
        StageDefinition(8, WorldChapter.BOOKS, "🦕", "easy", playable = false),
        StageDefinition(9, WorldChapter.BOOKS, "🦁", "easy", playable = false),

        // Chapter 4 — Classic Games
        StageDefinition(10, WorldChapter.CLASSIC_GAMES, "🧸", "medium", playable = false),
        StageDefinition(11, WorldChapter.CLASSIC_GAMES, "🏰", "hard", playable = false),
        StageDefinition(12, WorldChapter.CLASSIC_GAMES, "🎮", "hard", playable = false)
    )

    val totalStages: Int get() = stages.size

    fun stagesIn(chapter: WorldChapter): List<StageDefinition> =
        stages.filter { it.chapter == chapter }

    fun stageById(id: Int): StageDefinition? = stages.firstOrNull { it.id == id }
}
