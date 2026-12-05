package com.example.verbolandia.crossword

import kotlin.random.Random

object CrosswordGenerator {

    const val DEFAULT_GRID_SIZE = 12
    private const val MAX_RETRIES = 80

    fun generate(
        candidates: List<CrosswordClueCandidate>,
        targetCount: Int = 8,
        gridSize: Int = DEFAULT_GRID_SIZE,
        seed: Long? = null
    ): CrosswordBoard {
        val rng = if (seed != null) Random(seed) else Random.Default
        val maxWordLen = minOf(12, gridSize)
        val validCandidates = candidates
            .distinctBy { it.targetWord.uppercase() }
            .filter {
                it.targetWord.length in 3..maxWordLen && it.targetWord.all { ch -> ch in 'A'..'Z' }
            }

        if (validCandidates.isEmpty()) {
            return generateFallback(candidates.take(targetCount), gridSize)
        }

        val effectiveTarget = targetCount.coerceAtMost(validCandidates.size)
        var bestBoard: CrosswordBoard? = null

        for (attempt in 0 until MAX_RETRIES) {
            val shuffled = validCandidates.shuffled(rng)
            val board = tryBuildInterlockingBoard(shuffled, effectiveTarget, gridSize, rng)
            if (board != null) {
                if (board.words.size >= effectiveTarget) {
                    return board
                }
                if (bestBoard == null || board.words.size > bestBoard.words.size) {
                    bestBoard = board
                }
            }
        }

        if (bestBoard != null && bestBoard.words.size >= minOf(4, effectiveTarget)) {
            return bestBoard
        }

        return generateFallback(validCandidates.take(effectiveTarget), gridSize)
    }

    private data class PlacedInternal(
        val candidate: CrosswordClueCandidate,
        val word: String,
        val startRow: Int,
        val startCol: Int,
        val isVertical: Boolean
    )

    private fun tryBuildInterlockingBoard(
        candidates: List<CrosswordClueCandidate>,
        targetCount: Int,
        gridSize: Int,
        rng: Random
    ): CrosswordBoard? {
        val tempGrid = Array(gridSize) { Array(gridSize) { ' ' } }
        val placedList = mutableListOf<PlacedInternal>()

        // 1. Place first word horizontally near center
        val first = candidates[0]
        val firstWord = first.targetWord
        val maxStartCol = gridSize - firstWord.length
        if (maxStartCol < 0) return null
        val firstRow = (gridSize / 2).coerceIn(1, (gridSize - 2).coerceAtLeast(1))
        val firstCol = (maxStartCol / 2).coerceIn(0, maxStartCol)

        for (i in firstWord.indices) {
            tempGrid[firstRow][firstCol + i] = firstWord[i]
        }
        placedList.add(PlacedInternal(first, firstWord, firstRow, firstCol, false))

        // 2. Try placing remaining candidates intersecting placed words with 1-cell non-adjacency spacing
        for (candIdx in 1 until candidates.size) {
            if (placedList.size >= targetCount) break

            val cand = candidates[candIdx]
            val candWord = cand.targetWord
            if (placedList.any { it.word == candWord }) continue

            var placed = false
            val currentPlaced = placedList.shuffled(rng)

            for (parent in currentPlaced) {
                val parentWord = parent.word
                val parentRow = parent.startRow
                val parentCol = parent.startCol
                val candIsVertical = !parent.isVertical

                for (pIdx in parentWord.indices) {
                    for (cIdx in candWord.indices) {
                        if (parentWord[pIdx] == candWord[cIdx]) {
                            val startR = if (candIsVertical) parentRow - cIdx else parentRow + pIdx
                            val startC = if (candIsVertical) parentCol + pIdx else parentCol - cIdx

                            if (canPlaceWithSpacing(tempGrid, gridSize, candWord, startR, startC, candIsVertical)) {
                                for (step in candWord.indices) {
                                    val r = startR + (if (candIsVertical) step else 0)
                                    val c = startC + (if (candIsVertical) 0 else step)
                                    tempGrid[r][c] = candWord[step]
                                }
                                placedList.add(PlacedInternal(cand, candWord, startR, startC, candIsVertical))
                                placed = true
                                break
                            }
                        }
                    }
                    if (placed) break
                }
                if (placed) break
            }
        }

        if (placedList.size < 2 && targetCount >= 2) {
            return null
        }

        return buildFinalBoard(placedList, gridSize)
    }

    /**
     * Validates bounds, exact letter matches on intersections, empty cells before/after the word,
     * and empty parallel neighbor cells on every non-crossing cell so words stay separated by >= 1 cell.
     */
    private fun canPlaceWithSpacing(
        grid: Array<Array<Char>>,
        gridSize: Int,
        word: String,
        startR: Int,
        startC: Int,
        isVertical: Boolean
    ): Boolean {
        val dr = if (isVertical) 1 else 0
        val dc = if (isVertical) 0 else 1
        val endR = startR + (word.length - 1) * dr
        val endC = startC + (word.length - 1) * dc

        if (startR < 0 || startC < 0 || endR >= gridSize || endC >= gridSize) {
            return false
        }

        // Cell right before word start must be empty
        val beforeR = startR - dr
        val beforeC = startC - dc
        if (beforeR in 0 until gridSize && beforeC in 0 until gridSize && grid[beforeR][beforeC] != ' ') {
            return false
        }

        // Cell right after word end must be empty
        val afterR = endR + dr
        val afterC = endC + dc
        if (afterR in 0 until gridSize && afterC in 0 until gridSize && grid[afterR][afterC] != ' ') {
            return false
        }

        val perpR = if (isVertical) 0 else 1
        val perpC = if (isVertical) 1 else 0
        var intersections = 0

        for (step in word.indices) {
            val r = startR + step * dr
            val c = startC + step * dc
            val existing = grid[r][c]

            if (existing != ' ') {
                if (existing != word[step]) {
                    return false
                }
                // Avoid overlapping two adjacent cells consecutively along the same axis
                val prevR = r - dr
                val prevC = c - dc
                if (step > 0 && grid[prevR][prevC] != ' ' &&
                    (prevR - dr !in 0 until gridSize || prevC - dc !in 0 until gridSize || true)
                ) {
                    // Check if previous cell was ALREADY filled before this word (parallel overlap)
                    val prevStepR = startR + (step - 1) * dr
                    val prevStepC = startC + (step - 1) * dc
                    if (grid[prevStepR][prevStepC] != ' ') {
                        return false
                    }
                }
                intersections++
            } else {
                // Non-crossing cell: perpendicular neighbors must be empty (no 1-unit parallel crowding)
                val side1R = r + perpR
                val side1C = c + perpC
                if (side1R in 0 until gridSize && side1C in 0 until gridSize && grid[side1R][side1C] != ' ') {
                    return false
                }
                val side2R = r - perpR
                val side2C = c - perpC
                if (side2R in 0 until gridSize && side2C in 0 until gridSize && grid[side2R][side2C] != ' ') {
                    return false
                }
            }
        }

        return intersections >= 1
    }

    private fun generateFallback(
        candidates: List<CrosswordClueCandidate>,
        gridSize: Int
    ): CrosswordBoard {
        val placedList = mutableListOf<PlacedInternal>()
        var curRow = 1
        for (cand in candidates.take(minOf(6, gridSize / 2))) {
            val word = cand.targetWord.take(gridSize)
            if (curRow >= gridSize) break
            val startC = ((gridSize - word.length) / 2).coerceAtLeast(0)
            placedList.add(PlacedInternal(cand, word, curRow, startC, false))
            curRow += 2
        }
        return buildFinalBoard(placedList, gridSize)
    }

    private fun buildFinalBoard(
        placedList: List<PlacedInternal>,
        gridSize: Int
    ): CrosswordBoard {
        val cellGrid = Array(gridSize) { Array<CrosswordCell?>(gridSize) { null } }
        val finalWords = mutableListOf<CrosswordWord>()

        var wordNumber = 1
        for (p in placedList) {
            val cw = CrosswordWord(
                number = wordNumber,
                word = p.word,
                isVertical = p.isVertical,
                startRow = p.startRow,
                startCol = p.startCol,
                verbBase = p.candidate.base,
                tenseLabel = p.candidate.tenseLabel,
                exampleSentenceWithBlank = p.candidate.exampleSentence,
                spanishMeaning = p.candidate.spanishMeaning,
                phoneticChange = p.candidate.phoneticChange,
                verbId = p.candidate.verbId
            )
            finalWords.add(cw)

            for (step in p.word.indices) {
                val r = p.startRow + if (p.isVertical) step else 0
                val c = p.startCol + if (p.isVertical) 0 else step
                val ch = p.word[step]

                var cell = cellGrid[r][c]
                if (cell == null) {
                    cell = CrosswordCell(
                        row = r,
                        col = c,
                        expectedChar = ch,
                        enteredChar = ' '
                    )
                    cellGrid[r][c] = cell
                }
                cell.wordNumbers.add(wordNumber)
                if (step == 0) {
                    cell.isStartingCell = true
                    if (cell.cellNumber == 0) {
                        cell.cellNumber = wordNumber
                    }
                }
            }
            wordNumber++
        }

        return CrosswordBoard(gridSize, finalWords, cellGrid)
    }
}
