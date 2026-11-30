package com.example.verbolandia.adapter

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.verbolandia.R
import com.example.verbolandia.databinding.ItemBatteryCardBinding
import com.example.verbolandia.model.Verb
import com.google.android.material.color.MaterialColors

data class BatteryCardItem(
    val id: String,
    val verb: Verb,
    val word: String,
    val targetTense: Int, // 1 = V1 Base, 2 = V2 Pasado, 3 = V3 Participio
    var hadError: Boolean = false,
    var isEmptySlot: Boolean = false
)

class BatteryCardAdapter(
    private val onCardClicked: (BatteryCardItem, Int) -> Unit
) : RecyclerView.Adapter<BatteryCardAdapter.ViewHolder>() {

    private val items = mutableListOf<BatteryCardItem>()
    private var itemHeight: Int = 0
    private var selectedPosition: Int = RecyclerView.NO_POSITION

    @SuppressLint("NotifyDataSetChanged")
    fun submitList(newItems: List<BatteryCardItem>) {
        items.clear()
        items.addAll(newItems)
        selectedPosition = RecyclerView.NO_POSITION
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateItemHeight(height: Int) {
        if (itemHeight != height && height > 0) {
            itemHeight = height
            notifyDataSetChanged()
        }
    }

    fun setSelectedPosition(position: Int) {
        val prev = selectedPosition
        selectedPosition = position
        if (prev != RecyclerView.NO_POSITION && prev in items.indices) {
            notifyItemChanged(prev)
        }
        if (position != RecyclerView.NO_POSITION && position in items.indices) {
            notifyItemChanged(position)
        }
    }

    fun getSelectedPosition(): Int = selectedPosition

    fun getSelectedItem(): BatteryCardItem? {
        return if (selectedPosition in items.indices && !items[selectedPosition].isEmptySlot) {
            items[selectedPosition]
        } else null
    }

    fun replaceAt(position: Int, replacement: BatteryCardItem?) {
        if (position !in items.indices) return
        if (replacement != null) {
            items[position] = replacement
        } else {
            items[position] = items[position].copy(isEmptySlot = true)
        }
        if (selectedPosition == position) {
            selectedPosition = RecyclerView.NO_POSITION
        }
        notifyItemChanged(position)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemBatteryCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (itemHeight > 0) {
            val lp = holder.itemView.layoutParams
            if (lp.height != itemHeight) {
                lp.height = itemHeight
                holder.itemView.layoutParams = lp
            }
        }
        holder.bind(items[position], position)
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val binding: ItemBatteryCardBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BatteryCardItem, position: Int) {
            val context = binding.root.context
            if (item.isEmptySlot) {
                binding.cardBatteryOption.visibility = View.INVISIBLE
                binding.cardBatteryOption.isClickable = false
                return
            }

            binding.cardBatteryOption.visibility = View.VISIBLE
            binding.cardBatteryOption.isClickable = true
            binding.tvCardWord.text = item.word

            val isSelected = position == selectedPosition
            val primaryColor = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, 0)
            val outlineColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOutlineVariant, 0)
            val surfaceLowest = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerLowest, 0)
            val surfaceSelected = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerHigh, 0)
            val onSurface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, 0)

            val density = context.resources.displayMetrics.density
            if (isSelected) {
                binding.cardBatteryOption.strokeColor = primaryColor
                binding.cardBatteryOption.strokeWidth = (2.5f * density).toInt()
                binding.cardBatteryOption.setCardBackgroundColor(surfaceSelected)
                binding.tvCardWord.setTextColor(primaryColor)
            } else {
                binding.cardBatteryOption.strokeColor = outlineColor
                binding.cardBatteryOption.strokeWidth = (1f * density).toInt()
                binding.cardBatteryOption.setCardBackgroundColor(surfaceLowest)
                binding.tvCardWord.setTextColor(onSurface)
            }

            binding.cardBatteryOption.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onCardClicked(item, bindingAdapterPosition)
            }
        }

        fun shakeAndHighlightError() {
            val context = binding.root.context
            val errorColor = ContextCompat.getColor(context, R.color.error)
            val normalColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOutlineVariant, 0)

            binding.cardBatteryOption.strokeColor = errorColor
            val animator = ObjectAnimator.ofFloat(
                binding.cardBatteryOption,
                "translationX",
                0f, 18f, -18f, 14f, -14f, 6f, -6f, 0f
            )
            animator.duration = 380
            animator.start()

            binding.cardBatteryOption.postDelayed({
                if (bindingAdapterPosition != selectedPosition) {
                    binding.cardBatteryOption.strokeColor = normalColor
                }
            }, 550)
        }
    }
}
