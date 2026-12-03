/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version.diff

import kotlin.math.max

object LineDiff {
    private const val MAX_LCS_TABLE_CELLS = 2_000_000L
    private const val MIN_HIDDEN_RUN_LENGTH = 2
    private const val LINE_SEPARATOR = "\n"
    private const val CARRIAGE_RETURN = "\r"

    fun compute(oldText: String, newText: String): List<DiffLine> {
        val oldLines = splitLines(oldText)
        val newLines = splitLines(newText)
        val prefixLength = commonPrefixLength(oldLines, newLines)
        val suffixLength = commonSuffixLength(oldLines, newLines, prefixLength)

        return oldLines.take(prefixLength).map(::unchanged) +
            diffDifferingPart(
                oldLines.subList(prefixLength, oldLines.size - suffixLength),
                newLines.subList(prefixLength, newLines.size - suffixLength)
            ) +
            oldLines.takeLast(suffixLength).map(::unchanged)
    }

    fun collapseUnchanged(lines: List<DiffLine>, contextLineCount: Int): List<DiffEntry> {
        val visible = BooleanArray(lines.size)
        lines.forEachIndexed { index, line ->
            if (line.isChange) {
                val from = max(0, index - contextLineCount)
                val to = minOf(lines.lastIndex, index + contextLineCount)
                visible.fill(true, from, to + 1)
            }
        }

        val entries = mutableListOf<DiffEntry>()
        var index = 0
        while (index < lines.size) {
            val runEnd = findRunEnd(visible, index)
            val runLength = runEnd - index
            if (!visible[index] && runLength >= MIN_HIDDEN_RUN_LENGTH) {
                entries += DiffEntry.HiddenLines(runLength)
            } else {
                lines.subList(index, runEnd).mapTo(entries) { DiffEntry.Line(it) }
            }
            index = runEnd
        }
        return entries
    }

    private fun findRunEnd(visible: BooleanArray, start: Int): Int {
        var end = start
        while (end < visible.size && visible[end] == visible[start]) end++
        return end
    }

    private fun splitLines(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        return text.split(LINE_SEPARATOR).map { it.removeSuffix(CARRIAGE_RETURN) }
    }

    private fun commonPrefixLength(oldLines: List<String>, newLines: List<String>): Int {
        var length = 0
        while (length < oldLines.size && length < newLines.size && oldLines[length] == newLines[length]) length++
        return length
    }

    private fun commonSuffixLength(oldLines: List<String>, newLines: List<String>, prefixLength: Int): Int {
        var length = 0
        while (length < oldLines.size - prefixLength &&
            length < newLines.size - prefixLength &&
            oldLines[oldLines.lastIndex - length] == newLines[newLines.lastIndex - length]
        ) {
            length++
        }
        return length
    }

    private fun diffDifferingPart(oldLines: List<String>, newLines: List<String>): List<DiffLine> {
        if (oldLines.size.toLong() * newLines.size > MAX_LCS_TABLE_CELLS) {
            return oldLines.map(::removed) + newLines.map(::added)
        }

        val width = newLines.size + 1
        val lcs = buildLcsTable(oldLines, newLines)
        val result = ArrayList<DiffLine>(oldLines.size + newLines.size)
        var oldIndex = 0
        var newIndex = 0
        while (oldIndex < oldLines.size && newIndex < newLines.size) {
            when {
                oldLines[oldIndex] == newLines[newIndex] -> {
                    result += unchanged(oldLines[oldIndex++])
                    newIndex++
                }
                lcs[(oldIndex + 1) * width + newIndex] >= lcs[oldIndex * width + newIndex + 1] ->
                    result += removed(oldLines[oldIndex++])
                else -> result += added(newLines[newIndex++])
            }
        }
        oldLines.drop(oldIndex).mapTo(result, ::removed)
        newLines.drop(newIndex).mapTo(result, ::added)
        return result
    }

    private fun buildLcsTable(oldLines: List<String>, newLines: List<String>): IntArray {
        val width = newLines.size + 1
        val table = IntArray((oldLines.size + 1) * width)
        for (oldIndex in oldLines.indices.reversed()) {
            for (newIndex in newLines.indices.reversed()) {
                table[oldIndex * width + newIndex] = if (oldLines[oldIndex] == newLines[newIndex]) {
                    table[(oldIndex + 1) * width + newIndex + 1] + 1
                } else {
                    max(table[(oldIndex + 1) * width + newIndex], table[oldIndex * width + newIndex + 1])
                }
            }
        }
        return table
    }

    private fun unchanged(text: String) = DiffLine(DiffLineType.UNCHANGED, text)
    private fun removed(text: String) = DiffLine(DiffLineType.REMOVED, text)
    private fun added(text: String) = DiffLine(DiffLineType.ADDED, text)
}
