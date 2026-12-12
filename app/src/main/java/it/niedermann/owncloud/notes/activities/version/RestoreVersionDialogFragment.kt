/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import it.niedermann.owncloud.notes.NotesApplication
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.activities.repository.model.VersionReference
import it.niedermann.owncloud.notes.branding.BrandedDialogFragment
import it.niedermann.owncloud.notes.shared.util.extensions.getSerializableArgument

class RestoreVersionDialogFragment : BrandedDialogFragment() {

    private val version: VersionReference by lazy {
        requireNotNull(arguments.getSerializableArgument(ARG_VERSION, VersionReference::class.java)) {
            "Argument $ARG_VERSION is mandatory"
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val builder = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.version_restore_dialog_title)
            .setMessage(getString(R.string.version_restore_dialog_message, version.formattedModificationDate(context)))
            .setNegativeButton(R.string.simple_cancel, null)
            .setPositiveButton(R.string.version_restore_action) { _, _ ->
                setFragmentResult(REQUEST_KEY, bundleOf(ARG_VERSION to version))
            }
        NotesApplication.brandingUtil().dialog.colorMaterialAlertDialogBackground(context, builder)
        return builder.create()
    }

    override fun applyBrand(color: Int) = Unit

    companion object {
        private val TAG = RestoreVersionDialogFragment::class.simpleName
        private const val REQUEST_KEY = "restore_version"
        private const val ARG_VERSION = "version"

        fun show(fragmentManager: FragmentManager, version: VersionReference) {
            RestoreVersionDialogFragment()
                .apply { arguments = bundleOf(ARG_VERSION to version) }
                .show(fragmentManager, TAG)
        }

        fun onConfirmed(
            fragmentManager: FragmentManager,
            lifecycleOwner: LifecycleOwner,
            onRestore: (VersionReference) -> Unit
        ) {
            fragmentManager.setFragmentResultListener(REQUEST_KEY, lifecycleOwner) { _, result ->
                result.getSerializableArgument(ARG_VERSION, VersionReference::class.java)?.let(onRestore)
            }
        }
    }
}
