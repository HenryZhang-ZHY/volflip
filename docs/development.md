# 开发与构建

## 依赖

- `nsh` 0.8.1
- JDK 17
- Android SDK：`platforms;android-35`、`build-tools;35.0.0`、`platform-tools`
- Android NDK：`27.2.12479018`
- Rust stable + `rustup target add aarch64-linux-android`
- `libclang`（`quickjs-jit-sys` 的 bindgen 需要）
- 环境变量：`ANDROID_HOME`（或 `ANDROID_SDK_ROOT`）、`ANDROID_NDK_HOME`、需要时设置 `LIBCLANG_PATH`

## 常用命令

```bash
# 编译 Android 平台 jar 与权限 AAR
./tools/build_android_platform.sh

# 纯 JVM 协议检查（映射、HID 报告、按键队列）
./tools/test_android_protocol.sh

# Rust/TSX 类型检查与 headless 界面测试
nsh check
nsh test .

# Web 预览（不需要 Android SDK）
nsh package . --target web -o out-web

# Android arm64 APK
nsh package . --target android --abi arm64-v8a -o out
```

`nsh package` 默认使用 debug key；正式发布见 [发布](release.md)。

## 结构

源码布局与模块职责见 [架构](architecture.md)。改动行为时同步更新对应文档；`android/` 平台逻辑修改后先跑 `build_android_platform.sh` 和协议检查。
