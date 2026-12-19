/*
 * Nextcloud - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.activities.version

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.core.content.IntentCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.tabs.TabLayout
import com.nextcloud.android.common.ui.theme.utils.ColorRole
import it.niedermann.owncloud.notes.R
import it.niedermann.owncloud.notes.activities.adapter.model.VersionKind
import it.niedermann.owncloud.notes.activities.repository.model.VersionReference
import it.niedermann.owncloud.notes.activities.version.diff.DiffLineType
import it.niedermann.owncloud.notes.branding.BrandedActivity
import it.niedermann.owncloud.notes.branding.BrandingUtil
import it.niedermann.owncloud.notes.databinding.ActivityVersionBinding
import it.niedermann.owncloud.notes.persistence.entity.Note
import kotlinx.coroutines.launch

class VersionActivity : BrandedActivity() {

    private lateinit var binding: ActivityVersionBinding
    private lateinit var version: VersionReference
    private var noteId = NO_NOTE_ID
    private val viewModel: VersionViewModel by viewModels()
    private val diffFormatter by lazy {
        DiffTextFormatter(this, resources.getDimensionPixelSize(R.dimen.standard_padding))
    }
    private var renderedState: VersionScreenState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        parseExtras()

        binding = ActivityVersionBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupViews()

        RestoreVersionDialogFragment.onConfirmed(supportFragmentManager, this) { finishWithRestoreRequest() }
        viewModel.load(version, noteId)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun parseExtras() {
        val versionExtra = IntentCompat.getSerializableExtra(intent, EXTRA_VERSION, VersionReference::class.java)
        version = requireNotNull(versionExtra) { "Extra $EXTRA_VERSION is mandatory" }
        noteId = intent.getLongExtra(EXTRA_NOTE_ID, NO_NOTE_ID)
        require(noteId != NO_NOTE_ID) { "Extra $EXTRA_NOTE_ID is mandatory" }
    }

    private fun setupViews() = with(binding) {
        toolbar.title = intent.getStringExtra(EXTRA_NOTE_TITLE)
        toolbar.subtitle = if (version.kind == VersionKind.CURRENT) {
            getString(R.string.version_current)
        } else {
            getString(R.string.version_subtitle, version.formattedModificationDate(this@VersionActivity))
        }
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        legendRemoved.text = legendText(DiffLineType.REMOVED, R.string.version_diff_legend_removed)
        legendAdded.text = legendText(DiffLineType.ADDED, R.string.version_diff_legend_added)
        restore.isVisible = version.kind != VersionKind.CURRENT
        restore.setOnClickListener { RestoreVersionDialogFragment.show(supportFragmentManager, version) }
        retry.setOnClickListener { viewModel.retry(version, noteId) }
        viewModeTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) =
                viewModel.selectViewMode(VersionViewMode.entries[tab.position])

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
    }

    private fun legendText(type: DiffLineType, @StringRes label: Int): String =
        getString(R.string.version_diff_legend_entry, getString(type.marker), getString(label))

    private fun finishWithRestoreRequest() {
        setResult(RESULT_OK, Intent().putExtra(EXTRA_VERSION, version))
        finish()
    }

    private fun render(state: VersionScreenState) {
        if (state == renderedState) return
        renderedState = state

        binding.progress.isVisible = state is VersionScreenState.Loading
        binding.viewModeTabs.isVisible = state is VersionScreenState.Loaded && version.kind != VersionKind.CURRENT
        when (state) {
            VersionScreenState.Loading -> hideAll()
            VersionScreenState.NotFound -> showMessage(R.string.version_not_found, retryable = false)
            VersionScreenState.Failed -> showMessage(R.string.version_load_failed, retryable = true)
            is VersionScreenState.Loaded -> renderLoaded(state)
        }
    }

    private fun renderLoaded(state: VersionScreenState.Loaded) {
        state.noteTitle?.let { binding.toolbar.title = it }
        binding.viewModeTabs.getTabAt(state.viewMode.ordinal)?.select()
        when {
            state.viewMode == VersionViewMode.FULL_TEXT -> showContent(state.versionText, showLegend = false)
            state.changes.isEmpty() -> showMessage(R.string.version_no_changes, retryable = false)
            else -> showContent(diffFormatter.format(state.changes), showLegend = true)
        }
    }

    private fun hideAll() {
        binding.messageContainer.isVisible = false
        binding.legend.isVisible = false
        binding.scrollView.isVisible = false
    }

    private fun showContent(text: CharSequence, showLegend: Boolean) {
        binding.messageContainer.isVisible = false
        binding.legend.isVisible = showLegend
        binding.scrollView.isVisible = true
        binding.content.text = text
    }

    private fun showMessage(@StringRes message: Int, retryable: Boolean) {
        binding.scrollView.isVisible = false
        binding.legend.isVisible = false
        binding.messageContainer.isVisible = true
        binding.message.setText(message)
        binding.retry.isVisible = retryable
    }

    override fun applyBrand(color: Int) {
        val util = BrandingUtil.of(color, this)
        util.material.themeToolbar(binding.toolbar)
        util.material.colorProgressBar(binding.progress, ColorRole.PRIMARY)
        util.material.themeTabLayout(binding.viewModeTabs)
        util.material.themeExtendedFAB(binding.restore)
        util.material.colorMaterialButtonPrimaryFilled(binding.retry)
        util.platform.colorViewBackground(window.decorView)
        util.platform.colorViewBackground(binding.root)
    }

    companion object {
        const val EXTRA_VERSION = "version"
        private const val EXTRA_NOTE_ID = "noteId"
        private const val EXTRA_NOTE_TITLE = "noteTitle"
        private const val NO_NOTE_ID = -1L

        fun createIntent(context: Context, note: Note, version: VersionReference): Intent =
            Intent(context, VersionActivity::class.java)
                .putExtra(EXTRA_NOTE_ID, note.id)
                .putExtra(EXTRA_NOTE_TITLE, note.title)
                .putExtra(EXTRA_VERSION, version)
    }
}
