package com.example

import android.Manifest
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.Window
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.example.audio.ChristmasMusicPlayer
import com.example.audio.HorseNeighPlayer
import com.example.config.ApiConfig
import com.example.data.DataStoreFilterPreferences
import com.example.data.remote.AppUpdateInfo
import com.example.data.remote.GitHubAppUpdateChecker
import com.example.data.remote.RemoteQueretaroTimeProvider
import com.example.databinding.ActivityMainBinding
import com.example.databinding.DialogImagePreviewBinding
import com.example.databinding.ItemDetalleMonthRowBinding
import com.example.databinding.ItemDetallePrototypeChipBinding
import com.example.databinding.ItemStatRankRowBinding
import com.example.domain.DetainedYearStats
import com.example.domain.MonthInfo
import com.example.domain.MonthlyDetainedSummary
import com.example.domain.StatusChangeEvent
import com.example.domain.SubassemblyItem
import com.example.notifications.StatusNotificationHelper
import com.example.notifications.StatusWorkScheduler
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.NoFilterArrayAdapter
import com.example.ui.PieSlice
import com.example.ui.SubassemblyAdapter
import com.example.ui.UpdateFeedback
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels {
        viewModelFactoryOverride ?: MainViewModel.Factory(
            filterPreferences = DataStoreFilterPreferences(applicationContext),
            updateChecker = GitHubAppUpdateChecker(),
            timeProvider = RemoteQueretaroTimeProvider(),
        )
    }
    private lateinit var adapter: SubassemblyAdapter
    private lateinit var musicPlayer: ChristmasMusicPlayer
    private lateinit var horseNeighPlayer: HorseNeighPlayer
    private var updateDialog: AlertDialog? = null
    private var detenidoPillAnimator: ValueAnimator? = null
    private var detenidoPillDrawable: GradientDrawable? = null
    private var validadoPillAnimator: ValueAnimator? = null
    private var validadoPillDrawable: GradientDrawable? = null

    private var renderedYears: List<Int> = emptyList()
    private var renderedMonths: List<MonthInfo> = emptyList()
    private var renderedPrototypes: List<String> = emptyList()
    private var renderedDetailYear: Int? = Int.MIN_VALUE
    private var renderedDetailSummary: List<MonthlyDetainedSummary> = emptyList()
    private var renderedStatYear: Int? = Int.MIN_VALUE
    private var renderedYearStats: DetainedYearStats? = null
    private var isDetalleVisible: Boolean = false
    private var isStatVisible: Boolean = false

    private val detalleBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            closeDetalleScreen()
        }
    }

    private val statBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            closeStatScreen()
        }
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    private val statPiePalette = intArrayOf(
        Color.parseColor("#DC2626"),
        Color.parseColor("#2563EB"),
        Color.parseColor("#16A34A"),
        Color.parseColor("#D97706"),
        Color.parseColor("#7C3AED"),
        Color.parseColor("#0891B2"),
        Color.parseColor("#DB2777"),
        Color.parseColor("#EA580C"),
        Color.parseColor("#0D9488"),
        Color.parseColor("#4F46E5"),
        Color.parseColor("#65A30D"),
        Color.parseColor("#9333EA"),
    )
    private val statUnspecifiedSliceColor = Color.parseColor("#64748B")

    companion object {
        @VisibleForTesting
        internal var viewModelFactoryOverride: androidx.lifecycle.ViewModelProvider.Factory? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        musicPlayer = ChristmasMusicPlayer(this)
        horseNeighPlayer = HorseNeighPlayer()
        onBackPressedDispatcher.addCallback(this, detalleBackCallback)
        onBackPressedDispatcher.addCallback(this, statBackCallback)

        StatusNotificationHelper.ensureChannel(this)
        requestNotificationPermissionIfNeeded()
        runCatching { StatusWorkScheduler.schedulePeriodicSync(applicationContext) }

        applyEdgeToEdgeInsets()
        setupDropdownIconColors()
        setupRecyclerView()
        setupDropdownListeners()
        setupRefreshActions()
        setupDetalleActions()
        setupUpdateActions()
        setupMusicToggle()
        setupHorseTouchAction()
        styleSummaryPills()
        observeUiState()
        observeStatusChanges()
        startForegroundStatusPolling()
        handleNotificationDeepLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationDeepLink(intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !StatusNotificationHelper.hasNotificationPermission(this)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun handleNotificationDeepLink(intent: Intent?) {
        if (intent == null) return
        val year = intent.getIntExtra(StatusNotificationHelper.EXTRA_TARGET_YEAR, -1)
        val monthCode = intent.getStringExtra(StatusNotificationHelper.EXTRA_TARGET_MONTH_CODE)
        val prototypeCode = intent.getStringExtra(StatusNotificationHelper.EXTRA_TARGET_PROTOTYPE)
        if (year > 0 && !monthCode.isNullOrBlank() && !prototypeCode.isNullOrBlank()) {
            viewModel.selectPrototypeByCodes(year, monthCode, prototypeCode)
        }
    }

    override fun onStart() {
        super.onStart()
        musicPlayer.onStart()
        binding.snowHeaderOverlay.startAnimation()
        binding.snowHorseOverlay.startAnimation()
        binding.ivPotrotiposFooter.startAnimation()
    }

    override fun onStop() {
        binding.snowHeaderOverlay.pauseAnimation()
        binding.snowHorseOverlay.pauseAnimation()
        binding.ivPotrotiposFooter.pauseAnimation()
        stopDetenidoPillAnimation()
        stopValidadoPillAnimation()
        musicPlayer.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        stopDetenidoPillAnimation()
        stopValidadoPillAnimation()
        updateDialog?.dismiss()
        updateDialog = null
        musicPlayer.release()
        horseNeighPlayer.release()
        super.onDestroy()
    }

    private fun applyEdgeToEdgeInsets() {
        val initialHeaderTopPadding = binding.layoutHeader.paddingTop
        val initialFooterBottomPadding = binding.layoutFooter.paddingBottom
        val initialDetalleHeaderTopPadding = binding.layoutDetalleHeader.paddingTop
        val initialDetalleScrollBottomPadding = binding.scrollDetalleMonths.paddingBottom
        val initialStatHeaderTopPadding = binding.layoutStatScreen.layoutStatHeader.paddingTop
        val initialStatScrollBottomPadding = binding.layoutStatScreen.scrollStatContent.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLayout) { _, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.layoutHeader.updatePadding(top = initialHeaderTopPadding + systemBars.top)
            binding.layoutFooter.updatePadding(bottom = initialFooterBottomPadding + systemBars.bottom)
            binding.layoutDetalleHeader.updatePadding(top = initialDetalleHeaderTopPadding + systemBars.top)
            binding.scrollDetalleMonths.updatePadding(bottom = initialDetalleScrollBottomPadding + systemBars.bottom)
            binding.layoutStatScreen.layoutStatHeader.updatePadding(
                top = initialStatHeaderTopPadding + systemBars.top,
            )
            binding.layoutStatScreen.scrollStatContent.updatePadding(
                bottom = initialStatScrollBottomPadding + systemBars.bottom,
            )
            windowInsets
        }
    }

    private fun setupDropdownIconColors() {
        binding.tilYear.setEndIconTintList(null)
        binding.tilMonth.setEndIconTintList(null)
        binding.tilPrototype.setEndIconTintList(null)

        binding.dropdownYear.setDropDownBackgroundDrawable(ColorDrawable(Color.WHITE))
        binding.dropdownMonth.setDropDownBackgroundDrawable(ColorDrawable(Color.WHITE))
        binding.dropdownPrototype.setDropDownBackgroundDrawable(ColorDrawable(Color.WHITE))
    }

    private fun setupRecyclerView() {
        adapter = SubassemblyAdapter { item ->
            showImagePreviewDialog(item)
        }
        binding.rvComponents.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
            setHasFixedSize(false)
        }
    }

    private fun setupDropdownListeners() {
        binding.dropdownYear.setOnItemClickListener { parent, _, position, _ ->
            val selectedLabel =
                (parent?.getItemAtPosition(position) ?: binding.dropdownYear.adapter?.getItem(position))
                    ?.toString()
            val year = selectedLabel?.toIntOrNull()
            if (year != null) {
                binding.dropdownYear.setText(year.toString(), false)
                viewModel.selectYear(year)
            }
        }

        binding.dropdownMonth.setOnItemClickListener { parent, _, position, _ ->
            val selectedLabel =
                (parent?.getItemAtPosition(position) ?: binding.dropdownMonth.adapter?.getItem(position))
                    ?.toString()
            val month = renderedMonths.firstOrNull { it.name == selectedLabel }
            if (month != null) {
                binding.dropdownMonth.setText(month.name, false)
                viewModel.selectMonth(month)
            }
        }

        binding.dropdownPrototype.setOnItemClickListener { parent, _, position, _ ->
            val prototype =
                (parent?.getItemAtPosition(position)
                    ?: binding.dropdownPrototype.adapter?.getItem(position))
                    ?.toString()
            if (!prototype.isNullOrBlank()) {
                binding.dropdownPrototype.setText(prototype, false)
                viewModel.selectPrototype(prototype)
            }
        }
    }

    private fun setupRefreshActions() {
        binding.btnRefresh.setOnClickListener {
            viewModel.refresh()
        }
        binding.btnRetry.setOnClickListener {
            viewModel.refresh()
        }
        binding.swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(this, R.color.dark_red_primary),
            ContextCompat.getColor(this, R.color.status_validado_main),
        )
        binding.swipeRefresh.setOnRefreshListener {
            viewModel.refresh()
        }
    }

    private fun setupDetalleActions() {
        binding.btnDetalle.setOnClickListener {
            openDetalleScreen()
        }
        binding.btnDetalleBack.setOnClickListener {
            closeDetalleScreen()
        }
        binding.btnStat.setOnClickListener {
            openStatScreen()
        }
        // Oculto e inactivo temporalmente hasta volver a activarse
        binding.btnStat.visibility = View.GONE
        binding.btnStat.alpha = 0f
        binding.btnStat.isEnabled = false
        binding.btnStat.isClickable = false
        binding.layoutStatScreen.btnStatBack.setOnClickListener {
            closeStatScreen()
        }
    }

    private fun openDetalleScreen() {
        if (isDetalleVisible) return
        isDetalleVisible = true
        detalleBackCallback.isEnabled = true

        binding.mainScreenContainer.animate().cancel()
        binding.detalleScreenContainer.animate().cancel()
        binding.detalleScreenContainer.visibility = View.VISIBLE

        val width = binding.rootLayout.width.toFloat()
        if (width <= 0f) {
            binding.detalleScreenContainer.translationX = 0f
            binding.mainScreenContainer.translationX = 0f
            binding.mainScreenContainer.alpha = 1f
            return
        }

        val interpolator = FastOutSlowInInterpolator()
        binding.detalleScreenContainer.translationX = width
        binding.detalleScreenContainer.animate()
            .translationX(0f)
            .setDuration(280L)
            .setInterpolator(interpolator)
            .start()
        binding.mainScreenContainer.animate()
            .translationX(-width * 0.25f)
            .alpha(0.45f)
            .setDuration(280L)
            .setInterpolator(interpolator)
            .start()
    }

    private fun closeDetalleScreen() {
        if (!isDetalleVisible) return
        isDetalleVisible = false
        detalleBackCallback.isEnabled = false

        binding.mainScreenContainer.animate().cancel()
        binding.detalleScreenContainer.animate().cancel()

        val width = binding.rootLayout.width.toFloat()
        if (width <= 0f) {
            binding.detalleScreenContainer.visibility = View.GONE
            binding.detalleScreenContainer.translationX = 0f
            binding.mainScreenContainer.translationX = 0f
            binding.mainScreenContainer.alpha = 1f
            return
        }

        val interpolator = FastOutSlowInInterpolator()
        binding.mainScreenContainer.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(260L)
            .setInterpolator(interpolator)
            .start()
        binding.detalleScreenContainer.animate()
            .translationX(width)
            .setDuration(260L)
            .setInterpolator(interpolator)
            .withEndAction {
                if (!isDetalleVisible) {
                    binding.detalleScreenContainer.visibility = View.GONE
                    binding.detalleScreenContainer.translationX = 0f
                }
            }
            .start()
    }

    private fun openStatScreen() {
        if (isStatVisible) return
        isStatVisible = true
        statBackCallback.isEnabled = true

        val statRoot = binding.layoutStatScreen.statScreenContainer
        binding.detalleScreenContainer.animate().cancel()
        statRoot.animate().cancel()
        statRoot.visibility = View.VISIBLE

        val width = binding.rootLayout.width.toFloat()
        if (width <= 0f) {
            statRoot.translationX = 0f
            binding.detalleScreenContainer.translationX = 0f
            binding.detalleScreenContainer.alpha = 1f
            return
        }

        val interpolator = FastOutSlowInInterpolator()
        statRoot.translationX = width
        statRoot.animate()
            .translationX(0f)
            .setDuration(260L)
            .setInterpolator(interpolator)
            .start()
        binding.detalleScreenContainer.animate()
            .translationX(-width * 0.2f)
            .alpha(0.55f)
            .setDuration(260L)
            .setInterpolator(interpolator)
            .start()
    }

    private fun closeStatScreen() {
        if (!isStatVisible) return
        isStatVisible = false
        statBackCallback.isEnabled = false

        val statRoot = binding.layoutStatScreen.statScreenContainer
        binding.detalleScreenContainer.animate().cancel()
        statRoot.animate().cancel()

        val width = binding.rootLayout.width.toFloat()
        if (width <= 0f) {
            statRoot.visibility = View.GONE
            statRoot.translationX = 0f
            binding.detalleScreenContainer.translationX = 0f
            binding.detalleScreenContainer.alpha = 1f
            return
        }

        val interpolator = FastOutSlowInInterpolator()
        binding.detalleScreenContainer.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(240L)
            .setInterpolator(interpolator)
            .start()
        statRoot.animate()
            .translationX(width)
            .setDuration(240L)
            .setInterpolator(interpolator)
            .withEndAction {
                if (!isStatVisible) {
                    statRoot.visibility = View.GONE
                    statRoot.translationX = 0f
                }
            }
            .start()
    }

    private fun setupUpdateActions() {
        binding.btnCheckUpdate.setOnClickListener {
            viewModel.checkForUpdates(userInitiated = true)
        }
        binding.btnDownloadUpdate.setOnClickListener {
            val downloadUrl = viewModel.uiState.value.availableUpdate?.downloadUrl
                ?: ApiConfig.latestReleaseDownloadUrl()
            openUpdateDownload(downloadUrl)
        }
    }

    private fun setupMusicToggle() {
        binding.btnMusicToggle.setOnClickListener {
            viewModel.toggleMusic()
        }
    }

    private fun setupHorseTouchAction() {
        binding.ivPotrotiposFooter.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            binding.ivPotrotiposFooter.triggerNeighAndShake()
            horseNeighPlayer.play()
        }
    }

    private fun styleSummaryPills() {
        validadoPillDrawable = tintSummaryPill(
            binding.tvCountValidado,
            R.color.status_validado_bg,
            R.color.status_validado_border,
        )
        tintSummaryPill(
            binding.tvCountNoRevisado,
            R.color.status_no_revisado_bg,
            R.color.status_no_revisado_border,
        )
        detenidoPillDrawable = tintSummaryPill(
            binding.tvCountDetenido,
            R.color.status_detenido_bg,
            R.color.status_detenido_border,
        )
    }

    private fun tintSummaryPill(view: View, bgColorRes: Int, borderColorRes: Int): GradientDrawable {
        val density = resources.displayMetrics.density
        val strokePx = (1f * density).toInt().coerceAtLeast(1)
        val drawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * density
            setColor(ContextCompat.getColor(this@MainActivity, bgColorRes))
            setStroke(strokePx, ContextCompat.getColor(this@MainActivity, borderColorRes))
        }
        view.background = drawable
        return drawable
    }

    private fun updateDetenidoPillAnimation(active: Boolean) {
        if (!active) {
            stopDetenidoPillAnimation()
            val density = resources.displayMetrics.density
            val strokePx = (1f * density).toInt().coerceAtLeast(1)
            detenidoPillDrawable?.apply {
                setColor(ContextCompat.getColor(this@MainActivity, R.color.status_detenido_bg))
                setStroke(strokePx, ContextCompat.getColor(this@MainActivity, R.color.status_detenido_border))
            }
            binding.tvCountDetenido.setTextColor(
                ContextCompat.getColor(this, R.color.status_detenido_text),
            )
            return
        }

        if (detenidoPillAnimator?.isRunning == true) return
        val drawable = detenidoPillDrawable ?: return
        val density = resources.displayMetrics.density
        val strokePx = (1f * density).toInt().coerceAtLeast(1)

        val redBg = ContextCompat.getColor(this, R.color.status_detenido_bg)
        val redText = ContextCompat.getColor(this, R.color.status_detenido_text)
        val redBorder = ContextCompat.getColor(this, R.color.status_detenido_border)
        val yellowBg = ContextCompat.getColor(this, R.color.status_detenido_pulse_yellow_bg)
        val yellowText = ContextCompat.getColor(this, R.color.status_detenido_pulse_yellow_text)
        val yellowBorder = ContextCompat.getColor(this, R.color.status_detenido_pulse_yellow_border)

        val evaluator = ArgbEvaluator()
        detenidoPillAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1200L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
            addUpdateListener { animator ->
                val phase = animator.animatedValue as Float
                val (colorFraction, scale) = SubassemblyAdapter.evaluateHeartbeat(phase)
                val bgColor = evaluator.evaluate(colorFraction, redBg, yellowBg) as Int
                val textColor = evaluator.evaluate(colorFraction, redText, yellowText) as Int
                val borderColor = evaluator.evaluate(colorFraction, redBorder, yellowBorder) as Int
                drawable.setColor(bgColor)
                drawable.setStroke(strokePx, borderColor)
                binding.tvCountDetenido.setTextColor(textColor)
                binding.tvCountDetenido.scaleX = scale
                binding.tvCountDetenido.scaleY = scale
            }
            start()
        }
    }

    private fun stopDetenidoPillAnimation() {
        detenidoPillAnimator?.cancel()
        detenidoPillAnimator = null
        binding.tvCountDetenido.scaleX = 1f
        binding.tvCountDetenido.scaleY = 1f
    }

    private fun updateValidadoPillAnimation(active: Boolean) {
        if (!active) {
            stopValidadoPillAnimation()
            val density = resources.displayMetrics.density
            val strokePx = (1f * density).toInt().coerceAtLeast(1)
            validadoPillDrawable?.apply {
                setColor(ContextCompat.getColor(this@MainActivity, R.color.status_validado_bg))
                setStroke(strokePx, ContextCompat.getColor(this@MainActivity, R.color.status_validado_border))
            }
            binding.tvCountValidado.alpha = 1f
            return
        }

        if (validadoPillAnimator?.isRunning == true) return
        val drawable = validadoPillDrawable ?: return
        val density = resources.displayMetrics.density
        val strokePx = (1f * density).toInt().coerceAtLeast(1)

        val baseBg = ContextCompat.getColor(this, R.color.status_validado_bg)
        val twinkleBg = ContextCompat.getColor(this, R.color.status_validado_twinkle_bg)
        val baseBorder = ContextCompat.getColor(this, R.color.status_validado_border)
        val twinkleBorder = ContextCompat.getColor(this, R.color.status_validado_twinkle_border)

        val evaluator = ArgbEvaluator()
        validadoPillAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2000L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
            addUpdateListener { animator ->
                val phase = animator.animatedValue as Float
                val (pulse, alpha) = SubassemblyAdapter.evaluateValidadoTwinkle(phase)
                drawable.setColor(evaluator.evaluate(pulse, baseBg, twinkleBg) as Int)
                drawable.setStroke(strokePx, evaluator.evaluate(pulse, baseBorder, twinkleBorder) as Int)
                binding.tvCountValidado.alpha = alpha
            }
            start()
        }
    }

    private fun stopValidadoPillAnimation() {
        validadoPillAnimator?.cancel()
        validadoPillAnimator = null
        binding.tvCountValidado.alpha = 1f
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun observeStatusChanges() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.statusChangeEvents.collect { changes ->
                    onStatusChangesDetected(changes)
                }
            }
        }
    }

    private fun startForegroundStatusPolling() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    delay(60_000L)
                    viewModel.refresh(silent = true)
                }
            }
        }
    }

    private fun onStatusChangesDetected(changes: List<StatusChangeEvent>) {
        if (changes.isEmpty()) return
        StatusNotificationHelper.showStatusChangesNotification(this, changes)
        val first = changes.first()
        val snackMessage = if (changes.size == 1) {
            "Cambio de estatus: ${first.prototypeCode} • ${first.componentName} (${first.previousStatusLabel} → ${first.newStatusLabel})"
        } else {
            "${changes.size} cambios de estatus detectados (ej. ${first.prototypeCode} • ${first.componentName})"
        }
        Snackbar.make(binding.rootLayout, snackMessage, Snackbar.LENGTH_LONG)
            .setAction("Ver") {
                viewModel.selectPrototypeByCodes(first.year, first.monthCode, first.prototypeCode)
                closeStatScreen()
                closeDetalleScreen()
            }
            .show()
    }

    private fun renderState(state: MainUiState) {
        // Indicadores de carga y botón ACTUALIZAR
        binding.progressBar.visibility = if (state.isLoading) View.VISIBLE else View.GONE
        binding.swipeRefresh.isRefreshing = state.isLoading && state.totalRecordsLoaded > 0
        binding.btnRefresh.isEnabled = !state.isLoading

        // Verificación y aviso de actualización desde GitHub Releases
        binding.btnCheckUpdate.isEnabled = !state.isCheckingUpdate
        binding.btnCheckUpdate.alpha = if (state.isCheckingUpdate) 0.55f else 1.0f

        val updateInfo = state.availableUpdate
        binding.layoutUpdateBanner.visibility = if (updateInfo != null) View.VISIBLE else View.GONE
        if (updateInfo != null) {
            binding.tvUpdateBannerText.text =
                getString(R.string.update_banner_format, updateInfo.latestVersion)
        }

        if (state.shouldShowUpdateDialog && updateInfo != null) {
            showUpdateAvailableDialog(updateInfo)
        } else if (!state.shouldShowUpdateDialog && updateDialog?.isShowing == true) {
            updateDialog?.dismiss()
        }

        state.updateFeedback?.let { feedback ->
            val feedbackText = when (feedback) {
                is UpdateFeedback.UpToDate -> {
                    val versionLabel = feedback.currentVersion.ifBlank { BuildConfig.VERSION_NAME }
                    getString(R.string.update_up_to_date_format, versionLabel)
                }

                is UpdateFeedback.NoReleasesYet -> {
                    val versionLabel = feedback.currentVersion.ifBlank { BuildConfig.VERSION_NAME }
                    getString(R.string.update_no_releases_yet, versionLabel)
                }

                UpdateFeedback.CheckError -> getString(R.string.update_check_error)
            }
            Snackbar.make(binding.rootLayout, feedbackText, Snackbar.LENGTH_SHORT).show()
            viewModel.clearUpdateFeedback()
        }

        // Estado de música navideña
        musicPlayer.setEnabled(state.isMusicEnabled)
        binding.btnMusicToggle.setImageResource(
            if (state.isMusicEnabled) R.drawable.ic_music_on else R.drawable.ic_music_off,
        )
        binding.btnMusicToggle.contentDescription = getString(
            if (state.isMusicEnabled) R.string.cd_music_on else R.string.cd_music_off,
        )

        // Metadatos del encabezado
        binding.tvHeaderMeta.text = if (state.lastUpdatedTime != null) {
            val loadedPart = getString(R.string.records_loaded_format, state.totalRecordsLoaded)
            val timePart = getString(R.string.last_updated_format, state.lastUpdatedTime)
            "$loadedPart • $timePart"
        } else {
            getString(R.string.header_subtitle)
        }

        // 1. Lista desplegable Año
        if (renderedYears != state.availableYears) {
            renderedYears = state.availableYears
            val yearLabels = state.availableYears.map { it.toString() }
            binding.dropdownYear.setAdapter(NoFilterArrayAdapter(this, yearLabels))
        }
        binding.tilYear.isEnabled = state.availableYears.isNotEmpty()
        binding.dropdownYear.isEnabled = state.availableYears.isNotEmpty()
        val yearText = state.selectedYear?.toString().orEmpty()
        if (binding.dropdownYear.text?.toString() != yearText) {
            binding.dropdownYear.setText(yearText, false)
        }

        // 2. Lista desplegable Mes (filtrada por Año)
        if (renderedMonths != state.availableMonths) {
            renderedMonths = state.availableMonths
            val monthLabels = state.availableMonths.map { it.name }
            binding.dropdownMonth.setAdapter(NoFilterArrayAdapter(this, monthLabels))
        }
        val monthEnabled = state.selectedYear != null && state.availableMonths.isNotEmpty()
        binding.tilMonth.isEnabled = monthEnabled
        binding.dropdownMonth.isEnabled = monthEnabled
        val monthText = state.selectedMonth?.name.orEmpty()
        if (binding.dropdownMonth.text?.toString() != monthText) {
            binding.dropdownMonth.setText(monthText, false)
        }

        // 3. Lista desplegable Prototipo (filtrada por Año y Mes)
        if (renderedPrototypes != state.availablePrototypes) {
            renderedPrototypes = state.availablePrototypes
            binding.dropdownPrototype.setAdapter(NoFilterArrayAdapter(this, state.availablePrototypes))
        }
        val prototypeEnabled = state.selectedMonth != null && state.availablePrototypes.isNotEmpty()
        binding.tilPrototype.isEnabled = prototypeEnabled
        binding.dropdownPrototype.isEnabled = prototypeEnabled
        val prototypeText = state.selectedPrototype.orEmpty()
        if (binding.dropdownPrototype.text?.toString() != prototypeText) {
            binding.dropdownPrototype.setText(prototypeText, false)
        }

        // 4. Campo de solo lectura Cliente (mostrado automáticamente según Prototipo)
        val clienteEnabled = state.selectedPrototype != null && !state.selectedCliente.isNullOrBlank()
        binding.tilCliente.isEnabled = clienteEnabled
        binding.tvClienteValue.isEnabled = clienteEnabled
        val clienteText = state.selectedCliente.orEmpty()
        if (binding.tvClienteValue.text?.toString() != clienteText) {
            binding.tvClienteValue.setText(clienteText)
        }

        // Resumen de estatus del prototipo seleccionado
        val hasPrototypeSelected = state.selectedPrototype != null
        binding.layoutSummary.visibility =
            if (hasPrototypeSelected && state.filteredComponents.isNotEmpty()) View.VISIBLE else View.GONE
        if (hasPrototypeSelected) {
            val countText = getString(R.string.summary_count_format, state.filteredComponents.size)
            binding.tvSummaryTitle.text = "${state.selectedPrototype} • $countText"
            binding.tvCountValidado.text = "${state.validadoCount} V"
            binding.tvCountNoRevisado.text = "${state.noRevisadoCount} NR"
            binding.tvCountDetenido.text = "${state.detenidoCount} D"
            updateValidadoPillAnimation(state.validadoCount > 0 && state.filteredComponents.isNotEmpty())
            updateDetenidoPillAnimation(state.detenidoCount > 0 && state.filteredComponents.isNotEmpty())
        } else {
            updateValidadoPillAnimation(false)
            updateDetenidoPillAnimation(false)
        }

        // Lista vertical de componentes y estados vacíos/error
        adapter.submitList(state.filteredComponents)

        val showErrorFull = state.errorMessage != null && state.totalRecordsLoaded == 0 && !state.isLoading
        binding.layoutErrorState.visibility = if (showErrorFull) View.VISIBLE else View.GONE
        if (showErrorFull) {
            binding.tvErrorMessage.text = state.errorMessage
        }

        if (state.errorMessage != null && state.totalRecordsLoaded > 0 && !state.isLoading) {
            Snackbar.make(binding.rootLayout, state.errorMessage, Snackbar.LENGTH_LONG).show()
        }

        val showEmpty = !showErrorFull && !state.isLoading && state.filteredComponents.isEmpty()
        binding.layoutEmptyState.visibility = if (showEmpty) View.VISIBLE else View.GONE
        binding.rvComponents.visibility =
            if (state.filteredComponents.isNotEmpty()) View.VISIBLE else View.GONE

        if (showEmpty) {
            when {
                state.totalRecordsLoaded == 0 -> {
                    binding.tvEmptyTitle.setText(R.string.empty_no_data_title)
                    binding.tvEmptyBody.setText(R.string.empty_no_data_body)
                }

                state.selectedPrototype == null -> {
                    binding.tvEmptyTitle.setText(R.string.empty_select_filters_title)
                    binding.tvEmptyBody.setText(R.string.empty_select_filters_body)
                }

                else -> {
                    binding.tvEmptyTitle.setText(R.string.empty_no_components_title)
                    binding.tvEmptyBody.setText(R.string.empty_no_components_body)
                }
            }
        }

        renderDetalleSummary(state.detailYear, state.monthlyDetainedSummary)
        renderStatSummary(state.detailYear, state.detainedYearStats)
    }

    private fun renderDetalleSummary(
        detailYear: Int?,
        summary: List<MonthlyDetainedSummary>,
    ) {
        if (renderedDetailYear == detailYear && renderedDetailSummary == summary) return
        renderedDetailYear = detailYear
        renderedDetailSummary = summary

        val yearText = if (detailYear != null) {
            getString(R.string.detail_year_format, detailYear)
        } else {
            getString(R.string.detail_no_year)
        }
        binding.tvDetalleHeaderYear.text = yearText
        binding.tvDetalleYearBanner.text = yearText

        val totalDetainedPrototypes = summary.sumOf { it.detainedPrototypes.size }
        val totalDetainedSubassemblies = summary.sumOf { monthRow ->
            monthRow.detainedPrototypes.sumOf { it.detainedCount }
        }
        binding.tvDetalleTotalSummary.text = getString(
            R.string.detail_total_format,
            totalDetainedPrototypes,
            totalDetainedSubassemblies,
        )

        val density = resources.displayMetrics.density
        val strokePx = (1f * density).toInt().coerceAtLeast(1)
        val chipBgColor = ContextCompat.getColor(this, R.color.status_detenido_bg)
        val chipBorderColor = ContextCompat.getColor(this, R.color.status_detenido_border)
        val cardBorderColor = ContextCompat.getColor(this, R.color.md_theme_outlineVariant)
        val compColor = ContextCompat.getColor(this, R.color.md_theme_onSurface)
        val reasonColor = ContextCompat.getColor(this, R.color.status_detenido_text)
        val mutedReasonColor = ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant)
        val noReasonLabel = getString(R.string.detail_no_reason)

        binding.tvDetalleEmptyYear.visibility = if (summary.isEmpty()) View.VISIBLE else View.GONE
        binding.layoutDetalleMonthsList.removeAllViews()
        for (monthSummary in summary) {
            val rowBinding = ItemDetalleMonthRowBinding.inflate(
                layoutInflater,
                binding.layoutDetalleMonthsList,
                false,
            )
            rowBinding.tvMonthName.text = monthSummary.month.name.uppercase()
            rowBinding.llMonthPrototypes.removeAllViews()

            for (protoSummary in monthSummary.detainedPrototypes) {
                val chipBinding = ItemDetallePrototypeChipBinding.inflate(
                    layoutInflater,
                    rowBinding.llMonthPrototypes,
                    false,
                )
                chipBinding.root.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 10f * density
                    setColor(Color.WHITE)
                    setStroke(strokePx, cardBorderColor)
                }
                chipBinding.pillDetalleChip.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999f * density
                    setColor(chipBgColor)
                    setStroke(strokePx, chipBorderColor)
                }
                chipBinding.tvPrototypeCodeChip.text = protoSummary.prototypeCode

                val builder = SpannableStringBuilder()
                protoSummary.detainedItems.forEachIndexed { index, detail ->
                    if (index > 0) builder.append("\n")
                    val compStart = builder.length
                    builder.append("• ").append(detail.componentName.uppercase())
                    val compEnd = builder.length
                    builder.setSpan(
                        StyleSpan(Typeface.BOLD),
                        compStart,
                        compEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                    )
                    builder.setSpan(
                        ForegroundColorSpan(compColor),
                        compStart,
                        compEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                    )

                    builder.append(" — ")
                    val reasonStart = builder.length
                    val hasReason = detail.reason.isNotBlank()
                    val reasonText = if (hasReason) detail.reason else noReasonLabel
                    builder.append(reasonText)
                    val reasonEnd = builder.length
                    builder.setSpan(
                        StyleSpan(if (hasReason) Typeface.BOLD else Typeface.ITALIC),
                        reasonStart,
                        reasonEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                    )
                    builder.setSpan(
                        ForegroundColorSpan(if (hasReason) reasonColor else mutedReasonColor),
                        reasonStart,
                        reasonEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                    )
                }
                chipBinding.tvDetainedSubassemblies.text = builder

                chipBinding.root.contentDescription =
                    "${protoSummary.prototypeCode} ${getString(R.string.status_detenido)}: " +
                    protoSummary.detainedItems.joinToString(", ") {
                        val r = it.reason.ifBlank { noReasonLabel }
                        "${it.componentName} ($r)"
                    }
                chipBinding.root.setOnClickListener {
                    if (detailYear != null) {
                        viewModel.selectPrototypeFromDetail(
                            year = detailYear,
                            month = protoSummary.month,
                            prototypeCode = protoSummary.prototypeCode,
                        )
                        closeDetalleScreen()
                    }
                }
                rowBinding.llMonthPrototypes.addView(chipBinding.root)
            }

            binding.layoutDetalleMonthsList.addView(rowBinding.root)
        }
    }

    private fun renderStatSummary(
        detailYear: Int?,
        stats: DetainedYearStats,
    ) {
        if (renderedStatYear == detailYear && renderedYearStats == stats) return
        renderedStatYear = detailYear
        renderedYearStats = stats

        val statBinding = binding.layoutStatScreen
        val yearText = if (detailYear != null) {
            getString(R.string.detail_year_format, detailYear)
        } else {
            getString(R.string.detail_no_year)
        }
        statBinding.tvStatHeaderYear.text = yearText

        statBinding.tvStatKpiDetainedValue.text = stats.totalDetainedCount.toString()
        statBinding.tvStatKpiComponentsValue.text = stats.distinctComponentsCount.toString()
        statBinding.tvStatKpiReasonsValue.text = stats.distinctReasonsCount.toString()

        val hasStats = stats.totalDetainedCount > 0
        statBinding.tvStatEmptyYear.visibility = if (hasStats) View.GONE else View.VISIBLE
        statBinding.cardStatComponents.visibility = if (hasStats) View.VISIBLE else View.GONE
        statBinding.cardStatReasons.visibility = if (hasStats) View.VISIBLE else View.GONE

        statBinding.layoutStatComponentsList.removeAllViews()
        statBinding.layoutStatReasonsList.removeAllViews()
        if (!hasStats) {
            statBinding.pieStatComponents.setSlices(emptyList())
            statBinding.pieStatReasons.setSlices(emptyList())
            return
        }

        val density = resources.displayMetrics.density
        val strokePx = (1f * density).toInt().coerceAtLeast(1)
        val rowBorderColor = ContextCompat.getColor(this, R.color.md_theme_outlineVariant)
        val rankBgColor = ContextCompat.getColor(this, R.color.dark_red_muted)
        val countBgColor = ContextCompat.getColor(this, R.color.status_detenido_bg)
        val countBorderColor = ContextCompat.getColor(this, R.color.status_detenido_border)
        val trackBgColor = ContextCompat.getColor(this, R.color.list_divider)
        val unspecifiedColor = ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant)
        val defaultTitleColor = ContextCompat.getColor(this, R.color.md_theme_onSurface)

        val componentSlices = stats.componentStats.mapIndexed { index, comp ->
            PieSlice(
                label = comp.componentName,
                value = comp.count,
                percentage = comp.percentage,
                color = statPiePalette[index % statPiePalette.size],
            )
        }
        statBinding.pieStatComponents.setSlices(componentSlices)

        val maxCompCount = stats.componentStats.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
        stats.componentStats.forEachIndexed { index, comp ->
            val sliceColor = componentSlices[index].color
            val metaText = if (comp.topReason.isNotBlank()) {
                getString(R.string.stat_component_meta_format, comp.prototypeCount, comp.topReason)
            } else {
                getString(R.string.stat_component_meta_no_reason_format, comp.prototypeCount)
            }
            val barPercent = ((comp.count * 100f) / maxCompCount).coerceIn(6f, 100f)
            val rowView = inflateStatRankRow(
                parent = statBinding.layoutStatComponentsList,
                rank = index + 1,
                title = comp.componentName,
                countText = getString(R.string.stat_count_pct_format, comp.count, comp.percentage),
                metaText = metaText,
                barPercent = barPercent,
                sliceColor = sliceColor,
                titleColor = defaultTitleColor,
                isTitleItalic = false,
                density = density,
                strokePx = strokePx,
                rowBorderColor = rowBorderColor,
                rankBgColor = rankBgColor,
                countBgColor = countBgColor,
                countBorderColor = countBorderColor,
                trackBgColor = trackBgColor,
            )
            statBinding.layoutStatComponentsList.addView(rowView)
        }

        val reasonSlices = stats.reasonStats.mapIndexed { index, reason ->
            PieSlice(
                label = reason.reasonLabel,
                value = reason.count,
                percentage = reason.percentage,
                color = if (reason.isUnspecified) {
                    statUnspecifiedSliceColor
                } else {
                    statPiePalette[index % statPiePalette.size]
                },
            )
        }
        statBinding.pieStatReasons.setSlices(reasonSlices)

        val maxReasonCount = stats.reasonStats.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
        stats.reasonStats.forEachIndexed { index, reason ->
            val sliceColor = reasonSlices[index].color
            val metaText = getString(
                R.string.stat_reason_meta_format,
                reason.prototypeCount,
                reason.componentsSummary,
            )
            val barPercent = ((reason.count * 100f) / maxReasonCount).coerceIn(6f, 100f)
            val rowView = inflateStatRankRow(
                parent = statBinding.layoutStatReasonsList,
                rank = index + 1,
                title = reason.reasonLabel,
                countText = getString(R.string.stat_count_pct_format, reason.count, reason.percentage),
                metaText = metaText,
                barPercent = barPercent,
                sliceColor = sliceColor,
                titleColor = if (reason.isUnspecified) unspecifiedColor else defaultTitleColor,
                isTitleItalic = reason.isUnspecified,
                density = density,
                strokePx = strokePx,
                rowBorderColor = rowBorderColor,
                rankBgColor = rankBgColor,
                countBgColor = countBgColor,
                countBorderColor = countBorderColor,
                trackBgColor = trackBgColor,
            )
            statBinding.layoutStatReasonsList.addView(rowView)
        }
    }

    private fun inflateStatRankRow(
        parent: LinearLayout,
        rank: Int,
        title: String,
        countText: String,
        metaText: String,
        barPercent: Float,
        sliceColor: Int,
        titleColor: Int,
        isTitleItalic: Boolean,
        density: Float,
        strokePx: Int,
        rowBorderColor: Int,
        rankBgColor: Int,
        countBgColor: Int,
        countBorderColor: Int,
        trackBgColor: Int,
    ): View {
        val rowBinding = ItemStatRankRowBinding.inflate(layoutInflater, parent, false)
        rowBinding.root.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(Color.WHITE)
            setStroke(strokePx, rowBorderColor)
        }
        rowBinding.tvStatRankBadge.text = "#$rank"
        rowBinding.tvStatRankBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * density
            setColor(rankBgColor)
        }
        rowBinding.viewStatColorDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(sliceColor)
        }

        rowBinding.tvStatRowTitle.text = title
        rowBinding.tvStatRowTitle.setTextColor(titleColor)
        rowBinding.tvStatRowTitle.setTypeface(
            Typeface.SANS_SERIF,
            if (isTitleItalic) Typeface.ITALIC else Typeface.BOLD,
        )

        rowBinding.tvStatRowCount.text = countText
        rowBinding.tvStatRowCount.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * density
            setColor(countBgColor)
            setStroke(strokePx, countBorderColor)
        }

        rowBinding.layoutStatBarTrack.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * density
            setColor(trackBgColor)
        }
        rowBinding.viewStatBarFill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * density
            setColor(sliceColor)
        }
        rowBinding.viewStatBarFill.layoutParams = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.MATCH_PARENT,
            barPercent,
        )
        rowBinding.viewStatBarSpacer.layoutParams = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.MATCH_PARENT,
            (100f - barPercent).coerceAtLeast(0f),
        )

        rowBinding.tvStatRowMeta.text = metaText
        rowBinding.root.contentDescription = "$title: $countText. $metaText"
        return rowBinding.root
    }

    private fun showImagePreviewDialog(item: SubassemblyItem) {
        if (item.imageUrl.isBlank()) {
            Snackbar.make(
                binding.rootLayout,
                getString(R.string.image_preview_no_url),
                Snackbar.LENGTH_SHORT,
            ).show()
            return
        }

        val dialogBinding = DialogImagePreviewBinding.inflate(layoutInflater)
        val dialog = Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(dialogBinding.root)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.92f).toInt(),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }

        dialogBinding.tvDialogComponent.text = item.componentName
        dialogBinding.tvDialogSubtitle.text = listOf(
            item.prototypeCode,
            item.statusLabel,
            item.entryDate,
        ).filter { it.isNotBlank() }.joinToString(" • ")
        dialogBinding.btnCloseDialog.setOnClickListener { dialog.dismiss() }

        Glide.with(this)
            .load(item.imageUrl)
            .placeholder(R.drawable.ic_image_placeholder)
            .error(R.drawable.ic_image_broken)
            .into(dialogBinding.ivDialogFullImage)

        dialog.show()
    }

    private fun showUpdateAvailableDialog(info: AppUpdateInfo) {
        if (updateDialog?.isShowing == true) return

        val baseMessage = getString(
            R.string.update_dialog_message_format,
            info.latestVersion,
            BuildConfig.VERSION_NAME,
        )
        val fullMessage = if (info.releaseNotes.isNotBlank()) {
            getString(R.string.update_dialog_notes_format, baseMessage, info.releaseNotes)
        } else {
            baseMessage
        }

        updateDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.update_dialog_title)
            .setMessage(fullMessage)
            .setPositiveButton(R.string.update_dialog_download) { _, _ ->
                viewModel.dismissUpdateDialog()
                openUpdateDownload(info.downloadUrl)
            }
            .setNegativeButton(R.string.update_dialog_later) { _, _ ->
                viewModel.dismissUpdateDialog()
            }
            .setOnCancelListener {
                viewModel.dismissUpdateDialog()
            }
            .setOnDismissListener {
                updateDialog = null
            }
            .show()
    }

    private fun openUpdateDownload(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Snackbar.make(
                binding.rootLayout,
                getString(R.string.update_browser_error),
                Snackbar.LENGTH_LONG,
            ).show()
        }
    }
}
