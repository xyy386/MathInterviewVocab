# Windows 外壳评估：Electron 与 Tauri

评估日期：2026-12-10。对象：Windows 1.5.2（Electron 45.1.0）。结论先行：**短期继续用 Electron，先做低成本瘦身；满足文末任一触发条件后，再立项迁移到 Tauri 2。**

## 1. 现在的包为什么大

| 组成 | 大小 | 说明 |
| --- | ---: | --- |
| 应用自身（`.out/app`：界面、词库、公式、音频） | 约 54 MB（解压） | 其中 2328 段 MP3 约 51 MB，已是压缩格式，再压基本无收益 |
| Electron／Chromium 运行时 | 约 300 MB（解压） | `electron.exe`、`ffmpeg.dll`、ICU 数据、V8 快照、GPU 组件、56 个语言包等 |
| 成品 | Setup 155 MB · 便携 ZIP 207 MB | 字节数见 [版本归档](VERSION-ARCHIVE.md) |

按上表估算，Setup 里约 100 MB、ZIP 里约 150 MB 来自运行时本身。音频和三端共用，不属于外壳问题。

## 2. 已经做的短期优化

- **只保留 `zh-CN.pak`、`en-US.pak`**（`Windows/scripts/prune-locales.mjs`，由 `package-windows.mjs` 在生成 ZIP 和 Setup 之前调用）。界面只有中文，en-US 是 Chromium 在其他系统语言下的兜底。删掉的 54 个语言包解压约 50 MB、压缩约 13 MB。缺少任一保留语言包时打包会失败，清理后的语言包清单写入打包报告。
- **下载页标注体积**：README、`Windows/README.md` 的下载链接旁都写了大小，并说明 Windows 包大是因为自带运行时。

预期效果：Setup 约 142 MB，ZIP 约 194 MB。真实数字要等下次在 Windows runner 上打包后写入版本归档。

不做的事：

- 不删 `LICENSES.chromium.html`（许可义务）。
- 不删 `ffmpeg.dll`（MP3 播放需要）。
- 不重编码音频（已决定）。
- 不换 Electron 的精简分支（没有官方支持，更新链风险大）。

## 3. Tauri 2 方案

Tauri 使用系统自带的 WebView2（基于 Edge/Chromium），应用本体是一个 Rust 可执行文件。

### 3.1 体积预估

| 项目 | 预估 |
| --- | ---: |
| Rust 可执行文件（含 Tauri 运行时、更新与签名校验） | 5–10 MB |
| 应用资源（界面、词库、公式、音频） | 约 54 MB |
| **NSIS 安装包** | **约 55–60 MB**（现在 155 MB） |

这个预估假设使用系统已有的 WebView2。如果安装包要内嵌 WebView2 离线安装器，会再增加约 130 MB，体积优势基本没有了（见 3.3）。

### 3.2 迁移工作量

渲染进程（React + `src/shared/core.ts`，以及三端共用的规则用例）基本可以原样保留。需要重写的是主进程，大约 1,600 行 TypeScript：

| 现有模块 | 行数 | 迁移内容 |
| --- | ---: | --- |
| `main.ts` | 285 | 窗口、设置窗口、23 个 IPC 处理器改为 Tauri command 与事件；`vocab://` 自定义协议改为 `register_uri_scheme_protocol` |
| `persistence.ts` | 163 | 原子写入（临时文件 + fsync + 重命名）、备份、导入合并、损坏文件隔离用 Rust 重写；校验逻辑可以留在 TS 里，但写盘前必须由 Rust 端再做一次结构检查 |
| `updates.ts`、`accelerated-updates.ts`、`update-routes.ts` | 967 | 多线路竞速、HTTP Range 断点续传、慢速切线、持久化断点。**这部分最重**，需要用 reqwest 重写，并补上现在 `accelerated-updates.test.ts` 覆盖的全部场景 |
| `update-signature.ts` | 44 | Ed25519 校验改用 `ed25519-dalek`，必须继续通过 [更新索引规范](UPDATE-INDEX.md) 的 30 组共用测试向量 |
| `installer.ts` | 54 | 持有旧进程句柄、等待退出、交给 NSIS 安装，不经过 shell |
| `audio.ts` | 39 | 改为协议处理器直接读取资源文件 |

测试和工具链也要跟着改：

- `scripts/verify-keyboard.mjs`、`verify-update-ui.mjs`、`verify-math-ui.mjs` 依赖 Electron，要改用 `tauri-driver`（WebDriver）。
- 打包需要 Rust 工具链。Tauri 不支持在 macOS 上交叉编译 Windows 安装包，Windows 成品要改到 GitHub 的 Windows runner 上构建。现在已经在那个 runner 上做原生安装验收，可以合并成一个流程。

粗略估计 3–5 周，其中一半以上花在更新与下载模块，以及补齐对应测试上。

### 3.3 WebView2 在 Windows 10 上的可用性

- Windows 11 自带 WebView2。Windows 10 上，Microsoft 从 2021 年起通过系统更新推送 Evergreen WebView2，绝大多数联网更新过的机器已经装好。
- 例外是长期离线、更新被组策略关闭的 Windows 10 机器。本软件主打“全离线”，这类用户不能忽略。
- Tauri 的 NSIS 安装包可以选择 WebView2 的处理方式：
  - **嵌入引导程序**（约 +2 MB）：缺 WebView2 时需要联网下载。
  - **嵌入离线安装器**（约 +130 MB）：体积优势消失。
  - **固定版本运行时**：随应用携带一份 WebView2，体积和现在差不多。
- 建议做法：默认安装包嵌入引导程序，另外为离线用户提供一个带离线安装器的版本，或者保留 Electron 便携版作为离线兜底一段时间。

### 3.4 签名与更新链

- **可以复用**：
  - 现在的 Windows 签名更新索引（`Windows-update-index.json` + Ed25519 签名）、附件名白名单、SHA-256 与大小校验，都和外壳无关。
  - 用 Rust 实现同一规范即可，不需要 Tauri 自带的 updater 插件（它用 minisign 和自己的索引格式，会和三端统一的签名规范分叉）。
- **升级衔接**：
  - 已安装 1.4.0–1.5.x 的用户，会由现有 Electron 更新器下载新版 Setup 并交给 NSIS。只要 Tauri 版安装包沿用相同的附件命名和签名索引，就能从应用内直接升级上来。
  - 新版 NSIS 脚本需要卸载旧的 Electron 安装目录，同时不碰 `%LOCALAPPDATA%\MathInterviewVocab\`。
  - 数据目录必须显式写死成现在的路径，不能用 Tauri 默认的 `app_data_dir`（默认路径基于 identifier，会变成另一个目录）。
- **代码签名**：仍然没有 Authenticode 证书。Tauri 包同样会触发 SmartScreen 未知发布者提示，迁移本身不改善这一点。

### 3.5 风险

- **渲染差异**：WebView2 与 Electron 自带的 Chromium 版本不同、更新节奏不同。界面字体、公式 SVG 缩放、选词行为需要重新做一轮对齐验收。快捷键规则见 [桌面快捷键](KEYBOARD-SHORTCUTS.md)。
- **系统依赖**：用户机器上的 WebView2 被企业策略锁定在旧版本或被损坏时，应用无法启动，这类问题我们无法通过发版修复。
- **双技术栈**：维护者需要同时维护 Swift、Kotlin、TypeScript 和 Rust。Rust 只用于 Windows 主进程，复用率低。
- **验证成本**：原子写入、安装交接、断点续传都是“出错会丢数据或装坏”的路径，重写后需要重新做全部原生安装与数据保留场景。

## 4. 建议与触发条件

现在不迁移，理由：

1. 语言包裁剪之后，剩余体积大部分是运行时本身，用户只在首次安装或手动升级时下载一次。
2. 迁移的主要工作量落在更新与安装模块上，这部分刚稳定下来（1.5.x），重写风险高。
3. 离线 Windows 10 用户可能因为 WebView2 反而装不上。

满足以下任一条件时再立项：

- Windows 下载量明显超过 macOS 与 Android，或者有用户因体积放弃下载、反馈安装包太大。
- Electron 大版本升级的维护成本（安全更新、API 变更）开始高于一次性迁移成本。
- 决定购买 Authenticode 证书并重做 Windows 发布流程，届时可以一并切换外壳。
- 统计或反馈显示目标用户基本都在 Windows 11 上（WebView2 一定可用）。

立项时的顺序：

1. 先用 Rust 实现签名校验，并通过 30 组共用向量。
2. 再实现原子写入与导入合并，并通过 `rules.test.ts` 对应的共用规则用例。
3. 然后迁移更新下载。
4. 最后切换安装包，并保留一个版本周期的 Electron 便携版作为回退。

## 附：Android 的后续可选项

Android 已去掉 `material-icons-extended`，并让 dex 压缩存储，本地 release 构建从 104.2 MB 降到 61.7 MB。剩下的大头是约 46 MB 的离线音频。

如果以后还要继续缩小，可以评估开启 R8 代码压缩（预计 dex 还能再小几 MB）。前提是：

- 补齐 kotlinx.serialization、Tink 等的 keep 规则；
- 发布检查里增加对混淆后 APK 的序列化回归测试。

目前为了保持构建可审计、不影响 `progress.json` 的序列化契约，暂不开启。
