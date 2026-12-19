#!/usr/bin/env python3
"""BiliPai TV APK 审计：TV 清单声明 + Android 11 目标 + 可安装签名。

CI（.github/workflows/TvBuild.yml）与本地复核共用同一脚本，保证两侧证据同源。

工具链（按优先级）：
1. apkanalyzer（Android cmdline-tools，GitHub runner 自带）
2. aapt2（build-tools，兜底）
签名验证优先 apksigner，缺失时降级为 ZIP 结构检查并标注。

退出码：全部断言通过 = 0；任一失败 = 1。
"""

from __future__ import annotations

import argparse
import glob
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

EXPECTED_PACKAGE = "com.android.bilipai.tv"
EXPECTED_SDK = "30"  # Android 11


def _which_in_sdk(pattern: str) -> str | None:
    home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not home:
        return None
    matches = sorted(glob.glob(os.path.join(home, pattern)))
    return matches[-1] if matches else None


def _run(cmd: list[str]) -> str:
    proc = subprocess.run(cmd, capture_output=True, text=True, timeout=180)
    if proc.returncode != 0:
        raise RuntimeError(f"command failed: {' '.join(cmd)}\n{proc.stderr.strip()}")
    return proc.stdout


def locate_apkanalyzer() -> str | None:
    found = _which_in_sdk("cmdline-tools/*/bin/apkanalyzer")
    if found:
        return found
    home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if home:
        candidate = os.path.join(home, "cmdline-tools", "latest", "bin", "apkanalyzer")
        if os.path.exists(candidate):
            return candidate
    return None


def locate_aapt2() -> str | None:
    return _which_in_sdk("build-tools/*/aapt2")


def locate_apksigner() -> str | None:
    return _which_in_sdk("build-tools/*/apksigner")


class Audit:
    def __init__(self) -> None:
        self.lines: list[str] = []
        self.failures = 0

    def check(self, name: str, ok: bool, detail: str = "") -> None:
        status = "PASS" if ok else "FAIL"
        if not ok:
            self.failures += 1
        line = f"[{status}] {name}" + (f" — {detail}" if detail else "")
        self.lines.append(line)
        print(line)

    def report(self, path: str | None) -> None:
        if path:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write("\n".join(self.lines) + "\n")
        summary = os.environ.get("GITHUB_STEP_SUMMARY")
        if summary:
            with open(summary, "a", encoding="utf-8") as fh:
                fh.write("### TV APK 审计\n\n")
                for line in self.lines:
                    fh.write(f"- `{line.split(']')[0][1:]}` {line.split('] ', 1)[1]}\n")
                fh.write("\n")


def audit_with_apkanalyzer(apk: str, audit: Audit) -> None:
    az = locate_apkanalyzer()
    if not az:
        raise RuntimeError("apkanalyzer not found")
    package = _run([az, "manifest", "application-id", apk]).strip()
    min_sdk = _run([az, "manifest", "min-sdk", apk]).strip()
    target_sdk = _run([az, "manifest", "target-sdk", apk]).strip()
    manifest_xml = _run([az, "manifest", "print", apk])
    if not manifest_xml.lstrip().startswith("<?xml"):
        manifest_xml = '<?xml version="1.0" encoding="utf-8"?>\n' + manifest_xml

    audit.check("applicationId", package == EXPECTED_PACKAGE, package)
    audit.check(f"minSdk == {EXPECTED_SDK} (Android 11)", min_sdk == EXPECTED_SDK, min_sdk)
    audit.check(f"targetSdk == {EXPECTED_SDK} (Android 11)", target_sdk == EXPECTED_SDK, target_sdk)

    try:
        root = ET.fromstring(manifest_xml)
    except ET.ParseError:
        # 兜底：无法解析为 XML 时做子串断言（信息量降级但不漏判关键项）。
        audit.check("LEANBACK_LAUNCHER present", "android.intent.category.LEANBACK_LAUNCHER" in manifest_xml)
        audit.check("phone LAUNCHER present (desktop icon)", bool(re.search(r"android\.intent\.category\.LAUNCHER\"", manifest_xml)))
        audit.check("leanback required=true", "android.software.leanback" in manifest_xml and 'required="true"' in manifest_xml)
        audit.check("touchscreen required=false", "android.hardware.touchscreen" in manifest_xml and 'required="false"' in manifest_xml)
        audit.check("banner declared", "android:banner" in manifest_xml)
        return

    # 1) leanback 启动入口
    leanback = False
    phone_launcher = False
    for activity in root.iter("activity"):
        for intent_filter in activity.findall("intent-filter"):
            categories = {
                c.get(f"{ANDROID_NS}name") for c in intent_filter.findall("category")
            }
            actions = {a.get(f"{ANDROID_NS}name") for a in intent_filter.findall("action")}
            if "android.intent.category.LEANBACK_LAUNCHER" in categories and "android.intent.action.MAIN" in actions:
                leanback = True
            if "android.intent.category.LAUNCHER" in categories:
                phone_launcher = True
    audit.check("LEANBACK_LAUNCHER main entry", leanback)
    audit.check("phone LAUNCHER main entry (desktop icon)", phone_launcher)

    # 2) uses-feature 声明
    features = {
        f.get(f"{ANDROID_NS}name"): f.get(f"{ANDROID_NS}required")
        for f in root.iter("uses-feature")
    }
    audit.check(
        "uses-feature android.software.leanback required=true",
        features.get("android.software.leanback") == "true",
        str(features.get("android.software.leanback")),
    )
    audit.check(
        "uses-feature android.hardware.touchscreen required=false",
        features.get("android.hardware.touchscreen") == "false",
        str(features.get("android.hardware.touchscreen")),
    )

    # 3) banner / 单任务 / 横屏 / 控制器重连 configChanges
    application = root.find("application")
    banner = application.get(f"{ANDROID_NS}banner") if application is not None else None
    audit.check("android:banner declared", bool(banner), str(banner))

    activities = list(root.iter("activity"))
    tv_activity = next(
        (a for a in activities if (a.get(f"{ANDROID_NS}name") or "").endswith("TvActivity")),
        activities[0] if activities else None,
    )
    orientation = tv_activity.get(f"{ANDROID_NS}screenOrientation") if tv_activity is not None else None
    launch_mode = tv_activity.get(f"{ANDROID_NS}launchMode") if tv_activity is not None else None
    config_changes = tv_activity.get(f"{ANDROID_NS}configChanges") if tv_activity is not None else None
    # 二进制清单中枚举/位掩码以整数落地：landscape=0、singleTask=2、
    # configChanges 位掩码 keyboard=0x10 | keyboardHidden=0x20 | navigation=0x40 = 0x70。
    audit.check(
        "activity screenOrientation=landscape",
        orientation in ("landscape", "0"),
        str(orientation),
    )
    audit.check(
        "activity launchMode=singleTask",
        launch_mode in ("singleTask", "2"),
        str(launch_mode),
    )

    def _config_changes_ok(value: str | None) -> bool:
        if not value:
            return False
        text = str(value).strip()
        try:
            bits = int(text, 16) if text.lower().startswith("0x") else int(text)
            return (bits & 0x70) == 0x70
        except ValueError:
            return "keyboard" in text and "navigation" in text

    audit.check(
        "activity configChanges handles keyboard/navigation (controller reconnect)",
        _config_changes_ok(config_changes),
        str(config_changes),
    )


def audit_with_aapt2(apk: str, audit: Audit) -> None:
    aapt2 = locate_aapt2()
    if not aapt2:
        raise RuntimeError("neither apkanalyzer nor aapt2 available")
    badging = _run([aapt2, "dump", "badging", apk])
    tree = _run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", apk])

    pkg = re.search(r"package: name='([^']+)'", badging)
    sdk = re.search(r"sdkVersion:'(\d+)'", badging)
    target = re.search(r"targetSdkVersion:'(\d+)'", badging)
    audit.check("applicationId", bool(pkg) and pkg.group(1) == EXPECTED_PACKAGE, pkg.group(1) if pkg else "?")
    audit.check(f"minSdk == {EXPECTED_SDK}", bool(sdk) and sdk.group(1) == EXPECTED_SDK, sdk.group(1) if sdk else "?")
    audit.check(f"targetSdk == {EXPECTED_SDK}", bool(target) and target.group(1) == EXPECTED_SDK, target.group(1) if target else "?")
    audit.check("LEANBACK_LAUNCHER present", "android.intent.category.LEANBACK_LAUNCHER" in tree)
    audit.check("phone LAUNCHER present (desktop icon)", bool(re.search(r"category\.LAUNCHER\"", tree)))
    audit.check(
        "leanback required=true",
        "android.software.leanback" in tree and re.search(r"android\.software\.leanback.*?\n.*?required=true", tree, re.S) is not None,
    )
    audit.check("touchscreen declared not required", "android.hardware.touchscreen" in tree and "required=false" in tree)
    audit.check("banner declared", "android:banner" in tree)


def audit_signature(apk: str, audit: Audit) -> None:
    apksigner = locate_apksigner()
    if apksigner:
        try:
            out = _run([apksigner, "verify", "--verbose", apk])
            verified = "Verifies" in out or "verified" in out.lower()
            audit.check("signature verifies (apksigner)", verified, out.splitlines()[0] if out else "")
            return
        except RuntimeError as exc:
            audit.check("signature verifies (apksigner)", False, str(exc))
            return
    # 兜底：APK 必须携带签名块（v1 META-INF 或 v2/v3 ZIP 签名条目）。
    import zipfile

    with zipfile.ZipFile(apk) as zf:
        names = zf.namelist()
    has_v1 = any(n.startswith("META-INF/") and (n.endswith(".RSA") or n.endswith(".DSA") or n.endswith(".EC")) for n in names)
    audit.check("signed APK (v1 entries; apksigner unavailable, degraded check)", has_v1, "apksigner not found")


def main() -> int:
    parser = argparse.ArgumentParser(description="BiliPai TV APK audit")
    parser.add_argument("--apk", required=True)
    parser.add_argument("--report", default=None)
    args = parser.parse_args()

    if not os.path.exists(args.apk):
        print(f"APK not found: {args.apk}", file=sys.stderr)
        return 1

    audit = Audit()
    try:
        audit_with_apkanalyzer(args.apk, audit)
    except RuntimeError as exc:
        print(f"apkanalyzer path unavailable ({exc}); falling back to aapt2", file=sys.stderr)
        try:
            audit_with_aapt2(args.apk, audit)
        except RuntimeError as exc2:
            audit.check("manifest toolchain", False, str(exc2))
    audit_signature(args.apk, audit)
    audit.report(args.report)

    if audit.failures:
        print(f"\nTV APK audit FAILED: {audit.failures} check(s) failed", file=sys.stderr)
        return 1
    print("\nTV APK audit PASSED")
    return 0


if __name__ == "__main__":
    sys.exit(main())
