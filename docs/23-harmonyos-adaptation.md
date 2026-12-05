# 恒迹 HENGJI 鸿蒙全栈适配方案与验证说明

## 1. 适配策略总览

针对国内鸿蒙生态的双轨现状（**HarmonyOS 4.x / 卓易通兼容运行环境** 与 **HarmonyOS NEXT 5.0+ 纯血鸿蒙 Stage 模型**），恒迹采用“**双轨原生级适配**”方案，在不破坏原有严格依赖锁（`LockMode.STRICT` + SHA-256 `verification-metadata.xml`）的前提下完成全形态覆盖：

1. **HarmonyOS NEXT 原生工程（[apps/client/harmonyApp/](../apps/client/harmonyApp/README.md)）**：
   - 基于 **Stage 模型 + ArkTS / ArkUI（API 12–14 / HarmonyOS 5.0+）** 编写，零第三方网络依赖、零 `ohos.permission.INTERNET` 权限。
   - **硬件级密文安全存储（[HuksProtectedLedgerStore.ets](../apps/client/harmonyApp/entry/src/main/ets/storage/HuksProtectedLedgerStore.ets)）**：通过 `@kit.UniversalKeystoreKit`（HUKS）生成并托管仅限 TEE 内部使用的 `AES-256-GCM` 根密钥（`HUKS_STORAGE_ONLY_USED_IN_HUKS`），将数据存放于仅设备首次解锁后可访问的 `AreaMode.EL2` 隔离目录，并采用 `.tmp` 原子写入 + 修订号 CAS + Fail-Closed 策略。
   - **纯本机文件选择与中文账单兼容（[HarmonyDocumentBridge.ets](../apps/client/harmonyApp/entry/src/main/ets/storage/HarmonyDocumentBridge.ets)）**：调用鸿蒙系统 `picker.DocumentViewPicker` 授权单文件读取，不申请目录扫描权限；CSV 导入优先按严格 UTF-8 解码，失败时自动回退至严格 `GB18030`（兼容支付宝电子回单）。
   - **与 Kotlin 端同源的业务核心与跨端无损备份（[core/](../apps/client/harmonyApp/entry/src/main/ets/core/LedgerModels.ts)）**：
     - 金额严格使用整数最小货币单位 + `BigInt` 中间运算（`MoneyCore.ts`）。
     - `StableTransactionFingerprint` 复现双种子 64 位 FNV-1a 算法，产出完全一致的 `hj1_` 指纹与去重语义。
     - `HarmonyLedgerJsonCodec` 支持跨 Windows / Android / iOS / HarmonyOS 的完整 JSON 备份导入恢复与公式注入防护 CSV 导出。
   - **鸿蒙系统级入口**：支持 `ohos.want.action.sendData` 系统分享唤起预览，以及 `EntryFormAbility` 桌面快捷记账万能卡片（[HengjiQuickCard.ets](../apps/client/harmonyApp/entry/src/main/ets/widget/pages/HengjiQuickCard.ets)），卡片绝不读取或暴露账单明文。

2. **全市场华为 / 鸿蒙多形态设备自适应（含 HarmonyOS 4.x 平行视界与 Compose 多端矩阵）**：
   - **Huawei Pura X 1:1 方形外屏（`340×340dp/vp`）**：[AppShell.kt](../apps/client/src/commonMain/kotlin/com/hengji/app/ui/AppShell.kt) 与 [HarmonyFoldAndWindowPosture.ets](../apps/client/harmonyApp/entry/src/main/ets/ui/HarmonyFoldAndWindowPosture.ets) 自动识别矮方屏，切换为 `50.dp` 超紧凑底栏与 `44.dp` 悬浮操作按钮。
   - **Huawei Mate X5 / X6 双屏折痕**：当存在 **单条** 纵向折痕（`creaseCount == 1`）时启用双屏防铰链遮挡布局（`DualPaneHingeShell` / `DUAL_FOLD_HINGE`），左屏导航、右屏内容并避让折痕区。
   - **Huawei Mate XT 三折屏（`1092×756dp`）与 MatePad / 2in1**：在 [MainActivity.kt](../apps/client/androidApp/src/main/kotlin/com/hengji/app/MainActivity.kt) 中限制双屏分栏仅在 `verticalSeams.size == 1` 时触发，当检测到 2 条竖向折痕（三折展开）时直接平滑进入三栏全宽扩展模式（`ExpandedShell` / `EXPANDED_MULTI_COLUMN`）。
   - **HarmonyOS 4.x / 卓易通平行视界**：[AndroidManifest.xml](../apps/client/androidApp/src/main/AndroidManifest.xml) 启用 `android:resizeableActivity="true"` 与 `EasyGoClient`，并配置 [easygo.json](../apps/client/androidApp/src/main/assets/easygo.json) 声明自适应多窗行为。

---

## 2. 本机已验证能力与跨端诚实边界

| 检查项 | 状态 | 说明与证据 |
| :--- | :--- | :--- |
| TypeScript 严格编译与鸿蒙核心单测 | **已通过（5/5 用例，3 个套件）** | `tsc --strict` 零错误，覆盖 `MoneyCore`、`StableTransactionFingerprint`、支付宝/微信/银行 CSV 解析、词边界分类、JSON/CSV 无损备份、原子批量回滚与历史锚点洞察 |
| Kotlin Compose 多端华为机型渲染矩阵 | **已通过（`:apps:client:desktopTest` 85/85 用例）** | `RealDatasetAndMultiDeviceDesktopTest` 实测含 `340×340`（Pura X 外屏）、`572×915`（Pura X 16:10）与 `1092×756`（Mate XT 三折展开）全量渲染无溢出 |
| Android Host 构建与清单校验 | **已通过（`assembleDebug` & 64/64 用例）** | 验证 `EasyGoClient`、`resizeableActivity`、单折痕/多折痕分栏守卫，`:modules:core-data:testAndroidHostTest` 64/64 通过、`:apps:client:compileKotlinIosArm64` 编译通过 |
| `check_harmony_readiness.py` 静态就绪门禁 | **已通过（`PASSED harmony-readiness`）** | 协同 `formatting (218 files)`、`apple-readiness`、`architecture`、`release-guards`、`reproducibility`、`supply-chain-inventory`、`validate_finance_app (752 files, 0 warnings/errors)` 全部通过，并同步完成 Crystal Slate & Sapphire-Emerald 视觉主题、新品牌图标 `app_icon.png` 与 `HengjiQuickCard.ets` 卡片重绘 |
| `.hap` 打包与 HDC 鸿蒙真机实测 | **当前 Windows 宿主机未执行** | 本机未安装 DevEco Studio / HarmonyOS SDK / 华为开发者签名 Profile；待在 DevEco Studio 5.0+ 环境打开 `apps/client/harmonyApp` 运行 `hvigorw assembleHap` 并实机验证 HUKS 与万能卡片 |
