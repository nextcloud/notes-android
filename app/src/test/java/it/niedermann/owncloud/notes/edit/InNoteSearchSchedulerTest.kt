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
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    private val counts = mutableListOf<Int>()
    private var now = 0L

    @Before
    fun resumeLifecycle() {
        owner.registry.currentState = Lifecycle.State.RESUMED
    }

    @Test
    fun longQueryIsCountedAfterMinimumDelay() {
        search(scheduler(), LONG_QUERY)

        advanceBy(MIN_DELAY_MILLIS - 1)
        assertEquals(emptyList<Int>(), counts)
        advanceBy(1)
        assertEquals(listOf(LONG_QUERY_COUNT), counts)
    }

    @Test
    fun shortQueryWaitsExtraDelay() {
        search(scheduler(), SHORT_QUERY)

        advanceBy(MIN_DELAY_MILLIS + SHORT_QUERY_EXTRA_DELAY_MILLIS - 1)
        assertEquals(emptyList<Int>(), counts)
        advanceBy(1)
        assertEquals(listOf(SHORT_QUERY_COUNT), counts)
    }

    @Test
    fun delayIsTwiceTheMeasuredSearchDuration() {
        val scheduler = completedSearchTaking(MEASURED_DURATION_MILLIS)

        search(scheduler, OTHER_LONG_QUERY)

        advanceBy(DURATION_FACTOR * MEASURED_DURATION_MILLIS - 1)
        assertEquals(listOf(LONG_QUERY_COUNT), counts)
        advanceBy(1)
        assertEquals(listOf(LONG_QUERY_COUNT, OTHER_LONG_QUERY_COUNT), counts)
    }

    @Test
    fun shortQueryAddsExtraDelayToMeasuredDelay() {
        val scheduler = completedSearchTaking(MEASURED_DURATION_MILLIS)

        search(scheduler, SHORT_QUERY)

        advanceBy(DURATION_FACTOR * MEASURED_DURATION_MILLIS + SHORT_QUERY_EXTRA_DELAY_MILLIS - 1)
        assertEquals(listOf(LONG_QUERY_COUNT), counts)
        advanceBy(1)
        assertEquals(listOf(LONG_QUERY_COUNT, SHORT_QUERY_COUNT), counts)
    }

    @Test
    fun delayIsCappedAtMaximum() {
        val scheduler = completedSearchTaking(SLOW_DURATION_MILLIS)

        search(scheduler, OTHER_LONG_QUERY)

        advanceBy(MAX_DELAY_MILLIS - 1)
        assertEquals(listOf(LONG_QUERY_COUNT), counts)
        advanceBy(1)
        assertEquals(listOf(LONG_QUERY_COUNT, OTHER_LONG_QUERY_COUNT), counts)
    }

    @Test
    fun shortQueryDelayIsCappedAtMaximum() {
        val scheduler = completedSearchTaking(SLOW_DURATION_MILLIS)

        search(scheduler, SHORT_QUERY)

        advanceBy(MAX_DELAY_MILLIS - 1)
        assertEquals(listOf(LONG_QUERY_COUNT), counts)
        advanceBy(1)
        assertEquals(listOf(LONG_QUERY_COUNT, SHORT_QUERY_COUNT), counts)
    }

    @Test
    fun newerQueryReplacesPendingQuery() {
        val scheduler = scheduler()

        search(scheduler, LONG_QUERY)
        advanceBy(MIN_DELAY_MILLIS - 1)
        search(scheduler, OTHER_LONG_QUERY)
        advanceBy(MAX_DELAY_MILLIS)

        assertEquals(listOf(OTHER_LONG_QUERY_COUNT), counts)
    }

    @Test
    fun queryChangedWhileCountingDeliversOnlyNewestCount() {
        val dispatcher = QueuedDispatcher()
        val scheduler = scheduler(dispatcher)

        search(scheduler, LONG_QUERY)
        advanceBy(MIN_DELAY_MILLIS)
        assertTrue(dispatcher.hasPendingWork())
        search(scheduler, OTHER_LONG_QUERY)
        dispatcher.runPendingWork()
        advanceBy(MIN_DELAY_MILLIS)
        dispatcher.runPendingWork()

        assertEquals(listOf(OTHER_LONG_QUERY_COUNT), counts)
    }

    @Test
    fun countingRunsOffMainThreadAndCountIsDeliveredOnMainThread() {
        val executor = Executors.newSingleThreadExecutor()
        val dispatcher = RecordingDispatcher(executor.asCoroutineDispatcher())
        val deliveredOnMainThread = mutableListOf<Boolean>()
        try {
            scheduler(dispatcher).search(LONG_QUERY, { CONTENT }) { count ->
                deliveredOnMainThread += Looper.myLooper() == Looper.getMainLooper()
                counts += count
            }
            advanceBy(MIN_DELAY_MILLIS)
            awaitCounts(1)
        } finally {
            executor.shutdownNow()
        }

        assertEquals(listOf(LONG_QUERY_COUNT), counts)
        assertFalse(dispatcher.threads.isEmpty())
        assertTrue(dispatcher.threads.none { it == Looper.getMainLooper().thread })
        assertEquals(listOf(true), deliveredOnMainThread)
    }

    @Test
    fun noCountIsDeliveredAfterLifecycleIsDestroyed() {
        search(scheduler(), LONG_QUERY)

        owner.registry.currentState = Lifecycle.State.DESTROYED
        advanceBy(MAX_DELAY_MILLIS)

        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun noCountIsDeliveredWhenLifecycleIsDestroyedWhileCounting() {
        val dispatcher = QueuedDispatcher()
        search(scheduler(dispatcher), LONG_QUERY)
        advanceBy(MIN_DELAY_MILLIS)

        owner.registry.currentState = Lifecycle.State.DESTROYED
        dispatcher.runPendingWork()
        advanceBy(MAX_DELAY_MILLIS)

        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun cancelDropsPendingQuery() {
        val scheduler = scheduler()
        search(scheduler, LONG_QUERY)

        scheduler.cancel()
        advanceBy(MAX_DELAY_MILLIS)

        assertEquals(emptyList<Int>(), counts)
    }

    private fun scheduler(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined) =
        InNoteSearchScheduler(owner, dispatcher) { now }

    private fun completedSearchTaking(durationMillis: Long): InNoteSearchScheduler {
        val scheduler = scheduler()
        search(scheduler, LONG_QUERY, durationMillis = durationMillis)
        advanceBy(MIN_DELAY_MILLIS)
        return scheduler
    }

    private fun search(
        scheduler: InNoteSearchScheduler,
        query: String,
        content: () -> String? = { CONTENT },
        durationMillis: Long = 0L
    ) {
        scheduler.search(query, content) { count ->
            counts += count
            now += durationMillis
        }
    }

    private fun advanceBy(millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    }

    private fun awaitCounts(expected: Int) {
        val deadline = System.nanoTime() + AWAIT_TIMEOUT.toNanos()
        while (counts.size < expected) {
            check(System.nanoTime() < deadline) { "No count delivered within $AWAIT_TIMEOUT" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(POLL_INTERVAL_MILLIS)
        }
    }

    private class QueuedDispatcher : CoroutineDispatcher() {
        private val pendingWork = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            pendingWork.addLast(block)
        }

        fun hasPendingWork() = pendingWork.isNotEmpty()

        fun runPendingWork() {
            while (pendingWork.isNotEmpty()) {
                pendingWork.removeFirst().run()
            }
        }
    }

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        val threads = CopyOnWriteArrayList<Thread>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            delegate.dispatch(context) {
                threads += Thread.currentThread()
                block.run()
            }
        }
    }

    private companion object {
        const val MIN_DELAY_MILLIS = 50L
        const val MAX_DELAY_MILLIS = 750L
        const val SHORT_QUERY_EXTRA_DELAY_MILLIS = 150L
        const val DURATION_FACTOR = 2L
        const val MEASURED_DURATION_MILLIS = 200L
        const val SLOW_DURATION_MILLIS = 1_000L
        const val POLL_INTERVAL_MILLIS = 10L
        val AWAIT_TIMEOUT: Duration = Duration.ofSeconds(5)

        const val CONTENT = "Lorem ipsum dolor sit amet. LOREM IPSUM. lorem"
        const val LONG_QUERY = "lorem"
        const val LONG_QUERY_COUNT = 3
        const val OTHER_LONG_QUERY = "ipsum"
        const val OTHER_LONG_QUERY_COUNT = 2
        const val SHORT_QUERY = "sit"
        const val SHORT_QUERY_COUNT = 1
    }
}
