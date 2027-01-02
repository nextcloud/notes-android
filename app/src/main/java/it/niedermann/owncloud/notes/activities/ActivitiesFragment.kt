/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Daniele Verducci <daniele.verducci@nextcloud.com>
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.nextcloud.android.sso.helper.SingleAccountHelper
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.activities.adapter.ActivityListAdapter
import it.niedermann.owncloud.notes.activities.adapter.OnActivityClickListener
import it.niedermann.owncloud.notes.activities.repository.ActivitiesRepository
import it.niedermann.owncloud.notes.activities.repository.model.RestoreVersionsResult
import it.niedermann.owncloud.notes.activities.repository.model.VersionReference
import it.niedermann.owncloud.notes.activities.repository.VersionsRepository
import it.niedermann.owncloud.notes.activities.version.VersionActivity
import it.niedermann.owncloud.notes.activities.version.RestoreVersionDialogFragment
import it.niedermann.owncloud.notes.branding.BrandedFragment
import it.niedermann.owncloud.notes.branding.BrandedSnackbar
import it.niedermann.owncloud.notes.branding.BrandingUtil
import it.niedermann.owncloud.notes.databinding.FragmentActivitiesBinding
import it.niedermann.owncloud.notes.persistence.NotesRepository
import it.niedermann.owncloud.notes.persistence.entity.Account
import it.niedermann.owncloud.notes.persistence.entity.Note
import it.niedermann.owncloud.notes.shared.util.extensions.getSerializableArgument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ActivitiesFragment : BrandedFragment(), OnActivityClickListener, ActivitiesDataProvider.OnPageFetchedListener {

    lateinit var binding : FragmentActivitiesBinding
    private lateinit var note: Note
    private lateinit var account: Account
    private lateinit var adapter: ActivityListAdapter

    private lateinit var activityDataProvider: ActivitiesDataProvider

    private val versionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult(), ::onVersionScreenResult)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        adapter = ActivityListAdapter(requireContext(), this)
        binding = FragmentActivitiesBinding.inflate(inflater, container, false)

        initializeArguments()
        initializeList()
        RestoreVersionDialogFragment.onConfirmed(childFragmentManager, this, ::restoreVersion)

        return binding.root
    }

    private fun initializeArguments() {
        val bundler = arguments
        note = bundler.getSerializableArgument(ARG_NOTE, Note::class.java)
            ?: throw IllegalArgumentException("Argument $ARG_NOTE is mandatory")
        account = bundler.getSerializableArgument(ARG_ACCOUNT, Account::class.java)
            ?: throw IllegalArgumentException("Argument $ARG_ACCOUNT is mandatory")
    }

    private fun initializeList() {
        val id = note.remoteId
        if (id == null) {
            Log.e(TAG, "Unable to load list: note has no remoteId")
            return
        }

        activityDataProvider = ActivitiesDataProvider(
            requireContext(),
            lifecycleScope,
            id,
            this
        )
        binding.list.adapter = adapter
        binding.swipeContainingList.setOnRefreshListener {
            // Reload list
            activityDataProvider.reset()
            activityDataProvider.fetchFirstPage()
        }

        activityDataProvider.fetchFirstPage()
    }

    override fun applyBrand(color: Int) {
        adapter.applyBrand(color)
        val util = BrandingUtil.of(color, requireContext())
        util.platform.colorViewBackground(binding.getRoot())
        util.androidx.themeSwipeRefreshLayout(binding.swipeContainingList)
    }

    override fun onVersionItemClick(version: VersionReference) {
        versionLauncher.launch(VersionActivity.createIntent(requireContext(), note, version))
    }

    override fun onVersionRestoreClick(version: VersionReference) {
        RestoreVersionDialogFragment.show(childFragmentManager, version)
    }

    private fun onVersionScreenResult(result: ActivityResult) {
        if (result.resultCode != android.app.Activity.RESULT_OK) return
        val version = result.data?.let {
            IntentCompat.getSerializableExtra(it, VersionActivity.EXTRA_VERSION, VersionReference::class.java)
        } ?: return
        restoreVersion(version)
    }

    private fun restoreVersion(version: VersionReference) {
        showProgress(true)
        lifecycleScope.launch(Dispatchers.IO) {
            // Restore the version
            val ssoAccount =
                SingleAccountHelper.getCurrentSingleSignOnAccount(requireContext())
            val repository = VersionsRepository(requireContext(), ssoAccount)
            val result = repository.restoreVersion(version)
            withContext(Dispatchers.Main) {
                when (result) {
                    RestoreVersionsResult.Success -> syncNote()
                    RestoreVersionsResult.FailedUnsupported ->
                        showMessageAndHideProgress(R.string.version_restore_failed_unsupported)
                    else -> showMessageAndHideProgress(R.string.version_restore_failed)
                }
            }
        }
    }

    private fun syncNote() {
        // Sync the restored note
        val noteRepo = NotesRepository.getInstance(binding.root.context)
        noteRepo.addCallbackPull(account, {
            // Used in node editor: RESULT_OK means reload the note
            requireActivity().setResult(android.app.Activity.RESULT_OK)

            // Reload list
            activityDataProvider.reset()
            activityDataProvider.fetchFirstPage()

            // Notify user
            showMessageAndHideProgress(R.string.version_restored)
        })
        noteRepo.scheduleSync(account, false)
    }

    private fun showProgress(show: Boolean) { binding.swipeContainingList.isRefreshing = show }

    private fun showMessageAndHideProgress(@StringRes message: Int) {
        showProgress(false)
        BrandedSnackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    override fun lastActivityReached() {
        if (adapter.itemCount < ActivitiesRepository.PAGE_SIZE)
            return
        activityDataProvider.fetchNextPage()
    }

    @SuppressLint("NotifyDataSetChanged")
    override fun onPageFetched() {
        showProgress(false)
        binding.emptyList.visibility = View.GONE
        adapter.items.clear()
        adapter.items.addAll(
            activityDataProvider.data.getAggregatedList(requireContext())
        )
        adapter.lastActivity = activityDataProvider.data.activities.lastOrNull()
        adapter.notifyDataSetChanged()
    }

    override fun onPageFetchError() {
        showProgress(false)
        if (adapter.items.isEmpty()) binding.emptyList.visibility = View.VISIBLE
        BrandedSnackbar.make(binding.root, R.string.activities_error, Snackbar.LENGTH_SHORT).show()
    }

    companion object {
        val TAG = ActivitiesFragment::class.simpleName
        const val ARG_NOTE = "NOTE"
        const val ARG_ACCOUNT = "ACCOUNT"

        fun newInstance(note: Note, account: Account) : ActivitiesFragment = ActivitiesFragment().apply {
            arguments = Bundle().apply {
                putSerializable(ARG_NOTE, note)
                putSerializable(ARG_ACCOUNT, account)
            }
        }
    }
}