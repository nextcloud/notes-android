/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Daniele Verducci <daniele.verducci@nextcloud.com>
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.adapter.viewholder

import android.view.View
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.bumptech.glide.Glide
import com.nextcloud.android.common.core.utils.DateFormatter
import com.nextcloud.android.common.ui.theme.utils.ColorRole
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.activities.adapter.model.ActivityListItem
import it.niedermann.owncloud.notes.activities.adapter.OnActivityClickListener
import it.niedermann.owncloud.notes.branding.BrandedViewHolder
import it.niedermann.owncloud.notes.branding.BrandingUtil
import it.niedermann.owncloud.notes.databinding.ActivityListItemBinding
import java.util.Calendar


class ActivityViewHolder(
    val binding: ActivityListItemBinding,
    val dateFormatter: DateFormatter,
    val calendar: Calendar
) : BrandedViewHolder(binding.root) {

    fun bind(item: ActivityListItem, listener: OnActivityClickListener) {
        bindDateTime(item)
        bindSubject(item)
        bindMessage(item)
        bindIcon(item)
        bindActionIcon(item)
        bindClickListeners(item, listener)
    }

    private fun bindClickListeners(item: ActivityListItem, listener: OnActivityClickListener) {
        if (item !is ActivityListItem.FileVersionItem) {
            binding.root.setOnClickListener(null)
            binding.root.isClickable = false
            return
        }
        binding.root.setOnClickListener { listener.onVersionItemClick(item.toReference()) }
        binding.actionIcon.setOnClickListener { listener.onVersionRestoreClick(item.toReference()) }
        ViewCompat.replaceAccessibilityAction(
            binding.root,
            AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
            binding.root.context.getString(R.string.version_show),
            null
        )
    }

    private fun bindDateTime(activity: ActivityListItem) {
        binding.datetime.apply {
            visibility = View.VISIBLE
            text = activity.getExplicitDateTime() ?: dateFormatter.getConditionallyRelativeFormattedTimeSpan(
                calendar.apply {
                    timeInMillis = activity.getTimestamp()
                }
            )
        }
    }

    private fun bindSubject(activity: ActivityListItem) {
        binding.subject.text = activity.getTitle()
    }

    private fun bindMessage(activity: ActivityListItem) {
        binding.message.apply {
            when {
                activity.getMessage().isNullOrEmpty() -> visibility = View.GONE
                else -> {
                    visibility = View.VISIBLE
                    text = activity.getMessage()
                }
            }
        }
    }

    private fun bindIcon(activity: ActivityListItem) {
        val iconUrl = activity.getIconUrl()
        if (iconUrl.isNullOrEmpty()) {
            binding.icon.setImageResource(R.drawable.ic_activity)
            return
        }

        Glide
            .with(binding.icon.context)
            .load(iconUrl.toUri())
            .placeholder( R.drawable.ic_activity)
            .error(R.drawable.ic_activity)
            .into(binding.icon)
    }

    private fun bindActionIcon(activity: ActivityListItem) {
        binding.actionIcon.visibility =
            if (activity.canBeRestored()) View.VISIBLE
            else View.GONE
    }

    override fun applyBrand(color: Int) {
        val util = BrandingUtil.of(color, binding.root.context)
        util.platform.colorViewBackground(binding.root)
        util.platform.colorImageView(binding.icon, ColorRole.ON_SURFACE_VARIANT)
        util.platform.colorImageView(binding.actionIcon, ColorRole.ON_SURFACE_VARIANT)
    }

}