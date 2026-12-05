/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version.diff

data class DiffLine(val type: DiffLineType, val text: String) {
    val isChange: Boolean
        get() = type != DiffLineType.UNCHANGED
}
