/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2020-2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlin.time.toJavaDuration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InNoteSearchSchedulerTest {

    private val owner = TestLifecycleOwner()
    private val timeSource = TestTimeSource()
    private val pendingWork = ArrayDeque<Runnable>()
    private val queuedDispatcher = Executor(pendingWork::addLast).asCoroutineDispatcher()
    private val scheduler = scheduler(Dispatchers.Unconfined)
    private val counts = mutableListOf<Int>()

    @Before
    fun resumeLifecycle() {
        owner.registry.currentState = Lifecycle.State.RESUMED
    }

    @Test
    fun longQueryIsCountedAfterMinimumDelay() {
        search(LONG_QUERY)

        assertCountIsDeliveredAfter(MIN_DELAY)
    }

    @Test
    fun shortQueryWaitsExtraDelay() {
        search(SHORT_QUERY)

        assertCountIsDeliveredAfter(MIN_DELAY + SHORT_QUERY_EXTRA_DELAY)
        assertEquals(listOf(SHORT_QUERY_COUNT), counts)
    }

    @Test
    fun delayIsTwiceTheMeasuredSearchDuration() {
        completeSearchTaking(MEASURED_DURATION)
        search(OTHER_LONG_QUERY)

        assertCountIsDeliveredAfter(MEASURED_DURATION * 2)
    }

    @Test
    fun shortQueryAddsExtraDelayToMeasuredDelay() {
        completeSearchTaking(MEASURED_DURATION)
        search(SHORT_QUERY)

        assertCountIsDeliveredAfter(MEASURED_DURATION * 2 + SHORT_QUERY_EXTRA_DELAY)
    }

    @Test
    fun delayIsCappedAtMaximum() {
        completeSearchTaking(SLOW_DURATION)
        search(OTHER_LONG_QUERY)

        assertCountIsDeliveredAfter(MAX_DELAY)
    }

    @Test
    fun shortQueryDelayIsCappedAtMaximum() {
        completeSearchTaking(SLOW_DURATION)
        search(SHORT_QUERY)

        assertCountIsDeliveredAfter(MAX_DELAY)
    }

    @Test
    fun firstSearchInLongNoteWaitsDelayEstimatedFromNoteLength() {
        search(LONG_QUERY, "x".repeat(20_000))

        assertCountIsDeliveredAfter(200.milliseconds)
    }

    @Test
    fun measuredDurationReplacesNoteLengthEstimate() {
        search(LONG_QUERY, VERY_LONG_NOTE, MEASURED_DURATION)
        advanceBy(MAX_DELAY)

        search(OTHER_LONG_QUERY, VERY_LONG_NOTE)

        assertCountIsDeliveredAfter(MEASURED_DURATION * 2)
    }

    @Test
    fun emptyQueryKeepsNoteLengthEstimate() {
        search("", VERY_LONG_NOTE)
        advanceBy(MAX_DELAY)

        search(SHORT_QUERY, VERY_LONG_NOTE)

        assertCountIsDeliveredAfter(MAX_DELAY)
    }

    @Test
    fun contentIsReadOnceAfterTheDelayWhenSearchDurationIsMeasured() {
        completeSearchTaking(MEASURED_DURATION)
        var contentReads = 0
        val content = {
            contentReads++
            CONTENT
        }

        scheduler.search(LONG_QUERY, content) { counts += it }
        scheduler.search(OTHER_LONG_QUERY, content) { counts += it }
        assertEquals(0, contentReads)
        advanceBy(MAX_DELAY)

        assertEquals(1, contentReads)
    }

    @Test
    fun newerQueryReplacesPendingQuery() {
        search(LONG_QUERY)
        advanceBy(MIN_DELAY - TICK)
        search(OTHER_LONG_QUERY)
        advanceBy(MAX_DELAY)

        assertEquals(listOf(OTHER_LONG_QUERY_COUNT), counts)
    }

    @Test
    fun queryChangedWhileCountingDeliversOnlyNewestCount() {
        val scheduler = scheduler(queuedDispatcher)

        scheduler.search(LONG_QUERY, { CONTENT }) { counts += it }
        advanceBy(MIN_DELAY)
        scheduler.search(OTHER_LONG_QUERY, { CONTENT }) { counts += it }
        runPendingWork()
        advanceBy(MIN_DELAY)
        runPendingWork()

        assertEquals(listOf(OTHER_LONG_QUERY_COUNT), counts)
    }

    @Test
    fun countingRunsOffMainThreadAndCountIsDeliveredOnMainThread() {
        val threads = mutableListOf<Thread>()
        val executor = Executors.newSingleThreadExecutor()
        val dispatcher = Executor { work ->
            executor.execute {
                threads += Thread.currentThread()
                work.run()
            }
        }.asCoroutineDispatcher()

        scheduler(dispatcher).search(LONG_QUERY, { CONTENT }) { threads += Thread.currentThread() }
        advanceBy(MIN_DELAY)
        executor.shutdown()
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        advanceBy(TICK)

        assertEquals(2, threads.size)
        assertNotEquals(Looper.getMainLooper().thread, threads.first())
        assertEquals(Looper.getMainLooper().thread, threads.last())
    }

    @Test
    fun noCountIsDeliveredWhenLifecycleIsDestroyedWhileCounting() {
        scheduler(queuedDispatcher).search(LONG_QUERY, { CONTENT }) { counts += it }
        advanceBy(MIN_DELAY)

        owner.registry.currentState = Lifecycle.State.DESTROYED
        runPendingWork()
        advanceBy(MAX_DELAY)

        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun countStartsInBackgroundWithoutDelay() {
        scheduler(queuedDispatcher).count(LONG_QUERY, CONTENT) { counts += it }
        advanceBy(Duration.ZERO)
        assertEquals(emptyList<Int>(), counts)

        runPendingWork()
        assertEquals(listOf(LONG_QUERY_COUNT), counts)
    }

    @Test
    fun countKeepsPendingSearchAndIsReplacedByItsResult() {
        val scheduler = scheduler(queuedDispatcher)
        scheduler.search(OTHER_LONG_QUERY, { CONTENT }) { counts += it }
        advanceBy(MIN_DELAY)
        scheduler.count(LONG_QUERY, CONTENT) { counts += it }
        runPendingWork()

        assertEquals(listOf(OTHER_LONG_QUERY_COUNT), counts)
    }

    @Test
    fun cancelDropsPendingSearchAndRunningCount() {
        val scheduler = scheduler(queuedDispatcher)
        scheduler.search(LONG_QUERY, { CONTENT }) { counts += it }
        scheduler.count(LONG_QUERY, CONTENT) { counts += it }

        scheduler.cancel()
        advanceBy(MAX_DELAY)
        runPendingWork()

        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun countsEveryOccurrence() {
        assertEquals(LONG_QUERY_COUNT, InNoteSearchScheduler.countOccurrences(CONTENT, LONG_QUERY))
        assertEquals(1 shl 15, InNoteSearchScheduler.countOccurrences("Mike Chester Wang".repeat(1 shl 15), "chester"))
        assertEquals(1, InNoteSearchScheduler.countOccurrences("1.5 and 125", "1.5"))
    }

    @Test
    fun nullOrEmptyInputHasNoOccurrences() {
        listOf(null to "Hi", CONTENT to null, "" to "Hi", CONTENT to "").forEach { (content, query) ->
            assertEquals(0, InNoteSearchScheduler.countOccurrences(content, query))
        }
    }

    private fun scheduler(dispatcher: CoroutineDispatcher) = InNoteSearchScheduler(owner, dispatcher, timeSource)

    private fun search(query: String, content: String = CONTENT, duration: Duration = Duration.ZERO) {
        scheduler.search(query, { content }) { count ->
            counts += count
            timeSource += duration
        }
    }

    private fun completeSearchTaking(duration: Duration) {
        search(LONG_QUERY, duration = duration)
        advanceBy(MIN_DELAY)
    }

    private fun assertCountIsDeliveredAfter(delay: Duration) {
        val before = counts.size
        advanceBy(delay - TICK)
        assertEquals(before, counts.size)
        advanceBy(TICK)
        assertEquals(before + 1, counts.size)
    }

    private fun runPendingWork() {
        generateSequence(pendingWork::removeFirstOrNull).forEach(Runnable::run)
        advanceBy(Duration.ZERO)
    }

    private fun advanceBy(duration: Duration) {
        shadowOf(Looper.getMainLooper()).idleFor(duration.toJavaDuration())
    }

    private class TestLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private companion object {
        val MIN_DELAY = 50.milliseconds
        val MAX_DELAY = 750.milliseconds
        val SHORT_QUERY_EXTRA_DELAY = 150.milliseconds
        val MEASURED_DURATION = 200.milliseconds
        val SLOW_DURATION = 1.seconds
        val TICK = 1.milliseconds

        const val CONTENT = "Lorem ipsum dolor sit amet. LOREM IPSUM. lorem"
        const val LONG_QUERY = "lorem"
        const val LONG_QUERY_COUNT = 3
        const val OTHER_LONG_QUERY = "ipsum"
        const val OTHER_LONG_QUERY_COUNT = 2
        const val SHORT_QUERY = "sit"
        const val SHORT_QUERY_COUNT = 1
        val VERY_LONG_NOTE = "x".repeat(214_000)
    }
}
