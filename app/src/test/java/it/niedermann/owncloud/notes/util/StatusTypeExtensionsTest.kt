/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.util

import com.owncloud.android.lib.resources.users.StatusType
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StatusTypeExtensionsTest {

    @Test
    fun `offline has no icon`() {
        assertNull(StatusType.OFFLINE.imageResource)
    }

    @Test
    fun `every other status has an icon`() {
        StatusType.entries.filter { it != StatusType.OFFLINE }.forEach { assertNotNull(it.name, it.imageResource) }
    }
}
