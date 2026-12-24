/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.persistence

import androidx.annotation.WorkerThread
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.shared.model.DBStatus
import it.niedermann.owncloud.notes.shared.util.NoteUtil

private val remoteIdLock = Any()

@WorkerThread
fun NotesRepository.addPulledNote(accountId: Long, remoteNote: Note) = synchronized(remoteIdLock) {
    if (getLocalIdByRemoteId(accountId, requireNotNull(remoteNote.remoteId)) == null) {
        addNote(accountId, remoteNote)
    }
}

@WorkerThread
fun NotesRepository.markAsCreated(localNote: Note, remoteNote: Note) {
    assignRemoteId(localNote, requireNotNull(remoteNote.remoteId))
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

private fun NotesRepository.assignRemoteId(localNote: Note, remoteId: Long) = synchronized(remoteIdLock) {
    getLocalIdByRemoteId(localNote.accountId, remoteId)?.let { pulledCopy -> deleteByNoteId(pulledCopy, DBStatus.VOID) }
    updateRemoteId(localNote.id, remoteId)
}
