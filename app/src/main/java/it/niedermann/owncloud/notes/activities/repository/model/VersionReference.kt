/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.repository.model

import com.owncloud.android.lib.resources.files.model.FileVersion
import it.niedermann.owncloud.notes.activities.adapter.model.VersionKind
import java.io.Serializable

data class VersionReference(
    val fileId: Long,
    val revisionId: String,
    val modifiedTimestamp: Long,
    val kind: VersionKind
) : Serializable {

    companion object {
        private const val serialVersionUID = 1L

        fun of(version: FileVersion, kind: VersionKind) =
            VersionReference(version.localId, version.fileName, version.modifiedTimestamp, kind)
    }
}
