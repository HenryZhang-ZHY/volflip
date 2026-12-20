# 架构

## 层次

```text
TSX UI (src/)
  └─ Bridge.call(action, payload) ──┐
                                     ▼
Rust nshm (ext/volflip-native/)    JNI 转发 + NSH 运行时权限
                                     │
                                     ▼
Java 平台层 (android/src/)          PlatformBridge.call()
  ├─ VolFlipSession  状态与按键分发
  ├─ HidService      前台服务、Bluetooth HID、重试、通知
  ├─ VolFlipProtocol 纯逻辑：映射、报告、过滤、串行队列
  ├─ VolumeKeyAccessibilityService  可选后台翻页
  ├─ Diagnostics     本机环形日志
  └─ SettingsStore   私有 SharedPreferences
```

非 Android 目标使用 `src/platform-stub.ts`（`nsh.json` 的 `resolve.alias`），因此 Web 预览不需要 Android 工具链。

## 目录

```text
App.tsx                    入口、轮询、自动连接、导航
src/screens/               Home / Devices / Settings / Diagnostics / Focus
src/ui/                    图标、按钮、卡片、开关、页头
ext/volflip-native/        Rust NSH 模块
android/src/               Java 平台层
android/aar-manifest/      BLUETOOTH_SCAN neverForLocation 声明
android/res/               辅助功能 XML、通知资源
android/test/              纯 JVM 协议检查
tools/                     平台库构建与测试脚本
nsh.json                   权限、组件、更新配置
```

## 连接生命周期

1. 用户在 TSX 选择设备，`Bridge.call("connect")` 启动 `HidService` 前台服务。
2. 服务调用 `getProfileProxy(HID_DEVICE)` → `registerApp()` 注册键盘描述符。
3. 仅当系统回调 `STATE_CONNECTED` 且地址匹配时才进入已连接；12 秒无结果判定超时。
4. 未配对、权限、蓝牙开关等错误立即失败返回界面；可重试错误按 1/2/4/6/10/15 秒退避，最多 6 次。
5. 删除旧连接/无关设备的回调；HID Profile 丢失时尝试重建；已连接时切主机先断开旧主机。
6. 按键由 `VolFlipProtocol.KeyQueue` 串行化：按下 45ms、键间隔 25ms、松开发送空报告。

## 配对等待

“让其他设备发现”启动前台服务进入 pairing 模式，保持 HID 注册并等待主机连接；BroadcastReceiver 监听 `BOND_STATE_CHANGED`，绑定成功后自动发起连接。主机主动连入时同样会被接受并记住。实现见 `PlatformBridge.java` 与 `HidService.java`。

## 音量键路径

- VolFlip 在前台：`PlatformBridge.KeyHookCallback` 包装窗口回调，连接后拦截音量键。
- 其他 App 在前台：可选的 `VolumeKeyAccessibilityService` 过滤音量键。
- 两种路径都调用 `VolFlipSession.requestPageTurnByButton()`，共用同一套设置、队列与 HID 发送逻辑。

## 诊断

所有关键步骤写入 `Diagnostics`：内存环形缓冲 400 条 + App 私有文件 `volflip-diag.log`。`PlatformBridge.call("logs")` 供 TSX 轮询；复制/分享由用户显式触发。
