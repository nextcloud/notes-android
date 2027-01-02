/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlin.time.Duration
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class InNoteSearchScheduler @JvmOverloads constructor(
    private val lifecycleOwner: LifecycleOwner,
    private val countingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val timeSource: TimeSource = TimeSource.Monotonic
) {

    fun interface OccurrencesCountedListener {
        fun onOccurrencesCounted(count: Int)
    }

    private var pendingSearch: Job? = null
    private var pendingCount: Job? = null
    private var lastSearchDuration: Duration? = null

    fun search(query: String, content: () -> String?, listener: OccurrencesCountedListener) {
        cancel()
        val searchDelay = delayFor(query, lastSearchDuration ?: estimatedSearchDuration(content()))
        pendingSearch = lifecycleOwner.lifecycleScope.launch {
            delay(searchDelay)
            val start = timeSource.markNow()
            val count = countInBackground(content(), query)
            pendingCount?.cancel()
            listener.onOccurrencesCounted(count)
            if (query.isNotEmpty()) {
                lastSearchDuration = start.elapsedNow()
            }
        }
    }

    fun count(query: String?, content: String?, listener: OccurrencesCountedListener) {
        pendingCount?.cancel()
        pendingCount = lifecycleOwner.lifecycleScope.launch {
            listener.onOccurrencesCounted(countInBackground(content, query))
        }
    }

    fun cancel() {
        pendingSearch?.cancel()
        pendingSearch = null
        pendingCount?.cancel()
        pendingCount = null
    }

    private suspend fun countInBackground(content: String?, query: String?): Int =
        withContext(countingDispatcher) { countOccurrences(content, query) }

    private fun estimatedSearchDuration(content: String?): Duration =
        ASSUMED_SEARCH_DURATION_PER_CHAR * (content?.length ?: 0)

    private fun delayFor(query: String, searchDuration: Duration): Duration {
        val adaptiveDelay = (searchDuration * DURATION_FACTOR).coerceIn(MIN_DELAY, MAX_DELAY)
        if (query.length > SHORT_QUERY_MAX_LENGTH) {
            return adaptiveDelay
        }
        return (adaptiveDelay + SHORT_QUERY_EXTRA_DELAY).coerceAtMost(MAX_DELAY)
    }

    companion object {
        private val MIN_DELAY = 50.milliseconds
        private val MAX_DELAY = 750.milliseconds
        private val SHORT_QUERY_EXTRA_DELAY = 150.milliseconds
        private const val SHORT_QUERY_MAX_LENGTH = 3
        private const val DURATION_FACTOR = 2
        private val ASSUMED_SEARCH_DURATION_PER_CHAR = 5.microseconds

        @JvmStatic
        fun countOccurrences(haystack: String?, needle: String?): Int {
            if (haystack.isNullOrEmpty() || needle.isNullOrEmpty()) {
                return 0
            }
            return needle.toRegex(setOf(RegexOption.IGNORE_CASE, RegexOption.LITERAL)).findAll(haystack).count()
        }
    }
}
