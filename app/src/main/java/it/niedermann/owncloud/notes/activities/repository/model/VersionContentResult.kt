/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.repository.model

sealed class VersionContentResult {

    data class Success(val content: String) : VersionContentResult()
    data object NotFound : VersionContentResult()
    data object Failed : VersionContentResult()

}
