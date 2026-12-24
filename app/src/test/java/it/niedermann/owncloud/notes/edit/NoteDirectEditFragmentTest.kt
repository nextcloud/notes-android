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
import android.os.Looper
import android.view.View
import android.webkit.WebView
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.util.concurrent.MoreExecutors
import com.nextcloud.android.sso.api.ParsedResponse
import com.nextcloud.android.sso.helper.SingleAccountHelper
import com.nextcloud.android.sso.model.SingleSignOnAccount
import io.reactivex.Observable
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.TestScheduler
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.persistence.ApiProvider
import it.niedermann.owncloud.notes.persistence.NotesDatabase
import it.niedermann.owncloud.notes.persistence.NotesRepository
import it.niedermann.owncloud.notes.persistence.NotesTestingUtil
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
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteDirectEditFragmentTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notesApi = mock(NotesAPI::class.java)
    private lateinit var db: NotesDatabase
    private lateinit var repo: NotesRepository
    private lateinit var account: Account
    private var controller: ActivityController<EditNoteActivity>? = null

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, NotesDatabase::class.java).allowMainThreadQueries().build()
        repo = createRepository()
        setStaticField(NotesRepository::class.java, "instance", repo)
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
        setStaticField(NotesRepository::class.java, "instance", null)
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
    fun switchToPlainEditorHasToWaitForRunningCreation() {
        val timeouts = TestScheduler()
        RxJavaPlugins.setComputationSchedulerHandler { timeouts }
        val serverResponds = CountDownLatch(1)
        val call = mockCall()
        `when`(call.execute()).thenAnswer {
            serverResponds.await()
            throw IOException("timeout")
        }
        `when`(notesApi.createNote(any())).thenReturn(call)
        val activity = openNewNote()
        await("creation request") { mockingDetails(call).invocations.isNotEmpty() }

        timeouts.advanceTimeBy(1, TimeUnit.MINUTES)
        switchToPlainEditing(activity)
        await("dismissed error") { activity.snackbarAction() == null }
        assertNull(activity.findViewById(R.id.editContent))
        serverResponds.countDown()
        switchToPlainEditing(activity)

        awaitPlainEditor(activity, LOCAL_CONTENT)
    }

    @Test
    fun existingNoteOpensInPlainEditorAfterFailedCreation() {
        mockFailingCreation()
        val note = repo.addNote(account.id, localNote())
        repo.updateNoteMode(note.id, context.getString(R.string.pref_value_mode_direct_edit))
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
        await("created note") { activity.intent.hasExtra(EditNoteActivity.PARAM_NOTE_ID) }

        activity.callFromRichEditor("loaded")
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

    private fun EditNoteActivity.callFromRichEditor(function: String) {
        val webView = shadowOf(findViewById<WebView>(R.id.note_webview))
        val callbacks = webView.getJavascriptInterface("DirectEditingMobileInterface")
        callbacks.javaClass.getMethod(function).apply { isAccessible = true }.invoke(callbacks)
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
            .putString(
                context.getString(R.string.pref_key_note_mode),
                context.getString(R.string.pref_value_mode_direct_edit)
            )
            .commit()
        return launch(
            Intent(context, EditNoteActivity::class.java).putExtra(EditNoteActivity.PARAM_CONTENT, content)
        )
    }

    private fun launch(intent: Intent): EditNoteActivity =
        Robolectric.buildActivity(EditNoteActivity::class.java, intent).also { controller = it }.setup().get()

    private fun switchToPlainEditing(activity: EditNoteActivity) {
        val label = context.getString(R.string.switch_to_plain_editing)
        await("error with switch to plain editing") { activity.snackbarAction()?.text?.toString() == label }
        activity.snackbarAction()?.performClick()
    }

    private fun EditNoteActivity.snackbarAction(): TextView? =
        findViewById(com.google.android.material.R.id.snackbar_action)

    private fun awaitPlainEditor(activity: EditNoteActivity, expectedContent: String) {
        await("plain editor with \"$expectedContent\"") {
            activity.findViewById<TextView>(R.id.editContent)?.text?.toString() == expectedContent
        }
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MILLIS
        while (!condition() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(POLL_MILLIS)
        }
        assertTrue("Timed out waiting for $description", condition())
    }

    private fun createRepository(): NotesRepository {
        val executor = MoreExecutors.newDirectExecutorService()
        val inactiveSyncExecutor = mock(ExecutorService::class.java)
        return NotesRepository::class.java.getDeclaredConstructor(
            Context::class.java,
            NotesDatabase::class.java,
            ExecutorService::class.java,
            ExecutorService::class.java,
            ExecutorService::class.java,
            ApiProvider::class.java
        ).apply { isAccessible = true }
            .newInstance(context, db, executor, inactiveSyncExecutor, executor, ApiProvider.getInstance())
    }

    @Suppress("UNCHECKED_CAST")
    private fun notesApiCache(): MutableMap<String, NotesAPI> =
        ApiProvider::class.java.getDeclaredField("API_CACHE_NOTES")
            .apply { isAccessible = true }
            .get(null) as MutableMap<String, NotesAPI>

    private fun setStaticField(type: Class<*>, name: String, value: Any?) {
        type.getDeclaredField(name).apply { isAccessible = true }.set(null, value)
    }

    companion object {
        private const val ACCOUNT_NAME = "test@example.org"
        private const val SERVER_URL = "https://example.org"
        private const val REMOTE_ID = 42L
        private const val LOCAL_CONTENT = "Local text"
        private const val REMOTE_CONTENT = "Text from the rich editor"
        private const val TIMEOUT_MILLIS = 10_000L
        private const val POLL_MILLIS = 20L
    }
}
