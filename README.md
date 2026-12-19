# VolFlip

把 Android 手机变成蓝牙翻页器：按音量键，通过 Bluetooth HID 给平板、电脑或阅读器发送翻页按键。

3.0.0 是用 **NSH** 完整重写的新版本：界面和交互全部重新设计，Android 平台层只保留必要的蓝牙 HID / 后台服务 / 辅助功能能力，并加入面向问题排查的开发者模式。

## 功能

- **蓝牙 HID 翻页**：音量上下一页、音量下上一页；可选 Page Up/Down 或左右方向键。
- **反转音量键**：音量上/下互换。
- **震动反馈**：每次翻页轻微震动，可在设置里关闭。
- **专注阅读**：全屏深色界面、降低亮度、保持屏幕常亮，长按退出。
- **自动重连**：打开应用或连接意外断开时自动重连上次设备，带退避的有限重试。
- **后台翻页（可选）**：开启辅助功能服务后，切到其他阅读 App 时音量键仍然生效；服务只过滤音量键，不读取屏幕内容。
- **中英文界面**：跟随系统语言。
- **开发者模式 / 连接诊断**：见下文。

## 蓝牙稳定性改进

蓝牙 HID 的不稳定通常来自连接超时、旧回调干扰、HID Profile 丢失、系统回收前台服务等。新实现针对这些点做了处理：

- 连接状态机不再把“发起连接”当成“已连接”：只有系统回调 `STATE_CONNECTED` 且目标地址匹配才算成功。
- 12 秒连接超时，超时后主动断开并走失败/重试流程。
- 过滤旧连接的超时回调、其他设备的连接/断开回调，支持在已连接时切换主机。
- 前台服务以 `connectedDevice` 类型运行，拔出/丢失 HID Profile 时记录并重试。
- 自动重连按 1s、2s、4s、6s、10s、15s 退避，最多 6 次；非重试错误（未配对、缺少权限、蓝牙关闭等）立即停下，交回界面处理。
- 键盘报告串行化：按下 45ms、键间隔 25ms、松开后发送空报告，避免快速按键时前后报告粘连。
- 每次连接、注册、回调、失败、重试、按键发送都会写入本机诊断日志。

## 开发者模式：怎么把连接日志发出来

1. 打开 VolFlip，进入 **设置**。
2. 打开 **开发者模式**。
3. 点 **打开连接诊断**（首页底部也会出现“连接诊断”入口）。
4. 复现一次连接/翻页问题。
5. 在诊断页点 **复制日志** 或 **分享日志**，把内容发给开发者。

诊断页还会显示：

- 当前连接状态、目标设备与地址、重试次数、最近错误码；
- 蓝牙开关/权限、HID Profile 注册状态、前台服务、后台翻页状态；
- 手机型号、Android 版本、应用版本；
- **测试上一页 / 测试下一页**：连接后直接发一次 HID 报告，用来确认按键是否送达；
- 最近 400 条带时间戳的连接日志（同时持久化在 App 私有目录 `volflip-diag.log`）。

日志始终只保存在本机；只有在诊断页点击复制或分享时才会离开手机。**没有自动上传。**

## 隐私

- 无账号、无广告、无统计 SDK。
- 连接诊断日志只保存在 App 私有存储。
- Android 版由 NSH 运行时声明 `INTERNET` / `ACCESS_NETWORK_STATE` 权限；应用仅在启动时通过 NSH 更新模块检查 GitHub Releases 新版本，不会上传连接日志或阅读数据。
- 不读取屏幕内容；辅助功能服务只请求过滤按键事件。

## 项目结构

```text
App.tsx                     应用入口、轮询、自动连接与导航
src/                        TSX 界面、状态、i18n、Web 预览桩
  screens/                  Home / Devices / Settings / Diagnostics / Focus
  ui/                       图标、按钮、卡片、开关、页头
  platform-stub.ts          非 Android 平台的预览实现
ext/volflip-native/         Rust NSH 模块：JNI 转发 + 运行时权限申请
android/src/                Android 平台库（Java，编译为 jar）
  PlatformBridge.java       JS ↔ Android 的 JSON 入口、设置、剪贴板、日志、专注模式、音量键拦截
  HidService.java           前台服务、Bluetooth HID 注册/连接/重试/通知/按键队列
  VolFlipProtocol.java      纯逻辑：映射、HID 报告、按键过滤与串行队列
  VolFlipSession.java       进程内共享连接状态与按键分发
  VolumeKeyAccessibilityService.java  可选辅助功能服务
  Diagnostics.java          本机环形日志
  SettingsStore.java        SharedPreferences 设置
  VolFlipInitProvider.java  启动时初始化
android/res/               辅助功能 XML、通知图标与通知文案
android/test/              纯 JVM 协议测试
tools/                     Java 平台库构建、协议测试脚本
nsh.json                   NSH 应用、权限、服务/Provider 声明与更新配置
```

## 构建

需要：

- `nsh` 0.8.1
- JDK 17
- Android SDK：`platforms;android-35`、`build-tools;35.0.0`、`platform-tools`
- Android NDK：`27.2.12479018`
- Rust stable + `rustup target add aarch64-linux-android`
- `libclang`（`quickjs-jit-sys` 的 bindgen 需要）

```bash
# 1. 编译 Android 平台 Java 库（需要 ANDROID_HOME 或 ANDROID_SDK_ROOT）
./tools/build_android_platform.sh

# 2. 跑纯逻辑协议测试
./tools/test_android_protocol.sh

# 3. 类型检查
nsh check

# 4. Web 预览（不依赖 Android 工具链）
nsh package . --target web -o out-web

# 5. Android APK（arm64）
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
nsh package . --target android --abi arm64-v8a -o out
```

`nsh package` 默认用 debug key 签名；正式发布通过 `.github/workflows/release.yml` 使用仓库 Secrets：

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`

推送 `v*` tag 后，工作流会打包 arm64 APK、校验签名、生成 `latest.json` 更新清单并创建 GitHub Release。

## 版本

- **3.0.0**：NSH 完全重写；新 UI/UX；专注阅读；自动重连与退避；开发者模式 / 连接诊断 / 日志复制分享 / 测试翻页。
- 2.0.0：Kotlin + Compose 版本（保留在 git 历史中）。

图标部分来自 Lucide（ISC），见 [NOTICE.md](NOTICE.md)。
