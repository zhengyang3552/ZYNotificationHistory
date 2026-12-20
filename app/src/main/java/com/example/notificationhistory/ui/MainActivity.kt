package com.example.notificationhistory.ui

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.animation.PathInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doOnTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.notificationhistory.R
import com.example.notificationhistory.adapter.NotificationAdapter
import com.example.notificationhistory.data.NotificationEntity
import com.example.notificationhistory.databinding.ActivityMainBinding
import com.example.notificationhistory.util.AppIconCache
import com.example.notificationhistory.util.AppPreferences
import com.example.notificationhistory.util.NotificationAccess
import com.example.notificationhistory.util.TimeUtil
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 主界面：通知历史列表。
 *
 * 改造要点：
 * - 数据通过 ViewModel 的 StateFlow 驱动，旋转屏幕/切换主题后列表、搜索词与排序方式不丢；
 * - 列表改用 RecyclerView 独立滚动（改造前把 RecyclerView 放进 NestedScrollView 并设
 *   wrap_content，会一次性布局全部条目，条目多时明显卡顿且失去复用）;
 * - 顶部常驻胶囊搜索框：回车才提交过滤，避免边输入边重排列表；
 * - 搜索框右侧圆形筛选按钮：弹出排序小卡片（默认 / A-Z / Z-A / 时间最早 / 时间最晚），
 *   选中项左侧显示 ✓；
 * - 支持搜索、单条删除（侧滑 + 长按菜单，均可撤销）、详情查看与复制；
 * - 返回键不再被权限状态劫持（原实现在未授权时拦截返回键，用户无法退出应用）。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: NotificationAdapter
    private val viewModel: MainViewModel by viewModels()

    private var latestState = MainUiState()
    private var permissionGranted = false

    /** 排序浮层（内容只构建一次，重复点击按钮只做显示 / 收起） */
    private var filterPopup: FilterPopup? = null

    /** 已渲染的排序方式：数据库 Flow 高频刷新时避免重复设置按钮配色 */
    private var renderedSort: SortMode? = null

    /** 已渲染的搜索词：搜索词变化时把列表重新滚到顶部 */
    private var renderedQuery = ""

    /** 已启用排序 chip 是否处于显示状态（用于只在状态翻转时播放动画） */
    private var sortChipVisible = false

    /** 清空 FAB 是否处于显示状态（用于缩放/淡入淡出动画） */
    private var fabVisible = false

    /** M3 Expressive 的 emphasized easing：cubic-bezier(0.2, 0, 0, 1) */
    private val emphasizedInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)

    /** 搜索框描边动画：聚焦时 outline → primary，并把描边从 1dp 动画到 2dp */
    private var searchStrokeAnimator: ValueAnimator? = null
    private var searchStrokeColor = 0

    /**
     * 显示配置缓存：onResume 读一次 SharedPreferences 后，
     * 渲染流程（可能被数据库 Flow 高频触发）直接复用，不再反复读取。
     */
    private var displayOptions = NotificationAdapter.DisplayOptions()

    private companion object {
        /** 相对时间刷新周期：足够「实时」，又不会造成无谓的重绘 */
        const val TIME_REFRESH_INTERVAL_MS = 15_000L

        /** 搜索框聚焦过渡：控制在 150–200ms，符合扁平风格「快速、不抢戏」的动效基调 */
        const val SEARCH_FOCUS_ANIM_MS = 180L

        /** 已启用排序 chip 的出现 / 收起时长 */
        const val SORT_CHIP_SHOW_MS = 180L
        const val SORT_CHIP_HIDE_MS = 140L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 动态取色需在视图创建前应用（Android 12+ 跟随壁纸，关闭时回退统一品牌色）
        DynamicColor.apply(this)
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupHeader()
        setupSearchBar()
        setupRecyclerView()
        setupPermissionBanner()
        setupFab()
        setupBackHandling()
        observeState()
        startTimeTicker()

        refreshPermissionState()
    }

    override fun onResume() {
        super.onResume()
        // 从系统设置返回后权限状态与显示配置都可能已变化
        refreshPermissionState()
        displayOptions = currentDisplayOptions()
        adapter.submitOptions(displayOptions)
        render(latestState)
    }

    override fun onDestroy() {
        // 活动销毁时取消进行中的动效，避免动画回调持有已销毁的视图
        searchStrokeAnimator?.cancel()
        searchStrokeAnimator = null
        binding.chipSort.animate().cancel()
        binding.fabClearAll.animate().cancel()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- 初始化

    private fun setupHeader() {
        binding.btnSettings.setOnClickListener { openSettings() }
    }

    /**
     * 搜索行：胶囊输入框 + 圆形筛选按钮。
     *
     * 只在「回车 / 键盘搜索键」时提交关键词，输入过程中不过滤：
     * 历史记录量大时，逐字符过滤会让列表持续重排、打断输入。
     */
    private fun setupSearchBar() {
        // 静息态描边：outlineVariant；聚焦后由 animateSearchStroke() 过渡到 primary
        searchStrokeColor = MaterialColors.getColor(
            binding.searchBar,
            com.google.android.material.R.attr.colorOutlineVariant
        )
        binding.searchBar.setStrokeColor(searchStrokeColor)

        binding.searchBar.setOnClickListener {
            binding.etSearch.requestFocus()
            showKeyboard()
        }

        binding.etSearch.setOnFocusChangeListener { _, hasFocus ->
            animateSearchStroke(hasFocus)
        }

        binding.etSearch.doOnTextChanged { text, _, _, _ ->
            binding.btnClearSearch.isVisible = !text.isNullOrEmpty()
        }

        binding.etSearch.setOnEditorActionListener { _, actionId, event ->
            val hardwareEnter = event != null &&
                event.action == KeyEvent.ACTION_DOWN &&
                event.keyCode == KeyEvent.KEYCODE_ENTER
            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                hardwareEnter
            ) {
                submitSearch()
                true
            } else {
                false
            }
        }

        binding.btnClearSearch.setOnClickListener { clearSearch() }

        binding.btnFilter.setOnClickListener {
            binding.btnFilter.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            toggleFilterPopup()
        }

        // chip 本身就是「清除排序」动作：整枚可点，避免只靠关闭小图标（触控区过小）
        binding.chipSort.setOnClickListener {
            binding.chipSort.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            viewModel.onSortChange(SortMode.DEFAULT)
        }
    }

    private fun setupRecyclerView() {
        adapter = NotificationAdapter(
            onRecordClick = { record -> showDetail(record) },
            onRecordLongClick = { record -> showActions(record) }
        )

        binding.recyclerView.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
            setHasFixedSize(false)
            itemAnimator = DefaultItemAnimator().apply {
                // 关闭「内容变化」动画，避免后台通知更新时整行闪烁
                supportsChangeAnimations = false
            }
        }

        val swipeCallback = object : ItemTouchHelper.SimpleCallback(
            0,
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                // 日期标题不是可删除内容，禁用侧滑，避免划出空白行
                val position = viewHolder.bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION &&
                    adapter.currentList.getOrNull(position) is DisplayItem.DateHeader
                ) {
                    return makeMovementFlags(0, 0)
                }
                return super.getMovementFlags(recyclerView, viewHolder)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return
                when (val item = adapter.currentList.getOrNull(position)) {
                    is DisplayItem.DateHeader -> Unit
                    is DisplayItem.Stack -> deleteGroupWithUndo(item)
                    is DisplayItem.Single -> item.record.let(::deleteWithUndo)
                    null -> Unit
                }
            }
        }
        ItemTouchHelper(swipeCallback).attachToRecyclerView(binding.recyclerView)
    }

    private fun setupPermissionBanner() {
        binding.btnPermission.setOnClickListener { openNotificationAccessSettings() }
        // 空状态按钮在不同场景下承担不同动作：搜索无结果 → 清除搜索；否则 → 去开权限
        binding.btnEmptyAction.setOnClickListener {
            if (latestState.isSearching) clearSearch() else openNotificationAccessSettings()
        }
    }

    private fun setupFab() {
        binding.fabClearAll.setOnClickListener {
            binding.fabClearAll.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            showClearAllDialog()
        }
    }

    /**
     * 相对时间定时刷新。
     *
     * 相对时间只在条目绑定那一刻计算一次，数据库没有新事件时列表不会重新绑定，
     * 于是「13 秒前」会一直停在旧值。这里在界面可见期间每 15 秒发一次局部刷新，
     * 只重写时间 TextView（payload 复用），不触发布局、动画与滚动位置变化。
     */
    private fun startTimeTicker() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(TIME_REFRESH_INTERVAL_MS)
                    adapter.refreshTimes()
                }
            }
        }
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // 顺序：收起排序浮层 → 清空搜索 → 交给系统退出
                if (filterPopup?.isShowing() == true) {
                    filterPopup?.dismiss()
                    return
                }
                if (binding.etSearch.text?.isNotEmpty() == true ||
                    latestState.query.isNotEmpty()
                ) {
                    clearSearch()
                    return
                }
                if (binding.etSearch.hasFocus()) {
                    binding.etSearch.clearFocus()
                    hideKeyboard()
                    return
                }
                // 交还给系统处理，保持正常的退出行为
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        })
    }

    // ---------------------------------------------------------------- 状态渲染

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    latestState = state
                    render(state)
                }
            }
        }
    }

    private fun render(state: MainUiState) {
        // 换关键词或换排序后列表内容整体变化，重新从顶部开始展示
        val resetScroll = (renderedSort != null && renderedSort != state.sort) ||
            renderedQuery != state.query
        renderedQuery = state.query

        adapter.submitList(state.displayItems) {
            if (resetScroll) binding.recyclerView.scrollToPosition(0)
        }
        renderFilterButton(state.sort)
        renderSortChip(state.sort)
        renderStatus(state)

        binding.recyclerView.isVisible = state.hasRecords
        binding.emptyState.isVisible = !state.hasRecords
        renderFab(state.totalCount > 0)

        if (!state.hasRecords) {
            renderEmptyState(state)
        }
    }

    /**
     * 顶部状态胶囊：把「监听中 / 未授权」做成可一眼识别的色块状态，
     * 筛选时同时显示「筛选出 N 条 / 共 M 条」——颜色与文字同时表达状态。
     */
    private fun renderStatus(state: MainUiState) {
        val granted = permissionGranted
        val containerAttr = if (granted) {
            com.google.android.material.R.attr.colorPrimaryContainer
        } else {
            com.google.android.material.R.attr.colorErrorContainer
        }
        val onContainerAttr = if (granted) {
            com.google.android.material.R.attr.colorOnPrimaryContainer
        } else {
            com.google.android.material.R.attr.colorOnErrorContainer
        }
        val dotAttr = if (granted) {
            com.google.android.material.R.attr.colorPrimary
        } else {
            com.google.android.material.R.attr.colorError
        }

        binding.tvStatus.text = when {
            !granted -> getString(R.string.main_subtitle_idle)
            state.isSearching || state.sort != SortMode.DEFAULT ->
                getString(R.string.main_subtitle_filtered, state.records.size, state.totalCount)

            else -> getString(R.string.main_subtitle_recording, state.totalCount)
        }
        binding.tvStatus.setTextColor(MaterialColors.getColor(binding.tvStatus, onContainerAttr))
        binding.statusPill.backgroundTintList =
            ColorStateList.valueOf(MaterialColors.getColor(binding.statusPill, containerAttr))
        binding.statusDot.backgroundTintList =
            ColorStateList.valueOf(MaterialColors.getColor(binding.statusDot, dotAttr))
    }

    /** 清空 FAB 的显隐：缩放 + 淡入淡出，避免列表底部突然出现/消失一个按钮 */
    private fun renderFab(visible: Boolean) {
        if (visible == fabVisible) return
        fabVisible = visible
        binding.fabClearAll.animate().cancel()

        if (visible) {
            binding.fabClearAll.alpha = 0f
            binding.fabClearAll.scaleX = 0.8f
            binding.fabClearAll.scaleY = 0.8f
            binding.fabClearAll.isVisible = true
            binding.fabClearAll.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180L)
                .setInterpolator(emphasizedInterpolator)
                .start()
        } else {
            binding.fabClearAll.animate()
                .alpha(0f)
                .scaleX(0.8f)
                .scaleY(0.8f)
                .setDuration(140L)
                .setInterpolator(emphasizedInterpolator)
                .withEndAction { binding.fabClearAll.isVisible = false }
                .start()
        }
    }

    private fun refreshPermissionState() {
        permissionGranted = NotificationAccess.isGranted(this)
        binding.cardPermission.isVisible = !permissionGranted
    }

    private fun currentDisplayOptions() = NotificationAdapter.DisplayOptions(
        showPackageName = AppPreferences.showPackageName(this),
        timeFormat = AppPreferences.timeFormat(this)
    )

    /**
     * 筛选按钮状态：
     * - 默认排序 → secondaryContainer（中性，表示未筛选）；
     * - 其他排序 → primaryContainer（强调，提示列表顺序已被改变）。
     * 只在排序真正变化时重设，数据库 Flow 刷新不会重复分配 ColorStateList。
     */
    private fun renderFilterButton(sort: SortMode) {
        if (renderedSort == sort) return
        renderedSort = sort

        val active = sort != SortMode.DEFAULT
        val backgroundAttr = if (active) {
            com.google.android.material.R.attr.colorPrimaryContainer
        } else {
            com.google.android.material.R.attr.colorSecondaryContainer
        }
        val foregroundAttr = if (active) {
            com.google.android.material.R.attr.colorOnPrimaryContainer
        } else {
            com.google.android.material.R.attr.colorOnSecondaryContainer
        }

        val background = MaterialColors.getColor(binding.btnFilter, backgroundAttr)
        val foreground = MaterialColors.getColor(binding.btnFilter, foregroundAttr)
        val stroke = MaterialColors.getColor(
            binding.btnFilter,
            if (active) {
                com.google.android.material.R.attr.colorPrimary
            } else {
                com.google.android.material.R.attr.colorOutlineVariant
            }
        )

        binding.cardFilter.setCardBackgroundColor(background)
        binding.cardFilter.setStrokeColor(stroke)
        binding.btnFilter.imageTintList = ColorStateList.valueOf(foreground)
        binding.btnFilter.contentDescription = if (active) {
            getString(R.string.filter_action_active, getString(sort.labelRes))
        } else {
            getString(R.string.filter_action)
        }
    }

    /**
     * 已启用排序的显性提示。
     *
     * 只靠筛选按钮变色表达「列表已被重新排序」不够明确（颜色不是唯一标识），
     * 这里用一枚可点即清除的 chip 把当前顺序写出来；出现/收起各 180ms / 140ms。
     */
    private fun renderSortChip(sort: SortMode) {
        val active = sort != SortMode.DEFAULT
        if (active) {
            val label = getString(sort.labelRes)
            binding.chipSort.text = getString(R.string.sort_chip_label, label)
            binding.chipSort.contentDescription =
                getString(R.string.sort_chip_description, label)
        }

        if (active == sortChipVisible) return
        sortChipVisible = active
        binding.chipSort.animate().cancel()

        if (active) {
            binding.chipSort.alpha = 0f
            binding.chipSort.translationY = -dp(6).toFloat()
            binding.chipSort.isVisible = true
            binding.chipSort.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(SORT_CHIP_SHOW_MS)
                .setInterpolator(emphasizedInterpolator)
                .start()
        } else {
            binding.chipSort.animate()
                .alpha(0f)
                .translationY(-dp(6).toFloat())
                .setDuration(SORT_CHIP_HIDE_MS)
                .setInterpolator(emphasizedInterpolator)
                .withEndAction { binding.chipSort.isVisible = false }
                .start()
        }
    }

    /**
     * 空状态分场景，避免「死胡同」：
     * - 搜索无结果 → 说明原因 + 「清除搜索」；
     * - 未授权 → 「去开启」跳系统设置；
     * - 已授权但还没有记录 → 只说明「通知会自动出现在这里」，不塞无效按钮。
     */
    private fun renderEmptyState(state: MainUiState) {
        val searching = state.isSearching

        binding.ivEmptyIcon.setImageResource(
            if (searching) R.drawable.ic_search_24 else R.drawable.ic_inbox_24
        )
        binding.tvEmptyTitle.setText(
            if (searching) R.string.empty_search_title else R.string.empty_title
        )
        binding.tvEmptyMessage.text = if (searching) {
            getString(R.string.empty_search_message, state.query)
        } else {
            getString(R.string.empty_message)
        }
        binding.btnEmptyAction.isVisible = searching || !permissionGranted
        binding.btnEmptyAction.setText(
            if (searching) R.string.action_clear_search else R.string.empty_action
        )
    }

    // ---------------------------------------------------------------- 搜索与筛选

    /** 回车 / 键盘搜索键提交关键词；输入框留在原位，方便继续修改 */
    private fun submitSearch() {
        val query = binding.etSearch.text?.toString().orEmpty().trim()
        binding.etSearch.clearFocus()
        hideKeyboard()
        // 空关键词且此前也没有过滤条件时，不必触发一次空的状态更新
        if (query.isEmpty() && latestState.query.isEmpty()) return
        viewModel.onQueryChange(query)
    }

    /** 清空输入框与已提交的关键词，恢复完整列表 */
    private fun clearSearch() {
        binding.etSearch.text?.clear()
        binding.etSearch.clearFocus()
        hideKeyboard()
        viewModel.clearQuery()
    }

    private fun toggleFilterPopup() {
        val popup = filterPopup ?: FilterPopup(this) { sort -> viewModel.onSortChange(sort) }
            .also { filterPopup = it }

        if (popup.isShowing()) {
            popup.dismiss()
            return
        }
        // 弹出卡片前收起键盘，避免浮层被输入法顶起
        binding.etSearch.clearFocus()
        hideKeyboard()
        popup.show(binding.btnFilter, latestState.sort)
    }

    private fun showKeyboard() {
        val manager = getSystemService(InputMethodManager::class.java) ?: return
        binding.etSearch.post {
            manager.showSoftInput(binding.etSearch, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideKeyboard() {
        val manager = getSystemService(InputMethodManager::class.java) ?: return
        manager.hideSoftInputFromWindow(binding.etSearch.windowToken, 0)
    }

    /**
     * 搜索框聚焦过渡：描边颜色 outlineVariant → primary，宽度 1dp → 2dp。
     * 用属性动画而不是直接换背景，既能提示「已聚焦」，也不改变布局尺寸（不抖动）。
     */
    private fun animateSearchStroke(focused: Boolean) {
        val targetColor = MaterialColors.getColor(
            binding.searchBar,
            if (focused) {
                com.google.android.material.R.attr.colorPrimary
            } else {
                com.google.android.material.R.attr.colorOutlineVariant
            }
        )
        val targetWidth = if (focused) {
            resources.getDimensionPixelSize(R.dimen.stroke_focus)
        } else {
            resources.getDimensionPixelSize(R.dimen.divider_thickness)
        }

        val startColor = searchStrokeColor
        val startWidth = binding.searchBar.strokeWidth
        val evaluator = ArgbEvaluator()

        searchStrokeAnimator?.cancel()
        searchStrokeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SEARCH_FOCUS_ANIM_MS
            interpolator = emphasizedInterpolator
            addUpdateListener { animator ->
                val fraction = animator.animatedFraction
                val color = evaluator.evaluate(fraction, startColor, targetColor) as Int
                searchStrokeColor = color
                binding.searchBar.setStrokeColor(color)
                binding.searchBar.strokeWidth =
                    (startWidth + (targetWidth - startWidth) * fraction).roundToInt()
            }
            start()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    // ---------------------------------------------------------------- 交互

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun openNotificationAccessSettings() {
        if (!NotificationAccess.openSettings(this)) {
            showMessage(getString(R.string.permission_settings_unavailable))
        }
    }

    private fun showClearAllDialog() {
        val total = latestState.totalCount
        if (total <= 0) {
            showMessage(getString(R.string.empty_title))
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_clear_title)
            .setMessage(getString(R.string.dialog_clear_message, total))
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_clear) { _, _ ->
                viewModel.clearAll { deleted ->
                    if (isFinishing || isDestroyed) return@clearAll
                    showMessage(getString(R.string.msg_cleared, deleted))
                }
            }
            .show()
    }

    private fun deleteWithUndo(record: NotificationEntity) {
        viewModel.delete(record)
        Snackbar.make(binding.root, R.string.msg_deleted, Snackbar.LENGTH_LONG)
            .setAction(R.string.action_undo) {
                viewModel.restore(record)
                showMessage(getString(R.string.msg_restored))
            }
            .show()
    }

    /** 堆叠卡片侧滑：删除整组记录，撤销时整组恢复 */
    private fun deleteGroupWithUndo(item: DisplayItem.Stack) {
        viewModel.delete(item.records)
        Snackbar.make(
            binding.root,
            getString(R.string.msg_deleted_group, item.records.size),
            Snackbar.LENGTH_LONG
        )
            .setAction(R.string.action_undo) {
                viewModel.restore(item.records)
                showMessage(getString(R.string.msg_restored))
            }
            .show()
    }

    private fun showActions(record: NotificationEntity) {
        val actions = arrayOf(
            getString(R.string.action_detail),
            getString(R.string.action_copy),
            getString(R.string.action_delete)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(record.title.ifBlank { getString(R.string.detail_title) })
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> showDetail(record)
                    1 -> copyToClipboard(record)
                    else -> deleteWithUndo(record)
                }
            }
            .show()
    }

    /**
     * 详情弹窗。
     *
     * 改造前是一整段「应用：… 包名：… 时间：…」的拼接文本，信息密度高但难扫读；
     * 现在按「来源 → 状态/接收时间 → 标题 → 正文块」分层，长正文可滚动、可选中复制，
     * 删除仍走统一的确认 + Snackbar 撤销流程。
     */
    private fun showDetail(record: NotificationEntity) {
        val view = layoutInflater.inflate(R.layout.dialog_notification_detail, null)

        val icon = view.findViewById<ImageView>(R.id.iv_detail_icon)
        icon.tag = record.packageName
        val cachedIcon = AppIconCache.get(record.packageName)
        if (cachedIcon != null) {
            icon.setImageDrawable(cachedIcon)
        } else {
            icon.setImageResource(android.R.drawable.sym_def_app_icon)
            AppIconCache.loadAsync(this, record.packageName) { drawable ->
                // 弹窗可能已关闭，仍校验包名，避免把图标贴到错误的应用上
                if (icon.tag == record.packageName) icon.setImageDrawable(drawable)
            }
        }

        view.findViewById<TextView>(R.id.tv_detail_app).text =
            record.appName.ifBlank { getString(R.string.unknown_app) }

        val packageView = view.findViewById<TextView>(R.id.tv_detail_package)
        packageView.isVisible = record.packageName.isNotBlank()
        packageView.text = record.packageName

        NotificationTagStyle.applyTo(view.findViewById(R.id.chip_detail_tag), record)

        view.findViewById<TextView>(R.id.tv_detail_time).text = getString(
            R.string.detail_received_at,
            TimeUtil.formatAbsoluteWithSeconds(record.timestamp)
        )

        view.findViewById<TextView>(R.id.tv_detail_title).text =
            record.title.ifBlank { getString(R.string.detail_title) }

        view.findViewById<TextView>(R.id.tv_detail_content).text =
            record.content.ifBlank { getString(R.string.content_placeholder) }

        val dialog = MaterialAlertDialogBuilder(this)
            .setView(view)
            .setNegativeButton(R.string.action_close, null)
            .setNeutralButton(R.string.action_copy) { _, _ -> copyToClipboard(record) }
            .setPositiveButton(R.string.action_delete) { _, _ -> deleteWithUndo(record) }
            .create()

        // 删除是破坏性动作：只让该按钮使用 error 色，其余操作保持中性
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)?.setTextColor(
                MaterialColors.getColor(view, com.google.android.material.R.attr.colorError)
            )
        }
        dialog.show()
    }

    private fun copyToClipboard(record: NotificationEntity) {
        val text = record.content.ifBlank { record.title }
        if (text.isBlank()) {
            showMessage(getString(R.string.msg_empty_content))
            return
        }
        val clipboard = getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            showMessage(getString(R.string.msg_empty_content))
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
        showMessage(getString(R.string.msg_clipboard))
    }

    private fun showMessage(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT).show()
    }
}
