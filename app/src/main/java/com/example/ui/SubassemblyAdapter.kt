package com.example.ui

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import androidx.core.content.ContextCompat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.example.R
import com.example.databinding.ItemStatusHistoryEntryBinding
import com.example.databinding.ItemSubassemblyBinding
import com.example.domain.StatusHistoryEntry
import com.example.domain.StatusStampType
import com.example.domain.SubassemblyItem
import com.example.domain.ValidationStatus

class SubassemblyAdapter(
    private val onItemClick: (SubassemblyItem) -> Unit,
) : ListAdapter<SubassemblyItem, SubassemblyAdapter.SubassemblyViewHolder>(DiffCallback) {

    private val expandedHistoryIds = mutableSetOf<String>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SubassemblyViewHolder {
        val binding = ItemSubassemblyBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return SubassemblyViewHolder(binding, expandedHistoryIds, onItemClick)
    }

    override fun onBindViewHolder(holder: SubassemblyViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onViewAttachedToWindow(holder: SubassemblyViewHolder) {
        super.onViewAttachedToWindow(holder)
        holder.startStatusAnimationIfNeeded()
    }

    override fun onViewDetachedFromWindow(holder: SubassemblyViewHolder) {
        holder.stopStatusAnimation()
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewRecycled(holder: SubassemblyViewHolder) {
        holder.stopStatusAnimation()
        super.onViewRecycled(holder)
    }

    class SubassemblyViewHolder(
        private val binding: ItemSubassemblyBinding,
        private val expandedHistoryIds: MutableSet<String>,
        private val onItemClick: (SubassemblyItem) -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {

        private var boundStatus: ValidationStatus? = null
        private var boundStatusLabel: String = ""
        private var boundStampType: StatusStampType = StatusStampType.NONE
        private var isShowingAltDetenidoText: Boolean = false
        private var statusAnimator: ValueAnimator? = null
        private var currentPillDrawable: GradientDrawable? = null

        fun bind(item: SubassemblyItem) {
            stopStatusAnimation()
            boundStatus = item.status
            boundStatusLabel = item.statusLabel
            boundStampType = item.statusStampType
            isShowingAltDetenidoText = false
            val context = binding.root.context
            val isCompact = item.status == ValidationStatus.VALIDADO || item.status == ValidationStatus.DETENIDO
            applyRowSizing(isCompact = isCompact)

            binding.tvComponentName.text = item.componentName
            binding.tvStatusLabel.text = item.statusLabel

            val resolvedHistory = item.statusHistory.ifEmpty {
                if (item.entryDate.isNotBlank()) {
                    listOf(StatusHistoryEntry(item.status, item.statusLabel, item.entryDate))
                } else {
                    emptyList()
                }
            }

            if (item.entryDate.isNotBlank()) {
                binding.tvEntryDate.text = item.entryDate
                binding.layoutEntryDateTrigger.visibility = View.VISIBLE
                binding.layoutEntryDateTrigger.contentDescription =
                    context.getString(R.string.cd_toggle_status_history, item.entryDate)
            } else {
                binding.tvEntryDate.text = ""
                binding.layoutEntryDateTrigger.visibility = View.GONE
            }

            binding.ivComponentImage.contentDescription =
                context.getString(R.string.cd_component_image, item.componentName)
            binding.ivStatusIcon.contentDescription =
                context.getString(R.string.cd_status_icon, item.statusLabel)

            // Carga de imagen con Glide
            if (item.imageUrl.isNotBlank()) {
                Glide.with(binding.ivComponentImage)
                    .load(item.imageUrl)
                    .placeholder(R.drawable.ic_image_placeholder)
                    .error(R.drawable.ic_image_broken)
                    .transition(DrawableTransitionOptions.withCrossFade())
                    .centerCrop()
                    .into(binding.ivComponentImage)
            } else {
                Glide.with(binding.ivComponentImage).clear(binding.ivComponentImage)
                binding.ivComponentImage.setImageResource(R.drawable.ic_image_placeholder)
            }

            // Aplicación de colores por estatus:
            // VALIDADO=Verde, NO REVISADO=Azul, DETENIDO=Rojo con palpitación hacia Amarillo
            val style = styleForStatus(item.status)

            val mainColor = ContextCompat.getColor(context, style.mainColorRes)
            binding.viewStatusStrip.setBackgroundColor(mainColor)
            binding.tvStatusLabel.setTextColor(ContextCompat.getColor(context, style.textColorRes))
            binding.ivStatusIcon.setImageResource(style.iconRes)
            binding.ivStatusIcon.clearColorFilter()

            val density = context.resources.displayMetrics.density
            val strokePx = (1f * density).toInt().coerceAtLeast(1)
            val pillDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * density
                setColor(ContextCompat.getColor(context, style.bgColorRes))
                setStroke(strokePx, ContextCompat.getColor(context, style.borderColorRes))
            }
            currentPillDrawable = pillDrawable
            binding.layoutStatusBadge.background = pillDrawable
            binding.layoutStatusBadge.scaleX = 1f
            binding.layoutStatusBadge.scaleY = 1f

            // Lista desplegable del historial de cambios al presionar sobre la fecha
            val isExpanded = resolvedHistory.isNotEmpty() && expandedHistoryIds.contains(item.id)
            renderHistoryDropdown(context, resolvedHistory, isExpanded)

            binding.layoutEntryDateTrigger.setOnClickListener {
                if (resolvedHistory.isEmpty()) return@setOnClickListener
                val nextExpanded = if (expandedHistoryIds.contains(item.id)) {
                    expandedHistoryIds.remove(item.id)
                    false
                } else {
                    expandedHistoryIds.add(item.id)
                    true
                }
                renderHistoryDropdown(context, resolvedHistory, nextExpanded)
            }

            startStatusAnimationIfNeeded()
            bindStatusStamp(context, item.statusStampType)

            binding.root.setOnClickListener {
                onItemClick(item)
            }
        }

        private fun bindStatusStamp(context: Context, stampType: StatusStampType) {
            val stampView = binding.tvStatusStampOverlay
            if (stampType == StatusStampType.NONE) {
                binding.layoutStatusBadge.visibility = View.VISIBLE
                stampView.visibility = View.GONE
                stampView.text = ""
                stampView.background = null
                stampView.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
                return
            }

            binding.layoutStatusBadge.visibility = View.GONE

            val density = context.resources.displayMetrics.density
            val strokePx = (1.5f * density).roundToInt().coerceAtLeast(2)
            val (textRes, bgRes, borderRes) = when (stampType) {
                StatusStampType.MANUFACTURA -> StampPalette(
                    R.string.status_stamp_manufactura,
                    R.color.stamp_manufactura_bg,
                    R.color.stamp_manufactura_border,
                )

                StatusStampType.INGENIERIA -> StampPalette(
                    R.string.status_stamp_ingenieria,
                    R.color.stamp_ingenieria_bg,
                    R.color.stamp_ingenieria_border,
                )

                StatusStampType.NONE -> return
            }

            stampView.text = context.getString(textRes)
            stampView.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD)
            stampView.paint.isFakeBoldText = true
            stampView.alpha = 0.78f
            stampView.setTextColor(ContextCompat.getColor(context, R.color.stamp_ink_red))
            stampView.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            stampView.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 6f * density
                setColor(ContextCompat.getColor(context, bgRes))
                setStroke(strokePx, ContextCompat.getColor(context, borderRes), 6f * density, 3f * density)
            }
            stampView.visibility = View.VISIBLE
        }

        private fun applyRowSizing(isCompact: Boolean) {
            val context = binding.root.context
            val density = context.resources.displayMetrics.density
            val factor = if (isCompact) 0.8f else 1f

            val vPad = (8f * factor * density).roundToInt()
            binding.layoutRowContent.minHeight = (88f * factor * density).roundToInt()
            binding.layoutRowContent.setPadding(
                binding.layoutRowContent.paddingLeft,
                vPad,
                binding.layoutRowContent.paddingRight,
                vPad,
            )

            binding.viewStatusStrip.layoutParams = binding.viewStatusStrip.layoutParams.apply {
                width = (4f * factor * density).roundToInt().coerceAtLeast(3)
            }

            val imgSize = (76f * factor * density).roundToInt()
            binding.ivComponentImage.layoutParams = binding.ivComponentImage.layoutParams.apply {
                width = imgSize
                height = imgSize
            }

            binding.tvComponentName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * factor)
            (binding.tvComponentName.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.topMargin = (4f * factor * density).roundToInt()
                binding.tvComponentName.layoutParams = lp
            }

            val badgeHPad = (9f * factor * density).roundToInt()
            val badgeVPad = (3f * factor * density).roundToInt()
            binding.layoutStatusBadge.setPadding(badgeHPad, badgeVPad, badgeHPad, badgeVPad)
            (binding.layoutStatusBadge.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.topMargin = (8f * factor * density).roundToInt()
                binding.layoutStatusBadge.layoutParams = lp
            }

            val statusIconSize = (15f * factor * density).roundToInt()
            (binding.ivStatusIcon.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.width = statusIconSize
                lp.height = statusIconSize
                lp.marginEnd = (5f * factor * density).roundToInt()
                binding.ivStatusIcon.layoutParams = lp
            }

            binding.tvStatusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * factor)
            binding.tvEntryDate.setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                if (isCompact) 9.5f else 11f,
            )

            val chevronSize = (20f * factor * density).roundToInt()
            binding.ivChevron.layoutParams = binding.ivChevron.layoutParams.apply {
                width = chevronSize
                height = chevronSize
            }
        }

        private fun renderHistoryDropdown(
            context: Context,
            history: List<StatusHistoryEntry>,
            expanded: Boolean,
        ) {
            binding.ivEntryDateArrow.rotation = if (expanded) 180f else 0f
            binding.layoutHistoryDropdown.visibility = if (expanded && history.isNotEmpty()) {
                View.VISIBLE
            } else {
                View.GONE
            }
            if (!expanded || history.isEmpty()) return

            binding.tvHistoryHeader.text =
                context.getString(R.string.history_dropdown_title_format, history.size)
            val container = binding.layoutHistoryEntries
            container.removeAllViews()

            val inflater = LayoutInflater.from(context)
            val density = context.resources.displayMetrics.density
            val strokePx = (1f * density).toInt().coerceAtLeast(1)

            history.forEach { entry ->
                val entryBinding = ItemStatusHistoryEntryBinding.inflate(inflater, container, false)
                val entryStyle = styleForStatus(entry.status)
                entryBinding.ivHistoryStatusIcon.setImageResource(entryStyle.iconRes)
                entryBinding.ivHistoryStatusIcon.clearColorFilter()
                entryBinding.tvHistoryStatusLabel.text = entry.statusLabel
                entryBinding.tvHistoryStatusLabel.setTextColor(
                    ContextCompat.getColor(context, entryStyle.textColorRes),
                )
                entryBinding.tvHistoryDate.text = entry.date
                entryBinding.layoutHistoryStatusBadge.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999f * density
                    setColor(ContextCompat.getColor(context, entryStyle.bgColorRes))
                    setStroke(strokePx, ContextCompat.getColor(context, entryStyle.borderColorRes))
                }
                container.addView(entryBinding.root)
            }
        }

        fun startStatusAnimationIfNeeded() {
            when (boundStatus) {
                ValidationStatus.DETENIDO -> startDetenidoHeartbeat()
                ValidationStatus.VALIDADO -> startValidadoSparkleBlink()
                else -> hideSparkleStars()
            }
        }

        private fun startDetenidoHeartbeat() {
            hideSparkleStars()
            if (statusAnimator?.isRunning == true) return
            val pillDrawable = currentPillDrawable ?: return
            val context = binding.root.context
            val density = context.resources.displayMetrics.density
            val strokePx = (1f * density).toInt().coerceAtLeast(1)

            val redMain = ContextCompat.getColor(context, R.color.status_detenido_main)
            val redBg = ContextCompat.getColor(context, R.color.status_detenido_bg)
            val redText = ContextCompat.getColor(context, R.color.status_detenido_text)
            val redBorder = ContextCompat.getColor(context, R.color.status_detenido_border)

            val yellowMain = ContextCompat.getColor(context, R.color.status_detenido_pulse_yellow_main)
            val yellowBg = ContextCompat.getColor(context, R.color.status_detenido_pulse_yellow_bg)
            val yellowText = ContextCompat.getColor(context, R.color.status_detenido_pulse_yellow_text)
            val yellowBorder = ContextCompat.getColor(context, R.color.status_detenido_pulse_yellow_border)

            val redInk = ContextCompat.getColor(context, R.color.stamp_ink_red)
            val blackInk = ContextCompat.getColor(context, R.color.stamp_ink_black)
            val redSilhouetteBase = ContextCompat.getColor(context, R.color.stamp_silhouette_red)

            val baseLabel = boundStatusLabel.ifBlank { context.getString(R.string.status_detenido) }
            val altLabel = context.getString(R.string.status_detenido_alt)

            val evaluator = ArgbEvaluator()
            statusAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 4800L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                interpolator = LinearInterpolator()
                addUpdateListener { animator ->
                    val cyclePhase = animator.animatedValue as Float
                    val heartbeatPhase = (cyclePhase * 4f) % 1f
                    val (colorFraction, scale) = evaluateHeartbeat(heartbeatPhase)

                    val mainColor = evaluator.evaluate(colorFraction, redMain, yellowMain) as Int
                    val bgColor = evaluator.evaluate(colorFraction, redBg, yellowBg) as Int
                    val textColor = evaluator.evaluate(colorFraction, redText, yellowText) as Int
                    val borderColor = evaluator.evaluate(colorFraction, redBorder, yellowBorder) as Int

                    binding.viewStatusStrip.setBackgroundColor(mainColor)
                    if (boundStampType == StatusStampType.NONE) {
                        binding.ivStatusIcon.setColorFilter(mainColor)
                        binding.tvStatusLabel.setTextColor(textColor)
                        pillDrawable.setColor(bgColor)
                        pillDrawable.setStroke(strokePx, borderColor)
                        binding.layoutStatusBadge.scaleX = scale
                        binding.layoutStatusBadge.scaleY = scale

                        val showAlt = shouldShowDetenidoAltLabel(cyclePhase)
                        if (showAlt != isShowingAltDetenidoText) {
                            isShowingAltDetenidoText = showAlt
                            binding.tvStatusLabel.text = if (showAlt) altLabel else baseLabel
                            binding.tvStatusLabel.setTextSize(
                                TypedValue.COMPLEX_UNIT_SP,
                                if (showAlt) 8.0f else 12f * 0.8f,
                            )
                        }
                    }

                    if (boundStampType != StatusStampType.NONE &&
                        binding.tvStatusStampOverlay.visibility == View.VISIBLE
                    ) {
                        val inkFraction = evaluateStampInkFraction(cyclePhase)
                        val inkColor = evaluator.evaluate(inkFraction, redInk, blackInk) as Int
                        val silhouetteAlpha = (245f * inkFraction).roundToInt().coerceIn(0, 255)
                        val silhouetteColor = Color.argb(
                            silhouetteAlpha,
                            Color.red(redSilhouetteBase),
                            Color.green(redSilhouetteBase),
                            Color.blue(redSilhouetteBase),
                        )
                        val silhouetteRadius = 3.8f * density * inkFraction
                        binding.tvStatusStampOverlay.setTextColor(inkColor)
                        binding.tvStatusStampOverlay.setShadowLayer(
                            silhouetteRadius,
                            0f,
                            0f,
                            silhouetteColor,
                        )
                    }
                }
                start()
            }
        }

        private fun startValidadoSparkleBlink() {
            if (statusAnimator?.isRunning == true) return
            val pillDrawable = currentPillDrawable ?: return
            val context = binding.root.context
            val density = context.resources.displayMetrics.density
            val strokePx = (1f * density).toInt().coerceAtLeast(1)

            val baseBg = ContextCompat.getColor(context, R.color.status_validado_bg)
            val twinkleBg = ContextCompat.getColor(context, R.color.status_validado_twinkle_bg)
            val baseBorder = ContextCompat.getColor(context, R.color.status_validado_border)
            val twinkleBorder = ContextCompat.getColor(context, R.color.status_validado_twinkle_border)

            val greenStarColor = ContextCompat.getColor(context, R.color.status_validado_sparkle_green)
            val goldStarColor = ContextCompat.getColor(context, R.color.status_validado_sparkle_gold)

            binding.ivSparkleOne.setColorFilter(greenStarColor)
            binding.ivSparkleTwo.setColorFilter(goldStarColor)
            binding.ivSparkleThree.setColorFilter(greenStarColor)
            binding.ivSparkleOne.visibility = View.VISIBLE
            binding.ivSparkleTwo.visibility = View.VISIBLE
            binding.ivSparkleThree.visibility = View.VISIBLE

            val evaluator = ArgbEvaluator()
            statusAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 2000L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                interpolator = LinearInterpolator()
                addUpdateListener { animator ->
                    val phase = animator.animatedValue as Float
                    val (pulse, badgeAlpha) = evaluateValidadoTwinkle(phase)

                    val bgColor = evaluator.evaluate(pulse, baseBg, twinkleBg) as Int
                    val borderColor = evaluator.evaluate(pulse, baseBorder, twinkleBorder) as Int
                    pillDrawable.setColor(bgColor)
                    pillDrawable.setStroke(strokePx, borderColor)
                    binding.layoutStatusBadge.alpha = badgeAlpha

                    applyStarState(binding.ivSparkleOne, evaluateStarBlink(phase, 0f))
                    applyStarState(binding.ivSparkleTwo, evaluateStarBlink(phase, 0.33f))
                    applyStarState(binding.ivSparkleThree, evaluateStarBlink(phase, 0.66f))
                }
                start()
            }
        }

        private fun applyStarState(star: ImageView, state: Pair<Float, Float>) {
            val (alpha, scale) = state
            star.alpha = alpha
            star.scaleX = scale
            star.scaleY = scale
            star.rotation = -14f + 28f * alpha
        }

        private fun hideSparkleStars() {
            listOf(binding.ivSparkleOne, binding.ivSparkleTwo, binding.ivSparkleThree).forEach { star ->
                star.visibility = View.GONE
                star.alpha = 1f
                star.scaleX = 1f
                star.scaleY = 1f
                star.rotation = 0f
                star.clearColorFilter()
            }
        }

        fun stopStatusAnimation() {
            statusAnimator?.cancel()
            statusAnimator = null
            if (isShowingAltDetenidoText) {
                isShowingAltDetenidoText = false
                if (boundStatusLabel.isNotBlank()) {
                    binding.tvStatusLabel.text = boundStatusLabel
                }
                val isCompact = boundStatus == ValidationStatus.VALIDADO || boundStatus == ValidationStatus.DETENIDO
                binding.tvStatusLabel.setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    12f * (if (isCompact) 0.8f else 1f),
                )
            }
            binding.layoutStatusBadge.scaleX = 1f
            binding.layoutStatusBadge.scaleY = 1f
            binding.layoutStatusBadge.alpha = 1f
            binding.ivStatusIcon.clearColorFilter()
            hideSparkleStars()
        }
    }

    private data class StampPalette(
        val textRes: Int,
        val bgColorRes: Int,
        val borderColorRes: Int,
    )

    private data class StatusStyle(
        val mainColorRes: Int,
        val bgColorRes: Int,
        val textColorRes: Int,
        val borderColorRes: Int,
        val iconRes: Int,
    )

    private object DiffCallback : DiffUtil.ItemCallback<SubassemblyItem>() {
        override fun areItemsTheSame(oldItem: SubassemblyItem, newItem: SubassemblyItem): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: SubassemblyItem, newItem: SubassemblyItem): Boolean {
            return oldItem == newItem
        }
    }

    companion object {
        private fun styleForStatus(status: ValidationStatus): StatusStyle = when (status) {
            ValidationStatus.VALIDADO -> StatusStyle(
                R.color.status_validado_main,
                R.color.status_validado_bg,
                R.color.status_validado_text,
                R.color.status_validado_border,
                R.drawable.ic_check_circle,
            )

            ValidationStatus.NO_REVISADO -> StatusStyle(
                R.color.status_no_revisado_main,
                R.color.status_no_revisado_bg,
                R.color.status_no_revisado_text,
                R.color.status_no_revisado_border,
                R.drawable.ic_pending,
            )

            ValidationStatus.DETENIDO -> StatusStyle(
                R.color.status_detenido_main,
                R.color.status_detenido_bg,
                R.color.status_detenido_text,
                R.color.status_detenido_border,
                R.drawable.ic_error_stop,
            )

            ValidationStatus.OTRO -> StatusStyle(
                R.color.status_other_main,
                R.color.status_other_bg,
                R.color.status_other_text,
                R.color.status_other_border,
                R.drawable.ic_pending,
            )
        }

        fun evaluateHeartbeat(phase: Float): Pair<Float, Float> {
            val p = phase.coerceIn(0f, 1f)
            return when {
                p < 0.15f -> {
                    val s = smoothStep(p / 0.15f)
                    s to (1f + 0.09f * s)
                }

                p < 0.30f -> {
                    val s = smoothStep((p - 0.15f) / 0.15f)
                    (1f - 0.70f * s) to (1.09f - 0.075f * s)
                }

                p < 0.44f -> {
                    val s = smoothStep((p - 0.30f) / 0.14f)
                    (0.30f + 0.65f * s) to (1.015f + 0.06f * s)
                }

                p < 0.68f -> {
                    val s = smoothStep((p - 0.44f) / 0.24f)
                    (0.95f * (1f - s)) to (1.075f - 0.075f * s)
                }

                else -> 0f to 1f
            }
        }

        fun evaluateValidadoTwinkle(phase: Float): Pair<Float, Float> {
            val p = phase.coerceIn(0f, 1f)
            val pulse = when {
                p < 0.20f -> smoothStep(p / 0.20f)
                p < 0.40f -> 1f - smoothStep((p - 0.20f) / 0.20f)
                p < 0.58f -> 0.65f * smoothStep((p - 0.40f) / 0.18f)
                p < 0.76f -> 0.65f * (1f - smoothStep((p - 0.58f) / 0.18f))
                else -> 0f
            }
            val badgeAlpha = 1f - 0.14f * pulse
            return pulse to badgeAlpha
        }

        fun evaluateStarBlink(phase: Float, offset: Float = 0f): Pair<Float, Float> {
            val p = ((phase + offset) % 1f + 1f) % 1f
            val wave = when {
                p < 0.25f -> smoothStep(p / 0.25f)
                p < 0.55f -> 1f - smoothStep((p - 0.25f) / 0.30f)
                else -> 0f
            }
            val alpha = 0.12f + 0.88f * wave
            val scale = 0.42f + 0.78f * wave
            return alpha to scale
        }

        fun evaluateDetenidoDisplayText(cyclePhase: Float): String {
            return if (shouldShowDetenidoAltLabel(cyclePhase)) {
                "NO LIBERADO POR CALIDAD"
            } else {
                "DETENIDO"
            }
        }

        fun shouldShowDetenidoAltLabel(cyclePhase: Float): Boolean {
            val p = ((cyclePhase % 1f) + 1f) % 1f
            return p in 0.62f..0.96f
        }

        fun evaluateStampInkFraction(cyclePhase: Float): Float {
            val p = ((cyclePhase % 1f) + 1f) % 1f
            return ((1.0 - cos(2.0 * PI * 2.0 * p)) * 0.5).toFloat().coerceIn(0f, 1f)
        }

        private fun smoothStep(t: Float): Float {
            val clamped = t.coerceIn(0f, 1f)
            return clamped * clamped * (3f - 2f * clamped)
        }
    }
}
