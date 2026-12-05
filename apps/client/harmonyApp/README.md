# HarmonyOS NEXT 原生宿主入口（Stage Model / ArkTS）

`apps/client/harmonyApp` 为 **HarmonyOS NEXT（API 12–14 / HarmonyOS 5.0+）** 原生 Stage 模型工程，与 [androidApp](../androidApp) 和 [iosApp](../iosApp) 平行维护，实现“不申请网络权限、零云端上传、HUKS 硬件级 AES-256-GCM 密文持久化、一次开发多端部署”。

## 模块结构

- `AppScope/` & `entry/src/main/module.json5`：声明 `phone`、`tablet`、`2in1` 三类设备、无网络权限（`requestPermissions: []`）、`ohos.want.action.sendData` 系统分享入口以及 `EntryFormAbility` 桌面快捷记一笔万能卡片。
- `entry/src/main/ets/core/`：与 Kotlin 领域/导入/分析逻辑对齐的纯 TypeScript 财务核心（严格整数分计算、`hj1_` 同源指纹、`ChineseBillCsvNormalizer`、跨平台 JSON/CSV 备份编解码、`HarmonyInsightsEngine`），可在开发机独立通过 `tsc` + `node --test` 执行单元测试。
- `entry/src/main/ets/storage/`：`HuksProtectedLedgerStore.ets`（`@kit.UniversalKeystoreKit` 硬件根密钥 + `AreaMode.EL2` 原子换名写入，Fail-Closed）与 `HarmonyDocumentBridge.ets`（`DocumentViewPicker` + UTF-8/GB18030 解码与 5 MiB / 25 MiB 上限校验）。
- `entry/src/main/ets/ui/HarmonyFoldAndWindowPosture.ets`：适配华为 Pura X 1:1 方形外屏（`SQUARE_COVER`）、Mate X5/X6 双屏折痕（`DUAL_FOLD_HINGE`）及 Mate XT 三折/MatePad 扩展多栏布局（`EXPANDED_MULTI_COLUMN`）。

## 构建与真机验收边界

在安装了 DevEco Studio 5.0.3+（API 12–14 SDK 与 `hvigor`）的机器上打开 `apps/client/harmonyApp` 后执行：

```sh
hvigorw assembleHap --no-daemon
```

> 说明：Windows 宿主若未安装 DevEco Studio / HarmonyOS SDK / 华为开发者签名证书，本仓库仅对 `ets/core/` 运行 TypeScript 严格类型检查与 `node --test` 核心单测，以及 `check_harmony_readiness.py` 静态就绪门禁；不虚构 `.hap` 签名或真机 HUKS 实测结论。
