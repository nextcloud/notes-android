/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nextcloud.android.sso.helper.SingleAccountHelper
import it.niedermann.owncloud.notes.activities.adapter.model.VersionKind
import it.niedermann.owncloud.notes.activities.repository.VersionsRepository
import it.niedermann.owncloud.notes.activities.repository.model.VersionContentResult
import it.niedermann.owncloud.notes.activities.repository.model.VersionReference
import it.niedermann.owncloud.notes.activities.version.diff.DiffEntry
import it.niedermann.owncloud.notes.activities.version.diff.LineDiff
import it.niedermann.owncloud.notes.persistence.NotesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class VersionViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow<VersionScreenState>(VersionScreenState.Loading)
    val state: StateFlow<VersionScreenState> = _state.asStateFlow()

    private var loadJob: Job? = null

    fun load(version: VersionReference, noteId: Long) {
        if (loadJob != null) return
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            _state.value = try {
                fetchState(version, noteId)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to load version: $e")
                VersionScreenState.Failed
            }
        }
    }

    fun retry(version: VersionReference, noteId: Long) {
        loadJob = null
        _state.value = VersionScreenState.Loading
        load(version, noteId)
    }

    fun selectViewMode(viewMode: VersionViewMode) {
        _state.update { state ->
            if (state is VersionScreenState.Loaded) state.copy(viewMode = viewMode) else state
        }
    }

    private fun fetchState(version: VersionReference, noteId: Long): VersionScreenState {
        val context = getApplication<Application>()
        val note = NotesRepository.getInstance(context).getNoteById(noteId)
        val currentText = note?.content.orEmpty()
        if (version.kind == VersionKind.CURRENT) {
            return VersionScreenState.Loaded(note?.title, currentText, emptyList(), VersionViewMode.FULL_TEXT)
        }

        val ssoAccount = SingleAccountHelper.getCurrentSingleSignOnAccount(context)
        return when (val result = VersionsRepository(context, ssoAccount).fetchVersionContent(version)) {
            is VersionContentResult.Success -> VersionScreenState.Loaded(
                note?.title,
                result.content,
                computeChanges(result.content, currentText),
                VersionViewMode.CHANGES
            )
            VersionContentResult.NotFound -> VersionScreenState.NotFound
            VersionContentResult.Failed -> VersionScreenState.Failed
        }
    }

    private fun computeChanges(versionText: String, currentText: String): List<DiffEntry> {
        val lines = LineDiff.compute(versionText, currentText)
        if (lines.none { it.isChange }) return emptyList()
        return LineDiff.collapseUnchanged(lines, CONTEXT_LINE_COUNT)
    }

    companion object {
        private val TAG = VersionViewModel::class.simpleName
        private const val CONTEXT_LINE_COUNT = 3
    }
}
