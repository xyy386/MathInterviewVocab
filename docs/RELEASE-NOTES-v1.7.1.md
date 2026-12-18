# 数学面试词汇 1.7.1 · 界面更清爽

macOS **1.7.1 build 12**、Windows **1.7.1（file build 1.7.1.12）**、Android **1.7.1（versionCode 13）**。这一版只精简界面文字，词库、离线音频、公式、学习规则和学习记录格式都不变。

## 更新内容

- **去掉多余的说明小字**：词汇、词条详情、检测、学习记录、设置各页卡片下的灰色说明文字都已删去，只保留报错、正在进行的状态（检查更新、下载进度、导入导出结果）、确认弹窗和数据本身。
  - 删去了已经过时的“连续答对 3 次后标记为已掌握”（1.6.0 起改为复习间隔达到 21 天才算掌握）。
  - 答题和词条页的快捷键提示不再显示，快捷键照常可用。
- **学习记录**：只在有到期词时显示“N 个词已到期”。
- **设置**：“数据”分区只保留导出、导入合并和清空记录；软件更新与语音分区不再显示长段说明。
- **macOS**：修复词条英文名偶尔在单词中间断行、压到音标框上的问题。

## 下载

| 平台 | 文件 | 大小 |
| --- | --- | ---: |
| Windows（推荐） | [MathInterviewVocab-Windows-x64-Setup-v1.7.1.exe](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.1/MathInterviewVocab-Windows-x64-Setup-v1.7.1.exe) | 147 MB |
| Windows 便携版 | [MathInterviewVocab-Windows-x64-v1.7.1.zip](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.1/MathInterviewVocab-Windows-x64-v1.7.1.zip) | 194 MB |
| macOS（Apple Silicon / Intel） | [MathInterviewVocab-macOS-universal-v1.7.1.zip](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.1/MathInterviewVocab-macOS-universal-v1.7.1.zip) | 50 MB |
| Android 10+ | [MathInterviewVocab-Android-universal-v1.7.1.apk](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.1/MathInterviewVocab-Android-universal-v1.7.1.apk) | 62 MB |

校验文件：桌面版见 [SHA256SUMS.txt](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.1/SHA256SUMS.txt)，Android 见 [SHA256SUMS-Android.txt](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.1/SHA256SUMS-Android.txt)。Android 签名证书 SHA-256 为 `24e92a08b1fe647bb6d1726a6208ad75436c1ac2a391651d58c68c067dce1069`，与以往版本相同。

已安装的桌面 1.4.0 及以后版本、Android 1.2.0 及以后版本，都可以在 **设置 → 软件更新 → 检查更新** 里升级，学习记录保留；也可以直接下载上面的文件覆盖安装。Android 请勿先卸载旧版。

## 安全与验证

Mac 仍为 ad-hoc 签名、未经 Apple 公证；Windows 未使用商业代码签名。请核对来源和 SHA-256，不要关闭 Gatekeeper、SmartScreen、Play Protect 等系统防护。

规则说明见 [规则契约](RULES-CONTRACT.md)，三端功能差异见 [功能对齐表](FEATURE-PARITY.md)。
