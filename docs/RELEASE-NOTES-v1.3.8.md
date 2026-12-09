# 数学面试词汇 v1.3.8 · Android 签名更新索引

本次更新将 Android 原生版升级至 **1.3.8（versionCode 10）**，重点是让应用内更新只信任签名过的更新索引；同时发布桌面 [`v1.5.2`](https://github.com/xyy386/MathInterviewVocab/releases/tag/v1.5.2)。

## Android 1.3.8（versionCode 10）更新内容

1. **签名更新索引**：应用内检查更新改为读取仓库中的 `updates/android/latest.json` 及其 Ed25519 签名，只有签名通过、平台与版本正确、附件名在白名单内时才允许下载安装。下载地址只由固定仓库、版本号和附件名推导，不使用索引或网页里的任意链接；APK 大小、SHA-256 与原有正式签名证书核对全部保留。
2. **GitHub 兜底只给发布页**：签名索引暂时取不到或验证失败时，仍可通过 GitHub 发现新版本，但只会提示“打开发布页手动下载”，不会在应用内安装未签名来源的安装包。
3. **防回退**：应用运行期间一旦见过更高版本的签名索引，任何线路返回的旧索引都会被拒绝，避免被缓存或镜像引回旧版本。
4. **线路与下载逻辑整理**：多线路竞速、慢速线路切换与断点续传拆分为独立模块并补充测试，行为不变；镜像加速、暂停与继续照常可用。
5. **三端规则一致**：掌握度计数、筛选与出题规则改由三端共用的一份规则用例检查，Android 行为不变。
6. **内部整理**：拆分词汇页、检测页和界面状态等过大的单个文件，界面与行为不变。

签名验证使用 Google Tink（Apache-2.0），因为 Android 10–12 系统本身不提供 Ed25519；APK 因此增大约 3.1 MiB（较 1.3.7 增加 3,297,454 字节）。许可见随包 `THIRD-PARTY-NOTICES.md`。

## 下载与升级

- **Android Universal APK**：[MathInterviewVocab-Android-universal-v1.3.8.apk](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.3.8/MathInterviewVocab-Android-universal-v1.3.8.apk)（`104,214,538` 字节，SHA-256：`d862820177da124d11f6befa6b8192dcaf3c3c52c255174913bc9595c2cd5af1`）
- **Android 独立校验文件**：[SHA256SUMS-Android.txt](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.3.8/SHA256SUMS-Android.txt)（`114` 字节，SHA-256：`1cea669dc3c5ce2197c56b5314bdeaf2ae11d49ed959b47ef037ceb889117a5f`）
- **公开签名证书 SHA-256**：`24e92a08b1fe647bb6d1726a6208ad75436c1ac2a391651d58c68c067dce1069`（与以往版本相同）

已安装 `1.2.0`–`1.3.7` 的设备可在应用内打开 **设置 → 软件更新 → 检查更新** 升级（旧版仍按原有方式核对校验文件与证书），或从上方链接下载 APK 直接覆盖安装，本机学习记录自动保留。升级到 1.3.8 后，以后的应用内更新都要求签名索引。

## 验证与源码

- [Android 固定源码标签](https://github.com/xyy386/MathInterviewVocab/tree/android-v1.3.8) 与同名 [`v1.3.8` 标签](https://github.com/xyy386/MathInterviewVocab/tree/v1.3.8) 指向本次发布源码提交；APK 使用仓库外长期正式密钥签名，不更换签名证书。更新索引使用另一把 Android 专用 Ed25519 密钥，私钥不进入仓库或 CI。
- 本地自动化校验：`logic-tests` 122 项 JVM 测试、`:app:testDebugUnitTest`（161 项）与 `:app:testReleaseUnitTest`（161 项）全部通过，0 失败、0 跳过；Debug／Release Lint 均为 0 错误（24 条非阻断建议）。`verify-apk.py` 核对正式证书、包名与版本 `1.3.8`（`versionCode 10`）、API 29／36、326／130 词库、2328 段离线音频、63 个离线公式 SVG、9 份许可、原有 3 项权限与 4 个 Universal ABI。
- 证据边界：本次验证基于 JVM／Robolectric 单元测试、共用签名测试向量与 APK 静态核验，**未进行 Android 实体手机或平板真机实测**。升级时请勿先卸载旧版或清空应用数据，也不要关闭系统安全防护。
