package com.example.notificationhistory.ui

import androidx.annotation.StringRes
import com.example.notificationhistory.R

/**
 * 列表排序方式（筛选卡片中的五个选项）。
 *
 * - [DEFAULT]：数据库给出的默认顺序，纯时间倒序；
 * - [NAME_ASC] / [NAME_DESC]：按来源应用名排序（Collator 语言敏感比较）；
 * - [TIME_OLDEST] / [TIME_NEWEST]：按通知时间升序 / 降序。
 *
 * [value] 用于 SharedPreferences 持久化，重命名枚举项不会让旧配置失效。
 * 枚举声明顺序即筛选卡片中的展示顺序。
 */
enum class SortMode(@StringRes val labelRes: Int, val value: String) {

    DEFAULT(R.string.sort_default, "default"),
    NAME_ASC(R.string.sort_name_asc, "name_asc"),
    NAME_DESC(R.string.sort_name_desc, "name_desc"),
    TIME_OLDEST(R.string.sort_time_oldest, "time_oldest"),
    TIME_NEWEST(R.string.sort_time_newest, "time_newest");

    companion object {
        fun from(value: String?): SortMode =
            entries.firstOrNull { it.value == value } ?: DEFAULT
    }
}
