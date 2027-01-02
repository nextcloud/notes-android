/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan
import androidx.annotation.Px
import androidx.core.content.ContextCompat
import androidx.core.text.inSpans
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.activities.version.diff.DiffEntry
import it.niedermann.owncloud.notes.activities.version.diff.DiffLine

class DiffTextFormatter(private val context: Context, @param:Px private val horizontalPadding: Int) {

    private val hiddenLinesColor = ContextCompat.getColor(context, R.color.secondary_text_color)

    fun format(entries: List<DiffEntry>): CharSequence {
        val builder = SpannableStringBuilder()
        entries.forEach { entry ->
            when (entry) {
                is DiffEntry.Line -> builder.appendLine(entry.line)
                is DiffEntry.HiddenLines -> builder.appendHiddenLines(entry.count)
            }
        }
        return builder.removeSuffix(LINE_SEPARATOR)
    }

    private fun SpannableStringBuilder.appendLine(line: DiffLine) {
        val start = length
        inSpans(TypefaceSpan(MONOSPACE)) { append(context.getString(line.type.marker)) }
        append(line.text).append(LINE_SEPARATOR)
        line.type.backgroundColor?.let {
            val span = FullWidthBackgroundSpan(ContextCompat.getColor(context, it), horizontalPadding)
            setSpan(span, start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun SpannableStringBuilder.appendHiddenLines(count: Int) {
        val text = context.resources.getQuantityString(R.plurals.version_diff_hidden_lines, count, count)
        inSpans(ForegroundColorSpan(hiddenLinesColor)) { append(text) }
        append(LINE_SEPARATOR)
    }

    companion object {
        private const val MONOSPACE = "monospace"
        private const val LINE_SEPARATOR = "\n"
    }
}
