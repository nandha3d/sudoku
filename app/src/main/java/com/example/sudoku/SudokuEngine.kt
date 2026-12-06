package com.example.sudoku

import kotlin.random.Random

/**
 * High-speed bitmask Sudoku generator & unique-solution validator supporting
 * 5 difficulty levels (Classic, Hard, Expert, Master, Extreme).
 */
object SudokuEngine {

    private val ALL_DIGITS_MASK = 0x3FE // bits 1..9

    fun generatePuzzle(
        difficulty: SudokuDifficulty,
        random: Random = Random.Default
    ): GeneratedPuzzle {
        val solution = IntArray(81)
        fillBoard(solution, random)

        val puzzle = solution.copyOf()
        val indices = (0 until 81).shuffled(random)
        var cluesRemaining = 81
        val target = difficulty.targetClues

        // Pass 1: remove clues while strictly preserving a unique solution
        for (idx in indices) {
            if (cluesRemaining <= target) break
            val backup = puzzle[idx]
            if (backup == 0) continue
            puzzle[idx] = 0
            if (countSolutions(puzzle, limit = 2) == 1) {
                cluesRemaining--
            } else {
                puzzle[idx] = backup
            }
        }

        // For Master/Extreme, if first random order got stuck above target+3, try a second fresh board
        if ((difficulty == SudokuDifficulty.MASTER || difficulty == SudokuDifficulty.EXTREME) &&
            cluesRemaining > target + 4
        ) {
            val altSolution = IntArray(81)
            fillBoard(altSolution, random)
            val altPuzzle = altSolution.copyOf()
            var altClues = 81
            for (idx in (0 until 81).shuffled(random)) {
                if (altClues <= target) break
                val backup = altPuzzle[idx]
                altPuzzle[idx] = 0
                if (countSolutions(altPuzzle, limit = 2) == 1) {
                    altClues--
                } else {
                    altPuzzle[idx] = backup
                }
            }
            if (altClues < cluesRemaining) {
                return GeneratedPuzzle(
                    difficulty = difficulty,
                    puzzle = boardToString(altPuzzle),
                    solution = boardToString(altSolution)
                )
            }
        }

        return GeneratedPuzzle(
            difficulty = difficulty,
            puzzle = boardToString(puzzle),
            solution = boardToString(solution)
        )
    }

    fun generateRoomCode(random: Random = Random.Default): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    fun boardToString(board: IntArray): String = buildString(81) {
        for (i in 0 until 81) {
            append((board[i].coerceIn(0, 9)))
        }
    }

    fun stringToBoard(raw: String): IntArray {
        val result = IntArray(81)
        val len = minOf(raw.length, 81)
        for (i in 0 until len) {
            val c = raw[i]
            result[i] = if (c in '1'..'9') c - '0' else 0
        }
        return result
    }

    fun notesToString(notes: IntArray): String {
        if (notes.all { it == 0 }) return ""
        val entries = mutableListOf<String>()
        for (i in 0 until 81) {
            if (notes[i] != 0) {
                entries.add("$i:${notes[i]}")
            }
        }
        return entries.joinToString(",")
    }

    fun stringToNotes(raw: String): IntArray {
        val notes = IntArray(81)
        if (raw.isBlank()) return notes
        raw.split(",").forEach { token ->
            val parts = token.split(":")
            if (parts.size == 2) {
                val idx = parts[0].toIntOrNull()
                val mask = parts[1].toIntOrNull()
                if (idx != null && mask != null && idx in 0..80) {
                    notes[idx] = mask and ALL_DIGITS_MASK
                }
            }
        }
        return notes
    }

    fun computeAutoNotes(board: IntArray): IntArray {
        val notes = IntArray(81)
        val rowMask = IntArray(9)
        val colMask = IntArray(9)
        val boxMask = IntArray(9)

        for (i in 0 until 81) {
            val d = board[i]
            if (d in 1..9) {
                val bit = 1 shl d
                val r = i / 9
                val c = i % 9
                val b = (r / 3) * 3 + (c / 3)
                rowMask[r] = rowMask[r] or bit
                colMask[c] = colMask[c] or bit
                boxMask[b] = boxMask[b] or bit
            }
        }

        for (i in 0 until 81) {
            if (board[i] == 0) {
                val r = i / 9
                val c = i % 9
                val b = (r / 3) * 3 + (c / 3)
                notes[i] = ALL_DIGITS_MASK and (rowMask[r] or colMask[c] or boxMask[b]).inv()
            }
        }
        return notes
    }

    fun clearPeerNotes(notes: IntArray, cellIndex: Int, digit: Int): IntArray {
        val updated = notes.copyOf()
        val bit = (1 shl digit).inv()
        val r = cellIndex / 9
        val c = cellIndex % 9
        val boxRow = (r / 3) * 3
        val boxCol = (c / 3) * 3

        updated[cellIndex] = 0
        for (i in 0 until 9) {
            updated[r * 9 + i] = updated[r * 9 + i] and bit
            updated[i * 9 + c] = updated[i * 9 + c] and bit
        }
        for (dr in 0..2) {
            for (dc in 0..2) {
                val idx = (boxRow + dr) * 9 + (boxCol + dc)
                updated[idx] = updated[idx] and bit
            }
        }
        return updated
    }

    fun countCorrectCells(board: IntArray, solution: IntArray): Int {
        var count = 0
        for (i in 0 until 81) {
            if (board[i] != 0 && board[i] == solution[i]) count++
        }
        return count
    }

    fun isSolved(board: IntArray, solution: IntArray): Boolean {
        for (i in 0 until 81) {
            if (board[i] != solution[i]) return false
        }
        return true
    }

    fun peerIndicesOf(cellIndex: Int): Set<Int> {
        val peers = HashSet<Int>(24)
        val r = cellIndex / 9
        val c = cellIndex % 9
        val br = (r / 3) * 3
        val bc = (c / 3) * 3
        for (i in 0 until 9) {
            peers.add(r * 9 + i)
            peers.add(i * 9 + c)
        }
        for (dr in 0..2) {
            for (dc in 0..2) {
                peers.add((br + dr) * 9 + (bc + dc))
            }
        }
        peers.remove(cellIndex)
        return peers
    }

    private fun fillBoard(board: IntArray, random: Random): Boolean {
        val rowMask = IntArray(9)
        val colMask = IntArray(9)
        val boxMask = IntArray(9)

        fun backtrack(pos: Int): Boolean {
            if (pos == 81) return true
            val r = pos / 9
            val c = pos % 9
            val b = (r / 3) * 3 + (c / 3)
            val used = rowMask[r] or colMask[c] or boxMask[b]
            val available = ALL_DIGITS_MASK and used.inv()
            if (available == 0) return false

            val digits = IntArray(9)
            var count = 0
            for (d in 1..9) {
                if ((available and (1 shl d)) != 0) {
                    digits[count++] = d
                }
            }
            // Fisher-Yates shuffle on available digits
            for (i in count - 1 downTo 1) {
                val j = random.nextInt(i + 1)
                val tmp = digits[i]
                digits[i] = digits[j]
                digits[j] = tmp
            }

            for (i in 0 until count) {
                val d = digits[i]
                val bit = 1 shl d
                board[pos] = d
                rowMask[r] = rowMask[r] or bit
                colMask[c] = colMask[c] or bit
                boxMask[b] = boxMask[b] or bit
                if (backtrack(pos + 1)) return true
                board[pos] = 0
                rowMask[r] = rowMask[r] xor bit
                colMask[c] = colMask[c] xor bit
                boxMask[b] = boxMask[b] xor bit
            }
            return false
        }

        return backtrack(0)
    }

    /**
     * MRV (Minimum Remaining Values) bitmask solver to count solutions up to [limit].
     */
    fun countSolutions(board: IntArray, limit: Int = 2): Int {
        val rowMask = IntArray(9)
        val colMask = IntArray(9)
        val boxMask = IntArray(9)
        val working = board.copyOf()

        for (i in 0 until 81) {
            val d = working[i]
            if (d in 1..9) {
                val bit = 1 shl d
                val r = i / 9
                val c = i % 9
                val b = (r / 3) * 3 + (c / 3)
                if ((rowMask[r] and bit) != 0 || (colMask[c] and bit) != 0 || (boxMask[b] and bit) != 0) {
                    return 0
                }
                rowMask[r] = rowMask[r] or bit
                colMask[c] = colMask[c] or bit
                boxMask[b] = boxMask[b] or bit
            }
        }

        var solutions = 0

        fun search() {
            if (solutions >= limit) return
            var bestCell = -1
            var bestMask = 0
            var minCount = 10

            for (i in 0 until 81) {
                if (working[i] == 0) {
                    val r = i / 9
                    val c = i % 9
                    val b = (r / 3) * 3 + (c / 3)
                    val cand = ALL_DIGITS_MASK and (rowMask[r] or colMask[c] or boxMask[b]).inv()
                    val bits = Integer.bitCount(cand)
                    if (bits == 0) return
                    if (bits < minCount) {
                        minCount = bits
                        bestCell = i
                        bestMask = cand
                        if (bits == 1) break
                    }
                }
            }

            if (bestCell == -1) {
                solutions++
                return
            }

            val r = bestCell / 9
            val c = bestCell % 9
            val b = (r / 3) * 3 + (c / 3)
            var mask = bestMask
            while (mask != 0 && solutions < limit) {
                val bit = mask and -mask
                val d = Integer.numberOfTrailingZeros(bit)
                working[bestCell] = d
                rowMask[r] = rowMask[r] or bit
                colMask[c] = colMask[c] or bit
                boxMask[b] = boxMask[b] or bit
                search()
                working[bestCell] = 0
                rowMask[r] = rowMask[r] xor bit
                colMask[c] = colMask[c] xor bit
                boxMask[b] = boxMask[b] xor bit
                mask = mask xor bit
            }
        }

        search()
        return solutions
    }
}
