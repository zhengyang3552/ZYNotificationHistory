package com.example.notificationhistory.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.notificationhistory.data.NotificationEntity
import com.example.notificationhistory.data.NotificationRepository
import com.example.notificationhistory.util.AppPreferences
import com.example.notificationhistory.util.TimeUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator

/**
 * 主界面状态。
 * [loaded] 用于区分「首帧还没读到数据库」与「确实没有记录」，避免空状态误闪。
 * [sort] 为当前排序方式，筛选按钮据此显示选中项与「已启用」配色。
 */
data class MainUiState(
    val records: List<NotificationEntity> = emptyList(),
    val displayItems: List<DisplayItem> = emptyList(),
    val totalCount: Int = 0,
    val ongoingCount: Int = 0,
    val query: String = "",
    val sort: SortMode = SortMode.DEFAULT,
    val loaded: Boolean = false
) {
    val hasRecords: Boolean get() = records.isNotEmpty()
    val isSearching: Boolean get() = query.isNotEmpty()
}

/**
 * 主界面 ViewModel：把数据库 Flow、搜索过滤、排序与增删操作从 Activity 中剥离，
 * 保证屏幕旋转 / 主题切换（Activity 重建）时数据、搜索词与排序方式都不丢失。
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = NotificationRepository(application)

    private val allRecords = MutableStateFlow<List<NotificationEntity>>(emptyList())
    private val queryFlow = MutableStateFlow("")
    private val sortFlow = MutableStateFlow(
        SortMode.from(AppPreferences.sortMode(application))
    )
    private val loadedFlow = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            repository.observeAll()
                .catch {
                    // 读取失败时结束 loading，避免界面永远停在空态判断之前
                    loadedFlow.value = true
                }
                .collect { records ->
                    allRecords.value = records
                    loadedFlow.value = true
                }
        }
    }

    val uiState: StateFlow<MainUiState> =
        combine(allRecords, queryFlow, sortFlow, loadedFlow) { records, query, sort, loaded ->
            val filtered = filter(records, query)
            MainUiState(
                records = filtered,
                displayItems = withDateSections(sortItems(DisplayItem.from(filtered), sort), sort),
                totalCount = records.size,
                ongoingCount = records.count { it.isOngoing && !it.isDeleted },
                query = query,
                sort = sort,
                loaded = loaded
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MainUiState()
        )

    /**
     * 提交搜索词。
     * 由回车 / 搜索动作触发（输入过程中不过滤），保证输入长关键词时列表不会反复重排。
     */
    fun onQueryChange(query: String) {
        queryFlow.value = query.trim()
    }

    fun clearQuery() {
        queryFlow.value = ""
    }

    /** 切换排序方式并落盘，下次启动沿用 */
    fun onSortChange(sort: SortMode) {
        if (sortFlow.value == sort) return
        sortFlow.value = sort
        AppPreferences.setSortMode(getApplication(), sort.value)
    }

    fun delete(record: NotificationEntity) {
        viewModelScope.launch {
            runCatching { repository.delete(record.id) }
        }
    }

    /** 堆叠卡片侧滑：删除整组记录 */
    fun delete(records: List<NotificationEntity>) {
        viewModelScope.launch {
            runCatching { records.forEach { repository.delete(it.id) } }
        }
    }

    fun restore(record: NotificationEntity) {
        viewModelScope.launch {
            runCatching { repository.restore(record) }
        }
    }

    /** 撤销堆叠卡片删除：整组恢复 */
    fun restore(records: List<NotificationEntity>) {
        viewModelScope.launch {
            runCatching { records.forEach { repository.restore(it) } }
        }
    }

    fun clearAll(onFinished: (Int) -> Unit) {
        viewModelScope.launch {
            val deleted = runCatching { repository.clearAll() }.getOrDefault(0)
            onFinished(deleted)
        }
    }

    private fun filter(
        records: List<NotificationEntity>,
        query: String
    ): List<NotificationEntity> {
        if (query.isBlank()) return records
        return records.filter { record ->
            record.appName.contains(query, ignoreCase = true) ||
                record.title.contains(query, ignoreCase = true) ||
                record.content.contains(query, ignoreCase = true) ||
                record.packageName.contains(query, ignoreCase = true)
        }
    }

    /**
     * 对展示项排序。
     *
     * 排序放在「组装成展示项之后」而不是直接排原始记录：
     * 堆叠卡片内部始终保留时间倒序（正面永远是最新一条），
     * 排序只改变卡片之间的顺序，不会把旧消息翻到堆叠正面。
     */
    private fun sortItems(items: List<DisplayItem>, sort: SortMode): List<DisplayItem> =
        when (sort) {
            // 数据库查询本身已是时间倒序，默认与「通知时间最晚」一致
            SortMode.DEFAULT, SortMode.TIME_NEWEST -> items
            SortMode.TIME_OLDEST -> items.sortedBy { it.latestTimestamp }
            SortMode.NAME_ASC -> items.sortedWith(byAppName(ascending = true))
            SortMode.NAME_DESC -> items.sortedWith(byAppName(ascending = false))
        }

    /**
     * 在时间排序下插入日期分组标题。
     *
     * 只在「默认 / 时间最早 / 时间最晚」时插入：按应用名排序时日期不再连续，
     * 强行分组反而会误导。标题由展示项的代表时间（堆叠取最新一条）计算。
     */
    private fun withDateSections(items: List<DisplayItem>, sort: SortMode): List<DisplayItem> {
        if (sort == SortMode.NAME_ASC || sort == SortMode.NAME_DESC) return items
        if (items.isEmpty()) return items

        val result = ArrayList<DisplayItem>(items.size + 8)
        var currentKey: String? = null
        for (item in items) {
            val key = TimeUtil.dayKey(item.latestTimestamp)
            if (key != currentKey) {
                result += DisplayItem.DateHeader(
                    dayKey = key,
                    label = TimeUtil.formatDaySection(item.latestTimestamp)
                )
                currentKey = key
            }
            result += item
        }
        return result
    }

    /**
     * 应用名比较器：Collator 做语言敏感比较（中文按拼音、英文忽略大小写），
     * 同名卡片再按时间倒序，保证排序结果稳定可预期。
     */
    private fun byAppName(ascending: Boolean): Comparator<DisplayItem> {
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        return Comparator { a, b ->
            val result = collator.compare(a.sortAppName, b.sortAppName)
            val ordered = if (ascending) result else -result
            if (ordered != 0) ordered else b.latestTimestamp.compareTo(a.latestTimestamp)
        }
    }
}
