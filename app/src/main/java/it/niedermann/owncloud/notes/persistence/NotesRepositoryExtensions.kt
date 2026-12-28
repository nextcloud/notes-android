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

/**
 * @return the ID of the local note if the remote note has been created from this device in the meantime
 */
@WorkerThread
fun NotesRepository.addPulledNote(accountId: Long, remoteNote: Note): Long? = synchronized(remoteIdLock) {
    val localId = getLocalIdByRemoteId(accountId, requireNotNull(remoteNote.remoteId))
    if (localId == null) {
        addNote(accountId, remoteNote)
    }
    localId
}

@WorkerThread
fun NotesRepository.markAsCreated(localNote: Note, createdNote: Note) = synchronized(remoteIdLock) {
    val remoteId = requireNotNull(createdNote.remoteId)
    val pulledCopy = getLocalIdByRemoteId(localNote.accountId, remoteId)
        ?.let { getNoteById(it) }
        ?.takeIf { it.status == DBStatus.VOID }
    pulledCopy?.let { deleteByNoteId(it.id, DBStatus.VOID) }
    updateRemoteId(localNote.id, remoteId)

    val remoteNote = pulledCopy ?: createdNote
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
