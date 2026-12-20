package com.example.notificationhistory.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 时间格式化。
 *
 * 相比改造前增加的处理：
 * - 未来时间戳（设备时钟回拨、跨时区同步）不再出现负数或误判为「刚刚」；
 * - 超过一周时给出具体日期，长历史里仍然可读；
 * - 所有格式化都有兜底，日期格式化异常不会冒泡到列表绑定过程。
 */
object TimeUtil {

    private const val PATTERN_DATE_TIME = "yyyy-MM-dd HH:mm"
    private const val PATTERN_DATE_TIME_SECONDS = "yyyy-MM-dd HH:mm:ss"
    private const val PATTERN_TIME = "HH:mm"
    private const val PATTERN_DATE = "MM-dd"

    // SimpleDateFormat 创建成本不低，而本工具只在主线程被列表绑定/定时刷新调用，
    // 缓存单例即可；若未来有线程并发访问，需改为 ThreadLocal
    private val dateTimeFormat by lazy { SimpleDateFormat(PATTERN_DATE_TIME, Locale.getDefault()) }
    private val dateTimeSecondsFormat by lazy { SimpleDateFormat(PATTERN_DATE_TIME_SECONDS, Locale.getDefault()) }
    private val timeFormat by lazy { SimpleDateFormat(PATTERN_TIME, Locale.getDefault()) }
    private val dateFormat by lazy { SimpleDateFormat(PATTERN_DATE, Locale.getDefault()) }
    private val monthDayFormat by lazy { SimpleDateFormat("M月d日", Locale.getDefault()) }
    private val yearMonthDayFormat by lazy { SimpleDateFormat("yyyy年M月d日", Locale.getDefault()) }

    // 日期分组键在 ViewModel 里会对每条记录调用一次，复用 Calendar 避免长列表产生大量临时对象
    private val dayKeyCalendar = Calendar.getInstance()

    /** 日期分组键：同一天返回同一个 key（跨年也不会混淆） */
    fun dayKey(timestamp: Long): String = runCatching {
        dayKeyCalendar.timeInMillis = timestamp
        "${dayKeyCalendar.get(Calendar.YEAR)}-${dayKeyCalendar.get(Calendar.DAY_OF_YEAR)}"
    }.getOrElse { "unknown" }

    /**
     * 日期分组标题：今天 / 昨天 / M月d日（跨年时补年份）。
     * 与相对时间一样，这里也做了异常兜底，避免格式化失败影响列表绑定。
     */
    fun formatDaySection(
        timestamp: Long,
        now: Long = System.currentTimeMillis()
    ): String = runCatching {
        val target = Calendar.getInstance().apply { timeInMillis = timestamp }
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }

        when {
            isSameDay(target, today) -> "今天"
            isSameDay(target, yesterday) -> "昨天"
            target.get(Calendar.YEAR) == today.get(Calendar.YEAR) ->
                monthDayFormat.format(Date(timestamp))

            else -> yearMonthDayFormat.format(Date(timestamp))
        }
    }.getOrElse { "--" }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    fun formatAbsolute(timestamp: Long): String = format(timestamp, PATTERN_DATE_TIME)

    fun formatAbsoluteWithSeconds(timestamp: Long): String =
        format(timestamp, PATTERN_DATE_TIME_SECONDS)

    /**
     * 相对时间：刚刚 / N 秒前 / N 分钟前 / N 小时前 / 昨天 HH:mm / N 天前 / MM-dd
     */
    fun formatRelative(timestamp: Long, now: Long = System.currentTimeMillis()): String {
        val diff = now - timestamp
        // 时钟回拨或未来时间：按「刚刚」处理，避免出现「-3 分钟前」
        if (diff < 0) return "刚刚"

        val seconds = TimeUnit.MILLISECONDS.toSeconds(diff)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        val hours = TimeUnit.MILLISECONDS.toHours(diff)

        return when {
            seconds < 10 -> "刚刚"
            seconds < 60 -> "${seconds}秒前"
            minutes < 60 -> "${minutes}分钟前"
            hours < 24 -> "${hours}小时前"
            isYesterday(timestamp, now) -> "昨天 " + format(timestamp, PATTERN_TIME)
            hours < 24 * 7 -> "${hours / 24}天前"
            else -> format(timestamp, PATTERN_DATE)
        }
    }

    private fun isYesterday(timestamp: Long, now: Long): Boolean {
        val startOfToday = Calendar.getInstance().apply { timeInMillis = now }.startOfDay()
        val startOfYesterday = (startOfToday.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return timestamp >= startOfYesterday.timeInMillis && timestamp < startOfToday.timeInMillis
    }

    private fun Calendar.startOfDay(): Calendar = apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun format(timestamp: Long, pattern: String): String =
        runCatching {
            val format = when (pattern) {
                PATTERN_DATE_TIME -> dateTimeFormat
                PATTERN_DATE_TIME_SECONDS -> dateTimeSecondsFormat
                PATTERN_TIME -> timeFormat
                else -> dateFormat
            }
            format.format(Date(timestamp))
        }.getOrElse { "--" }
}
