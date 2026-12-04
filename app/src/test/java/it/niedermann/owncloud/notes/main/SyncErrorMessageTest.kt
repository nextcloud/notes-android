/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.main

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.persistence.NoteSyncException
import it.niedermann.owncloud.notes.persistence.SyncFailureReason
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncErrorMessageTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun singleLockedNoteIsNamed() {
        val syncError = SyncErrorMessage(listOf(noteSyncException(GROCERIES, HTTP_LOCKED)))

        assertEquals(SyncFailureReason.LOCKED, syncError.reasonOf())
        assertEquals(
            context.getString(R.string.error_sync_note_locked, GROCERIES),
            syncError.lockedNotesText(context)
        )
    }

    @Test
    fun severalLockedNotesAreCounted() {
        val syncError = SyncErrorMessage(
            listOf(
                noteSyncException(GROCERIES, HTTP_LOCKED),
                noteSyncException(INVOICES, HTTP_LOCKED)
            )
        )

        assertEquals(SyncFailureReason.LOCKED, syncError.reasonOf())
        assertEquals(
            context.resources.getQuantityString(R.plurals.error_sync_notes_locked, 2, 2),
            syncError.lockedNotesText(context)
        )
    }

    @Test
    fun lockedNoteIsFoundInCauseChain() {
        val wrapped = RuntimeException(IllegalStateException(noteSyncException(GROCERIES, HTTP_LOCKED)))

        val syncError = SyncErrorMessage(listOf(wrapped))

        assertEquals(
            context.getString(R.string.error_sync_note_locked, GROCERIES),
            syncError.lockedNotesText(context)
        )
    }

    @Test
    fun lockWithoutKnownNoteGetsGenericLockedText() {
        val syncError = SyncErrorMessage(listOf(IllegalStateException()))

        assertEquals(
            context.getString(R.string.error_sync_unknown_note_locked),
            syncError.lockedNotesText(context)
        )
    }

    @Test
    fun lockedTogetherWithOtherFailuresIsNotReportedAsLocked() {
        val syncError = SyncErrorMessage(
            listOf(
                noteSyncException(GROCERIES, HTTP_LOCKED),
                noteSyncException(INVOICES, HTTP_INSUFFICIENT_STORAGE)
            )
        )

        assertEquals(SyncFailureReason.UNKNOWN, syncError.reasonOf())
    }

    private fun noteSyncException(title: String, statusCode: Int) =
        NoteSyncException(title, Response.error<Any>(statusCode, "".toResponseBody()))

    companion object {
        private const val GROCERIES = "Groceries"
        private const val INVOICES = "Invoices"
        private const val HTTP_LOCKED = 423
        private const val HTTP_INSUFFICIENT_STORAGE = 507
    }
}
