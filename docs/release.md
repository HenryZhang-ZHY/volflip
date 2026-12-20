# 发布

## 版本与 tag

- 同步递增 `nsh.json` 的 `version` 和 `build`（Android `versionCode`）。
- 提交后打 annotated tag：`v<version>`，推送 tag 触发 `.github/workflows/release.yml`。
- workflow 打包 arm64 APK、校验签名、生成 `latest.json` 并创建 GitHub Release。

## Release 说明必须简短

tag 正文会同时写入 GitHub Release 和 `latest.json` 的 `notes`，并显示在手机的应用内更新弹窗里。规则见 [AGENTS.md](../AGENTS.md)：最多 3 条短句、总长不超过 80 个汉字，不写标题/表格/安装步骤。

```bash
git tag -a vX.Y.Z --cleanup=verbatim -F release-notes.md
git push origin vX.Y.Z
```

## 构建与签名

发布使用固定密钥，通过 GitHub Actions Secrets 注入：

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`（`volflip`）

CI 步骤：构建 Java 平台 jar/AAR → 协议检查 → `nsh check` → `nsh package --target android --abi arm64-v8a --keystore …` → `apksigner verify` → `nsh update-manifest` → 发布 Release。

从 3.0.0 起使用当前发布签名；若设备装过 2.0 测试版（旧签名），需要卸载一次，3.0+ 可直接覆盖升级。

## 本地验证

先跑 [开发与构建](development.md) 中的检查，再构建一次 debug APK；发布前确认 `latest.json` 的 `notes` 长度和 APK 版本号。
