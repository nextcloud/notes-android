/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version

import it.niedermann.owncloud.notes.activities.version.diff.DiffEntry

sealed class VersionScreenState {
    data object Loading : VersionScreenState()
    data object NotFound : VersionScreenState()
    data object Failed : VersionScreenState()
    data class Loaded(
        val noteTitle: String?,
        val versionText: String,
        val changes: List<DiffEntry>,
        val viewMode: VersionViewMode
    ) : VersionScreenState()
}
