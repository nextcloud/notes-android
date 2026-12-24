/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import androidx.preference.PreferenceManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.nextcloud.android.sso.api.ParsedResponse
import com.nextcloud.android.sso.helper.SingleAccountHelper
import com.nextcloud.android.sso.model.SingleSignOnAccount
import io.reactivex.Observable
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.TestScheduler
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.persistence.NotesDatabase
import it.niedermann.owncloud.notes.persistence.NotesRepository
import it.niedermann.owncloud.notes.persistence.NotesTestingUtil
import it.niedermann.owncloud.notes.persistence.createRepositoryWithoutSync
import it.niedermann.owncloud.notes.persistence.notesApiCache
import it.niedermann.owncloud.notes.persistence.replaceRepositoryInstance
import it.niedermann.owncloud.notes.persistence.entity.Account
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.persistence.sync.NotesAPI
import it.niedermann.owncloud.notes.shared.model.Capabilities
import it.niedermann.owncloud.notes.shared.model.DBStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import retrofit2.Call
import retrofit2.Response
import java.io.IOException
import java.util.Calendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteDirectEditFragmentTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val richMode = context.getString(R.string.pref_value_mode_direct_edit)
    private val notesApi = mock(NotesAPI::class.java)
    private lateinit var db: NotesDatabase
    private lateinit var repo: NotesRepository
    private lateinit var account: Account
    private var controller: ActivityController<EditNoteActivity>? = null

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, NotesDatabase::class.java).allowMainThreadQueries().build()
        repo = createRepositoryWithoutSync(context, db)
        replaceRepositoryInstance(repo)
        notesApiCache()[ACCOUNT_NAME] = notesApi

        val capabilities = Capabilities().apply { isDirectEditingAvailable = true }
        val accountId = db.accountDao.insert(Account(SERVER_URL, "test", ACCOUNT_NAME, null, capabilities))
        account = db.accountDao.getAccountById(accountId)
        NotesTestingUtil.mockSingleSignOn(SingleSignOnAccount(ACCOUNT_NAME, "test", "1337", SERVER_URL, ""))
        SingleAccountHelper.commitCurrentAccount(context, ACCOUNT_NAME)
    }

    @After
    fun tearDown() {
        controller?.pause()?.stop()?.destroy()
        notesApiCache().remove(ACCOUNT_NAME)
        replaceRepositoryInstance(null)
        db.close()
        RxJavaPlugins.reset()
    }

    @Test
    fun newNoteIsNotPushedAgainAfterSuccessfulCreation() {
        mockSuccessfulCreation()
        openNewNote()

        await("synchronized note") { repo.getNoteByRemoteId(REMOTE_ID)?.status == DBStatus.VOID }
    }

    @Test
    fun hangingCreationDoesNotBlockPlainEditorAndIsCompletedLater() {
        val timeouts = TestScheduler()
        RxJavaPlugins.setComputationSchedulerHandler { timeouts }
        val serverResponds = CountDownLatch(1)
        val call = mockCall()
        `when`(call.execute()).thenAnswer {
            serverResponds.await()
            Response.success(remoteNote(LOCAL_CONTENT))
        }
        `when`(notesApi.createNote(any())).thenReturn(call)
        val activity = openNewNote()
        await("creation request") { mockingDetails(call).invocations.isNotEmpty() }

        timeouts.advanceTimeBy(1, TimeUnit.MINUTES)
        switchToPlainEditing(activity)
        awaitPlainEditor(activity, LOCAL_CONTENT)
        serverResponds.countDown()

        await("stored remote ID") { repo.getNoteByRemoteId(REMOTE_ID)?.status == DBStatus.VOID }
    }

    @Test
    fun existingNoteOpensInPlainEditorAfterFailedCreation() {
        mockFailingCreation()
        val note = repo.addNote(account.id, localNote())
        repo.updateNoteMode(note.id, richMode)
        val activity = openExistingNote(note.id)

        switchToPlainEditing(activity)

        awaitPlainEditor(activity, LOCAL_CONTENT)
        val storedNote = repo.getNoteById(note.id)
        assertEquals(LOCAL_CONTENT, storedNote.content)
        assertEquals(context.getString(R.string.pref_value_mode_edit), storedNote.noteMode)
    }

    @Test
    fun newNoteKeepsItsTextInPlainEditorAfterFailedCreation() {
        mockFailingCreation()
        val activity = openNewNote()

        switchToPlainEditing(activity)

        awaitPlainEditor(activity, LOCAL_CONTENT)
        val storedNote = repo.getLocalModifiedNotes(account.id).single()
        assertEquals(context.getString(R.string.pref_value_mode_edit), storedNote.noteMode)
    }

    @Test
    fun unsyncedTextIsNotReplacedByServerContentIfRichEditorFails() {
        mockSuccessfulCreation()
        val note = repo.addNote(account.id, localNote().apply { remoteId = REMOTE_ID })
        repo.updateNoteMode(note.id, richMode)
        val activity = openExistingNote(note.id)

        switchToPlainEditing(activity)

        awaitPlainEditor(activity, LOCAL_CONTENT)
    }

    @Test
    fun newNoteShowsServerContentInPlainEditorAfterSuccessfulCreation() {
        mockSuccessfulCreation()
        val activity = openNewNote()

        switchToPlainEditing(activity)

        awaitPlainEditor(activity, REMOTE_CONTENT)
        assertEquals(REMOTE_CONTENT, repo.getLocalModifiedNotes(account.id).single().content)
    }

    @Test
    fun newNoteIsNeitherPushedNorDeletedIfServerContentCannotBeFetched() {
        mockSuccessfulCreation("")
        `when`(notesApi.getNote(REMOTE_ID)).thenReturn(Observable.error(IOException("offline")))
        val activity = openNewNote("")

        switchToPlainEditing(activity)

        awaitPlainEditor(activity, "")
        activity.close()
        assertTrue(repo.getLocalModifiedNotes(account.id).isEmpty())
    }

    @Test
    fun typedTextIsNotReplacedByLocalCopyIfItCannotBeFetched() {
        mockSuccessfulCreation("")
        val fetch = notesApi.getNote(REMOTE_ID)
        `when`(notesApi.getNote(REMOTE_ID)).thenReturn(Observable.error(IOException("offline")))
        val activity = openNewNote("")
        await("created note") { activity.snackbarAction() != null }

        activity.callFromRichEditor("loaded")
        await("dismissed error") { activity.snackbarAction() == null }
        activity.findViewById<View>(R.id.plain_editing_fab).performClick()
        activity.callFromRichEditor("close")
        await("error") { activity.snackbarAction() != null }
        assertNull(activity.findViewById(R.id.editContent))
        `when`(notesApi.getNote(REMOTE_ID)).thenReturn(fetch)
        switchToPlainEditing(activity)

        awaitPlainEditor(activity, REMOTE_CONTENT)
    }

    @Test
    fun openedFileIsNotOfferedForPlainEditing() {
        val file = Uri.parse("content://files/file.txt")
        shadowOf(context.contentResolver).registerInputStream(file, LOCAL_CONTENT.byteInputStream())
        val activity = launch(Intent(Intent.ACTION_VIEW, file, context, EditNoteActivity::class.java))

        activity.changeMode(BaseNoteFragment.NoteFragmentListener.Mode.DIRECT_EDIT, false)

        val label = context.getString(R.string.action_back)
        await("error without switch") { activity.snackbarAction()?.text?.toString() == label }
    }

    @Test
    fun serverContentIsFetchedIfLocalTextIsUnchanged() {
        mockSuccessfulCreation()
        val note = repo.addNote(account.id, localNote().apply { remoteId = REMOTE_ID })
        repo.updateNoteMode(note.id, richMode)
        val activity = openExistingNote(note.id)
        await("load error") { activity.snackbarAction() != null }
        db.noteDao.updateStatus(note.id, DBStatus.LOCAL_FAVORITED)

        switchToPlainEditing(activity)

        awaitPlainEditor(activity, REMOTE_CONTENT)
    }

    @Test
    fun noteSyncedAfterFailedCreationOpensWithServerContent() {
        mockFailingCreation()
        val note = repo.addNote(account.id, localNote())
        repo.updateNoteMode(note.id, richMode)
        val activity = openExistingNote(note.id)
        await("load error") { activity.snackbarAction() != null }
        mockSuccessfulCreation()
        repo.updateRemoteId(note.id, REMOTE_ID)
        db.noteDao.updateStatus(note.id, DBStatus.VOID)

        switchToPlainEditing(activity)

        awaitPlainEditor(activity, REMOTE_CONTENT)
    }

    private fun mockFailingCreation() {
        val call = mockCall()
        `when`(call.execute()).thenThrow(IOException("offline"))
        `when`(notesApi.createNote(any())).thenReturn(call)
    }

    private fun mockSuccessfulCreation(content: String = LOCAL_CONTENT) {
        val call = mockCall()
        `when`(call.execute()).thenReturn(Response.success(remoteNote(content)))
        `when`(notesApi.createNote(any())).thenReturn(call)
        `when`(notesApi.getNote(REMOTE_ID)).thenReturn(Observable.just(ParsedResponse.of(remoteNote(REMOTE_CONTENT))))
    }

    private fun remoteNote(content: String) =
        Note(REMOTE_ID, Calendar.getInstance(), "Title", content, "", false, "etag-$content")

    @Suppress("UNCHECKED_CAST")
    private fun mockCall(): Call<Note> = mock(Call::class.java) as Call<Note>

    private fun localNote() = Note(null, Calendar.getInstance(), "Title", LOCAL_CONTENT, "", false, null).apply {
        status = DBStatus.LOCAL_EDITED
    }

    private fun openExistingNote(noteId: Long) = launch(
        Intent(context, EditNoteActivity::class.java)
            .putExtra(EditNoteActivity.PARAM_NOTE_ID, noteId)
            .putExtra(EditNoteActivity.PARAM_ACCOUNT_ID, account.id)
    )

    private fun openNewNote(content: String = LOCAL_CONTENT): EditNoteActivity {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(context.getString(R.string.pref_key_note_mode), richMode)
            .commit()
        return launch(
            Intent(context, EditNoteActivity::class.java).putExtra(EditNoteActivity.PARAM_CONTENT, content)
        )
    }

    private fun launch(intent: Intent): EditNoteActivity =
        Robolectric.buildActivity(EditNoteActivity::class.java, intent).also { controller = it }.setup().get()

    companion object {
        private const val ACCOUNT_NAME = "test@example.org"
        private const val SERVER_URL = "https://example.org"
        private const val REMOTE_ID = 42L
        private const val LOCAL_CONTENT = "Local text"
        private const val REMOTE_CONTENT = "Text from the rich editor"
    }
}
