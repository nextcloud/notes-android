/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.os.SystemClock
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import java.util.regex.Pattern
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class InNoteSearchScheduler @JvmOverloads constructor(
    private val lifecycleOwner: LifecycleOwner,
    private val countingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime
) {

    fun interface OccurrencesCountedListener {
        fun onOccurrencesCounted(count: Int)
    }

    private var pendingSearch: Job? = null
    private var lastSearchDurationMillis: Long? = null

    fun search(query: String, content: () -> String?, listener: OccurrencesCountedListener) {
        cancel()
        val delayMillis = delayFor(query, lastSearchDurationMillis ?: estimatedSearchDurationMillis(content()))
        pendingSearch = lifecycleOwner.lifecycleScope.launch {
            delay(delayMillis)
            val startMillis = elapsedRealtime()
            val snapshot = content()
            val count = withContext(countingDispatcher) { countOccurrences(snapshot, query) }
            listener.onOccurrencesCounted(count)
            if (query.isNotEmpty()) {
                lastSearchDurationMillis = elapsedRealtime() - startMillis
            }
        }
    }

    fun cancel() {
        pendingSearch?.cancel()
        pendingSearch = null
    }

    private fun estimatedSearchDurationMillis(content: String?): Long =
        (content?.length ?: 0).toLong() / ASSUMED_SEARCH_SPEED_CHARS_PER_MILLI

    private fun delayFor(query: String, searchDurationMillis: Long): Long {
        val adaptiveDelay = (searchDurationMillis * DURATION_FACTOR).coerceIn(MIN_DELAY_MILLIS, MAX_DELAY_MILLIS)
        if (query.length > SHORT_QUERY_MAX_LENGTH) {
            return adaptiveDelay
        }
        return (adaptiveDelay + SHORT_QUERY_EXTRA_DELAY_MILLIS).coerceAtMost(MAX_DELAY_MILLIS)
    }

    companion object {
        private const val MIN_DELAY_MILLIS = 50L
        private const val MAX_DELAY_MILLIS = 750L
        private const val SHORT_QUERY_EXTRA_DELAY_MILLIS = 150L
        private const val SHORT_QUERY_MAX_LENGTH = 3
        private const val DURATION_FACTOR = 2
        private const val ASSUMED_SEARCH_SPEED_CHARS_PER_MILLI = 200

        @JvmStatic
        fun countOccurrences(haystack: String?, needle: String?): Int {
            if (haystack.isNullOrEmpty() || needle.isNullOrEmpty()) {
                return 0
            }
            val matcher = Pattern.compile(needle, Pattern.CASE_INSENSITIVE or Pattern.LITERAL).matcher(haystack)
            var count = 0
            while (matcher.find()) {
                count++
            }
            return count
        }
    }
}
