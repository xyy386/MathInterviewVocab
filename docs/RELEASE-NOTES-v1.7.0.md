# 数学面试词汇 1.7.0 · 三端界面焕新

macOS **1.7.0 build 11**、Windows **1.7.0（file build 1.7.0.11）**、Android **1.7.0（versionCode 12）**。这一版只改界面，词库、离线音频、公式、学习规则和学习记录格式都不变。

## 更新内容

- **Windows：按 Windows 11 的习惯重新设计**
  - 窗口右上角改用系统自带的最小化、最大化、关闭按钮。悬停最大化按钮可以选贴靠布局，双击标题栏可以最大化。
  - 左侧改为 Windows 风格的导航窗格：宽窗口展开显示文字，窄窗口收成图标，选中项左侧有蓝色指示条。
  - 设置移到导航窗格底部，在主窗口里打开，不再单独弹出窗口。从设置切回词汇，正在进行的更新下载不会中断。
  - 控件、字体（Segoe UI Variable）和圆角都换成 Windows 11 的样式。筛选菜单是半透明的弹出层；词汇列表的分组标题停在顶部，列表在它下面滚动。
  - 新增 **Ctrl+F** 跳到搜索框；Ctrl+1/2/3 切换页面、Ctrl+, 打开设置不变。
- **macOS**
  - 工具栏中间的“词汇／检测／学习记录”改成胶囊形切换，选中块会滑动。macOS 26 起使用系统工具栏的 Liquid Glass。
  - 搜索框改成胶囊形；更新进度条变成浮在内容上方的卡片。
  - macOS 26 起，内容滚到工具栏下方时柔和淡出。
- **Android**
  - 卡片、按钮等圆角改为连续曲率，过渡更平滑。
  - 状态提示和更新提示改成四周留白的浮动卡片，不再贴满整行。
  - 阅读页只在还能继续滚动时，才在上下边缘显示淡出。
- 开启系统的“降低透明度”或 Windows 高对比度时，半透明效果自动改为实色。

三端共用的设计规则见 [三端设计规范](DESIGN-GUIDELINES.md)。

## 下载

| 平台 | 文件 | 大小 |
| --- | --- | ---: |
| Windows（推荐） | [MathInterviewVocab-Windows-x64-Setup-v1.7.0.exe](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.0/MathInterviewVocab-Windows-x64-Setup-v1.7.0.exe) | 147 MB |
| Windows 便携版 | [MathInterviewVocab-Windows-x64-v1.7.0.zip](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.0/MathInterviewVocab-Windows-x64-v1.7.0.zip) | 194 MB |
| macOS（Apple Silicon / Intel） | [MathInterviewVocab-macOS-universal-v1.7.0.zip](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.0/MathInterviewVocab-macOS-universal-v1.7.0.zip) | 50 MB |
| Android 10+ | [MathInterviewVocab-Android-universal-v1.7.0.apk](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.0/MathInterviewVocab-Android-universal-v1.7.0.apk) | 62 MB |

校验文件：桌面版见 [SHA256SUMS.txt](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.0/SHA256SUMS.txt)，Android 见 [SHA256SUMS-Android.txt](https://github.com/xyy386/MathInterviewVocab/releases/download/v1.7.0/SHA256SUMS-Android.txt)。Android 签名证书 SHA-256 为 `24e92a08b1fe647bb6d1726a6208ad75436c1ac2a391651d58c68c067dce1069`，与以往版本相同。

已安装的桌面 1.4.0 及以后版本、Android 1.2.0 及以后版本，都可以在 **设置 → 软件更新 → 检查更新** 里升级，学习记录保留；也可以直接下载上面的文件覆盖安装。Android 请勿先卸载旧版。

## 安全与验证

Mac 仍为 ad-hoc 签名、未经 Apple 公证；Windows 未使用商业代码签名。请核对来源和 SHA-256，不要关闭 Gatekeeper、SmartScreen、Play Protect 等系统防护。

规则说明见 [规则契约](RULES-CONTRACT.md)，三端功能差异见 [功能对齐表](FEATURE-PARITY.md)。
