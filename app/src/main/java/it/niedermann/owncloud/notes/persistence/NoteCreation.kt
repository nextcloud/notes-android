/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.persistence

import androidx.annotation.WorkerThread
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.persistence.sync.NotesAPI
import it.niedermann.owncloud.notes.shared.model.DBStatus
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Both the synchronization and the rich editor create notes on the server. Only one of them may create a given note,
 * and the other one has to notice that the note exists by now.
 */
object NoteCreation {

    private val locks = ConcurrentHashMap<Long, Any>()

    fun interface Push {
        @Throws(Exception::class)
        fun push(note: Note)
    }

    @JvmStatic
    @WorkerThread
    @Throws(Exception::class)
    fun pushOnce(repo: NotesRepository, note: Note, push: Push) {
        if (note.remoteId != null) {
            push.push(note)
            return
        }

        synchronized(lockFor(note.id)) {
            val currentNote = repo.getNoteById(note.id) ?: return
            if (currentNote.status != DBStatus.VOID) {
                push.push(currentNote)
            }
        }
    }

    @WorkerThread
    @Throws(IOException::class)
    fun createOnce(repo: NotesRepository, notesApi: NotesAPI, noteId: Long): Note = synchronized(lockFor(noteId)) {
        val localNote = repo.requireNote(noteId)
        if (localNote.remoteId != null) {
            return localNote
        }

        val response = notesApi.createNote(localNote).execute()
        val remoteNote = response.body() ?: throw IOException("Could not create note (HTTP ${response.code()})")
        repo.markAsCreated(localNote, remoteNote)
        repo.requireNote(noteId)
    }

    private fun lockFor(noteId: Long): Any = locks.getOrPut(noteId) { Any() }

    private fun NotesRepository.requireNote(noteId: Long): Note =
        getNoteById(noteId) ?: throw IOException("Note #$noteId does not exist")
}
