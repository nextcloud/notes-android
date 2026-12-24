/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.preference.PreferenceManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.util.concurrent.MoreExecutors
import com.nextcloud.android.sso.helper.SingleAccountHelper
import com.nextcloud.android.sso.model.SingleSignOnAccount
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import retrofit2.Call
import retrofit2.Response
import java.util.Calendar
import java.util.concurrent.ExecutorService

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
    }

    @Test
    fun newNoteIsNotPushedAgainAfterSuccessfulCreation() {
        mockSuccessfulCreation()
        openNewNote()

        await("synchronized note") { repo.getNoteByRemoteId(REMOTE_ID)?.status == DBStatus.VOID }
    }

    private fun mockSuccessfulCreation() {
        val createdNote = Note(REMOTE_ID, Calendar.getInstance(), "Title", LOCAL_CONTENT, "", false, "etag")
        val call = mockCall()
        `when`(call.execute()).thenReturn(Response.success(createdNote))
        `when`(notesApi.createNote(any())).thenReturn(call)
    }

    @Suppress("UNCHECKED_CAST")
    private fun mockCall(): Call<Note> = mock(Call::class.java) as Call<Note>

    private fun openNewNote(): EditNoteActivity {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(
                context.getString(R.string.pref_key_note_mode),
                context.getString(R.string.pref_value_mode_direct_edit)
            )
            .commit()
        return launch(
            Intent(context, EditNoteActivity::class.java).putExtra(EditNoteActivity.PARAM_CONTENT, LOCAL_CONTENT)
        )
    }

    private fun launch(intent: Intent): EditNoteActivity =
        Robolectric.buildActivity(EditNoteActivity::class.java, intent).also { controller = it }.setup().get()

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
        private const val TIMEOUT_MILLIS = 10_000L
        private const val POLL_MILLIS = 20L
    }
}
