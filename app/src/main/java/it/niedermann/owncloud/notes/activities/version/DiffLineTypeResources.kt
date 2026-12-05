/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.activities.version.diff.DiffLineType

@get:StringRes
val DiffLineType.marker: Int
    get() = when (this) {
        DiffLineType.UNCHANGED -> R.string.version_diff_marker_unchanged
        DiffLineType.REMOVED -> R.string.version_diff_marker_removed
        DiffLineType.ADDED -> R.string.version_diff_marker_added
    }

@get:ColorRes
val DiffLineType.backgroundColor: Int?
    get() = when (this) {
        DiffLineType.UNCHANGED -> null
        DiffLineType.REMOVED -> R.color.diff_removed_background
        DiffLineType.ADDED -> R.color.diff_added_background
    }
