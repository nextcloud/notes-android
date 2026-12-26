/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.nextcloud.android.sso.api.ParsedResponse
import it.niedermann.owncloud.notes.persistence.entity.Account
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.persistence.sync.NotesAPI
import it.niedermann.owncloud.notes.shared.model.Capabilities
import it.niedermann.owncloud.notes.shared.model.DBStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Call
import retrofit2.Response
import java.util.Calendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteCreationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notesApi = mock(NotesAPI::class.java)
    private val requestSent = CountDownLatch(1)
    private val serverResponds = CountDownLatch(1)
    private lateinit var db: NotesDatabase
    private lateinit var repo: NotesRepository
    private lateinit var note: Note

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, NotesDatabase::class.java).allowMainThreadQueries().build()
        repo = createRepositoryWithoutSync(context, db)
        val accountId = db.accountDao.insert(Account("https://example.org", "test", "test", null, Capabilities()))
        note = repo.addNote(accountId, newNote())
        mockCreation()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun syncDoesNotCreateNoteAgainWhileEditorCreatesIt() {
        val editor = thread { createInEditor() }
        assertTrue(requestSent.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        val sync = thread { pushInSync() }

        finish(sync, editor)

        verify(notesApi, times(1)).createNote(any())
        assertEquals(DBStatus.VOID, repo.getNoteById(note.id).status)
    }

    @Test
    fun editorUsesNoteWhichSyncIsCreating() {
        val sync = thread { pushInSync() }
        assertTrue(requestSent.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        var noteInEditor: Note? = null
        val editor = thread { noteInEditor = createInEditor() }

        finish(sync, editor)

        verify(notesApi, times(1)).createNote(any())
        assertEquals(REMOTE_ID, noteInEditor?.remoteId)
    }

    @Test
    fun noteDeletedDuringCreationStaysDeletedAndKnowsItsRemoteId() {
        val editor = thread { createInEditor() }
        assertTrue(requestSent.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        db.noteDao.updateStatus(note.id, DBStatus.LOCAL_DELETED)

        finish(editor)

        val deletedNote = repo.getNoteById(note.id)
        assertEquals(DBStatus.LOCAL_DELETED, deletedNote.status)
        assertEquals(REMOTE_ID, deletedNote.remoteId)
    }

    @Test
    fun hangingCreationDoesNotBlockOtherNotes() {
        val editor = thread { createInEditor() }
        assertTrue(requestSent.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        val otherNote = repo.addNote(note.accountId, newNote())
        val pushed = CountDownLatch(1)

        val sync = thread { NoteCreation.pushOnce(repo, otherNote) { pushed.countDown() } }

        assertTrue(pushed.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        finish(sync, editor)
    }

    @Test
    fun pullDuringCreationDoesNotDuplicateNote() {
        val editor = thread { createInEditor() }
        assertTrue(requestSent.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        repo.addPulledNote(note.accountId, remoteNote())

        finish(editor)

        assertEquals(mapOf(REMOTE_ID to note.id), repo.getIdMap(note.accountId))
    }

    @Test
    fun outdatedPullAfterCreationDoesNotDuplicateNote() {
        serverResponds.countDown()
        createInEditor()

        repo.addPulledNote(note.accountId, remoteNote())

        assertEquals(mapOf(REMOTE_ID to note.id), repo.getIdMap(note.accountId))
    }

    @Test
    fun textPulledAfterCreationIsStored() {
        serverResponds.countDown()
        createInEditor()
        val account = db.accountDao.getAccountById(note.accountId)

        RemoteNotesMerger(repo, account).merge(ParsedResponse.of(listOf(remoteNote("Newer text"))), emptyMap())

        assertEquals("Newer text", repo.getNoteById(note.id).content)
    }

    @Test
    fun textPulledDuringCreationIsStored() {
        val editor = thread { createInEditor() }
        assertTrue(requestSent.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        repo.addPulledNote(note.accountId, remoteNote("Newer text"))

        finish(editor)

        assertEquals("Newer text", repo.getNoteById(note.id).content)
    }

    @Test
    fun duplicateRemoteIdDoesNotBreakPull() {
        repo.updateRemoteId(note.id, REMOTE_ID)
        repo.addNote(note.accountId, remoteNote())

        assertEquals(1, repo.getIdMap(note.accountId).size)
    }

    private fun createInEditor() = NoteCreation.createOnce(repo, notesApi, note.id)

    private fun newNote() = Note(null, Calendar.getInstance(), "Title", CONTENT, "", false, null).apply {
        status = DBStatus.LOCAL_EDITED
    }

    private fun remoteNote(content: String = CONTENT) =
        Note(REMOTE_ID, Calendar.getInstance(), "Title", content, "", false, "etag")

    private fun pushInSync() = NoteCreation.pushOnce(repo, note) {
        repo.markAsCreated(it, requireNotNull(notesApi.createNote(it).execute().body()))
    }

    private fun finish(vararg threads: Thread) {
        threads.last().join(OVERLAP_MILLIS)
        serverResponds.countDown()
        threads.forEach { it.join(TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS)) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun mockCreation() {
        val call = mock(Call::class.java) as Call<Note>
        `when`(call.execute()).thenAnswer {
            requestSent.countDown()
            serverResponds.await()
            Response.success(remoteNote())
        }
        `when`(notesApi.createNote(any())).thenReturn(call)
    }

    companion object {
        private const val CONTENT = "Local text"
        private const val REMOTE_ID = 42L
        private const val TIMEOUT_SECONDS = 10L
        private const val OVERLAP_MILLIS = 300L
    }
}
