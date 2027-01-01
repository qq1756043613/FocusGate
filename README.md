<p align="center">
  <img src="icon-preview.png" width="108" alt="念止 FocusGate 图标" />
</p>

<h1 align="center">念止 · FocusGate</h1>

<p align="center">
  <strong>一款极简、纯本地、零联网权限的安卓应用时间门禁软件</strong><br/>
  先明目的 · 限时使用 · 到点锁定 · 不可延长
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-1F5A47?style=flat-square" />
  <img alt="Size" src="https://img.shields.io/badge/APK-~1.23%20MB-2E735C?style=flat-square" />
  <img alt="Privacy" src="https://img.shields.io/badge/INTERNET-None%20(100%25%20Offline)-4C6A5F?style=flat-square" />
  <img alt="License" src="https://img.shields.io/badge/License-MIT-B5711D?style=flat-square" />
</p>

---

## 为什么做「念止」？

很多人刷短视频或社区软件并不是真的想看很久，而是原本只想查一条信息，结果在无意识的滑动里耗掉一两个小时。

「念止 FocusGate」在每次点开受管应用（如抖音、小红书、B站等）之前加入一道清醒门禁：
1. **必须手写本次目的**：至少 4 个有效字符，拦截 `1111 / aaaa / 随便看看` 等敷衍输入，不设一键快捷标签。
2. **预设本次使用时长**：从受上限约束的档位中选择本次窗口（如 1 / 3 / 5 / 10 / 15 分钟），中途切微信回消息再切回来不重填目的，窗口倒计时持续流逝。
3. **到点自动锁定 + 冷却**：剩余 30 秒轻量提示并回显你当初写的目的；时间一到立刻全屏锁定并进入冷却（默认 1 小时），**不可延长、无紧急破例**。

---

## 核心特性

- **清醒门禁与防敷衍校验**：用前先问「这次需要打开吗？」，把「算了，不看了 ✦」设为主操作；点放弃即退回桌面并点亮 1 颗清醒星。
- **清醒星图 & 28 天热力图**：每一次主动劝退与提前结束都会点亮星图中的一颗星，并支持导出 **Markdown** 日志与 **UTF-8 CSV** 表格（Excel/WPS 不乱码）。
- **应用分组联动冷却**：将抖音、小红书、快手、B站归入同一组（如「短视频组」），任一应用到期，整组同步进入冷却，彻底堵死“轮流刷”。
- **深夜宵禁模式**：自由配置时段（支持跨午夜如 `23:30 – 07:00`），进入时段后受管应用直接全屏锁定，随时可手动调节。
- **防绕过机制**：
  - 使用中 / 冷却期锁定对应应用规则，不可调高上限、缩短冷却或移出列表；
  - 仅在使用中或冷却期按需拦截系统设置中的本应用「强行停止 / 卸载 / 关闭无障碍」页面，平时零干扰；
  - 单调时钟 + 重启校验，改系统时间或重启手机无法提前解禁；
  - 可选激活设备管理器防一键卸载。
- **最近任务后台隐藏**：支持在最近任务列表中自动隐藏卡片，清爽不占位且防一键清理误杀。
- **极简桌面小组件（Widget）**：桌面实时展示今日清醒星、主动劝退次数与当前冷却/宵禁状态。
- **全链路浅色 / 深色 / 跟随系统主题**：应用界面、清醒星图、悬浮门禁弹窗与桌面小组件统一换肤。
- **100% 离线隐私承诺**：安装包仅 **~1.23 MB**，**未申请 `INTERNET` 权限**，所有目的记录与日志仅存储在本地 SQLite 数据库。

---

## 安装与全品牌安卓权限指引

支持 **Android 8.0+（API 26+）**，已针对小米 / Redmi（HyperOS / MIUI）、OPPO / 一加 / 真我（ColorOS）、vivo / iQOO（OriginOS）、华为（HarmonyOS 4 及以下）/ 荣耀（MagicOS）、三星（OneUI）及类原生安卓完成自启动与防绕过适配（注：纯血鸿蒙 HarmonyOS NEXT 5.0+ 不兼容安卓 APK）。

前往 [Releases](../../releases) 下载最新 APK 安装，打开底部 **「权限」** 页按当前机型的自动引导开启：

1. **无障碍服务（必选）**
   - Android 13+ 侧载安装若提示「受限设置」，请先进入本应用 **应用信息 → 右上角 `⋮` → 允许受限设置**，再返回开启「念止 · 应用时间门禁」。
   - **去掉侧边悬浮球**：无障碍页里只开启主服务开关，**关闭下方「快捷方式」**即可。
2. **悬浮窗权限（必选）**：用于弹出全屏目的门禁与冷却锁（兼容小窗与分屏）。
3. **通知权限（推荐）**：常驻显示倒计时、本次目的与「提前结束」按钮。
4. **品牌专属保活要点**：
   - **小米 / Redmi（HyperOS / MIUI）**：在权限管理中开启「后台弹出界面」「读取应用列表」与「自启动」，省电策略选「无限制」。
   - **OPPO / 一加 / vivo / iQOO**：开启「自启动」与电池无限制；如需检索全部第三方 App，在权限管理允许「读取应用列表」。
   - **华为 / 荣耀**：在「应用启动管理」中将「念止」改为「手动管理」并全勾允许自启动、关联启动与后台活动。
   - **三星 / 类原生安卓**：关闭电池优化限制即可稳定运行。

---

## 本地编译与自动化发布

### 技术栈
- Kotlin + Jetpack Compose (Material 3)
- 原生 SQLite (`SQLiteOpenHelper` + WAL) + `StateFlow`
- `AccessibilityService` + `ForegroundService (specialUse)` + `WindowManager` Overlay + `AppWidgetProvider`
- R8 全量混淆与资源裁剪

### 本地构建
需要 **JDK 17** 与 **Android SDK（API 36）**：

```bash
# 运行单元测试
./gradlew testDebugUnitTest

# 编译精简 Release APK
./gradlew assembleRelease
```

Windows 用户也可直接运行根目录下的 `build-apk.bat`。

### GitHub Actions 自动签名发布（可选）
项目已内置 `.github/workflows/android-ci.yml`。如需在推送 `v*` 标签时自动使用你自己的签名密钥发布 Release，只需在仓库 `Settings → Secrets and variables → Actions` 添加：
- `FOCUSGATE_KEYSTORE_BASE64`（`.jks` 文件的 Base64 编码）
- `FOCUSGATE_KEYSTORE_PASSWORD`
- `FOCUSGATE_KEY_ALIAS`
- `FOCUSGATE_KEY_PASSWORD`

未配置以上 Secrets 时，Actions 会自动回退为 debug 签名完成测试与构建。

---

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。欢迎 Issue、PR 或按你的自律习惯二次定制。
