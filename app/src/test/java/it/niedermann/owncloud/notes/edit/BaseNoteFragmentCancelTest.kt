/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.widget.ScrollView
import androidx.fragment.app.FragmentActivity
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.edit.BaseNoteFragment.NoteFragmentListener
import it.niedermann.owncloud.notes.persistence.NotesRepository
import it.niedermann.owncloud.notes.persistence.entity.Account
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.shared.model.DBStatus
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.ArgumentMatchers.eq
import org.mockito.ArgumentMatchers.isNull
import org.mockito.MockedStatic
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.never
import org.mockito.Mockito.timeout
import org.mockito.Mockito.verify
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenuItem
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BaseNoteFragmentCancelTest {

    private lateinit var repo: NotesRepository
    private lateinit var account: Account
    private lateinit var repositoryProvider: MockedStatic<NotesRepository>
    private lateinit var controller: ActivityController<HostActivity>
    private lateinit var fragment: EditableNoteFragment

    @Before
    fun setUp() {
        repo = mock(NotesRepository::class.java)
        account = mock(Account::class.java)
        repositoryProvider = mockStatic(NotesRepository::class.java)
        repositoryProvider.`when`<NotesRepository> { NotesRepository.getInstance(any()) }.thenReturn(repo)

        controller = Robolectric.buildActivity(HostActivity::class.java).setup()
        fragment = EditableNoteFragment()
        controller.get().supportFragmentManager.beginTransaction().add(fragment, null).commitNow()
        setPrivateField("localAccount", account)
    }

    @After
    fun tearDown() {
        repositoryProvider.close()
    }

    @Test
    fun cancelOnExistingNote_restoresOriginalAndDoesNotSaveUnsavedEditOnPause() {
        val original = note(ORIGINAL_CONTENT)
        fragment.note = original
        setPrivateField("originalNote", original)
        fragment.editorContent = EDITED_CONTENT

        fragment.onOptionsItemSelected(RoboMenuItem(R.id.menu_cancel))
        controller.pause()

        verify(repo, timeout(REVERT_TIMEOUT_MILLIS)).updateNoteAndSync(account, original, null, null, null)
        verify(repo, never()).updateNoteAndSync(any(), any(), eq(EDITED_CONTENT), any(), any())
    }

    @Test
    fun cancelOnNewNote_deletesItAndDoesNotResurrectItOnPause() {
        fragment.note = note(ORIGINAL_CONTENT)
        fragment.editorContent = EDITED_CONTENT

        fragment.onOptionsItemSelected(RoboMenuItem(R.id.menu_cancel))
        controller.pause()

        verify(repo, timeout(REVERT_TIMEOUT_MILLIS)).deleteNoteAndSync(account, NOTE_ID)
        verify(repo, never()).updateNoteAndSync(any(), any(), eq(EDITED_CONTENT), any(), any())
    }

    @Test
    fun pauseWithoutCancel_stillSavesUnsavedEdit() {
        val original = note(ORIGINAL_CONTENT)
        fragment.note = original
        setPrivateField("originalNote", original)
        fragment.editorContent = EDITED_CONTENT

        controller.pause()

        verify(repo).updateNoteAndSync(eq(account), eq(original), eq(EDITED_CONTENT), isNull(), isNull())
        verify(repo, never()).deleteNoteAndSync(any(), anyLong())
    }

    @Test
    fun resumeAfterCancel_savesNewEditsAgain() {
        val original = note(ORIGINAL_CONTENT)
        fragment.note = original
        setPrivateField("originalNote", original)
        fragment.editorContent = EDITED_CONTENT

        fragment.onOptionsItemSelected(RoboMenuItem(R.id.menu_cancel))
        controller.pause()
        controller.resume()
        fragment.editorContent = EDITED_AFTER_RETURN_CONTENT
        controller.pause()

        verify(repo).updateNoteAndSync(eq(account), eq(original), eq(EDITED_AFTER_RETURN_CONTENT), isNull(), isNull())
    }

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

    private fun setPrivateField(name: String, value: Any?) {
        BaseNoteFragment::class.java.getDeclaredField(name).apply {
            isAccessible = true
            set(fragment, value)
        }
    }

    class HostActivity :
        FragmentActivity(),
        NoteFragmentListener {
        override fun close() = Unit

        override fun onNoteUpdated(note: Note?) = Unit

        override fun changeMode(mode: NoteFragmentListener.Mode, reloadNote: Boolean) = Unit
    }

    class EditableNoteFragment : BaseNoteFragment() {
        var editorContent = ""

        override fun getScrollView(): ScrollView? = null

        override fun scrollToY(scrollY: Int) = Unit

        override fun getContent(): String = editorContent

        override fun applyBrand(color: Int) = Unit
    }

    private companion object {
        const val NOTE_ID = 1L
        const val REMOTE_ID = 1001L
        const val ACCOUNT_ID = 1L
        const val TITLE = "Title"
        const val ORIGINAL_CONTENT = "original content"
        const val EDITED_CONTENT = "edited content"
        const val EDITED_AFTER_RETURN_CONTENT = "edited after return"
        const val REVERT_TIMEOUT_MILLIS = 2_000L
    }
}
