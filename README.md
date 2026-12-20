# VolFlip

把 Android 手机变成蓝牙翻页器：按音量键，通过 Bluetooth HID 控制平板、电脑或阅读器。

[下载最新版](https://github.com/HenryZhang-ZHY/volflip/releases/latest) · [版本记录](docs/changelog.md)

## 30 秒上手

1. 打开 VolFlip，点 **添加设备**。
2. 二选一：
   - **让其他设备发现**：在平板、电脑或阅读器的蓝牙列表里选择 VolFlip 并配对；
   - **搜索附近设备**（Android 12+）：选中目标设备，确认系统配对。
3. 配对完成后自动连接，按手机侧边的音量键翻页。

想在别的阅读 App 里继续用音量键：**设置 → 后台 → 开启**。想要全屏安静阅读：点 **开始专注阅读**。

## 遇到问题

**设置 → 开发者模式 → 连接诊断**，复现问题后点 **复制日志** 或 **分享日志**。排查说明见 [连接诊断](docs/diagnostics.md)。

## 文档

按需阅读，不必一次看完：

| 想了解 | 文档 |
| --- | --- |
| 按键模式、专注阅读、后台翻页、设置 | [使用说明](docs/usage.md) |
| 为什么需要系统配对、权限与兼容性 | [配对与权限](docs/pairing.md) |
| 开发者模式、日志、测试翻页 | [连接诊断](docs/diagnostics.md) |
| 开发环境、构建、测试 | [开发与构建](docs/development.md) |
| 架构与蓝牙稳定性设计 | [架构](docs/architecture.md) |
| 发版流程、签名、Release 说明规范 | [发布](docs/release.md) |
| 版本变化 | [版本记录](docs/changelog.md) |

隐私：无账号、无广告、无统计；连接日志只保存在本机；辅助功能服务只过滤音量键，不读取屏幕内容。细节见 [配对与权限](docs/pairing.md) 与 [连接诊断](docs/diagnostics.md)。

## 许可证

见 [LICENSE.txt](LICENSE.txt)。图标部分来自 Lucide（ISC），见 [NOTICE.md](NOTICE.md)。
