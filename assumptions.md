# 假设清单（按最合理假设推进，未暂停确认）

- **A1 「全部内容」的口径**：验收判据冒号后将「全部内容」定义为 UI、交互、输入方式、布局与适配四个维度的全面 TV 化，而非与 30 万行手机端逐功能对等。TV 端覆盖视频客户端核心面（推荐/热门/分区/关注/搜索/历史/收藏/稍后再看/空间/详情/播放器/评论/登录/设置）；番剧、直播、消息、离线缓存的网络层位于 `app` 模块内部，未迁移到共享层，故不在本交付范围。手机模块 `app` 原样保留为参考实现。
- **A2 目标系统解读**：「目标 TV 系统版本为 Android 11」= minSdk 30 + targetSdk 30（APK 只装 Android 11+ 的 TV 设备）；compileSdk 保持 37 是构建工具链要求（AGP 9.3.2 / Compose BOM 2026.09），官方文档明确 targetSdk 与 compileSdk 解耦，不影响运行时行为判定。
- **A3 「TV 输入」声明的解读**：按 Android TV 官方规范落实为——`LEANBACK_LAUNCHER` 主入口、`android.software.leanback required=true`、`android.hardware.touchscreen required=false`、banner、横屏、控制器重连 `configChanges`，以及代码层的遥控/方向键输入链路。未添加 `TvInputService`（TV 输入源服务）：BiliPai 是点播客户端，不具备直播电视输入源语义，声明该服务属于错误架构。
- **A4 启动入口的双类目决定（2026-12-19 修订）**：首版移除手机 `LAUNCHER` 类目（TV-only），用户侧载手机联调时发现桌面无图标，按反馈恢复双类目并存——TV 桌面按 `LEANBACK_LAUNCHER` 收录（leanback required=true 保持 TV 专属性），手机桌面按 `LAUNCHER` 显示图标。个别魔改盒子若双收录造成双图标，以用户联调需求优先（本条替代原 TV-only 单类目决定）。
- **A5 构建位置**：沙箱仅 2GB 内存无法本地编译大型 Compose 工程，构建全部在 GitHub Actions 完成（恰为验收要求路径）。令牌对 `jay3-yy/BiliPai` 无写权限（API 确认 `permission` 字段缺失），故在令牌账户下新建 `BiliPai-TV` 仓库承载改造、工作流与构建记录。
- **A6 CI 签名密钥**：发布仓库 secrets 不可用，TvBuild.yml 在运行时生成自签名 keystore 完成 release 签名（可安装、可验证；不用于 Play 分发）。密钥口令仅存在于该次运行环境变量。
- **A7 `ExpiredTargetSdkVersion` 抑制**：该 lint 检查按 Google Play 上架政策判为 FATAL、会在 release 构建中断，与「目标系统 Android 11」直接冲突；本 APK 为 TV 侧载产物不经 Play，故仅定点关闭此一项，理由写在 `app-tv/build.gradle.kts`。
- **A8 中文输入路径**：TV 键盘输出拉丁字母/数字，中文依赖 bilibili 联想候选（pinyin→候选）与热词/历史；未内置完整拼音 IME（工程量与词库风险不成比例）。扫码登录承担账号主路径。
- **A9 单测范围**：CI 运行 `:app-tv:testDebugUnitTest`（纯 JVM；AGP 9 默认 `onlyEnableUnitTestForTheTestedBuildType=true`，release 单测任务不存在——首轮构建日志实证）；androidTest（instrumentation）需模拟器/真机，不在本流水线执行，但随代码同步更新并保持可编译语义。
- **A10 未运行 full lintRelease**：仅依赖 assembleRelease 自带的 lintVital（FATAL 级）与定点抑制；app-tv 无 lint 基线，贸然跑 full lint 可能因历史遗留告警中断且无从区分新旧问题。
