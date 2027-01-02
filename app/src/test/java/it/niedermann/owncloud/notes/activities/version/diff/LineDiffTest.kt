/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version.diff

import it.niedermann.owncloud.notes.activities.version.diff.DiffLineType.ADDED
import it.niedermann.owncloud.notes.activities.version.diff.DiffLineType.REMOVED
import it.niedermann.owncloud.notes.activities.version.diff.DiffLineType.UNCHANGED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineDiffTest {

    @Test
    fun identicalTextsHaveNoChanges() {
        val lines = LineDiff.compute("a\nb\nc", "a\nb\nc")

        assertTrue(lines.none { it.isChange })
        assertEquals(listOf("a", "b", "c"), lines.map { it.text })
    }

    @Test
    fun replacedLineIsListedAsRemovedThenAdded() {
        val lines = LineDiff.compute("a\nold\nc", "a\nnew\nc")

        assertEquals(
            listOf(
                DiffLine(UNCHANGED, "a"),
                DiffLine(REMOVED, "old"),
                DiffLine(ADDED, "new"),
                DiffLine(UNCHANGED, "c")
            ),
            lines
        )
    }

    @Test
    fun insertedAndDeletedLinesKeepCommonLinesUnchanged() {
        val lines = LineDiff.compute("a\nb\nc\nd", "a\nc\nx\nd")

        assertEquals(
            listOf(
                DiffLine(UNCHANGED, "a"),
                DiffLine(REMOVED, "b"),
                DiffLine(UNCHANGED, "c"),
                DiffLine(ADDED, "x"),
                DiffLine(UNCHANGED, "d")
            ),
            lines
        )
    }

    @Test
    fun emptyOldTextMarksEverythingAsAdded() {
        val lines = LineDiff.compute("", "a\nb")

        assertEquals(listOf(DiffLine(ADDED, "a"), DiffLine(ADDED, "b")), lines)
    }

    @Test
    fun windowsLineEndingsAreIgnored() {
        val lines = LineDiff.compute("a\r\nb", "a\nb")

        assertTrue(lines.none { it.isChange })
    }

    @Test
    fun trailingNewlineIsReportedAsAddedEmptyLine() {
        val lines = LineDiff.compute("a", "a\n")

        assertEquals(listOf(DiffLine(UNCHANGED, "a"), DiffLine(ADDED, "")), lines)
    }

    @Test
    fun hugeDifferenceFallsBackToReplacingAllLines() {
        val lineCount = 1_500
        val oldText = (1..lineCount).joinToString("\n") { "old $it" }
        val newText = (1..lineCount).joinToString("\n") { "new $it" }

        val lines = LineDiff.compute(oldText, newText)

        assertEquals(List(lineCount) { REMOVED } + List(lineCount) { ADDED }, lines.map { it.type })
    }

    @Test
    fun unchangedLinesFarFromChangesAreCollapsed() {
        val oldText = (1..10).joinToString("\n")
        val newText = oldText.replace("5", "five")

        val entries = LineDiff.collapseUnchanged(LineDiff.compute(oldText, newText), contextLineCount = 1)

        assertEquals(
            listOf(
                DiffEntry.HiddenLines(3),
                DiffEntry.Line(DiffLine(UNCHANGED, "4")),
                DiffEntry.Line(DiffLine(REMOVED, "5")),
                DiffEntry.Line(DiffLine(ADDED, "five")),
                DiffEntry.Line(DiffLine(UNCHANGED, "6")),
                DiffEntry.HiddenLines(4)
            ),
            entries
        )
    }

    @Test
    fun singleUnchangedLineBetweenContextsIsNotCollapsed() {
        val lines = LineDiff.compute("a\nb\nc\nd\ne", "x\nb\nc\nd\ny")

        val entries = LineDiff.collapseUnchanged(lines, contextLineCount = 1)

        assertTrue(entries.none { it is DiffEntry.HiddenLines })
    }
}
