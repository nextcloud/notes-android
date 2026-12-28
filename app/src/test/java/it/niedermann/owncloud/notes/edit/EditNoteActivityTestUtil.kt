/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.edit

import android.os.Looper
import android.webkit.WebView
import android.widget.TextView
import it.niedermann.owncloud.notes.R
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf

private const val TIMEOUT_MILLIS = 10_000L
private const val POLL_MILLIS = 20L

fun EditNoteActivity.callFromRichEditor(function: String) {
    val webView = shadowOf(findViewById<WebView>(R.id.note_webview))
    val callbacks = webView.getJavascriptInterface("DirectEditingMobileInterface")
    callbacks.javaClass.getMethod(function).apply { isAccessible = true }.invoke(callbacks)
}

fun switchToPlainEditing(activity: EditNoteActivity) {
    val label = activity.getString(R.string.switch_to_plain_editing)
    await("error with switch to plain editing") { activity.snackbarAction()?.text?.toString() == label }
    activity.snackbarAction()?.performClick()
}

fun EditNoteActivity.snackbarAction(): TextView? =
    findViewById(com.google.android.material.R.id.snackbar_action)

fun awaitPlainEditor(activity: EditNoteActivity, expectedContent: String) {
    await("plain editor with \"$expectedContent\"") {
        activity.findViewById<TextView>(R.id.editContent)?.text?.toString() == expectedContent
    }
}

fun await(description: String, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + TIMEOUT_MILLIS
    while (!condition() && System.currentTimeMillis() < deadline) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(POLL_MILLIS)
    }
    assertTrue("Timed out waiting for $description", condition())
}
