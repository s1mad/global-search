package com.simad.global_search.ui.textmotion

import java.lang.Character.UnicodeScript
import java.text.Normalizer
import kotlin.math.abs

private const val SIMILAR_GLYPH_RANGE_EM = 2.5f
private const val DISCOVERY_RANGE_EM = 1.5f
private const val SILHOUETTE_CHANGE_EM = 0.55f
private const val SHAPE_CHANGE_EM = 1.25f
private const val ROTATION_CHANGE_EM = 2.5f
private const val LOCAL_MATCH_SCORE_EM = 4f
private const val EXACT_TIE_ADVANTAGE_EM = 0.0001f
private const val MAX_NEARBY_GLYPHS_PER_SIDE = 8
private const val MAX_SHAPE_CHECKS = 384
private const val MAX_MIXED_GROUP_SIZE = 64
private const val SINGLE_RING_GLYPHS = "OОΟoоο"

private val SilhouetteGroups = listOf(
    "AАΑ",
    "BВΒ",
    "CСϹcсϲ",
    "EЕΕ",
    "HНΗ",
    "IІΙ",
    "JЈ",
    "KКΚkкκ",
    "MМΜ",
    "NΝ",
    SINGLE_RING_GLYPHS,
    "PРΡpрρ",
    "SЅsѕ",
    "TТΤ",
    "Uu",
    "Vvν",
    "Ww",
    "XХΧxхχ",
    "YΥ",
    "ZΖz",
    "aаα",
    "eе",
    "iі",
    "jј",
    "yу",
    "ГΓг",
    "ЛΛ",
    "ПΠпπ",
    "Ё",
    "É",
    "ё",
    "é",
)

private val ApproximateGroups = listOf(
    "CСϹ" to "OОΟ",
    "cсϲ" to "oоο",
    "EЕΕ" to "ЁÉ",
    "eе" to "ёé",
    "n" to "h",
    "И" to "Й",
    "Ш" to "Щ",
    "Ь" to "Ъ",
    "и" to "й",
    "ш" to "щ",
    "ь" to "ъ",
)

private val FoldGroups = listOf(
    "V" to "W",
    "v" to "w",
)

internal enum class OpticalPairKind {
    Silhouette,
    Approximate,
    Fold,
    Diacritic,
    Tail,
    Arch,
    Diagonals,
    Shelves,
    Discovered,
    Rotate,
}

private val StructuralPairs = mapOf(
    ('Q' to 'O') to OpticalPairKind.Tail,
    ('m' to 'п') to OpticalPairKind.Arch,
    ('V' to 'X') to OpticalPairKind.Diagonals,
    ('F' to 'Ϝ') to OpticalPairKind.Shelves,
)

private val OpticalLinks = buildMap {
    fun link(
        groups: List<Pair<String, String>>,
        kind: OpticalPairKind,
    ) {
        for ((left, right) in groups) {
            for (source in left) {
                for (destination in right) {
                    put(source to destination, kind)
                    put(destination to source, kind)
                }
            }
        }
    }

    link(ApproximateGroups, OpticalPairKind.Approximate)
    link(FoldGroups, OpticalPairKind.Fold)
}

private val SilhouetteFamilies = buildMap {
    SilhouetteGroups.forEachIndexed { index, group ->
        for (glyph in group) check(put(glyph, index) == null)
    }
}

internal data class GlyphPosition(
    val text: String,
    val line: Int,
    val centerX: Float,
    val baseline: Float,
    val word: Int = 0,
) {
    private val canonicalText = Normalizer.normalize(text, Normalizer.Form.NFC)
    private val opticalChar = canonicalText.singleOrNull()
    private val decomposed = Normalizer.normalize(canonicalText, Normalizer.Form.NFD).codePoints().toArray()
    private val hasDiacritic = decomposed.size == 2 && Character.getType(decomposed[1]) == Character.NON_SPACING_MARK.toInt()

    internal val discoveryBase = decomposed.firstOrNull()?.takeIf {
        (decomposed.size == 1 || hasDiacritic) && Character.isLetter(it) &&
            when (UnicodeScript.of(it)) {
                UnicodeScript.LATIN, UnicodeScript.CYRILLIC, UnicodeScript.GREEK -> true
                else -> false
            }
    }

    val glyphProbe: String get() = canonicalText

    fun usesIsolatedRingWith(other: GlyphPosition): Boolean = opticalChar != null && other.opticalChar != null &&
        opticalChar in SINGLE_RING_GLYPHS && other.opticalChar in SINGLE_RING_GLYPHS

    fun isShapeReference(
        other: GlyphPosition,
        kind: OpticalPairKind,
    ): Boolean = when (kind) {
        OpticalPairKind.Fold -> opticalChar == 'W' || opticalChar == 'w'
        OpticalPairKind.Tail -> opticalChar == 'Q'
        OpticalPairKind.Arch -> opticalChar == 'm'
        OpticalPairKind.Diagonals -> opticalChar == 'V'
        OpticalPairKind.Rotate -> glyphProbe < other.glyphProbe
        else -> false
    }

    fun opticalPairKind(other: GlyphPosition): OpticalPairKind? {
        val source = opticalChar ?: return null
        val destination = other.opticalChar ?: return null
        if (isExcludedHalfTurn(other)) return null
        val family = SilhouetteFamilies[source]
        if (family != null && family == SilhouetteFamilies[destination]) {
            return OpticalPairKind.Silhouette
        }
        return OpticalLinks[source to destination]
    }

    fun discoveredPairKind(other: GlyphPosition): OpticalPairKind? {
        val source = discoveryBase ?: return null
        val destination = other.discoveryBase ?: return null
        if (isExcludedHalfTurn(other) || isCompactPair(source, destination)) return null
        if (opticalChar != null && other.opticalChar != null) {
            val structural = StructuralPairs[opticalChar to other.opticalChar] ?: StructuralPairs[other.opticalChar to opticalChar]
            if (structural != null) return structural
        }
        return if (source == destination && (hasDiacritic || other.hasDiacritic)) {
            OpticalPairKind.Diacritic
        } else {
            OpticalPairKind.Discovered
        }
    }

    private fun isExcludedHalfTurn(other: GlyphPosition): Boolean = (opticalChar == 'b' && other.opticalChar == 'q') ||
        (opticalChar == 'q' && other.opticalChar == 'b')
}

private fun isCompactPair(
    source: Int,
    destination: Int,
): Boolean {
    if (!Character.isBmpCodePoint(source) || !Character.isBmpCodePoint(destination)) return false
    val before = Character.toLowerCase(source).toChar()
    val after = Character.toLowerCase(destination).toChar()
    val openForms = "cсϲ"
    val angularForms = "kкκ"
    return (before in openForms && after in angularForms) || (after in openForms && before in angularForms)
}

internal data class LetterMatch(
    val old: Int,
    val new: Int,
)

internal data class SimilarGlyphMatch(
    val pair: LetterMatch,
    val kind: OpticalPairKind,
)

internal data class OpticalGlyphMatches(
    val exact: List<LetterMatch>,
    val similar: List<SimilarGlyphMatch>,
)

internal fun matchOpticalGlyphs(
    old: List<GlyphPosition>,
    new: List<GlyphPosition>,
    em: Float,
    acceptsShape: (Int, Int, OpticalPairKind, Boolean) -> Boolean,
): OpticalGlyphMatches {
    val oldUsed = BooleanArray(old.size)
    val newUsed = BooleanArray(new.size)

    val exact = mutableListOf<LetterMatch>()
    val similar = mutableListOf<SimilarGlyphMatch>()

    fun claim(
        pair: LetterMatch,
        kind: OpticalPairKind? = null,
    ) {
        oldUsed[pair.old] = true
        newUsed[pair.new] = true
        if (kind == null) exact.add(pair) else similar.add(SimilarGlyphMatch(pair, kind))
    }

    for (pair in wholeWordMatches(old, new)) claim(pair)
    val oldRemaining = old.indices.filterNot { oldUsed[it] }
    val newRemaining = new.indices.filterNot { newUsed[it] }
    val coincident = occurrenceMatches(oldRemaining.map { old[it].location() }, newRemaining.map { new[it].location() })
    for ((before, after) in coincident) claim(LetterMatch(oldRemaining[before], newRemaining[after]))

    val anchoredCount = exact.size
    if (em > 0f) {
        val optical = findOpticalCandidates(old, new, oldUsed, newUsed, em, acceptsShape)
        val matches = assignMixedGroups(old, new, oldUsed, newUsed, optical, em)
        for ((pair, kind) in matches) claim(pair, kind)
    }

    for (pair in matchExactGroups(old, new, oldUsed, newUsed)) claim(pair)
    val ordered = exact.take(anchoredCount) + preserveExactOrder(old, new, exact.drop(anchoredCount))
    return OpticalGlyphMatches(ordered.sortedBy { it.old }, similar.sortedBy { it.pair.old })
}

private data class GlyphLocation(
    val text: String,
    val line: Int,
    val centerX: Float,
    val baseline: Float,
)

private fun GlyphPosition.location(): GlyphLocation = GlyphLocation(text, line, centerX, baseline)

private fun wholeWordMatches(
    old: List<GlyphPosition>,
    new: List<GlyphPosition>,
): List<LetterMatch> {
    fun words(positions: List<GlyphPosition>): List<List<Int>> = positions.indices
        .groupBy { positions[it].word }
        .values
        .toList()

    fun byText(
        positions: List<GlyphPosition>,
        words: List<List<Int>>,
    ): Map<List<String>, List<Int>> {
        val order = visualOrder(positions)
        return words.indices
            .groupBy { word -> words[word].map { positions[it].text } }
            .mapValues { (_, indices) -> indices.sortedWith { a, b -> order.compare(words[a].first(), words[b].first()) } }
    }

    val oldWords = words(old)
    val newWords = words(new)
    val newGroups = byText(new, newWords)
    return byText(old, oldWords).flatMap { (text, source) ->
        val destination = newGroups[text] ?: return@flatMap emptyList()
        val pairs = closestOrderedMatches(source, destination) { before, after ->
            travelDistance(old[oldWords[before].first()], new[newWords[after].first()])
        }
        pairs.flatMap { (before, after) -> oldWords[before].zip(newWords[after], ::LetterMatch) }
    }
}

private data class ShapeCandidate(
    val pair: LetterMatch,
    val kind: OpticalPairKind,
    val distance: Float,
)

private fun findOpticalCandidates(
    old: List<GlyphPosition>,
    new: List<GlyphPosition>,
    oldUsed: BooleanArray,
    newUsed: BooleanArray,
    em: Float,
    acceptsShape: (Int, Int, OpticalPairKind, Boolean) -> Boolean,
): List<SimilarGlyphMatch> {
    val byLine = new.indices
        .filter { !newUsed[it] && new[it].discoveryBase != null }
        .groupBy { new[it].line }
        .mapValues { (_, indices) -> indices.sortedBy { new[it].centerX } }
    val candidates = buildList {
        for ((source, before) in old.withIndex()) {
            if (oldUsed[source] || before.discoveryBase == null) continue
            val line = byLine[before.line] ?: continue
            val split = line.binarySearchBy(before.centerX) { new[it].centerX }
            val index = if (split >= 0) split else -split - 1
            val start = (index - MAX_NEARBY_GLYPHS_PER_SIDE).coerceAtLeast(0)
            val end = (index + MAX_NEARBY_GLYPHS_PER_SIDE).coerceAtMost(line.size)
            for (candidate in start until end) {
                val destination = line[candidate]
                val after = new[destination]
                val distance = abs(after.centerX - before.centerX) / em
                if (before.text == after.text || distance > SIMILAR_GLYPH_RANGE_EM) continue
                val known = before.opticalPairKind(after)
                val kind = if (known == null) {
                    if (distance > DISCOVERY_RANGE_EM) continue
                    before.discoveredPairKind(after) ?: continue
                } else {
                    known
                }
                add(ShapeCandidate(LetterMatch(source, destination), kind, distance))
            }
        }
    }.sortedWith(compareBy<ShapeCandidate>({ it.kind }, { it.distance }, { abs(it.pair.old - it.pair.new) }))
    if (candidates.isEmpty()) return emptyList()
    val oldText = old.indices.filterNot { oldUsed[it] }.mapTo(mutableSetOf()) { old[it].text }
    val newText = new.indices.filterNot { newUsed[it] }.mapTo(mutableSetOf()) { new[it].text }
    return buildList {
        var checks = 0

        fun accepts(
            pair: LetterMatch,
            kind: OpticalPairKind,
        ): Boolean {
            checks++
            val competesWithExact = old[pair.old].text in newText || new[pair.new].text in oldText
            return acceptsShape(pair.old, pair.new, kind, competesWithExact)
        }

        val rotations = mutableListOf<LetterMatch>()
        for ((pair, kind) in candidates) {
            if (checks == MAX_SHAPE_CHECKS) break
            if (accepts(pair, kind)) {
                add(SimilarGlyphMatch(pair, kind))
            } else if (kind == OpticalPairKind.Discovered && old[pair.old].glyphProbe != new[pair.new].glyphProbe) {
                rotations.add(pair)
            }
        }
        for (pair in rotations) {
            if (checks == MAX_SHAPE_CHECKS) break
            if (accepts(pair, OpticalPairKind.Rotate)) {
                add(SimilarGlyphMatch(pair, OpticalPairKind.Rotate))
            }
        }
    }
}

private data class GlyphAssignment(
    val pair: LetterMatch,
    val kind: OpticalPairKind?,
)

private fun assignMixedGroups(
    old: List<GlyphPosition>,
    new: List<GlyphPosition>,
    oldUsed: BooleanArray,
    newUsed: BooleanArray,
    optical: List<SimilarGlyphMatch>,
    em: Float,
): List<GlyphAssignment> {
    if (optical.isEmpty()) return emptyList()
    val links = mutableMapOf<String, MutableSet<String>>()
    val bySourceText = optical.groupBy { old[it.pair.old].text }
    for ((pair) in optical) {
        val source = old[pair.old].text
        val destination = new[pair.new].text
        links.getOrPut(source, ::mutableSetOf).add(destination)
        links.getOrPut(destination, ::mutableSetOf).add(source)
    }

    val oldGroups = exactGroups(old, oldUsed)
    val newGroups = exactGroups(new, newUsed)
    val remaining = links.keys.toMutableSet()
    return buildList {
        for (start in links.keys) {
            if (!remaining.remove(start)) continue
            val texts = mutableListOf(start)
            var index = 0
            while (index < texts.size) {
                for (linked in links.getValue(texts[index++])) {
                    if (remaining.remove(linked)) texts.add(linked)
                }
            }

            val candidates = texts.flatMap { bySourceText[it].orEmpty() }
            val source = texts.flatMap { oldGroups[it].orEmpty() }
            val destination = texts.flatMap { newGroups[it].orEmpty() }
            if (maxOf(source.size, destination.size) > MAX_MIXED_GROUP_SIZE) {
                val exact = texts.flatMap { text ->
                    closestOrderedMatches(oldGroups[text].orEmpty(), newGroups[text].orEmpty()) { before, after ->
                        travelDistance(old[before], new[after])
                    }
                }
                addAll(assignLargeMixedGroup(old, new, exact, candidates, em))
            } else {
                addAll(assignMixedGroup(old, new, source.sortedWith(visualOrder(old)), destination.sortedWith(visualOrder(new)), candidates, em))
            }
        }
    }
}

private fun assignMixedGroup(
    old: List<GlyphPosition>,
    new: List<GlyphPosition>,
    source: List<Int>,
    destination: List<Int>,
    optical: List<SimilarGlyphMatch>,
    em: Float,
): List<GlyphAssignment> {
    val size = maxOf(source.size, destination.size)
    val kinds = optical.associate { it.pair to it.kind }
    val scores = Array(size) { FloatArray(size) }
    for ((row, before) in source.withIndex()) {
        for ((column, after) in destination.withIndex()) {
            val kind = kinds[LetterMatch(before, after)]
            if (kind != null || old[before].text == new[after].text) {
                scores[row][column] = matchScore(old[before], new[after], kind, em).coerceAtLeast(0f)
            }
        }
    }
    return maximumWeightAssignment(scores).mapIndexedNotNull { column, row ->
        if (scores[row][column] <= 0f) return@mapIndexedNotNull null
        val pair = LetterMatch(source[row], destination[column])
        GlyphAssignment(pair, kinds[pair])
    }
}

private fun assignLargeMixedGroup(
    old: List<GlyphPosition>,
    new: List<GlyphPosition>,
    exact: List<LetterMatch>,
    optical: List<SimilarGlyphMatch>,
    em: Float,
): List<GlyphAssignment> {
    val candidates = exact.map { GlyphAssignment(it, null) } + optical.map { GlyphAssignment(it.pair, it.kind) }
    val ranked = candidates
        .map { match -> match to matchScore(old[match.pair.old], new[match.pair.new], match.kind, em) }
        .sortedWith(compareByDescending<Pair<GlyphAssignment, Float>> { it.second }.thenBy { it.first.kind != null })
    val oldUsed = mutableSetOf<Int>()
    val newUsed = mutableSetOf<Int>()
    return buildList {
        for ((match, score) in ranked) {
            val (before, after) = match.pair
            if (score <= 0f || before in oldUsed || after in newUsed) continue
            oldUsed.add(before)
            newUsed.add(after)
            add(match)
        }
    }
}

private fun matchScore(
    before: GlyphPosition,
    after: GlyphPosition,
    kind: OpticalPairKind?,
    em: Float,
): Float {
    val travel = travelDistance(before, after) / em
    val shapeChange = when (kind) {
        null -> -EXACT_TIE_ADVANTAGE_EM
        OpticalPairKind.Silhouette -> SILHOUETTE_CHANGE_EM
        OpticalPairKind.Rotate -> ROTATION_CHANGE_EM
        else -> SHAPE_CHANGE_EM
    }
    return LOCAL_MATCH_SCORE_EM - travel - shapeChange
}

private fun travelDistance(
    before: GlyphPosition,
    after: GlyphPosition,
): Float = abs(before.centerX - after.centerX) + abs(before.baseline - after.baseline)

private fun visualOrder(positions: List<GlyphPosition>): Comparator<Int> = compareBy({ positions[it].line }, { positions[it].centerX }, { it })

private fun exactGroups(
    positions: List<GlyphPosition>,
    used: BooleanArray,
): Map<String, List<Int>> = positions.indices
    .filterNot { used[it] }
    .groupBy { positions[it].text }
    .mapValues { (_, indices) -> indices.sortedWith(visualOrder(positions)) }

private fun matchExactGroups(
    old: List<GlyphPosition>,
    new: List<GlyphPosition>,
    oldUsed: BooleanArray,
    newUsed: BooleanArray,
): List<LetterMatch> {
    val oldGroups = exactGroups(old, oldUsed)
    val newGroups = exactGroups(new, newUsed)
    return oldGroups.flatMap { (text, source) ->
        val destination = newGroups[text] ?: return@flatMap emptyList()
        closestOrderedMatches(source, destination) { before, after -> travelDistance(old[before], new[after]) }
    }
}

private fun preserveExactOrder(
    old: List<GlyphPosition>,
    new: List<GlyphPosition>,
    matches: List<LetterMatch>,
): List<LetterMatch> {
    val oldOrder = visualOrder(old)
    val newOrder = visualOrder(new)
    return matches.groupBy { old[it.old].text }.values.flatMap { group ->
        if (group.size < 2) return@flatMap group
        val source = group.map { it.old }.sortedWith(oldOrder)
        val destination = group.map { it.new }.sortedWith(newOrder)
        val ordered = source.zip(destination, ::LetterMatch)
        val originalTravel = group.sumOf { travelDistance(old[it.old], new[it.new]).toDouble() }
        val orderedTravel = ordered.sumOf { travelDistance(old[it.old], new[it.new]).toDouble() }
        if (orderedTravel <= originalTravel) ordered else group
    }
}
