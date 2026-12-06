package com.example

import com.example.sudoku.SudokuDifficulty
import com.example.sudoku.SudokuEngine
import com.example.sudoku.SudokuHintEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SudokuEngineTest {

    @Test
    fun allDifficultiesGenerateUniquelySolvablePuzzles() {
        val rng = Random(42)
        for (diff in SudokuDifficulty.entries) {
            val generated = SudokuEngine.generatePuzzle(diff, rng)
            assertEquals(81, generated.puzzle.length)
            assertEquals(81, generated.solution.length)
            val puzzleArr = SudokuEngine.stringToBoard(generated.puzzle)
            val solutionArr = SudokuEngine.stringToBoard(generated.solution)

            // Every given clue matches solution
            for (i in 0 until 81) {
                if (puzzleArr[i] != 0) {
                    assertEquals(solutionArr[i], puzzleArr[i])
                }
            }

            // Strict unique solution
            assertEquals(1, SudokuEngine.countSolutions(puzzleArr, limit = 2))
            assertTrue(SudokuEngine.isSolved(solutionArr, solutionArr))
        }
    }

    @Test
    fun hintEngineRepairsMistakesAndSuggestsValidMoves() {
        val generated = SudokuEngine.generatePuzzle(SudokuDifficulty.EXPERT, Random(7))
        val puzzleArr = SudokuEngine.stringToBoard(generated.puzzle)
        val solutionArr = SudokuEngine.stringToBoard(generated.solution)

        // Valid logical hint on open board
        val hint = SudokuHintEngine.computeHint(puzzleArr, solutionArr)
        assertNotNull(hint)
        assertEquals(solutionArr[hint!!.cellIndex], hint.digit)

        // Mistake repair hint takes priority
        val emptyIdx = puzzleArr.indexOfFirst { it == 0 }
        val wrongDigit = if (solutionArr[emptyIdx] == 9) 1 else solutionArr[emptyIdx] + 1
        val brokenBoard = puzzleArr.copyOf().apply { this[emptyIdx] = wrongDigit }
        val repairHint = SudokuHintEngine.computeHint(brokenBoard, solutionArr)
        assertNotNull(repairHint)
        assertTrue(repairHint!!.isMistakeCorrection)
        assertEquals(emptyIdx, repairHint.cellIndex)
        assertEquals(solutionArr[emptyIdx], repairHint.digit)
    }
}
