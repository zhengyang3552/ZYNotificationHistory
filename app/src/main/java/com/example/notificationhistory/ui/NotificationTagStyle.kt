package com.example.notificationhistory.ui

import android.graphics.drawable.GradientDrawable
import android.widget.TextView
import androidx.annotation.StringRes
import com.example.notificationhistory.R
import com.example.notificationhistory.data.NotificationEntity
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MATERIAL_R

/**
 * 状态标签（常驻 / 临时 / 已移除）的语义色映射。
 *
 * 列表 Adapter 为了性能会缓存按主题解析好的样式；详情弹窗是一次性渲染，
 * 直接复用这里的一套映射，避免两处各写一份「哪种状态用哪个容器色」。
 * 颜色只做辅助，状态同时以文字表达（颜色不是唯一标识）。
 */
object NotificationTagStyle {

    fun applyTo(tag: TextView, record: NotificationEntity) {
        tag.setText(labelRes(record))

        val (containerAttr, onContainerAttr) = when {
            record.isDeleted -> Pair(
                MATERIAL_R.attr.colorSurfaceContainerHighest,
                MATERIAL_R.attr.colorOnSurfaceVariant
            )

            record.isOngoing -> Pair(
                MATERIAL_R.attr.colorTertiaryContainer,
                MATERIAL_R.attr.colorOnTertiaryContainer
            )

            else -> Pair(
                MATERIAL_R.attr.colorSecondaryContainer,
                MATERIAL_R.attr.colorOnSecondaryContainer
            )
        }

        tag.setTextColor(MaterialColors.getColor(tag, onContainerAttr))
        tag.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = tag.resources.getDimension(R.dimen.radius_sm)
            setColor(MaterialColors.getColor(tag, containerAttr))
        }
    }

    @StringRes
    private fun labelRes(record: NotificationEntity): Int = when {
        record.isDeleted -> R.string.tag_removed
        record.isOngoing -> R.string.tag_ongoing
        else -> R.string.tag_normal
    }
}
