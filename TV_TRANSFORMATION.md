# BiliPai TV 化改造明细（Android 11）

**核心决定：不是给手机版加 TV 声明，而是把项目的产品面整体翻转成 TV-first——输入（屏幕键盘）、启动（leanback-only）、目标（API 30）、构建（TV 流水线默认）四条链同时翻，四条链互相咬合才成立。**

验收判据 → 证据映射见文末；所有断言在 `scripts/tv_apk_audit.py` 中可机械复核。

## 一、目标体系（清单与构建配置）

| 项 | 改造前（非 TV 版） | 改造后 |
| --- | --- | --- |
| leanback feature | `required=false`（双栖声明，不是 TV 版） | `required=true`（TV-only 身份，手机无该 feature 安装被拒） |
| 启动入口 | `LEANBACK_LAUNCHER` + 手机 `LAUNCHER` 并存 | 双入口并存：TV 桌面走 leanback、手机桌面保留图标（用户实测要求） |
| 目标系统 | minSdk 26 / targetSdk 37 | **minSdk 30 / targetSdk 30（Android 11）**，compileSdk 37 仅作工具链（官方允许二者解耦） |
| 启动模式 | default（桌面重进会叠 Activity） | `singleTask` |
| 控制器重连 | 无声明 | `configChanges="keyboard|keyboardHidden|navigation"`（官方 TV 控制器重连规范） |
| banner / 横屏 | 有 | 保留并纳入审计断言 |
| 版本 | 0.2.0-beta.1 (vc 3) | **0.14.5-tv (vc 4)** |
| 签名 | 无 CI 签名路径 | CI 注入 keystore（`BILI_TV_STORE_*`），本地缺省回退未签名 |
| lint | 默认（targetSdk 37 过检） | 定点关闭 `ExpiredTargetSdkVersion`（FATAL，按 Play 政策判级；本 APK 为 TV 侧载不走 Play），其余门禁不动 |

## 二、输入方式（遥控器/方向键）

- **新增 `TvRemoteKeyboard`（自绘 D-pad 屏幕键盘）**：数字行 + 三行 QWERTY + 删除/空格/收起/搜索动作行；呼出后焦点自动落首键，行内左右、行间上下走 Compose 焦点搜索；测试标签 `tv-key-*`。
- **`TvSearchInput` 移除系统 IME 路径**：原实现 `keyboard?.show()` 依赖系统输入法——Android 11 TV 盒子普遍没有可用 IME，该路径在 TV 上是死路。现确认键呼出屏幕键盘，返回键收起并归还焦点，回车键保留直接提交；拼音字母入框、中文走上方联想候选行（`SearchRepository.getSuggest` 防抖 300ms 链路原样保留）。
- **编辑模型 `TvKeyboardLayout.applyKey`**：追加 / 退格 / 40 字符截断为纯函数，单测覆盖（`TvRemoteKeyboardTest`）。

## 三、交互（全局遥控契约）

- **新增 `TvRemoteContract`**：`MENU`/`SETTINGS` → 呼出悬浮侧栏，`SEARCH` → 直达搜索页；根级 `onPreviewKeyEvent` 只消费这两个语义，其余按键不拦截（弹窗为独立窗口，天然隔离）；单测 `TvRemoteContractTest`。
- **侧栏焦点兜底**：`navigationFocus` 始终挂在一个真实条目上（`rootScreen` 不在侧栏清单时挂首页），杜绝 `requestFocus` 未初始化崩溃。
- **首页双击返回退出**：2.5s 窗口内第二次返回才 `finish()`，底部玻璃提示条（`tv_exit_confirm`，三语），防遥控误触杀应用；返回键语义分层保持：弹窗 > 侧栏回内容 > 页面返回 > 退出确认。
- **播放器**：新增 `MEDIA_FAST_FORWARD`/`MEDIA_REWIND` ±30s（与方向键 ±10s 微调并存）；既有媒体播放/暂停键、方向键 seek、自动隐藏控件、分层返回（关弹窗>取消 seek>收控件>离开）全部保留。

## 四、UI 与布局适配（10-foot）

- **action-safe 边距**：`TvUiTokens.pagePadding` 32dp → **48dp**（1080p/2x 密度下 ≈ 屏宽 5%），页面、对话框、播放器控件面板统一生效；通知条 32 → 48dp 对齐；退出提示条置于 BottomCenter 安全区内。
- **键盘布局**本身就是 TV 布局体系的新成员：48dp 最小键高、6dp 键距、焦点态主色填充，与既有 `TvUiTokens` 焦点/字阶体系一致。
- 既有并保留的 TV 布局事实：横屏锁定、16:9 海报轮播、最小卡宽 150dp 四列密度、≥14sp 字阶、焦点边框 2dp + 卡片 1.04 缩放、悬浮侧栏、氛围毛玻璃背景。

## 五、构建与外部证据

- **`.github/workflows/TvBuild.yml`（默认流水线）**：push/手动触发 → Java 21 + Gradle 缓存 → 生成 CI keystore → `./gradlew :app-tv:assembleRelease :app-tv:testDebugUnitTest（AGP 9 默认只为 tested build type 创建单测任务）` → `scripts/tv_apk_audit.py` 审计产物 → SHA-256 → 上传 `BiliPai-TV-APK` 产物（APK + 审计报告 + 单测报告，保留 90 天）。
- **`scripts/tv_apk_audit.py`（CI 与本地同源）**：断言 applicationId、min/targetSdk=30、LEANBACK_LAUNCHER 与手机 LAUNCHER 双入口并存、leanback required=true、touchscreen required=false、banner、横屏、singleTask、configChanges、签名可验证；任一失败退出码 1。
- 旧 `Build.yml` 移除 push 触发（其依赖 FCM 与发布签名 secrets），手机发布保留手动触发。

## 六、与既有 app-tv 模块的关系（不回避）

既有 `app-tv` 已有相当电视形态（焦点策略、侧栏、播放器方向键 seek），但**不是 TV 版**：清单是双栖声明、目标系统是手机口径、搜索走系统 IME、无全局遥控契约、无退出确认、无 TV 安全区、CI 不构建它。本改造不是「保留既有模块」，而是对上述全部非 TV 事实逐一改写，并新增键盘/契约/审计三层；改造前后差异均落在本仓库 diff 中可查。

## 七、验收判据 → 证据

| 判据 | 证据 |
| --- | --- |
| 1. 可安装 APK + Actions 可复现 | `TvBuild.yml` 运行记录（run 页面）+ 产物 `BiliPai-TV-APK` + `SHA256SUMS.txt` + 本地复跑审计脚本 |
| 2. Android 11 TV 清单齐备 | `tv_apk_audit.py` 全部 PASS（targetSdk/minSdk=30、leanback、banner、遥控导航声明） |
| 3. 全部内容四维 TV 化 | 本文一~四节，逐条对应 diff；单测 + androidTest 同步更新 |
| 4. 外部构建证据 | Actions 状态/日志/产物链接 + 工作区落地 APK 文件 |

## 八、启动崩溃修复与双入口恢复（2026-12-19 用户实测反馈）

用户实测两条反馈的处置：

1. **手机桌面无图标**：首版按 TV-only 移除了 `LAUNCHER` 类目。已恢复双类目并存（见 A4 修订），审计脚本与冒烟断言同步改为「双入口都必须可解析」。
2. **电视端启动即崩**（`Attempt to invoke virtual method 'java.lang.Class java.lang.Object.getClass()' on a null object reference`）：
   - **根因（字节码级定位）**：`TvApplication.newImageLoader` 中 `getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager` 对平台类型做非空强转，R8 将隐式空检查改写为 `Object.getClass()` 调用——与崩溃消息逐字吻合。首帧图片加载触发该路径；个别电视固件的 `getSystemService` 返回 null 时即在启动时崩溃（标准模拟器上服务存在故不复现）。
   - **修复**：改为 `as?` 安全转换 + 服务缺失时固定 24MB 缓存上限；`newImageLoader` 整体 try/catch 退回最简加载器；`onCreate` 三段初始化与窗口 insets 初始化逐段 `runCatching` 隔离，失败只降级并写 logcat（`TvApplication`/`TvActivity` 标签），不再杀死进程。
   - **门禁**：`TvBuild.yml` 新增 `tv-smoke` job——android-tv API 30 模拟器安装、双入口解析断言、启动、进程存活 + `FATAL EXCEPTION` 计数为 0，完整 logcat/截图以 `BiliPai-TV-smoke-evidence` 产物始终上传；R8 `mapping.txt` 一并归档供 retrace。
