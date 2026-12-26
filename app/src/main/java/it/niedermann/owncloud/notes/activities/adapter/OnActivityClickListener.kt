/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Daniele Verducci <daniele.verducci@nextcloud.com>
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.adapter

import it.niedermann.owncloud.notes.activities.repository.model.VersionReference

interface OnActivityClickListener {
    fun onVersionItemClick(version: VersionReference)
    fun onVersionRestoreClick(version: VersionReference)
    fun lastActivityReached()
}