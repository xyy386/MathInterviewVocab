# 三端设计规范

三个平台共用同一套内容、品牌色（墨蓝 `#14213D`、公式蓝 `#2E5AAC`、纸白、网格蓝、正确绿、错误红）与信息层级，但界面框架遵循各自系统的操作习惯。下面的规则在三端都成立，只是用各平台自己的手段实现。

## 共同规则

1. **连续曲率圆角**：圆角从直边平滑过渡，不在切点处突然开始弯曲。
2. **同心圆角**：内层元素缩进 `p` 后，圆角取 `外圆角 − p`；缩进大于外圆角时保留一个最小圆角。胶囊里的胶囊天然同心。
3. **材质只给导航与控件**：玻璃／亚克力只用于工具栏、导航、菜单、浮动提示等“控件层”；词汇卡片、释义等内容保持实色。系统开启“降低透明度”时改为实色。
4. **滚动边缘柔和**：内容滚到栏下时柔和淡出或在半透明标题下滚动，不被硬切。
5. **字号层级**：正文与次要信息拉开两档，最小说明文字不低于 11（桌面）。
6. **浮动而非贴边**：更新进度、错误提示等临时信息浮在内容上方并四周留白，不贴满整行。

## 各平台实现

| 规则 | macOS（SwiftUI） | Windows（Electron，Windows 11 风格） | Android（Compose，Material） |
| --- | --- | --- | --- |
| 窗口框架 | 系统工具栏；macOS 26 起自动 Liquid Glass | 系统原生最小化／最大化／关闭（`titleBarOverlay`，含贴靠布局），自绘标题只放图标与标题 | 顶部应用栏 + 底部导航栏／侧边导航栏 |
| 导航 | 工具栏中央胶囊分段，选中胶囊滑动 | 左侧 NavigationView：展开 220／收起 48，选中项左侧 3×16 强调色条，设置在底部 | Material 底部导航与 NavigationRail |
| 连续曲率 | `RoundedRectangle(style: .continuous)` | Fluent 圆角小（4／8px），保留系统圆弧 | `SmoothCornerShape`（过渡长度 1.52×半径） |
| 同心圆角 | `AcademicTheme.concentricRadius` | 卡片／弹出层 8 − 内边距 4 = 菜单项 4；Segmented 6 − 2 = 4 | `concentricRadius()`，如提示条 16 − 4 = 按钮 12 |
| 材质 | `academicGlass`：macOS 26 用 `glassEffect`，更早系统用材质，降低透明度时实色 | 亚克力菜单与吸顶分组标题（`backdrop-filter`），`prefers-reduced-transparency` 时实色 | 不使用玻璃，浮动提示条用实色卡片 + 细描边 + 轻阴影 |
| 滚动边缘 | `scrollEdgeEffectStyle(.soft)`（macOS 26 起） | 词汇列表分组标题吸顶、半透明模糊 | `ScrollEdgeFade`：仍可向该方向滚动时才出现的渐隐 |
| 字号 | 系统文字样式 | Segoe UI Variable，Caption 12 / Body 14 / Subtitle 20 / Title 28 | Material 3 字号阶梯 |
| 键盘 | ⌘1/2/3、⌘, | Ctrl+1/2/3、Ctrl+,、Ctrl+F 搜索 | — |
