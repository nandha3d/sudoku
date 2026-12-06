package com.example.sudoku

enum class SudokuDifficulty(
    val label: String,
    val subtitle: String,
    val targetClues: Int,
    val baseScore: Int,
    val tierBadge: String
) {
    CLASSIC("Classic", "Balanced logic • 36 clues", 36, 1000, "I"),
    HARD("Hard", "Tricky eliminations • 30 clues", 30, 1600, "II"),
    EXPERT("Expert", "Deep box/line logic • 26 clues", 26, 2400, "III"),
    MASTER("Master", "Minimalist grid • 23 clues", 23, 3500, "IV"),
    EXTREME("Extreme", "Diabolical challenge • 20 clues", 20, 5000, "V");

    companion object {
        fun fromRaw(raw: String): SudokuDifficulty =
            entries.firstOrNull { it.name == raw } ?: CLASSIC
    }
}

data class GeneratedPuzzle(
    val difficulty: SudokuDifficulty,
    val puzzle: String,
    val solution: String
)

data class SudokuHint(
    val cellIndex: Int,
    val digit: Int,
    val technique: String,
    val explanation: String,
    val relatedIndices: Set<Int> = emptySet(),
    val isMistakeCorrection: Boolean = false
)

data class MoveSnapshot(
    val board: IntArray,
    val notes: IntArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MoveSnapshot) return false
        return board.contentEquals(other.board) && notes.contentEquals(other.notes)
    }

    override fun hashCode(): Int {
        var result = board.contentHashCode()
        result = 31 * result + notes.contentHashCode()
        return result
    }
}

object SudokuScoreCalculator {
    fun calculateScore(
        difficulty: SudokuDifficulty,
        elapsedSec: Long,
        mistakes: Int,
        hintsUsed: Int,
        wonMultiplayer: Boolean = false
    ): Long {
        val targetSec = when (difficulty) {
            SudokuDifficulty.CLASSIC -> 360L
            SudokuDifficulty.HARD -> 540L
            SudokuDifficulty.EXPERT -> 780L
            SudokuDifficulty.MASTER -> 1080L
            SudokuDifficulty.EXTREME -> 1500L
        }
        val speedBonus = ((targetSec - elapsedSec).coerceAtLeast(0L) * 2L)
        val mistakePenalty = mistakes * 180L
        val hintPenalty = hintsUsed * 220L
        val mpBonus = if (wonMultiplayer) 600L else 0L
        return (difficulty.baseScore + speedBonus + mpBonus - mistakePenalty - hintPenalty)
            .coerceAtLeast(200L)
    }

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val mins = safe / 60
        val secs = safe % 60
        return "%02d:%02d".format(mins, secs)
    }
}
