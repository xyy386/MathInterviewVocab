# 桌面 1.5.2 · 三端规则对齐与维护整理

macOS **1.5.2 build 9**、Windows **1.5.2（file build 1.5.2.9）**。同时发布 Android [`v1.3.8`](https://github.com/xyy386/MathInterviewVocab/releases/tag/v1.3.8)，Android 继续保留独立 Latest。

## 更新内容

- **Mac 检测出题与 Windows／Android 一致**：词池很小且同义词多（例如两个英文都是 eigenvalue 的词条）、凑不齐四个不同答案文字时，Mac 旧版会把因文字重复而跳过的词条也记为“已用”，按词条补位时补不进来，可能出不满四个选项。现在与另外两端相同：只要词池有四个不同词条，就能出满四选一；文字不重复的选项仍然优先。
- **Mac 搜索与筛选细节对齐**：只含空格、换行、不换行空格或 BOM（U+FEFF）的搜索词按空搜索处理；空字符串科目视为“全部科目”。答题文字比较使用同一套去除规则。
- **三端共用规则测试**：新增一份与语言无关的规则用例，Mac、Windows、Android 共同检查掌握度计数、筛选与出题结果，以后改一端规则时其他两端会同时报错。
- **更新签名索引统一**：桌面原有的签名更新索引格式整理成三端统一规范，并新增共用测试向量（有效、篡改一字节、换钥、多字段、非白名单附件名等 30 组），三端都必须给出同样的判断。桌面更新流程本身不变。
- **内部整理**：拆分 Mac 检测／词汇页、Windows 学习页、词汇页和样式表等过大的单个文件，界面与行为不变。

## 下载与升级

- [Windows 安装版（推荐）](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.5.2/MathInterviewVocab-Windows-x64-Setup-v1.5.2.exe)
- [Windows 便携 ZIP](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.5.2/MathInterviewVocab-Windows-x64-v1.5.2.zip)
- [macOS Universal ZIP](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.5.2/MathInterviewVocab-macOS-universal-v1.5.2.zip)
- [SHA256SUMS.txt](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.5.2/SHA256SUMS.txt)

1.4.0 及以后的桌面版可在设置中主动检查、确认安装并重新启动；1.3.0 及更早桌面版本仍需手动安装一次。没有启动自动检查、静默安装或退出后下载服务。

326 条词汇、130 条重点、2328 段 Kokoro 音频、63 个离线公式、英美 IPA、快捷键、学习记录格式及保存位置不变。历史安装包和标签不覆盖。

## 安全与验证边界

Mac 仍为 ad-hoc 签名、未 Apple 公证；Windows 未商业代码签名。请核对本仓库来源及 SHA-256，不关闭 Gatekeeper、SmartScreen 或其他系统防护。

验证范围见 [发布检查](RELEASE-CHECKS.md)，规则用例见 [规则契约](RULES-CONTRACT.md)，更新索引见 [更新索引规范](UPDATE-INDEX.md)。Windows 原生安装验收使用 GitHub 官方托管 runner，不是实体设备测试；不使用 PD。
