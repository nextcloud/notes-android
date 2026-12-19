/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version.diff

sealed class DiffEntry {
    data class Line(val line: DiffLine) : DiffEntry()
    data class HiddenLines(val count: Int) : DiffEntry()
}
