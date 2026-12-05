from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

from common import print_result, project_root, relative


def check(root: Path) -> dict[str, Any]:
    issues: list[dict[str, str]] = []
    checked_paths: set[Path] = set()
    check_count = 0

    def issue(rule: str, path: Path, message: str) -> None:
        issues.append({"rule": rule, "path": relative(path, root), "message": message})

    def read(relative_path: str) -> tuple[Path, str]:
        path = root / relative_path
        checked_paths.add(path)
        if not path.is_file():
            issue("HARMONY-REQUIRED-FILE", path, "Required HarmonyOS source or manifest is missing")
            return path, ""
        return path, path.read_text(encoding="utf-8")

    def require_text(relative_path: str, needle: str, rule: str, message: str) -> None:
        nonlocal check_count
        check_count += 1
        path, content = read(relative_path)
        if needle not in content:
            issue(rule, path, message)

    def forbid_text(relative_path: str, needle: str, rule: str, message: str) -> None:
        nonlocal check_count
        check_count += 1
        path, content = read(relative_path)
        if needle in content:
            issue(rule, path, message)

    app_json_path, app_json_text = read("apps/client/harmonyApp/AppScope/app.json5")
    check_count += 1
    try:
        app_cfg = json.loads(app_json_text)
        if app_cfg.get("app", {}).get("bundleName") != "com.hengji.app.hm":
            issue("HARMONY-BUNDLE", app_json_path, "HarmonyOS bundleName must be com.hengji.app.hm")
    except json.JSONDecodeError as error:
        issue("HARMONY-APP-JSON", app_json_path, f"Invalid AppScope/app.json5: {error}")

    module_path, module_text = read("apps/client/harmonyApp/entry/src/main/module.json5")
    check_count += 1
    try:
        module_cfg = json.loads(module_text).get("module", {})
        device_types = set(module_cfg.get("deviceTypes", []))
        if not {"phone", "tablet", "2in1"}.issubset(device_types):
            issue(
                "HARMONY-ONE-MULTI",
                module_path,
                "module.json5 deviceTypes must include phone, tablet, and 2in1",
            )
        permissions = module_cfg.get("requestPermissions", [])
        if any(p.get("name") == "ohos.permission.INTERNET" for p in permissions if isinstance(p, dict)):
            issue("HARMONY-NO-INTERNET", module_path, "Local-first HarmonyOS entry must not request INTERNET permission")
        extensions = module_cfg.get("extensionAbilities", [])
        if any(ext.get("type") == "backup" for ext in extensions if isinstance(ext, dict)):
            issue("HARMONY-NO-CLOUD-BACKUP", module_path, "Device-bound encrypted vault must not expose cloud backup extension")
    except json.JSONDecodeError as error:
        issue("HARMONY-MODULE-JSON", module_path, f"Invalid module.json5: {error}")

    require_text(
        "apps/client/harmonyApp/entry/src/main/module.json5",
        "EntryFormAbility",
        "HARMONY-SERVICE-WIDGET",
        "HarmonyOS module must declare EntryFormAbility quick-entry widget",
    )
    require_text(
        "apps/client/harmonyApp/entry/src/main/module.json5",
        "ohos.want.action.sendData",
        "HARMONY-SYSTEM-SHARE",
        "HarmonyOS EntryAbility must register system share receive intent",
    )
    require_text(
        "apps/client/harmonyApp/entry/src/main/module.json5",
        '"floating"',
        "HARMONY-FREE-MULTI-WINDOW",
        "HarmonyOS EntryAbility must declare fullscreen, split, and floating window modes",
    )

    huks_store = "apps/client/harmonyApp/entry/src/main/ets/storage/HuksProtectedLedgerStore.ets"
    for required in ("HUKS_STORAGE_ONLY_USED_IN_HUKS", "HUKS_MODE_GCM", "AreaMode.EL2", "StorageProtectionError"):
        require_text(huks_store, required, "HARMONY-HUKS-CRYPTO", f"HUKS store missing security invariant: {required}")
    forbid_text(
        huks_store,
        "fallbackToPlaintext",
        "HARMONY-FAIL-CLOSED",
        "HUKS store must fail closed instead of falling back to plaintext",
    )

    doc_bridge = "apps/client/harmonyApp/entry/src/main/ets/storage/HarmonyDocumentBridge.ets"
    require_text(doc_bridge, "5 * 1024 * 1024", "HARMONY-IMPORT-LIMIT", "Document bridge must enforce 5 MiB import limit")
    require_text(doc_bridge, "25 * 1024 * 1024", "HARMONY-RESTORE-LIMIT", "Document bridge must enforce 25 MiB restore limit")
    require_text(doc_bridge, "gb18030", "HARMONY-GB18030", "Document bridge must support GB18030 CSV fallback")

    posture = "apps/client/harmonyApp/entry/src/main/ets/ui/HarmonyFoldAndWindowPosture.ets"
    for expected in ("SQUARE_COVER", "DUAL_FOLD_HINGE", "EXPANDED_MULTI_COLUMN", "getCurrentFoldCreaseRegion"):
        require_text(posture, expected, "HARMONY-FOLD-POSTURE", f"Fold/cover posture classifier missing: {expected}")

    index_ets = "apps/client/harmonyApp/entry/src/main/ets/pages/Index.ets"
    for expected in ("LazyForEach", "查看隐私说明", "清除所有本机数据？", "跟随系统", "进一步减少动态效果"):
        require_text(index_ets, expected, "HARMONY-UI-PARITY", f"Index.ets missing required UI capability: {expected}")

    android_manifest = "apps/client/androidApp/src/main/AndroidManifest.xml"
    require_text(android_manifest, "EasyGoClient", "HARMONY-EASYGO-MANIFEST", "Android manifest must opt in to HarmonyOS EasyGo")
    require_text(android_manifest, 'android:resizeableActivity="true"', "HARMONY-RESIZABLE", "Android MainActivity must allow free multi-window")
    require_text(
        "apps/client/androidApp/src/main/assets/easygo.json",
        '"magicwindow"',
        "HARMONY-EASYGO-JSON",
        "easygo.json must configure HarmonyOS Magic Window behavior",
    )
    require_text(
        "apps/client/androidApp/src/main/kotlin/com/hengji/app/MainActivity.kt",
        "verticalSeams.size == 1",
        "HARMONY-TRIFOLD-GUARD",
        "MainActivity must avoid splitting tri-fold screens with 2 creases into asymmetric dual panes",
    )

    return {
        "gate": "harmony-readiness",
        "status": "failed" if issues else "passed",
        "checkedFiles": len(checked_paths),
        "testCount": check_count,
        "issues": issues,
        "limitations": [
            "Static readiness and TypeScript/Node core logic audit only; .hap packaging, HDC deploy, and HUKS device execution require DevEco Studio and HarmonyOS signing credentials",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Check HarmonyOS NEXT and HarmonyOS multi-device readiness invariants")
    parser.add_argument("--project", type=Path, default=project_root())
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    result = check(args.project.resolve())
    print_result(result, args.json)
    return 0 if result["status"] == "passed" else 1


if __name__ == "__main__":
    raise SystemExit(main())
