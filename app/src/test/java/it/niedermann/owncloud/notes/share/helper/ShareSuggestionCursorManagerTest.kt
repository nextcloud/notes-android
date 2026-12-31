/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.share.helper

import android.app.SearchManager
import android.content.Context
import android.database.MatrixCursor
import android.provider.BaseColumns
import androidx.test.core.app.ApplicationProvider
import it.niedermann.owncloud.notes.persistence.entity.Account
import it.niedermann.owncloud.notes.share.adapter.SuggestionAdapter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareSuggestionCursorManagerTest {

    private fun createAdapter(): SuggestionAdapter {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return SuggestionAdapter(context, null, mock(Account::class.java))
    }

    private fun createSuggestionCursor(label: String): MatrixCursor {
        val cursor = MatrixCursor(arrayOf(BaseColumns._ID, SearchManager.SUGGEST_COLUMN_TEXT_1))
        cursor.addRow(arrayOf<Any>(1L, label))
        return cursor
    }

    @Test
    fun deliver_replacesActiveCursorAndClosesPreviousCursor() {
        val adapter = createAdapter()
        val manager = ShareSuggestionCursorManager(adapter)
        val first = createSuggestionCursor("alice")
        val second = createSuggestionCursor("bob")

        manager.deliver(first, isSearchActive = true)
        assertSame(first, adapter.cursor)
        assertFalse(first.isClosed)

        manager.deliver(second, isSearchActive = true)
        assertTrue(first.isClosed)
        assertSame(second, adapter.cursor)
        assertFalse(second.isClosed)

        manager.close()
        assertTrue(second.isClosed)
    }

    @Test
    fun deliver_whenSearchInactive_closesIncomingCursorWithoutReplacingActiveCursor() {
        val adapter = createAdapter()
        val manager = ShareSuggestionCursorManager(adapter)
        val active = createSuggestionCursor("alice")
        val stale = createSuggestionCursor("bob")

        manager.deliver(active, isSearchActive = true)
        manager.deliver(stale, isSearchActive = false)

        assertTrue(stale.isClosed)
        assertSame(active, adapter.cursor)
        assertFalse(active.isClosed)

        manager.close()
        assertTrue(active.isClosed)
    }

    @Test
    fun clear_closesActiveCursorAndDetachesFromAdapter() {
        val adapter = createAdapter()
        val manager = ShareSuggestionCursorManager(adapter)
        val cursor = createSuggestionCursor("alice")

        manager.deliver(cursor, isSearchActive = true)
        manager.clear()

        assertTrue(cursor.isClosed)
        assertNull(adapter.cursor)
    }

    @Test
    fun close_closesActiveCursorAndRejectsLateDeliveries() {
        val adapter = createAdapter()
        val manager = ShareSuggestionCursorManager(adapter)
        val active = createSuggestionCursor("alice")
        val late = createSuggestionCursor("bob")

        manager.deliver(active, isSearchActive = true)
        manager.close()
        manager.deliver(late, isSearchActive = true)

        assertTrue(active.isClosed)
        assertTrue(late.isClosed)
        assertNull(adapter.cursor)
    }
}
