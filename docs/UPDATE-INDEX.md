# 三端签名更新索引

macOS、Windows、Android 使用同一种更新索引格式：仓库内 `updates/<平台>/latest.json` 加一份分离的 Ed25519 签名 `latest.json.sig`。客户端先对**原始字节**验签，再解释字段；下载地址只由固定仓库、版本号与白名单附件名推导，索引和镜像都不能把客户端引到别处。设计参考了 [motty](https://github.com/t8y2/motty) 的签名清单做法：未签名的来源只能提示新版本、打开发布页，不能在应用内安装。

| 平台 | `platform` | 索引 | 附件白名单 | `build` | 公钥位置 |
| --- | --- | --- | --- | --- | --- |
| macOS | `macos-universal` | `updates/macos/latest.json` | `MathInterviewVocab-macOS-universal-v<版本>.zip`、`appcast.xml` | `CFBundleVersion` 整数 | `App/Core/UpdateRoutes.swift`（`DesktopUpdatePolicy.publicKey`） |
| Windows | `windows-x64` | `updates/windows/latest.json` | `MathInterviewVocab-Windows-x64-Setup-v<版本>.exe`、`Windows-update.json`、`Windows-update.json.sig` | `<版本>.<构建号>` | `Windows/src/main/update-signature.ts` |
| Android | `android-universal` | `updates/android/latest.json` | `MathInterviewVocab-Android-universal-v<版本>.apk`、`SHA256SUMS-Android.txt` | `versionCode` 整数 | `Android/.../updates/UpdateIndex.kt`（`UpdateIndexPolicy.PUBLIC_KEY`） |

三个平台各用一把独立密钥（macOS 沿用 Sparkle EdDSA 公钥，Windows 与 Android 各一把 Ed25519），一把泄露不影响另外两端。私钥只放在仓库外的 `MathInterviewVocab-ReleaseKeys/`，不提交、不上传 CI、不作为 Release 附件。

## 格式（schema 1）

```json
{
  "schema": 1,
  "platform": "android-universal",
  "version": "1.3.8",
  "build": "10",
  "notes": "# 发布说明（Markdown，最多 8000 字符）",
  "assets": [
    { "name": "MathInterviewVocab-Android-universal-v1.3.8.apk", "bytes": 104000000, "sha256": "<64 位小写十六进制>" },
    { "name": "SHA256SUMS-Android.txt", "bytes": 98, "sha256": "<64 位小写十六进制>" }
  ]
}
```

`latest.json.sig` 是对 `latest.json` 完整字节的 Ed25519 签名，Base64 编码（88 个字符），可以带一个结尾换行。签名后不能再格式化或改动索引中的任何字节。

## 客户端规则

1. 索引不超过 64 KiB，签名不超过 1 KiB；签名先验，失败即拒绝。
2. 顶层字段必须恰好是 `schema, platform, version, build, notes, assets`，每个附件恰好是 `name, bytes, sha256`；多一个字段、少一个附件、附件名不在白名单、`sha256` 不是小写十六进制、版本不是 `x.y.z` 正式版本，一律拒绝。
3. `platform` 必须是本平台；另一个平台的有效索引同样拒绝。
4. 下载地址固定为 `https://github.com/xyy386/MathInterviewVocab/releases/download/v<version>/<name>`，再按用户选择的线路（官方直连、gh-proxy、ghfast、ghproxy.net）转发；下载后按索引中的字节数与 SHA-256 校验。jsDelivr 只用于读取仓库里的索引文件本身。
5. 同一次运行中已验证过更高版本时，任何线路返回的更旧索引都视为陈旧缓存并拒绝，不覆盖已知新版本。
6. 签名索引在所有线路上都取不到或验证失败时，客户端可以读取 GitHub 未签名的发布信息，但**只能提示新版本、打开发布页**，不能下载安装（Android：`ReleaseCheck.PageOnly`）。
7. Android 在索引之外继续核对 `SHA256SUMS-Android.txt`、APK 包名、更高的 `versionCode` 以及与已安装应用一致的签名证书；macOS 继续由 Sparkle 验证签名 appcast 与归档；Windows 继续验证签名安装清单。

## 三端共享测试向量

[`Tests/Fixtures/update-index-vectors.json`](../Tests/Fixtures/update-index-vectors.json) 由 [`Scripts/generate_update_index_vectors.mjs`](../Scripts/generate_update_index_vectors.mjs) 用**测试专用**密钥生成，可逐字节复现（`--check` 检查是否过期）。每个平台 10 个向量：有效索引、签名后改动一个字节、未知密钥签名、多余顶层字段、白名单外附件名、附件多余字段、缺少附件、大写摘要、非正式版本号、schema 2。每端只接受本平台的有效向量，其余（含其他平台的有效索引）一律拒绝：

- macOS：`Tests/UpdateIndexVectorTests.swift`
- Windows：`Windows/tests/update-index-vectors.test.ts`
- Android：`app/src/test/.../updates/UpdateIndexTest.kt`（logic-tests 同样运行）

## 发布顺序

1. 构建并核验安装包，生成校验文件。
2. 签名索引：
   - 桌面：`WINDOWS_UPDATE_SIGNING_KEY=… node Scripts/prepare_desktop_release.mjs …`（同时生成 macOS 与 Windows 索引，macOS 由 Sparkle 钥匙串账号签名）。
   - Android：`ANDROID_UPDATE_SIGNING_KEY=… node Scripts/sign_android_index.mjs <APK> <SHA256SUMS-Android.txt> <发布说明.md> <新输出目录>`，脚本会核对私钥与应用内固定公钥一致，并立即回验签名。
3. Release 以草稿上传附件，完整回读核对字节数与 SHA-256，再公开并匿名回读。
4. **最后**才把索引与签名原样提交到 `updates/<平台>/`，让客户端看到新版本。不得先让索引指向尚未公开的附件。
5. Android 1.3.7 及更早版本仍读取 GitHub Latest 与 `Android/latest-release.json`，发布 Android 新版本时需要同时更新这两处，直到旧版本用户都升级为止。
