package com.simad.global_search.ui.textmotion

private const val MAX_ASSIGNMENT_CELLS = 250_000L

internal fun <T> occurrenceMatches(
    old: List<T>,
    new: List<T>,
): List<LetterMatch> {
    val available = old.indices.groupBy { old[it] }.mapValues { ArrayDeque(it.value) }
    return new.mapIndexedNotNull { index, text ->
        available[text]?.removeFirstOrNull()?.let { LetterMatch(it, index) }
    }
}

internal fun closestOrderedMatches(
    source: List<Int>,
    destination: List<Int>,
    distance: (Int, Int) -> Float,
): List<LetterMatch> {
    if (source.size == destination.size || source.isEmpty() || destination.isEmpty()) {
        return source.zip(destination, ::LetterMatch)
    }

    val columns = destination.size + 1
    val cells = (source.size + 1).toLong() * columns
    if (cells > MAX_ASSIGNMENT_CELLS) return closestOrderedMatchesWithLookahead(source, destination, distance)

    val costs = FloatArray(cells.toInt())
    val joins = BooleanArray(cells.toInt())
    for (before in source.indices.reversed()) {
        for (after in destination.indices.reversed()) {
            val cell = before * columns + after
            val difference = (source.size - before) - (destination.size - after)
            val skip = when {
                difference > 0 -> costs[cell + columns]
                difference < 0 -> costs[cell + 1]
                else -> Float.POSITIVE_INFINITY
            }
            val join = distance(source[before], destination[after]) + costs[cell + columns + 1]
            costs[cell] = minOf(join, skip)
            joins[cell] = join <= skip
        }
    }

    return buildList {
        var before = 0
        var after = 0
        while (before < source.size && after < destination.size) {
            when {
                joins[before * columns + after] -> add(LetterMatch(source[before++], destination[after++]))
                source.size - before > destination.size - after -> before++
                else -> after++
            }
        }
    }
}

private fun closestOrderedMatchesWithLookahead(
    source: List<Int>,
    destination: List<Int>,
    distance: (Int, Int) -> Float,
): List<LetterMatch> = buildList {
    var before = 0
    var after = 0
    while (before < source.size && after < destination.size) {
        val current = distance(source[before], destination[after])
        val difference = (source.size - before) - (destination.size - after)
        when {
            difference > 0 && distance(source[before + 1], destination[after]) < current -> before++
            difference < 0 && distance(source[before], destination[after + 1]) < current -> after++
            else -> add(LetterMatch(source[before++], destination[after++]))
        }
    }
}

internal fun maximumWeightAssignment(scores: Array<FloatArray>): List<Int> {
    val rowOffsets = FloatArray(scores.size + 1)
    val columnOffsets = FloatArray(scores.size + 1)
    val rowByColumn = IntArray(scores.size + 1)
    for (row in 1..scores.size) {
        rowByColumn[0] = row
        val previousColumn = IntArray(scores.size + 1)
        val visited = BooleanArray(scores.size + 1)
        val remainingCost = FloatArray(scores.size + 1) { Float.POSITIVE_INFINITY }
        var column = 0
        do {
            visited[column] = true
            val currentRow = rowByColumn[column]
            var delta = Float.POSITIVE_INFINITY
            var nextColumn = 0
            for (candidate in 1..scores.size) {
                if (visited[candidate]) continue
                val cost = -scores[currentRow - 1][candidate - 1] - rowOffsets[currentRow] - columnOffsets[candidate]
                if (cost < remainingCost[candidate]) {
                    remainingCost[candidate] = cost
                    previousColumn[candidate] = column
                }
                if (remainingCost[candidate] < delta) {
                    delta = remainingCost[candidate]
                    nextColumn = candidate
                }
            }
            for (candidate in 0..scores.size) {
                if (visited[candidate]) {
                    rowOffsets[rowByColumn[candidate]] += delta
                    columnOffsets[candidate] -= delta
                } else {
                    remainingCost[candidate] -= delta
                }
            }
            column = nextColumn
        } while (rowByColumn[column] != 0)

        while (column != 0) {
            val previous = previousColumn[column]
            rowByColumn[column] = rowByColumn[previous]
            column = previous
        }
    }
    return (1..scores.size).map { rowByColumn[it] - 1 }
}
