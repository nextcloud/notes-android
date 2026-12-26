/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version

import android.graphics.Canvas
import android.graphics.Paint
import android.text.style.LineBackgroundSpan
import androidx.annotation.ColorInt
import androidx.annotation.Px

class FullWidthBackgroundSpan(
    @param:ColorInt private val color: Int,
    @param:Px private val horizontalPadding: Int
) : LineBackgroundSpan {

    override fun drawBackground(
        canvas: Canvas,
        paint: Paint,
        left: Int,
        right: Int,
        top: Int,
        baseline: Int,
        bottom: Int,
        text: CharSequence,
        start: Int,
        end: Int,
        lineNumber: Int
    ) {
        val textColor = paint.color
        paint.color = color
        canvas.drawRect(
            (left - horizontalPadding).toFloat(),
            top.toFloat(),
            (right + horizontalPadding).toFloat(),
            bottom.toFloat(),
            paint
        )
        paint.color = textColor
    }
}
