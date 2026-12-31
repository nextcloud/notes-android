/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.share.helper

import android.database.Cursor
import androidx.cursoradapter.widget.CursorAdapter

class ShareSuggestionCursorManager(
    private val adapter: CursorAdapter,
) {
    private var closed = false

    fun deliver(cursor: Cursor?, isSearchActive: Boolean) {
        if (!closed && isSearchActive) {
            adapter.changeCursor(cursor)
        } else {
            cursor?.close()
        }
    }

    fun clear() {
        adapter.changeCursor(null)
    }

    fun close() {
        closed = true
        adapter.changeCursor(null)
    }
}
