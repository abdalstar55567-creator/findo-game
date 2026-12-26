package com.abdalstar.findit

/**
 * Pure Kotlin scoring and star-rating rules shared across all Findo levels.
 *
 * Scoring rules:
 * - Finding a target: +100
 * - Completing all 10 targets: +500
 * - Completing with no hints used: +300
 * - Completing with no mistakes: +200
 * - Wrong tap penalty: -10 (live score floored at 0)
 * - Using a hint penalty: -50 (live score floored at 0)
 *
 * Star rating rules (1..3 stars upon completion):
 * - 3 stars: score >= 1700, mistakes <= 2, and no hints used
 * - 2 stars: score >= 1350, mistakes <= 5, and at most 2 hints used
 * - 1 star: level completed otherwise
 */
data class ScoreBreakdown(
    val foundCount: Int,
    val totalTargets: Int,
    val basePoints: Int,
    val completionBonus: Int,
    val noHintBonus: Int,
    val noMistakeBonus: Int,
    val mistakes: Int,
    val mistakePenalty: Int,
    val hintsUsed: Int,
    val hintPenalty: Int,
    val finalScore: Int,
    val stars: Int
)

object ScoringSystem {
    const val TOTAL_TARGETS = 10
    const val TARGET_POINTS = 100
    const val LEVEL_COMPLETE_BONUS = 500
    const val NO_HINT_BONUS = 300
    const val NO_MISTAKE_BONUS = 200
    const val MISTAKE_PENALTY = 10
    const val HINT_PENALTY = 50
    const val MAX_SCORE = TOTAL_TARGETS * TARGET_POINTS + LEVEL_COMPLETE_BONUS + NO_HINT_BONUS + NO_MISTAKE_BONUS
    const val MAX_STARS = 3

    const val THREE_STAR_MIN_SCORE = 1700
    const val THREE_STAR_MAX_MISTAKES = 2
    const val THREE_STAR_MAX_HINTS = 0

    const val TWO_STAR_MIN_SCORE = 1350
    const val TWO_STAR_MAX_MISTAKES = 5
    const val TWO_STAR_MAX_HINTS = 2

    fun applyPenalty(currentScore: Int, penalty: Int): Pair<Int, Int> {
        val nextScore = (currentScore - penalty).coerceAtLeast(0)
        val deducted = (currentScore - nextScore).coerceAtLeast(0)
        return nextScore to deducted
    }

    fun calculateStars(finalScore: Int, mistakes: Int, hintsUsed: Int): Int = when {
        finalScore >= THREE_STAR_MIN_SCORE &&
            mistakes <= THREE_STAR_MAX_MISTAKES &&
            hintsUsed <= THREE_STAR_MAX_HINTS -> 3
        finalScore >= TWO_STAR_MIN_SCORE &&
            mistakes <= TWO_STAR_MAX_MISTAKES &&
            hintsUsed <= TWO_STAR_MAX_HINTS -> 2
        else -> 1
    }

    /**
     * Predicts how many stars the player would earn if they completed the level
     * with their current mistakes and hints count.
     */
    fun projectedStars(
        mistakes: Int,
        hintsUsed: Int,
        totalTargets: Int = TOTAL_TARGETS
    ): Int {
        val noHint = if (hintsUsed == 0) NO_HINT_BONUS else 0
        val noMistake = if (mistakes == 0) NO_MISTAKE_BONUS else 0
        val projectedScore = (
            totalTargets * TARGET_POINTS +
                LEVEL_COMPLETE_BONUS +
                noHint +
                noMistake -
                mistakes * MISTAKE_PENALTY -
                hintsUsed * HINT_PENALTY
            ).coerceAtLeast(0)
        return calculateStars(projectedScore, mistakes, hintsUsed)
    }

    fun calculateBreakdown(
        foundCount: Int,
        totalTargets: Int,
        mistakes: Int,
        hintsUsed: Int,
        appliedMistakePenalty: Int,
        appliedHintPenalty: Int
    ): ScoreBreakdown {
        val basePoints = foundCount * TARGET_POINTS
        val completed = foundCount >= totalTargets
        val completionBonus = if (completed) LEVEL_COMPLETE_BONUS else 0
        val noHintBonus = if (completed && hintsUsed == 0) NO_HINT_BONUS else 0
        val noMistakeBonus = if (completed && mistakes == 0) NO_MISTAKE_BONUS else 0
        val finalScore = (
            basePoints +
                completionBonus +
                noHintBonus +
                noMistakeBonus -
                appliedMistakePenalty -
                appliedHintPenalty
            ).coerceAtLeast(0)
        val stars = if (completed) calculateStars(finalScore, mistakes, hintsUsed) else 0
        return ScoreBreakdown(
            foundCount = foundCount,
            totalTargets = totalTargets,
            basePoints = basePoints,
            completionBonus = completionBonus,
            noHintBonus = noHintBonus,
            noMistakeBonus = noMistakeBonus,
            mistakes = mistakes,
            mistakePenalty = appliedMistakePenalty,
            hintsUsed = hintsUsed,
            hintPenalty = appliedHintPenalty,
            finalScore = finalScore,
            stars = stars
        )
    }
}
