/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.persistence

import androidx.annotation.WorkerThread
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.shared.util.NoteUtil

@WorkerThread
fun NotesRepository.markAsCreated(localNote: Note, remoteNote: Note) {
    updateRemoteId(localNote.id, remoteNote.remoteId)
    updateIfNotModifiedLocallyDuringSync(
        localNote.id,
        requireNotNull(remoteNote.modified).timeInMillis,
        remoteNote.title,
        remoteNote.favorite,
        remoteNote.eTag,
        remoteNote.content,
        NoteUtil.generateNoteExcerpt(remoteNote.content, remoteNote.title),
        localNote.content,
        localNote.category,
        localNote.favorite
    )
}
