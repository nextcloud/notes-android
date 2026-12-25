/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.persistence.sync

import com.google.gson.JsonParser
import it.niedermann.owncloud.notes.shared.model.Capabilities
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UserStatusCapabilityTest {

    @Test
    fun `user status is available when the server announces it`() {
        assertTrue(capabilities("""{"user_status": {"enabled": true, "supports_busy": true}}""").isUserStatusAvailable)
    }

    @Test
    fun `user status is unavailable when the server does not announce it`() {
        assertFalse(capabilities("{}").isUserStatusAvailable)
    }

    private fun capabilities(json: String): Capabilities =
        CapabilitiesDeserializer().deserialize(JsonParser.parseString("""{"capabilities": $json}"""), null, null)
}
