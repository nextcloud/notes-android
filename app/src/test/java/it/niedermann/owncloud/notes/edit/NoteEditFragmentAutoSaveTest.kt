/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.os.Bundle
import android.os.Looper
import android.widget.EditText
import androidx.fragment.app.FragmentActivity
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.edit.BaseNoteFragment.NoteFragmentListener
import it.niedermann.owncloud.notes.persistence.NotesRepository
import it.niedermann.owncloud.notes.persistence.entity.Account
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.shared.model.DBStatus
import it.niedermann.owncloud.notes.shared.model.ISyncCallback
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.ArgumentMatchers.isNull
import org.mockito.MockedStatic
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteEditFragmentAutoSaveTest {

    private lateinit var repo: NotesRepository
    private lateinit var account: Account
    private lateinit var repositoryProvider: MockedStatic<NotesRepository>
    private lateinit var fragment: NoteEditFragment
    private lateinit var editor: EditText

    @Before
    fun setUp() {
        repo = mock(NotesRepository::class.java)
        account = mock(Account::class.java)
        repositoryProvider = mockStatic(NotesRepository::class.java)
        repositoryProvider.`when`<NotesRepository> { NotesRepository.getInstance(any()) }.thenReturn(repo)
        `when`(repo.updateNoteAndSync(any(), any(), anyString(), isNull(), any())).thenAnswer { invocation ->
            invocation.getArgument<ISyncCallback?>(CALLBACK_ARGUMENT)?.onFinish()
            note(invocation.getArgument(CONTENT_ARGUMENT))
        }

        val activity = Robolectric.buildActivity(HostActivity::class.java).setup().get()
        fragment = NoteEditFragment()
        activity.supportFragmentManager.beginTransaction().add(android.R.id.content, fragment).commitNow()
        editor = fragment.requireView().findViewById(R.id.editContent)
        BaseNoteFragment::class.java.getDeclaredField("localAccount").apply {
            isAccessible = true
            set(fragment, account)
        }
    }

    @After
    fun tearDown() {
        repositoryProvider.close()
    }

    @Test
    fun editsAfterLoadingAreAutoSavedWhileTheEditorStaysOpen() {
        val loaded = note(LOADED_CONTENT)
        fragment.note = loaded
        fragment.onNoteLoaded(loaded)
        awaitEditorText(LOADED_CONTENT)
        idleFor(PAST_AUTO_SAVE_DELAY)

        editor.append(FIRST_INPUT)
        idleFor(PAST_AUTO_SAVE_DELAY)
        editor.append(SECOND_INPUT)
        idleFor(PAST_AUTO_SAVE_DELAY)

        verify(repo).updateNoteAndSync(eq(account), any(), eq(LOADED_CONTENT + FIRST_INPUT), isNull(), any())
        verify(repo).updateNoteAndSync(
            eq(account),
            any(),
            eq(LOADED_CONTENT + FIRST_INPUT + SECOND_INPUT),
            isNull(),
            any()
        )
    }

    @Test
    fun saveWithoutChangesCompletesTheCallback() {
        fragment.note = note(LOADED_CONTENT)
        editor.setText(LOADED_CONTENT)
        val callback = mock(ISyncCallback::class.java)

        fragment.saveNote(callback)

        verify(callback).onFinish()
    }

    @Test
    fun saveOfOnlyANewScrollPositionCompletesTheCallback() {
        fragment.note = note(LOADED_CONTENT).apply { scrollY = SCROLL_Y }
        editor.setText(LOADED_CONTENT)
        val callback = mock(ISyncCallback::class.java)

        fragment.saveNote(callback)

        verify(repo).updateScrollY(NOTE_ID, SCROLL_Y)
        verify(callback).onFinish()
    }

    private fun awaitEditorText(expected: String) {
        val deadline = System.currentTimeMillis() + LOAD_TIMEOUT_MILLIS
        while (editor.text.toString() != expected) {
            check(System.currentTimeMillis() < deadline) { "Editor did not show the loaded note" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(POLL_INTERVAL_MILLIS)
        }
    }

    private fun idleFor(duration: Duration) = shadowOf(Looper.getMainLooper()).idleFor(duration)

    private fun note(content: String) = Note(
        NOTE_ID,
        REMOTE_ID,
        Calendar.getInstance(),
        TITLE,
        content,
        "",
        false,
        null,
        DBStatus.VOID,
        ACCOUNT_ID,
        "",
        0
    )

    class HostActivity :
        FragmentActivity(),
        NoteFragmentListener {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.AppTheme)
            super.onCreate(savedInstanceState)
        }

        override fun close() = Unit

        override fun onNoteUpdated(note: Note?) = Unit

        override fun changeMode(mode: NoteFragmentListener.Mode, reloadNote: Boolean) = Unit
    }

    private companion object {
        const val NOTE_ID = 1L
        const val REMOTE_ID = 1001L
        const val ACCOUNT_ID = 1L
        const val SCROLL_Y = 120
        const val TITLE = "Title"
        const val LOADED_CONTENT = "loaded content"
        const val FIRST_INPUT = " first"
        const val SECOND_INPUT = " second"
        const val CONTENT_ARGUMENT = 2
        const val CALLBACK_ARGUMENT = 4
        const val LOAD_TIMEOUT_MILLIS = 5_000L
        const val POLL_INTERVAL_MILLIS = 10L
        val PAST_AUTO_SAVE_DELAY: Duration = Duration.ofMillis(2_500)
    }
}
