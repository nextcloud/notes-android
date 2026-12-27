/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.persistence.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Suppress("ClassName", "Detekt.ClassNaming", "Detekt.MagicNumber")
class Migration_30_31 : Migration(30, 31) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Account ADD COLUMN userStatusAvailable INTEGER NOT NULL DEFAULT 1")
        // remove capabilities etag to force refresh
        db.execSQL("UPDATE Account SET capabilitiesETag = NULL")
    }
}
