/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.os.Looper
import androidx.lifecycle.Lifecycle
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InNoteSearchSchedulerInitialDelayTest {

    private var now = 0L
    private val owner = TestLifecycleOwner()
    private val scheduler = InNoteSearchScheduler(owner, Dispatchers.Unconfined) { now }
    private val counts = mutableListOf<Int>()

    @Before
    fun resumeLifecycle() {
        owner.registry.currentState = Lifecycle.State.RESUMED
    }

    @Test
    fun firstSearchInShortNoteKeepsMinimumDelay() {
        search(LONG_QUERY, note(SHORT_NOTE_LENGTH))

        advanceBy(MIN_DELAY_MILLIS - 1)
        assertEquals(emptyList<Int>(), counts)
        advanceBy(1)
        assertEquals(listOf(NO_MATCHES), counts)
    }

    @Test
    fun firstSearchInLongNoteWaitsDelayEstimatedFromNoteLength() {
        search(LONG_QUERY, note(LONG_NOTE_LENGTH))

        advanceBy(LONG_NOTE_DELAY_MILLIS - 1)
        assertEquals(emptyList<Int>(), counts)
        advanceBy(1)
        assertEquals(listOf(NO_MATCHES), counts)
    }

    @Test
    fun firstShortQueryInVeryLongNoteWaitsMaximumDelay() {
        search(SHORT_QUERY, note(VERY_LONG_NOTE_LENGTH))

        advanceBy(MAX_DELAY_MILLIS - 1)
        assertEquals(emptyList<Int>(), counts)
        advanceBy(1)
        assertEquals(listOf(NO_MATCHES), counts)
    }

    @Test
    fun measuredDurationReplacesNoteLengthEstimate() {
        val veryLongNote = note(VERY_LONG_NOTE_LENGTH)
        search(LONG_QUERY, veryLongNote, MEASURED_DURATION_MILLIS)
        advanceBy(MAX_DELAY_MILLIS)

        search(OTHER_LONG_QUERY, veryLongNote)

        advanceBy(DURATION_FACTOR * MEASURED_DURATION_MILLIS - 1)
        assertEquals(listOf(NO_MATCHES), counts)
        advanceBy(1)
        assertEquals(listOf(NO_MATCHES, NO_MATCHES), counts)
    }

    @Test
    fun emptyQueryKeepsNoteLengthEstimate() {
        val veryLongNote = note(VERY_LONG_NOTE_LENGTH)
        search(EMPTY_QUERY, veryLongNote)
        advanceBy(MAX_DELAY_MILLIS)

        search(SHORT_QUERY, veryLongNote)

        advanceBy(MAX_DELAY_MILLIS - 1)
        assertEquals(listOf(NO_MATCHES), counts)
        advanceBy(1)
        assertEquals(listOf(NO_MATCHES, NO_MATCHES), counts)
    }

    @Test
    fun contentIsReadOnceAfterTheDelayWhenSearchDurationIsMeasured() {
        val shortNote = note(SHORT_NOTE_LENGTH)
        search(LONG_QUERY, shortNote, MEASURED_DURATION_MILLIS)
        advanceBy(MIN_DELAY_MILLIS)
        var contentReads = 0
        val countingReads = {
            contentReads++
            shortNote
        }

        scheduler.search(LONG_QUERY, countingReads) { counts += it }
        scheduler.search(OTHER_LONG_QUERY, countingReads) { counts += it }
        assertEquals(0, contentReads)
        advanceBy(MAX_DELAY_MILLIS)

        assertEquals(1, contentReads)
    }

    private fun search(query: String, content: String, durationMillis: Long = 0L) {
        scheduler.search(query, { content }) { count ->
            counts += count
            now += durationMillis
        }
    }

    private fun note(length: Int) = NOTE_FILLER.repeat(length)

    private fun advanceBy(millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    }

    private companion object {
        const val MIN_DELAY_MILLIS = 50L
        const val MAX_DELAY_MILLIS = 750L
        const val DURATION_FACTOR = 2L
        const val MEASURED_DURATION_MILLIS = 200L

        const val SHORT_NOTE_LENGTH = 5_000
        const val LONG_NOTE_LENGTH = 20_000
        const val LONG_NOTE_DELAY_MILLIS = 200L
        const val VERY_LONG_NOTE_LENGTH = 214_000

        const val NOTE_FILLER = "x"
        const val NO_MATCHES = 0
        const val EMPTY_QUERY = ""
        const val LONG_QUERY = "lorem"
        const val OTHER_LONG_QUERY = "ipsum"
        const val SHORT_QUERY = "t"
    }
}
