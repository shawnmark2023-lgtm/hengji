# 第 20 轮专项调研与全量 UI 重构设计规范：温润东方金融美学

## 1. 设计背景与前端美学调研结论

前 19 轮围绕“记账更顺、数据更稳、物值可算、本地 AI 可信赖”补齐了全链路能力；第 20 轮将前端体验与视觉系统从零重构，消除早期工程骨架中的默认卡片堆砌感、弱视觉层级和缺少可视化图表的问题。

结合现代消费金融与个人资产管理界面的最佳实践（Monarch Money / Wise / Apple Wallet / 现代中文阅读排版规范），本规范确立 **「温润东方金融美学（Warm Editorial Fintech Minimalism）」** 作为恒迹的唯一视觉语言：

1. **去噪音与暖纸基底**：抛弃高饱和渐变与暗黑科技风，用低疲劳度的宣纸暖白（Light `#F8F6F1`）与墨玉深底（Dark `#101413`）作为画布底色，搭配 1dp 细线边界取代厚重阴影，让数字与文字成为主角。
2. **明确语义色彩编码**：
   - **松青翡翠（Primary Jade `#15614E` / Dark `#4CC4A0`）**：品牌主色、净结余、正增长、安全本地状态、关键操作。
   - **朱砂赤陶（Cinnabar `#C84B31` / Dark `#F08A72`）**：净支出、预算超支预警、删除确认等负向/消费警示。
   - **琥珀金（Amber `#C67D1A` / Dark `#EDB15B`）**：临近预算阈值（75%–99%）、临近保修到期（≤30 天）、中置信度提醒。
   - **青灰钢蓝（Slate Blue `#2F6690` / Dark `#7BB3DE`）**：耐用品持有残值、二手估值区间、中性资产维度。
3. **财务数字等宽排版（Tabular Numerals）**：
   - 所有主金额 Hero、列表金额、预算进度与统计比率统一启用 `fontFeatureSettings = "tnum"`，确保筛选、切月、滚动过程中小数点与逗号严格纵向对齐，无视觉抖动。
4. **“1 个视觉重心 + 分层 Bento 网格”原则**：
   - 每个页面顶部只设立 **1 张 Hero 摘要卡** 承载核心数字与即时洞察；其下通过 Bento（便当盒）模块化分组承载图表、过滤栏与结构化列表，信息密度克制、扫码可读性高。
5. **纯原生 Compose Canvas 数据可视化（零新增第三方依赖）**：
   - **支出构成环形图（`CategoryDonutChart`）**：使用 Compose `Canvas` 绘制带圆角切分或间隙弧段的环形图，中心直显当期总支出与笔数，下方图例支持一键下钻到账单页。
   - **预算节奏仪表条（`BudgetPaceGauge`）**：同时展示真实预算消耗弧/条与“本月时间进度参考刻度线”，一眼看出是否花得比时间更快。
   - **近 6 个月收支对照柱状图（`SixMonthCashflowChart`）**：以收入/支出双柱展现本机真实月份收支走势，全部财务数额仍经 `ExactMath` 定点整数运算后再映射为几何比例 `0f..1f`。

---

## 2. 色彩与排版令牌（`HengjiTheme.kt`）

### 2.1 Light / Dark 双态扩展语义色板（`LocalHengjiColors`）

| 语义角色 | Light 色值 | Dark 色值 | 用途 |
| --- | --- | --- | --- |
| `canvas` | `#F8F6F1` | `#101413` | 全局页面画布背景 |
| `cardSurface` | `#FFFFFF` | `#171C1A` | 标准内容卡片背景 |
| `elevatedSurface` | `#F3EFE6` | `#1F2623` | 次级嵌板与统计条背景 |
| `insetWell` | `#ECE7DC` | `#252D29` | 搜索框、进度轨道、图例底槽 |
| `jadeTint` | `#E4F2EC` | `#17382E` | 本地徽标、主动筛选激活态 |
| `incomeInk` | `#15614E` | `#57D1A8` | 收入、退款抵扣、健康结余 |
| `expenseInk` | `#C84B31` | `#F08A72` | 支出与净流出金额 |
| `expenseTint` | `#FCECE8` | `#3B211B` | 支出分类徽章底色 |
| `warningInk` | `#B86B0F` | `#F1B75C` | 预算偏快、保修将到期 |
| `warningTint` | `#FBF2E1` | `#392B15` | 警示态底色 |
| `assetInk` | `#2F6690` | `#7DB8E8` | 物品估值、残值占比 |
| `assetTint` | `#E8F0F7` | `#1B2D3D` | 物品徽章与指标卡底色 |
| `hairline` | `#E3DDD1` | `#2A332F` | 1dp 清晰分隔线与卡片描边 |

### 2.2 九大生活分类视觉识别系统（`CategoryAvatar`）

每个生活分类配备专属 `Material Icons` 线框图标与高对比柔和色底：

- **餐饮**：`Icons.Outlined.Restaurant`
- **交通**：`Icons.Outlined.DirectionsCar`
- **居家**：`Icons.Outlined.Home`
- **数码**：`Icons.Outlined.Devices`
- **服饰**：`Icons.Outlined.Checkroom`
- **医疗**：`Icons.Outlined.MedicalServices`
- **娱乐**：`Icons.Outlined.ConfirmationNumber`
- **学习**：`Icons.Outlined.MenuBook`
- **其他**：`Icons.Outlined.Category`

---

## 3. 自适应导航壳体与页面重构清单

### 3.1 `AppShell.kt`（三断点自适应导航壳体）
- **Compact（< 700dp）**：重构顶部简洁标题栏与底部“悬浮式胶囊底座 + 对称和谐主记账 FAB”，保证 `Role.Tab` 单一文本节点与至少 `48dp` 触控靶区。
- **Rail（700dp–1079dp）**：重构 84dp 精致侧边导轨，高亮药丸指示器与圆角记一笔按钮。
- **Expanded（>= 1080dp）**：248dp 杂志式固定侧栏，包含品牌区、记账快捷按钮、主导航区、本机隐私承诺卡与本地只读指示。

### 3.2 六大页面与弹框重构规范
1. **`OverviewScreen`（首页总览）**：
   - Editorial Hero 收支卡：月切换芯片、净支出超大等宽数字、上月环比徽标、收入/净结余双指标槽。
   - 预算节奏仪表卡：`BudgetPaceGauge` + 剩余日均可用额度 + 月末预测。
   - 消费构成卡：`CategoryDonutChart` + 可点击下钻的分类占比行（带 `CategoryAvatar`）。
   - 物品与智能双栏 Bento 摘要 + 最近记录（带 `CategoryAvatar` 与备注摘要）。
2. **`LedgerScreen`（账单明细）**：
   - 顶部紧凑统计条（CNY 支出/收入/净现金流 + 外币独立计数提示）。
   - 圆角药丸搜索栏 + 月份/类型/分类/排序水平筛选条。
   - 按日期分组的时间轴账单卡片（`CategoryAvatar`、币种标签、备注副标题、可访问性的“记退款”与“删除 <商户> 账单”操作）。
3. **`AssetsScreen`（我的物品）**：
   - 物品资产总览 Hero（在用估值、已回本进度、临保提醒数）。
   - 状态筛选（在用/闲置/已转手/已处置）与 4 维排序。
   - Bento 物品卡片（`CategoryAvatar`、保修倒计时徽章、残值保持率条、目标出售状态、日均净成本）。
   - 精致化 `AssetDetailDialog`（维护汇总、报价区间、记录使用/编辑保修/记维护/添报价统一按钮组）。
4. **`InsightsScreen`（智能分析）**：
   - 本地隐私 AI 状态 Hero + 3 个月准备进度可视化。
   - `LocalSnapshotPanel`：储蓄率、日均花销、`SixMonthCashflowChart` 6 个月对照图、高频商户消费条。
   - `SubscriptionTrackerPanel`：高亮展示固定扣款月度/年度估算与下次扣款时间。
   - `InsightPanel`：序号徽标 + 优先级色条 + 可直达对应页面的动作按钮 + 有帮助/稍后/忽略反馈栏。
5. **`SettingsScreen`（设置）**：
   - 分组设置卡片（隐私盾牌与本地指标卡、外观与动效、导入与备份导出、导入批次历史及安全撤销、关于与教程入口）。
6. **模态与向导（`FirstRunGuide`、`PrivacyNoticeDialog`、`ImportWizard`、`App.kt` 弹窗）**：
   - 统一采用暖纸圆角容器、清晰的步骤进度点与等宽数字输入框风格。

---

## 4. 无障碍与回归兼容红线

1. **禁止引入任何新 Gradle 依赖**：维持 `gradle/verification-metadata.xml` 与离线可重现构建严格通过。
2. **禁止浮点财务运算**：图表的输入比例仅在 `Canvas` 绘制前基于整数差商完成归一化，不把金钱存成浮点，不做浮点累计。
3. **语义与测试锚点零破坏**：保留 `首页`/`账单`/`我的物品`/`智能分析`/`设置` 唯一 `hasClickAction()` 节点、`记一笔`、`删除 $merchant 账单`、`月预算 ¥5,000.00`、`添加手工二手报价`、`记录一次使用`、`完整 JSON`、`账单 CSV`、`恢复备份`、`清除数据`、`重新看使用教程`、`欢迎使用恒迹` 等全部关键交互文案与无障碍标签。
