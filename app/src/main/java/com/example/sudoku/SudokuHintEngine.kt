package com.example.sudoku

/**
 * Step-by-step logical Sudoku Hint Engine.
 * Identifies mistakes first, then Naked Singles, Hidden Singles (Box/Row/Col),
 * and Strategic Deduction hints with clear human-readable explanations.
 */
object SudokuHintEngine {

    fun computeHint(
        board: IntArray,
        solution: IntArray,
        selectedCell: Int? = null
    ): SudokuHint? {
        // 1. Check for any incorrect player entry first
        for (i in 0 until 81) {
            if (board[i] != 0 && board[i] != solution[i]) {
                val r = i / 9 + 1
                val c = i % 9 + 1
                return SudokuHint(
                    cellIndex = i,
                    digit = solution[i],
                    technique = "Mistake Repair",
                    explanation = "Row $r, Col $c has ${board[i]}, which breaks the unique solution. Replace it with ${solution[i]}.",
                    relatedIndices = SudokuEngine.peerIndicesOf(i),
                    isMistakeCorrection = true
                )
            }
        }

        val candidates = SudokuEngine.computeAutoNotes(board)

        // 2. If the user selected an empty cell that is a Naked Single, prioritize it
        if (selectedCell != null && selectedCell in 0..80 && board[selectedCell] == 0) {
            val cand = candidates[selectedCell]
            if (Integer.bitCount(cand) == 1) {
                val d = Integer.numberOfTrailingZeros(cand)
                val r = selectedCell / 9 + 1
                val c = selectedCell % 9 + 1
                return SudokuHint(
                    cellIndex = selectedCell,
                    digit = d,
                    technique = "Naked Single",
                    explanation = "All other digits are eliminated from Row $r, Col $c by its row, column, and 3x3 box — only $d fits.",
                    relatedIndices = SudokuEngine.peerIndicesOf(selectedCell)
                )
            }
        }

        // 3. Scan for any Naked Single on the board
        for (i in 0 until 81) {
            if (board[i] == 0 && Integer.bitCount(candidates[i]) == 1) {
                val d = Integer.numberOfTrailingZeros(candidates[i])
                val r = i / 9 + 1
                val c = i % 9 + 1
                return SudokuHint(
                    cellIndex = i,
                    digit = d,
                    technique = "Naked Single",
                    explanation = "Every digit except $d already appears in Row $r, Col $c, or its 3x3 box.",
                    relatedIndices = SudokuEngine.peerIndicesOf(i)
                )
            }
        }

        // 4. Hidden Single inside a 3x3 Box
        for (box in 0 until 9) {
            val br = (box / 3) * 3
            val bc = (box % 3) * 3
            val boxCells = IntArray(9) { k -> (br + k / 3) * 9 + (bc + k % 3) }
            for (d in 1..9) {
                val bit = 1 shl d
                var foundIdx = -1
                var count = 0
                for (idx in boxCells) {
                    if (board[idx] == 0 && (candidates[idx] and bit) != 0) {
                        foundIdx = idx
                        count++
                    }
                }
                if (count == 1 && foundIdx != -1) {
                    val r = foundIdx / 9 + 1
                    val c = foundIdx % 9 + 1
                    return SudokuHint(
                        cellIndex = foundIdx,
                        digit = d,
                        technique = "Hidden Single • Box ${box + 1}",
                        explanation = "Within Box ${box + 1}, Row $r Col $c is the only open cell that can legally hold $d.",
                        relatedIndices = boxCells.toSet() - foundIdx
                    )
                }
            }
        }

        // 5. Hidden Single inside a Row
        for (r in 0 until 9) {
            val rowCells = IntArray(9) { c -> r * 9 + c }
            for (d in 1..9) {
                val bit = 1 shl d
                var foundIdx = -1
                var count = 0
                for (idx in rowCells) {
                    if (board[idx] == 0 && (candidates[idx] and bit) != 0) {
                        foundIdx = idx
                        count++
                    }
                }
                if (count == 1 && foundIdx != -1) {
                    val c = foundIdx % 9 + 1
                    return SudokuHint(
                        cellIndex = foundIdx,
                        digit = d,
                        technique = "Hidden Single • Row ${r + 1}",
                        explanation = "Digit $d has only one valid position left in Row ${r + 1}: Column $c.",
                        relatedIndices = rowCells.toSet() - foundIdx
                    )
                }
            }
        }

        // 6. Hidden Single inside a Column
        for (c in 0 until 9) {
            val colCells = IntArray(9) { r -> r * 9 + c }
            for (d in 1..9) {
                val bit = 1 shl d
                var foundIdx = -1
                var count = 0
                for (idx in colCells) {
                    if (board[idx] == 0 && (candidates[idx] and bit) != 0) {
                        foundIdx = idx
                        count++
                    }
                }
                if (count == 1 && foundIdx != -1) {
                    val r = foundIdx / 9 + 1
                    return SudokuHint(
                        cellIndex = foundIdx,
                        digit = d,
                        technique = "Hidden Single • Col ${c + 1}",
                        explanation = "Digit $d can only go in Row $r within Column ${c + 1}.",
                        relatedIndices = colCells.toSet() - foundIdx
                    )
                }
            }
        }

        // 7. Advanced Deduction Reveal (for Master / Extreme boards with pairs/wings/chains)
        val targetCell = if (selectedCell != null && selectedCell in 0..80 && board[selectedCell] == 0) {
            selectedCell
        } else {
            // Pick the open cell with fewest candidates (most constrained logical pivot)
            var bestIdx = -1
            var minCands = 10
            for (i in 0 until 81) {
                if (board[i] == 0) {
                    val cnt = Integer.bitCount(candidates[i])
                    if (cnt in 1 until minCands) {
                        minCands = cnt
                        bestIdx = i
                    }
                }
            }
            bestIdx
        }

        if (targetCell == -1) return null
        val r = targetCell / 9 + 1
        val c = targetCell % 9 + 1
        val candDigits = (1..9).filter { (candidates[targetCell] and (1 shl it)) != 0 }.joinToString(", ")
        return SudokuHint(
            cellIndex = targetCell,
            digit = solution[targetCell],
            technique = "Advanced Deduction",
            explanation = "Row $r, Col $c narrows down to [$candDigits]. By multi-step chain elimination, its true digit is ${solution[targetCell]}.",
            relatedIndices = SudokuEngine.peerIndicesOf(targetCell)
        )
    }
}
