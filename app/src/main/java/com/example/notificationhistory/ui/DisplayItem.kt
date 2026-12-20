package com.example.notificationhistory.ui

import com.example.notificationhistory.data.NotificationEntity

/**
 * 主列表的展示项模型。
 *
 * 与数据库记录一一对应的[Single]之外，同一应用的普通通知会聚合为[Stack]：
 * 卡片默认只展示最新一条，其余作为「历史消息」折叠在堆叠中，
 * 视觉上复刻应用图标「消息流堆叠」的层次效果。
 * 常驻通知不参与堆叠，但同样按时间排在所属位置（不强制置顶）。
 */
sealed class DisplayItem {

    /** 稳定标识，供 DiffUtil 与展开状态记忆使用 */
    abstract val key: String

    /** 卡片代表时间：堆叠取最新一条，供「通知时间最早 / 最晚」排序使用 */
    abstract val latestTimestamp: Long

    /** 按应用名排序用的键：应用名缺失时退化为包名 */
    abstract val sortAppName: String

    /**
     * 日期分组标题。
     * 不是数据库记录，只由 ViewModel 在时间排序下插入，
     * 让长列表有「今天 / 昨天 / M月d日」的段落节奏。
     */
    data class DateHeader(
        val dayKey: String,
        val label: String
    ) : DisplayItem() {
        override val key: String = "header-$dayKey"
        override val latestTimestamp: Long = 0L
        override val sortAppName: String = ""
    }

    /** 独立卡片：单条普通通知或常驻通知 */
    data class Single(val record: NotificationEntity) : DisplayItem() {
        override val key: String = "single-${record.id}"
        override val latestTimestamp: Long get() = record.timestamp
        override val sortAppName: String get() = record.appName.ifBlank { record.packageName }
    }

    /**
     * 堆叠卡片：同一应用的多条通知，[records] 按时间倒序，
     * 第一条为最新消息（堆叠正面），其余为展开后的历史消息。
     */
    data class Stack(
        val packageName: String,
        val records: List<NotificationEntity>
    ) : DisplayItem() {
        override val key: String = "stack-$packageName"
        val latest: NotificationEntity get() = records.first()
        val history: List<NotificationEntity> get() = records.drop(1)
        override val latestTimestamp: Long get() = latest.timestamp
        override val sortAppName: String get() = latest.appName.ifBlank { packageName }
    }

    companion object {

        /** 展示项在列表中的占位：常驻单条，或某个应用的堆叠组（首条记录的位置） */
        private sealed class Slot {
            data class Ongoing(val record: NotificationEntity) : Slot()
            data class Group(val packageName: String) : Slot()
        }

        /**
         * 把按时间倒序的记录流组装为展示项。
         * 展示顺序严格跟随输入流（最新一条在最上面）：
         * - 常驻（未删除）记录占一个独立卡片，出现在它的时间位置上；
         * - 其余按包名归组，堆叠卡片出现在组内最新一条的位置。
         */
        fun from(records: List<NotificationEntity>): List<DisplayItem> {
            val groups = LinkedHashMap<String, MutableList<NotificationEntity>>()
            val slots = mutableListOf<Slot>()
            for (record in records) {
                if (record.isOngoing && !record.isDeleted) {
                    slots += Slot.Ongoing(record)
                    continue
                }
                val group = groups[record.packageName]
                if (group == null) {
                    groups[record.packageName] = mutableListOf(record)
                    slots += Slot.Group(record.packageName)
                } else {
                    group += record
                }
            }

            return slots.map { slot ->
                when (slot) {
                    is Slot.Ongoing -> Single(slot.record)
                    is Slot.Group -> {
                        val list = groups[slot.packageName].orEmpty()
                        if (list.size > 1) Stack(slot.packageName, list) else Single(list.first())
                    }
                }
            }
        }
    }
}
