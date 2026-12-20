# 设计系统说明（Material 3）

本文档记录本次界面改造的设计依据、色彩方案与落地约束，供后续维护时保持一致。

## 1. 设计目标

| 维度 | 目标 | 落地方式 |
| --- | --- | --- |
| 一致性 | 明暗两套模式、两个页面使用同一套语义角色 | `values/colors.xml` + `values-night/colors.xml` 同名角色，主题只做「角色 → 属性」转接 |
| 层次 | 用色彩容器与字号建立层级，而不是堆阴影 | `surfaceContainerLow/High/Highest` 阶梯 + M3 字号（titleMedium / bodyMedium / labelSmall） |
| 可维护 | 改一处生效全局，禁止把十六进制散落在布局里 | 布局与代码只引用 `?attr/color*` 与 `@dimen/*` 令牌 |
| 可访问 | 触控区 ≥ 48dp，文字对比度 ≥ 4.5:1 | 见第 6 节实测数据 |

## 2. 色彩方案

### 2.1 种子色与统一设计规范

本应用的配色属于一套**跨应用统一设计规范**：与 ZYEmail、RemoteFileManager 使用同一品牌种子色 **`#0B57D0`（HCT 色相 270.3°，彩度 65，tone 40.3）**，色板由 Material Color Utilities 的 `SchemeTonalSpot` 统一推导，保证几个应用的观感一致、可被用户当作同一套产品识别。

选择蓝色系作为品牌色的依据：

1. **语义贴合**：蓝色承载「系统、可信、归档」的心智，与「通知历史」这类工具型应用契合，长时间阅读不疲劳；
2. **状态可分辨**：主色（270°）、第三色（约 335° 的紫红）、错误色（25° 的红）在色相环上相互远离，「常驻 / 临时 / 已移除」三类状态标签不会混淆，红色只留给真正的异常；
3. **明暗都可读**：深色模式推导出 `#B2C5FF` 这类高明度主色，暗色环境下不刺眼；浅色模式 `#0856CF` 对白字对比度 6.48:1，可直接承载主按钮与彩色文字。

> 全部 47 个语义角色由 **Material Color Utilities**（`SchemeTonalSpot(seed, isDark, contrastLevel = 0)`）计算生成，
> 其中 26 个核心角色与统一规范基线值完全一致，surface container 阶梯、fixed 角色等补充角色按同一种子色推导，
> 保证与规范同源且满足本应用对容器色阶的完整需求。后续如需换品牌色，只需替换种子色重新生成两个 colors.xml。

**动态取色（Material You）**：Android 12+ 上可在「设置 → 外观」开启「动态取色」，由 `DynamicColors.applyToActivityIfAvailable`
以壁纸取色包装当前主题；关闭或低版本时回退到上述统一品牌色方案。开关状态存于 `notification_prefs`，
切换后 `recreate()` 立即生效。

### 2.2 语义角色对照

命名规则：`md_theme_<role>`（snake_case），`values` 为浅色、`values-night` 为深色，角色名与 M3 官方一致。

| 语义角色 | 浅色 | 深色 |
| --- | --- | --- |
| `primary` | `#0856CF` | `#B2C5FF` |
| `on_primary` | `#FFFFFF` | `#002B72` |
| `primary_container` | `#DAE2FF` | `#0040A1` |
| `on_primary_container` | `#001847` | `#DAE2FF` |
| `inverse_primary` | `#B2C5FF` | `#495D92` |
| `secondary` | `#585E71` | `#C0C6DD` |
| `on_secondary` | `#FFFFFF` | `#2A3042` |
| `secondary_container` | `#DCE2F9` | `#404659` |
| `on_secondary_container` | `#151B2C` | `#DCE2F9` |
| `tertiary` | `#735471` | `#E1BBDD` |
| `on_tertiary` | `#FFFFFF` | `#412741` |
| `tertiary_container` | `#FED7F9` | `#5A3D59` |
| `on_tertiary_container` | `#2B122B` | `#FED7F9` |
| `error` | `#B4271F` | `#FFB4AA` |
| `on_error` | `#FFFFFF` | `#690003` |
| `error_container` | `#FFDAD5` | `#910809` |
| `on_error_container` | `#410001` | `#FFDAD5` |
| `background` | `#FBF8FD` | `#131316` |
| `on_background` | `#1B1B1F` | `#E4E2E6` |
| `surface` | `#FBF8FD` | `#131316` |
| `on_surface` | `#1B1B1F` | `#E4E2E6` |
| `surface_variant` | `#E1E2EC` | `#45464F` |
| `on_surface_variant` | `#45464F` | `#C5C6D0` |
| `surface_dim` | `#DAD9E0` | `#121318` |
| `surface_bright` | `#FAF8FF` | `#38393F` |
| `surface_container_lowest` | `#FFFFFF` | `#0D0E13` |
| `surface_container_low` | `#F4F3FA` | `#1A1B21` |
| `surface_container` | `#EEEDF4` | `#1E1F25` |
| `surface_container_high` | `#E8E7EF` | `#282A2F` |
| `surface_container_highest` | `#E2E2E9` | `#33343A` |
| `outline` | `#757780` | `#8F909A` |
| `outline_variant` | `#C5C6D0` | `#45464F` |
| `inverse_surface` | `#303034` | `#E4E2E6` |
| `inverse_on_surface` | `#F2F0F4` | `#303034` |
| `scrim` | `#000000` | `#000000` |
| `primary_fixed` | `#DAE2FF` | `#DAE2FF` |
| `primary_fixed_dim` | `#B2C5FF` | `#B2C5FF` |
| `on_primary_fixed` | `#001847` | `#001847` |
| `on_primary_fixed_variant` | `#304578` | `#304578` |
| `secondary_fixed` | `#DCE2F9` | `#DCE2F9` |
| `secondary_fixed_dim` | `#C0C6DD` | `#C0C6DD` |
| `on_secondary_fixed` | `#151B2C` | `#151B2C` |
| `on_secondary_fixed_variant` | `#404659` | `#404659` |
| `tertiary_fixed` | `#FED7F9` | `#FED7F9` |
| `tertiary_fixed_dim` | `#E1BBDD` | `#E1BBDD` |
| `on_tertiary_fixed` | `#2B122B` | `#2B122B` |
| `on_tertiary_fixed_variant` | `#5A3D59` | `#5A3D59` |

此外还提供 `primary/secondary/tertiary_fixed(_dim)` 与对应的 `on_*_fixed(_variant)` 共 12 个固定角色，
用于「不随明暗翻转的同色块」（例如未来做分享卡片、图表配色）；当前界面未直接使用，但作为完整角色集保留。

### 2.3 状态色语义映射

| 状态 | 背景角色 | 前景角色 | 设计依据 |
| --- | --- | --- | --- |
| 临时（默认） | `secondary_container` | `on_secondary_container` | 默认态是「绝大多数」，应用低饱和容器色，避免每条通知都在争夺注意力 |
| 常驻 | `tertiary_container` | `on_tertiary_container` | 「持续存在」是一种特殊但非异常的状态，用第三色与默认态区分 |
| 已移除 | `surface_container_highest` | `on_surface_variant` | 「已从通知栏移除」是信息性状态而非错误，用中性容器色；红色只留给权限缺失等真正的异常 |
| 权限缺失提示条 | `error_container` | `on_error_container` | 阻塞型状态，需要用户立即处理 |

### 2.4 对比度实测（WCAG 2.1）

| 前景 / 背景 | 浅色 | 深色 |
| --- | --- | --- |
| `on_surface` / `surface` | 16.31:1 | 14.41:1 |
| `on_surface_variant` / `surface` | 8.90:1 | 10.92:1 |
| `on_primary` / `primary` | 6.48:1 | 7.76:1 |
| `on_primary_container` / `primary_container` | 13.35:1 | 7.25:1 |
| `on_secondary_container` / `secondary_container` | 13.30:1 | 7.28:1 |
| `on_tertiary_container` / `tertiary_container` | 13.32:1 | 7.26:1 |
| `on_error_container` / `error_container` | 13.26:1 | 7.24:1 |
| `on_error` / `error` | 6.46:1 | 7.72:1 |
| `primary` / `surface` | 6.15:1 | 10.88:1 |
| `error` / `surface` | 6.14:1 | 10.92:1 |

全部组合 ≥ 4.5:1，正文与次要文字均满足 AA；主要阅读文本（16:1 左右）接近 AAA。

### 2.5 明暗模式策略

- **单一主题，派生覆盖**：`Theme.NotificationHistory.Base` 定义全部语义色映射，`Theme.NotificationHistory`
  继承它；导航栏这类受 API 限制的属性只在 `values-v27` / `values-night-v27` 中覆盖，避免用 `tools:ignore` 掩盖问题。
  低版本设备沿用系统默认导航栏（黑底白图标），不会出现「透明栏 + 白色图标」不可见的组合。
- **冷启动即正确**：`App.onCreate()` 读取已保存的模式并调用 `AppCompatDelegate.setDefaultNightMode`，
  修正了改造前「只有设置页应用主题、冷启动会先按系统主题绘制一帧」的闪烁问题。
- **动态取色按需启用**：默认关闭（保持统一品牌识别），开启后由 Material DynamicColors 接管，
  关闭立即回退品牌色，两种模式都保证文字对比度达标。
- **关闭框架二次调制**：`elevationOverlayEnabled=false`（M3 用容器色表达高度，不再叠加 elevation overlay）、
  `forceDarkAllowed=false`（避免系统强制深色改写我们已定义的色值）。

## 3. 设计令牌

间距采用 4dp 栅格；圆角对齐 M3 shape scale（4 / 8 / 12 / 16 / 28）。

| 类别 | 令牌 | 值 | 用途 |
| --- | --- | --- | --- |
| 间距 | `space_xxs` … `space_3xl` | 2 / 4 / 8 / 12 / 16 / 24 / 32 / 48dp | 页面留白、卡片内边距、元素间隔 |
| 圆角 | `radius_xs` … `radius_xl` | 4 / 8 / 12 / 16 / 20 / 28dp | 标签 8dp、正文块 12dp、卡片 20dp、FAB 28dp |
| 页面 | `screen_margin` | 16dp | 页面左右安全边距 |
| 列表 | `list_horizontal_inset` / 条目外边距 | 12dp + 4dp | 视觉上仍是 16dp 页边距，同时给卡片留出涟漪与阴影空间 |
| 图标 | `app_icon_size` / `icon_size_md` | 48dp / 24dp | 应用图标容器、行内图标 |
| 状态 | `status_dot_size` | 6dp | 顶部状态胶囊的实时圆点 |
| 无障碍 | `min_touch_target` | 48dp | 设置项、按钮最小高度 |

字号全部使用 M3 语义字号，不自造 sp 值：`titleLarge`(22) 页面标题、`titleMedium`(16) 通知标题、
`bodyMedium`(14) 正文、`labelLarge`(14) 应用名、`labelSmall`(11) 时间与包名。

## 4. 组件规范

| 组件 | 规范 |
| --- | --- |
| 内容卡片 | `surfaceContainer` + 20dp 圆角（`radius_card`）+ 0 阴影 + 无描边（M3 Expressive tonal elevation，`Widget.ZYNH.Card`） |
| 列表项 | 同上，纵向间距 8dp；涟漪由 `selectableItemBackground` 提供；单条卡片不再显示右侧箭头 |
| 状态标签 | `labelSmall` + 8dp 圆角 + 水平 8dp / 垂直 2dp 内边距，颜色由状态注入 |
| 顶部头部 | 自定义大标题 `headlineMedium`（28sp）+ 48dp 设置图标 + 状态胶囊，替代标准 Toolbar，形成页面视觉重心 |
| 状态胶囊 | `primaryContainer` 胶囊 + 6dp 圆点 + `labelMedium` 文案；未授权时切换 `errorContainer` / `error`，文字同步说明 |
| 搜索胶囊 | 最小 48dp 高（大字号时随内容增高）+ 24dp 全圆角（`radius_pill`）+ `surfaceContainerHigh`，静息 1dp `outlineVariant` 描边，聚焦 180ms 过渡到 2dp `primary`；前置 18dp 搜索图标，提示文字「关键词」 |
| 筛选按钮 | 固定 48×48dp 圆形 `MaterialCardView`（`Widget.ZYNH.Card.Filter`）+ 48dp `ImageButton`，1dp `outlineVariant` 描边；默认 `secondaryContainer` / `onSecondaryContainer`，启用排序后改为 `primaryContainer` / `onPrimaryContainer`，描边同步切到 `primary` |
| 排序卡片 | `PopupWindow` + `Widget.ZYNH.Card.Popup`（`surfaceContainerHigh`、16dp 圆角、8dp 阴影、无描边），每行 48dp，选中项左侧 18dp ✓ + 主色文字 |
| 日期分组 | 仅时间排序出现：`primaryContainer` 胶囊标签（今天 / 昨天 / M月d日）+ 右侧细线，插入在每组第一张卡片之前 |
| 已启用排序 chip | Assist chip：`secondaryContainer` 底 + `onSecondaryContainer` 文字 + 18dp 关闭图标，整枚可点即恢复「默认」；出现 180ms / 收起 140ms |
| 详情弹窗 | 自定义 `MaterialAlertDialog`：48dp 应用图标 + 应用名/包名 → 状态标签 + 接收时间 → 标题 → `surfaceContainerLow` 正文块（可滚动、可选中）；按钮固定底部，删除用 error 色 |
| 空状态 | 88dp 圆形 `secondaryContainer` 底 + 32dp 图标 + 标题/说明/胶囊形主行动按钮；按场景分为「未授权」「无记录」「搜索无结果」 |
| 权限提示条 | `error_container` 卡片（无描边），图标 + 标题 + 说明 + 文本按钮，未授权时常驻 |
| 清空入口 | `ExtendedFloatingActionButton.Tertiary`（`tertiaryContainer` 底），显隐带 140–180ms 缩放淡入淡出 + 触觉反馈 |

## 5. 布局与交互改进

| 位置 | 改造前 | 改造后 | 目的 |
| --- | --- | --- | --- |
| 列表容器 | `NestedScrollView` 内嵌 `RecyclerView` 且 `wrap_content` | `RecyclerView` 独立滚动 + `clipToPadding=false` | 恢复 ViewHolder 复用，条目多时不再一次性布局全部内容 |
| 条目层级 | 应用名与标题同为 `titleMedium` 加粗，卡片内 1dp 分隔线 | 应用名 `labelLarge`/次级色 → 标题 `titleMedium`/主色 → 正文 `bodyMedium`/次级色 → 元信息 `labelSmall` | 形成「来源 → 时间 → 标题 → 正文 → 状态」的阅读顺序 |
| 时间位置 | 右下角标签行内 | 标题行右上角，与 M3 通知样式一致 | 扫读时先看到时间，减少视线折返 |
| 设置页配色 | 硬编码深棕（`#2A2420`/`#D4A87C`），与主界面紫色主题冲突，且不随明暗切换 | 与主界面同一套语义角色 | 跨页面一致性；深色/浅色都可读 |
| 设置项控件 | 3 个 `RadioGroup` + 手写 3 按钮底栏 | `MaterialButtonToggleGroup` 分段按钮 + `MaterialSwitch` + 可点击行 + `BottomNavigationView` | 减少点击次数，控件密度更合理，底栏与主界面同构 |
| 返回键 | 未授权时拦截返回并弹 Snackbar，用户无法退出 | 正常退出；搜索展开时先收起搜索 | 修复可用性缺陷 |
| 主题切换 | `recreate()` + `onResume` 再次应用主题 | 一次 `setDefaultNightMode` 由框架统一重建 | 消除重复重建与闪烁 |
| 空状态 | 灰色信息图标 + 两行文字 | 圆形容器图标 + 标题/说明/「去开启」按钮 | 空状态可操作 |
| 搜索 | 无 | 顶部栏 `SearchView`，按应用/标题/正文/包名过滤 | 历史记录量大时的核心诉求 |
| 搜索（二次改造） | 顶部栏折叠 `SearchView`，逐字符实时过滤 | 顶部常驻胶囊搜索框（48dp 高、24dp 全圆角、`surfaceContainerHigh`），回车 / 键盘搜索键才提交关键词 | 搜索入口常驻可见，一眼可用；输入长关键词时列表不再逐字符重排 |
| 排序筛选 | 无（固定时间倒序） | 搜索框右侧 48dp 圆形按钮，点击弹出排序卡片：默认 / A-Z / Z-A / 通知时间最早 / 通知时间最晚，选中项左侧显示 ✓ | 记录量大时按应用或时间定位，减少滚动 |
| 卡片边界 | `surfaceContainerLow` 与页面底色仅差约 4% 明度，无阴影时边界发虚 | 卡片改为 `surfaceContainer` + 20dp 圆角、无描边，用 M3 Expressive 的 tonal elevation 分层 | 卡片与页面自然分层，同时保持「无重阴影」；设置页与列表页一致 |
| 搜索聚焦 | 输入框只有静态描边，聚焦与否视觉差异不明显 | 聚焦时描边 180ms 过渡：1dp `outlineVariant` → 2dp `primary`，不改变布局尺寸 | 明确「输入中」状态，避免疑似纯文本 |
| 排序状态 | 仅筛选按钮变色 + 弹层内 ✓，主界面看不到当前顺序 | 搜索框下方出现可点即清除的 chip「排序：A-Z」 | 状态可发现、可一键恢复，颜色不再是唯一标识 |
| 空状态 | 搜索无结果时只显示一句话，没有出路 | 搜索无结果 → 「清除搜索」；未授权 → 「去开启」；无记录 → 只说明原因 | 避免死胡同，空状态始终有下一步 |
| 详情查看 | 一整段拼接文本，正文与元信息混在一起 | 结构化弹窗：来源 → 状态/时间 → 标题 → 正文块，长文可滚动、可选中复制 | 扫读更快，长正文不挤占操作按钮 |
| 清空入口 | 主色 Extended FAB，破坏性操作视觉权重最高 | `ExtendedFloatingActionButton.Tertiary`（`tertiaryContainer`），缩放淡入淡出 + 触觉反馈；破坏性动作只保留一处红色文字（详情里的「删除」） | 降低误触风险，主色留给真正的核心操作，同时保留 Expressive 的彩色强调 |
| 顶部信息层级 | 标准 Toolbar（22sp 标题 + 小字副标题），状态只是一行文字 | 28sp 大标题 + 状态胶囊（圆点 + 文案 + 容器色）+ 48dp 设置入口 | 页面重心更明确，监听/未授权状态可一眼识别 |
| 长列表节奏 | 全部卡片等距排列，跨天时没有任何段落 | 时间排序下插入「今天 / 昨天 / M月d日」日期胶囊分组标题 | 长历史也能快速定位，视觉上形成段落节奏 |
| 筛选图标 | 三条横线（更像列表） | 漏斗图标 `ic_filter_alt_24` | 与「筛选/排序」语义一致 |

### 5.1 搜索与排序细则

- **搜索**：只匹配「应用名 / 标题 / 正文 / 包名」，忽略大小写；空关键词等于不过滤。
  提交时机为回车或输入法搜索键，输入框右侧的清除按钮会立即恢复完整列表。
- **默认**：沿用数据库 `ORDER BY timestamp DESC, id DESC`，即纯时间倒序。
- **A-Z / Z-A**：按来源应用名排序，使用 `java.text.Collator`（强度 `PRIMARY`）做语言敏感比较，
  中文按拼音、英文忽略大小写；同名卡片之间仍按时间倒序，保证顺序稳定。
- **通知时间最早 / 最晚**：按卡片代表时间排序。堆叠卡片取「最新一条」的时间作为代表时间，
  卡片内部始终保留时间倒序（正面永远是最新消息），排序只改变卡片之间的顺序。
- **状态可见**：排序非「默认」时，筛选按钮由 `secondaryContainer` 切换为 `primaryContainer`，
  作为「列表已被重新排序」的常驻提示；选中项同时以 ✓ 与主色文字标记。
- **持久化**：排序方式写入 `notification_prefs.sort_mode`，冷启动沿用上次选择。

### 5.2 本轮视觉审查依据（UI Pro Max）

设计检索命中 **Material 3 Expressive (Mobile)**（style id `material-you-md3-mobile`），其框架兼容列表明确包含 `android-views`。
本轮按该风格的实现清单落地：

| 检索结论 / 清单项 | 落地 |
| --- | --- |
| Tonal elevation：用容器色阶代替强阴影 | 卡片 `surfaceContainer`、搜索 `surfaceContainerHigh`、浮层 `surfaceContainerHigh` + 8dp 阴影；列表卡片 0 阴影 |
| 所有主要 CTA 胶囊形（999 / 50%） | 搜索胶囊、筛选圆按钮、排序 chip、空状态行动按钮均为胶囊/圆形；FAB 为胶囊 |
| 对比形状（Contrasting shapes） | 20dp 大圆角卡片 + 24dp 胶囊搜索 + 48dp 正圆筛选 + 小圆角状态标签，形成形状节奏 |
| 灵活字号（Flexible typography） | 页面标题升到 `headlineMedium`（28sp），副信息用 `labelMedium`，卡片标题 `titleMedium` |
| Emphasized easing `cubic-bezier(0.2, 0, 0, 1)` | 搜索聚焦、排序 chip、FAB 显隐统一使用 `PathInterpolator(0.2, 0, 0, 1)`，时长 140–180ms |
| 状态层（State layer）替代透明度硬编码 | 卡片/按钮/chip 全部用 ripple + 容器色，未使用半透明压暗 |
| FAB 使用 tertiary 色 | 清空 FAB 改为 `ExtendedFloatingActionButton.Tertiary`，与主色搜索形成对比 |
| 触觉反馈（Haptics） | 筛选、清除排序、清空 FAB 触发 `CONTEXT_CLICK` |
| 输入要有可交互外观（Input Affordance） | 搜索胶囊静息态 1dp 描边，聚焦态过渡到 2dp `primary` |
| 当前状态要可见（Active State），颜色不是唯一标识 | 排序 chip 写出「排序：A-Z」；状态胶囊同时有圆点、容器色与文字 |
| 空状态要给下一步（Empty States） | 未授权 / 无记录 / 搜索无结果三种场景各给出对应动作 |
| 破坏性动作要确认，且不应成为最强视觉焦点 | 清空二次确认；FAB 用 tertiary；详情里只有「删除」用 error 色 |
| 触控区 ≥ 48dp（Android） | 搜索、筛选、清除、chip、FAB、设置入口均满足；相邻目标间距 ≥ 8dp |
| 明暗两套主题都要验证 | 所有颜色走语义角色；tonal elevation 在浅色/深色下都不依赖阴影 |
| 图标同族、尺寸用令牌 | 全部 Material filled 图标，18 / 24dp 两档 |
| 安全区 / 大字号 | 根布局 `fitsSystemWindows`；搜索框 `wrap + minHeight`，标题与卡片文字均为 sp 语义字号 |

**保留项（有意不采纳检索里的通用建议）：**

- **配色**：检索给出通用青绿/紫色板，但本项目属于跨应用统一规范（种子色 `#0B57D0`，与 ZYEmail / RemoteFileManager 同源），
  换色会破坏产品识别；因此只沿用 M3 Expressive 的「tonal elevation + 胶囊形状 + 强调动效」，不替换色板。
- **字体**：检索推荐 Inter / Plus Jakarta Sans，但这是 Android 原生应用：系统字体本身支持 Dynamic Type 与多语言，
  额外打包字体既增加 APK 体积，也会让中文回退到系统字体造成中英混排。继续使用 M3 语义字号。
- **浮动标签输入框**：搜索框是 M3 Search Bar 语义（回车提交），不是表单字段，故不使用浮动标签，保留提示文字 + 聚焦描边。
- **阴影**：只在排序浮层保留 8dp 阴影，列表/设置卡片依赖容器色分层，保持轻量。

## 6. 可访问性

- 所有可点击元素（设置行、标签按钮、列表项）最小高度 48dp；M3 按钮视觉高度 40dp 时由框架把触控区扩到 48dp。
- 图标默认 `contentDescription=null`（装饰性），信息由相邻文字承担；纯图标按钮（清空 FAB、筛选、清除搜索）均带 `contentDescription`。
- 状态不只依赖颜色：标签同时有文字（常驻 / 临时 / 已移除）；排序同时有 chip 文案与筛选按钮配色。
- 搜索框高度使用 `wrap_content + minHeight 48dp`，系统字号放大时随内容增高，不裁切文字。
- 弹窗与列表的文字均使用语义字号（sp），跟随系统字体缩放；动效使用系统 Animator 时长缩放，关闭动画时立即到位。
- 文字对比度见 2.4 节，全部 ≥ 4.5:1。

## 7. 维护约定

1. **不要在布局或 Kotlin 中写死颜色**，只引用 `?attr/color*` 或 `@color/md_theme_*`；
   需要按状态取色时用 `MaterialColors.getColor(view, attrRes)`（见 `NotificationAdapter`）。
2. **不要在布局中写死间距/圆角**，只引用 `@dimen/*` 令牌。
3. 新增颜色 → 用统一规范的生成流程（Material Color Utilities，种子色 `#0B57D0`）重新生成
   `values/colors.xml` 与 `values-night/colors.xml`，不要单独补一个色值；
   26 个核心角色的取值必须与统一设计规范基线保持一致。
4. 组件级视觉规则（卡片、标签、设置行、分段按钮）放在 `values/styles.xml`，布局只描述结构。
