# 配对与权限

## 为什么必须经过系统配对

VolFlip 使用 Android 的 `BluetoothHidDevice` API，让手机扮演蓝牙键盘（HID Device）。HID 协议要求主机与键盘先建立蓝牙绑定（bond），之后才能建立 HID 连接。Android 同时限制了普通应用：

- 不能静默创建绑定；首次配对必须出现系统配对确认框，或由主机在蓝牙列表中发起配对。
- 不能静默把手机设为可被发现；“允许被发现”需要系统弹窗确认，最长 120 秒。
- 包内配对流程只是在应用内发起和等待这些系统步骤，配对成功后自动发起 HID 连接。

3.0.0 曾只列出系统已绑定设备，看起来像“只能连系统设置里配过的设备”；3.1.0 起已内置发现、配对、等待与自动连接。

## 权限

| 权限 | 用途 |
| --- | --- |
| 附近设备（`BLUETOOTH_CONNECT` / `BLUETOOTH_SCAN` / `BLUETOOTH_ADVERTISE`） | 连接、搜索设备、允许被发现 |
| 通知（`POST_NOTIFICATIONS`） | Android 13+ 前台服务通知，可拒绝 |
| 辅助功能服务（可选） | 在其他 App 中过滤音量键；不读取屏幕内容 |
| 震动（`VIBRATE`） | 翻页震动反馈 |

`BLUETOOTH_SCAN` 通过 AAR manifest 声明了 `neverForLocation`，VolFlip 不使用定位权限，也不从扫描结果推断位置；“搜索附近设备”只在用户点击时启动。Android 12 以下不提供扫描入口，使用“让其他设备发现”。

应用没有账号、广告或统计 SDK。NSH 运行时会声明 `INTERNET` / `ACCESS_NETWORK_STATE`（用于启动时检查 GitHub Release 更新）；扫描结果和连接日志不会上传。

## 兼容性

- 手机作为 Bluetooth Classic HID 键盘，需要 Android 9（API 28）及以上；主机需支持蓝牙键盘。
- 主机可以是平板、电脑、电子阅读器，但阅读 App 对按键的响应不同：优先尝试 `Page Up / Down`，无效时切到方向键。
- 某些设备的蓝牙栈在手机主动发起配对时行为不稳定；优先尝试“让其他设备发现”，仍不行再用“搜索附近设备”或系统蓝牙设置。
