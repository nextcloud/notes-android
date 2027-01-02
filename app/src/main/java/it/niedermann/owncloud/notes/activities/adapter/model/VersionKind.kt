/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.adapter.model

import androidx.annotation.StringRes
import it.niedermann.owncloud.notes.R

enum class VersionKind(@param:StringRes val title: Int) {
    CURRENT(R.string.version_current),
    INITIAL(R.string.version_initial),
    INTERMEDIATE(R.string.new_version_was_created)
}
