package com.example.ui

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.example.R
import com.example.databinding.ItemSubassemblyBinding
import com.example.domain.SubassemblyItem
import com.example.domain.ValidationStatus

class SubassemblyAdapter(
    private val onItemClick: (SubassemblyItem) -> Unit,
) : ListAdapter<SubassemblyItem, SubassemblyAdapter.SubassemblyViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SubassemblyViewHolder {
        val binding = ItemSubassemblyBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return SubassemblyViewHolder(binding, onItemClick)
    }

    override fun onBindViewHolder(holder: SubassemblyViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class SubassemblyViewHolder(
        private val binding: ItemSubassemblyBinding,
        private val onItemClick: (SubassemblyItem) -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: SubassemblyItem) {
            val context = binding.root.context

            binding.tvComponentName.text = item.componentName
            binding.tvStatusLabel.text = item.statusLabel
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

            // Aplicación de colores por estatus: VALIDADO=Verde, NO REVISADO=Azul, DETENIDO DIMENSIONES=Rojo, ACTUALIZACIÓN INGENIERÍA=Amarillo
            val (mainColorRes, bgColorRes, textColorRes, borderColorRes, iconRes) = when (item.status) {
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

                ValidationStatus.ACTUALIZACION_INGENIERIA -> StatusStyle(
                    R.color.status_actualizacion_main,
                    R.color.status_actualizacion_bg,
                    R.color.status_actualizacion_text,
                    R.color.status_actualizacion_border,
                    R.drawable.ic_engineering_update,
                )

                ValidationStatus.OTRO -> StatusStyle(
                    R.color.status_other_main,
                    R.color.status_other_bg,
                    R.color.status_other_text,
                    R.color.status_other_border,
                    R.drawable.ic_pending,
                )
            }

            binding.viewStatusStrip.setBackgroundColor(ContextCompat.getColor(context, mainColorRes))
            binding.tvStatusLabel.setTextColor(ContextCompat.getColor(context, textColorRes))
            binding.ivStatusIcon.setImageResource(iconRes)

            val pillDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * context.resources.displayMetrics.density
                setColor(ContextCompat.getColor(context, bgColorRes))
                setStroke(
                    (1f * context.resources.displayMetrics.density).toInt(),
                    ContextCompat.getColor(context, borderColorRes),
                )
            }
            binding.layoutStatusBadge.background = pillDrawable

            binding.root.setOnClickListener {
                onItemClick(item)
            }
        }
    }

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
}
