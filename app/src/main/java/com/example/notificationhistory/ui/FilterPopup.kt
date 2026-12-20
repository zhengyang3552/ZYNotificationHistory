package com.example.notificationhistory.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.view.isInvisible
import com.example.notificationhistory.R
import com.google.android.material.color.MaterialColors

/**
 * 筛选（排序）浮层：一个小卡片，逐行列出 [SortMode]。
 *
 * 交互约定：
 * - 选中项左侧显示 ✓（未选中用 INVISIBLE 占位，保证文字左对齐）；
 * - 点击任意选项 → 立即应用排序并关闭卡片；
 * - 点击卡片外部 / 返回键 → 仅关闭卡片，不改变排序；
 * - 卡片右边缘与筛选按钮右边缘对齐，紧贴按钮下方弹出。
 */
class FilterPopup(
    private val context: Context,
    private val onSortSelected: (SortMode) -> Unit
) {

    private val inflater = LayoutInflater.from(context)

    private val content: View = inflater.inflate(R.layout.popup_filter_menu, null)

    private val popup = PopupWindow(
        content,
        context.resources.getDimensionPixelSize(R.dimen.filter_popup_width),
        ViewGroup.LayoutParams.WRAP_CONTENT,
        true
    ).apply {
        // 背景透明 + 窗口阴影：卡片自身的圆角与阴影不被窗口方形背景覆盖
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        elevation = context.resources.getDimension(R.dimen.popup_elevation)
        isOutsideTouchable = true
        inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
    }

    private class Row(val root: View, val check: ImageView, val label: TextView)

    private val rows = LinkedHashMap<SortMode, Row>()

    /** 卡片文字色：选中项用主色强调，其余用正文色 */
    private val selectedTextColor = MaterialColors.getColor(
        content,
        com.google.android.material.R.attr.colorPrimary
    )
    private val normalTextColor = MaterialColors.getColor(
        content,
        com.google.android.material.R.attr.colorOnSurface
    )

    init {
        val container = content.findViewById<LinearLayout>(R.id.filter_options)
        for (mode in SortMode.entries) {
            val row = inflater.inflate(R.layout.item_filter_option, container, false)
            val label = row.findViewById<TextView>(R.id.tv_filter_label)
            label.setText(mode.labelRes)
            row.setOnClickListener {
                updateSelection(mode)
                dismiss()
                onSortSelected(mode)
            }
            container.addView(row)
            rows[mode] = Row(row, row.findViewById(R.id.iv_filter_check), label)
        }
    }

    fun show(anchor: View, selected: SortMode) {
        updateSelection(selected)
        val yOffset = anchor.resources.getDimensionPixelSize(R.dimen.space_xxs)
        // showAsDropDown 的 x 偏移以锚点左边缘为基准：左移一个自身宽度即右对齐
        val xOffset = anchor.width - popup.width
        popup.showAsDropDown(anchor, xOffset, yOffset)
    }

    fun dismiss() {
        if (popup.isShowing) popup.dismiss()
    }

    fun isShowing(): Boolean = popup.isShowing

    private fun updateSelection(selected: SortMode) {
        for ((mode, row) in rows) {
            val checked = mode == selected
            row.check.isInvisible = !checked
            row.label.setTextColor(if (checked) selectedTextColor else normalTextColor)
            // 让读屏软件能播报「已选择」状态，而不是只靠左侧 ✓ 的视觉差异
            row.root.isSelected = checked
            row.root.contentDescription = if (checked) {
                context.getString(R.string.sort_option_selected, row.label.text)
            } else {
                row.label.text
            }
        }
    }
}
