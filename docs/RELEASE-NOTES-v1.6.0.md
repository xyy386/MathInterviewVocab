# 数学面试词汇 1.6.0 · 间隔复习与换设备

macOS **1.6.0 build 10**、Windows **1.6.0（file build 1.6.0.10）**、Android **1.6.0（versionCode 11）**。从这一版起三端使用同一个版本号，并在同一个发布页发布。Android 从 1.3.8 直接升到 1.6.0，跳过的 1.4、1.5 是桌面版用过的版本号。

## 更新内容

- **间隔复习**：
  - 按遗忘曲线安排复习（SM-2）。答对且到了复习时间，下次复习间隔按 1 天 → 6 天 → 逐次拉长；答错就回到 1 天后再复习。
  - 同一轮里反复答对同一个词，不会提前推进复习时间。
  - **复习间隔达到 21 天才算“已掌握”**。以前在一轮里连对 3 次就算掌握，现在需要隔几天、多次答对。
  - 错题本规则不变：答错进错题本，连续答对 2 次移出。
- **到期复习**：检测新增“到期复习”范围，只出已经到复习时间的词，最久没复习的先出。学习记录页会显示当前有多少个词到期。
- **换设备不丢进度**：
  - 设置里新增“导出学习记录”和“导入并合并”。三端文件格式相同，可以从 Mac 导到 Android，也可以反过来。
  - 合并时，两边的作答记录和收藏都会保留；每个词的状态以最后作答的那台设备为准；检测偏好保留本机。
  - 导入前会自动备份本机原来的记录。文件不是有效的学习记录时，整体拒绝导入，不改动本机数据。
  - 仍然没有账号和云同步，文件只在你自己手里流转。
- **安装包变小**：
  - Android APK 不再打包整套扩展图标库，程序代码改为压缩存储。大小从 104 MB 降到 62 MB，界面图标不变。
  - Windows 只附带中文和英文两个浏览器语言包。

## 老用户升级须知

- 原来已标记为“已掌握”的词会自动换算成 21 天的复习间隔，升级后仍是已掌握，进度不会丢。
- 升级后再答题，按新规则计算掌握。旧版客户端仍能读取新版写出的学习记录文件。
- Android 手动“标记已掌握”会同时设置 21 天复习间隔；手动加入错题本会按答错一次处理。

## 下载

| 平台 | 文件 | 大小 |
| --- | --- | ---: |
| Windows（推荐） | [MathInterviewVocab-Windows-x64-Setup-v1.6.0.exe](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.6.0/MathInterviewVocab-Windows-x64-Setup-v1.6.0.exe) | 147 MB |
| Windows 便携版 | [MathInterviewVocab-Windows-x64-v1.6.0.zip](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.6.0/MathInterviewVocab-Windows-x64-v1.6.0.zip) | 194 MB |
| macOS（Apple Silicon / Intel） | [MathInterviewVocab-macOS-universal-v1.6.0.zip](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.6.0/MathInterviewVocab-macOS-universal-v1.6.0.zip) | 50 MB |
| Android 10+ | [MathInterviewVocab-Android-universal-v1.6.0.apk](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.6.0/MathInterviewVocab-Android-universal-v1.6.0.apk) | 62 MB |

校验文件：桌面版见 [SHA256SUMS.txt](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.6.0/SHA256SUMS.txt)，Android 见 [SHA256SUMS-Android.txt](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.6.0/SHA256SUMS-Android.txt)。Android 签名证书 SHA-256 为 `24e92a08b1fe647bb6d1726a6208ad75436c1ac2a391651d58c68c067dce1069`，与以往版本相同。

已安装的桌面 1.4.0 及以后版本、Android 1.2.0 及以后版本，都可以在 **设置 → 软件更新 → 检查更新** 里升级，学习记录保留；也可以直接下载上面的文件覆盖安装。Android 请勿先卸载旧版。

## 安全与验证

Mac 仍为 ad-hoc 签名、未经 Apple 公证；Windows 未使用商业代码签名。请核对来源和 SHA-256，不要关闭 Gatekeeper、SmartScreen、Play Protect 等系统防护。

规则说明见 [规则契约](RULES-CONTRACT.md)，三端功能差异见 [功能对齐表](FEATURE-PARITY.md)。
