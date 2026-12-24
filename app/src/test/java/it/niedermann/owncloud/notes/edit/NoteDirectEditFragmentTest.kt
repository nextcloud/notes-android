/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import com.nextcloud.android.sso.api.ParsedResponse
import io.reactivex.Observable
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.TestScheduler
import io.reactivex.subjects.PublishSubject
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.shared.model.DBStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mockingDetails
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteDirectEditFragmentTest : DirectEditTest() {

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

    @Test
    fun noteCreatedInPlainEditorCanReturnFromRichEditor() {
        mockSuccessfulCreation()
        val activity = openNewNote(mode = context.getString(R.string.pref_value_mode_edit))
        awaitPlainEditor(activity, LOCAL_CONTENT)
        val note = repo.getLocalModifiedNotes(account.id).single()
        repo.updateRemoteId(note.id, REMOTE_ID)
        activity.findViewById<TextView>(R.id.editContent).append("!")
        activity.changeMode(BaseNoteFragment.NoteFragmentListener.Mode.DIRECT_EDIT, false)
        await("load error") { activity.snackbarAction() != null }
        activity.callFromRichEditor("loaded")

        activity.findViewById<View>(R.id.plain_editing_fab).performClick()
        activity.callFromRichEditor("close")

        awaitPlainEditor(activity, REMOTE_CONTENT)
    }

    @Test
    fun hangingFetchShowsErrorUntilServerResponds() {
        val timeouts = TestScheduler()
        RxJavaPlugins.setComputationSchedulerHandler { timeouts }
        mockSuccessfulCreation()
        val response = PublishSubject.create<ParsedResponse<Note>>()
        `when`(notesApi.getNote(REMOTE_ID)).thenReturn(response)
        val activity = openNewNote()
        await("load error") { activity.snackbarAction() != null }
        timeouts.advanceTimeBy(9, TimeUnit.SECONDS)
        activity.callFromRichEditor("loaded")
        await("dismissed error") { activity.snackbarAction() == null }

        activity.findViewById<View>(R.id.plain_editing_fab).performClick()
        activity.callFromRichEditor("close")
        await("request") { response.hasObservers() }
        timeouts.advanceTimeBy(9, TimeUnit.SECONDS)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(activity.snackbarAction())
        timeouts.advanceTimeBy(1, TimeUnit.SECONDS)
        switchToPlainEditing(activity)
        timeouts.advanceTimeBy(10, TimeUnit.SECONDS)
        await("error") { activity.snackbarAction() != null }
        response.onNext(ParsedResponse.of(remoteNote(REMOTE_CONTENT)))
        response.onComplete()

        awaitPlainEditor(activity, REMOTE_CONTENT)
        await("dismissed error") { activity.snackbarAction() == null }
    }

    @Test
    fun repeatedSwitchDoesNotCancelHangingFetch() {
        val timeouts = TestScheduler()
        RxJavaPlugins.setComputationSchedulerHandler { timeouts }
        mockSuccessfulCreation()
        val response = PublishSubject.create<ParsedResponse<Note>>()
        `when`(notesApi.getNote(REMOTE_ID)).thenReturn(response, Observable.never())
        val activity = openNewNote()
        await("load error") { activity.snackbarAction() != null }
        switchToPlainEditing(activity)
        await("request") { response.hasObservers() }
        timeouts.advanceTimeBy(10, TimeUnit.SECONDS)
        await("error") { activity.snackbarAction() != null }

        switchToPlainEditing(activity)
        response.onError(IOException("timeout"))

        awaitPlainEditor(activity, LOCAL_CONTENT)
    }
}
