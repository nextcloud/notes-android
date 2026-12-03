/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version

import android.content.Context
import android.text.format.DateUtils
import it.niedermann.owncloud.notes.activities.repository.model.VersionReference

fun VersionReference.formattedModificationDate(context: Context): String =
    DateUtils.formatDateTime(
        context,
        modifiedTimestamp,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME
    )
