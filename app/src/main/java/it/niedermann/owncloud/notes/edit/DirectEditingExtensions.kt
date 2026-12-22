/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.content.Context
import androidx.preference.PreferenceManager
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.persistence.entity.Account

fun Account?.isDirectEditingEnabled(context: Context): Boolean {
    if (this == null || !isDirectEditingAvailable) return false

    return PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        .getBoolean(context.getString(R.string.pref_key_enable_direct_edit), true)
}
