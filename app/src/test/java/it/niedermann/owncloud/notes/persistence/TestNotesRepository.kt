/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.persistence

import android.content.Context
import com.google.common.util.concurrent.MoreExecutors
import it.niedermann.owncloud.notes.persistence.sync.NotesAPI
import org.mockito.Mockito.mock
import java.util.concurrent.ExecutorService

fun createRepositoryWithoutSync(context: Context, db: NotesDatabase): NotesRepository {
    val executor = MoreExecutors.newDirectExecutorService()
    val inactiveSyncExecutor = mock(ExecutorService::class.java)
    return NotesRepository::class.java.getDeclaredConstructor(
        Context::class.java,
        NotesDatabase::class.java,
        ExecutorService::class.java,
        ExecutorService::class.java,
        ExecutorService::class.java,
        ApiProvider::class.java
    ).apply { isAccessible = true }
        .newInstance(context, db, executor, inactiveSyncExecutor, executor, ApiProvider.getInstance())
}

fun replaceRepositoryInstance(repo: NotesRepository?) {
    NotesRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
}

@Suppress("UNCHECKED_CAST")
fun notesApiCache(): MutableMap<String, NotesAPI> =
    ApiProvider::class.java.getDeclaredField("API_CACHE_NOTES")
        .apply { isAccessible = true }
        .get(null) as MutableMap<String, NotesAPI>
