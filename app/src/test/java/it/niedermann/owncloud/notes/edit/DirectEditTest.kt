/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.content.Context
import android.content.Intent
import androidx.preference.PreferenceManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.nextcloud.android.sso.api.ParsedResponse
import com.nextcloud.android.sso.helper.SingleAccountHelper
import com.nextcloud.android.sso.model.SingleSignOnAccount
import io.reactivex.Observable
import io.reactivex.plugins.RxJavaPlugins
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.persistence.NotesDatabase
import it.niedermann.owncloud.notes.persistence.NotesRepository
import it.niedermann.owncloud.notes.persistence.NotesTestingUtil
import it.niedermann.owncloud.notes.persistence.createRepositoryWithoutSync
import it.niedermann.owncloud.notes.persistence.entity.Account
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.persistence.notesApiCache
import it.niedermann.owncloud.notes.persistence.replaceRepositoryInstance
import it.niedermann.owncloud.notes.persistence.sync.NotesAPI
import it.niedermann.owncloud.notes.shared.model.Capabilities
import it.niedermann.owncloud.notes.shared.model.DBStatus
import org.junit.After
import org.junit.Before
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import retrofit2.Call
import retrofit2.Response
import java.io.IOException
import java.util.Calendar

abstract class DirectEditTest {

    protected val context: Context = ApplicationProvider.getApplicationContext()
    protected val richMode = context.getString(R.string.pref_value_mode_direct_edit)
    protected val notesApi = mock(NotesAPI::class.java)
    protected lateinit var db: NotesDatabase
    protected lateinit var repo: NotesRepository
    protected lateinit var account: Account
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

    protected fun mockFailingCreation() {
        val call = mockCall()
        `when`(call.execute()).thenThrow(IOException("offline"))
        `when`(notesApi.createNote(any())).thenReturn(call)
    }

    protected fun mockSuccessfulCreation(content: String = LOCAL_CONTENT) {
        val call = mockCall()
        `when`(call.execute()).thenReturn(Response.success(remoteNote(content)))
        `when`(notesApi.createNote(any())).thenReturn(call)
        `when`(notesApi.getNote(REMOTE_ID)).thenReturn(Observable.just(ParsedResponse.of(remoteNote(REMOTE_CONTENT))))
    }

    protected fun remoteNote(content: String) =
        Note(REMOTE_ID, Calendar.getInstance(), "Title", content, "", false, "etag-$content")

    @Suppress("UNCHECKED_CAST")
    protected fun mockCall(): Call<Note> = mock(Call::class.java) as Call<Note>

    protected fun localNote() = Note(null, Calendar.getInstance(), "Title", LOCAL_CONTENT, "", false, null).apply {
        status = DBStatus.LOCAL_EDITED
    }

    protected fun openExistingNote(noteId: Long) = launch(
        Intent(context, EditNoteActivity::class.java)
            .putExtra(EditNoteActivity.PARAM_NOTE_ID, noteId)
            .putExtra(EditNoteActivity.PARAM_ACCOUNT_ID, account.id)
    )

    protected fun openNewNote(content: String = LOCAL_CONTENT, mode: String = richMode): EditNoteActivity {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(context.getString(R.string.pref_key_note_mode), mode)
            .commit()
        return launch(
            Intent(context, EditNoteActivity::class.java).putExtra(EditNoteActivity.PARAM_CONTENT, content)
        )
    }

    protected fun launch(intent: Intent): EditNoteActivity =
        Robolectric.buildActivity(EditNoteActivity::class.java, intent).also { controller = it }.setup().get()

    companion object {
        const val ACCOUNT_NAME = "test@example.org"
        const val SERVER_URL = "https://example.org"
        const val REMOTE_ID = 42L
        const val LOCAL_CONTENT = "Local text"
        const val REMOTE_CONTENT = "Text from the rich editor"
    }
}
