# 三端业务规则契约

词库契约保证三端**数据**一致；本契约保证三端**规则**一致。掌握判定、词汇筛选、组卷范围、题量和出题不变量写在一份语言无关的夹具里，macOS、Windows、Android 各自的测试读取同一份文件运行。改任何一端的规则，三端测试必须同时通过。

- 夹具：[`Tests/Fixtures/rule-cases.json`](../Tests/Fixtures/rule-cases.json)
- macOS：[`Tests/RuleFixtureTests.swift`](../Tests/RuleFixtureTests.swift)，调用 `ProgressStore`、`TermFilter`、`QuizPoolBuilder`、`QuizLength`、`QuizEngine`
- Windows：[`Windows/tests/rules.test.ts`](../Windows/tests/rules.test.ts)，调用 `src/shared/core.ts`
- Android：[`RuleFixtureTest.kt`](../Android/app/src/test/java/com/xingyiyao/mathinterviewvocab/core/RuleFixtureTest.kt)，调用 `VocabularyCore`（`logic-tests` 与 `:app:testDebugUnitTest` 都会运行）

## 运行

```sh
xcodebuild -project MathInterviewVocab.xcodeproj -scheme MathInterviewVocab -destination 'platform=macOS' test -only-testing:MathInterviewVocabTests/RuleFixtureTests
cd Windows && node --import tsx --test tests/rules.test.ts
cd Android && ./scripts/with-env.sh ./gradlew -p logic-tests test --tests '*RuleFixtureTest'
```

## 夹具结构

| 段 | 输入 | 期望 |
| --- | --- | --- |
| `terms` | 12 条自带小词库（3 个科目、两组英文同义词条） | 不依赖 326 条正式词库，词库增删不影响规则用例 |
| `mastery` | 一串作答 `{termID, correct}` | 每步可选断言连续答对数、是否在错题本、是否已掌握 |
| `filter` | 搜索词、科目、重点／收藏／错题开关；进度取 `filterProgress` | **按编号排序**后的结果（各端展示顺序可以不同） |
| `pool` | 检测范围、科目、是否包含已掌握 | 排序后的题池编号 |
| `questionCount` | 题量档位与可用数 | 实际题数 |
| `quiz` | 题池、干扰项来源（编号列表或 `"all"`）、题数、方向 | 不变量：题数、四个不同选项且含正确答案、方向、同科目干扰项、选项文字互不重复 |
| `quizGolden` | 种子与正式词库 | 逐位一致的题目与选项编号；仅限 `platforms` 中列出的平台 |

任何用例都可以带 `platforms` 字段（`macos`／`windows`／`android`），缺省表示三端都要通过。随机出题的不变量用例在每端用 40 个种子各跑一遍。

## 当前规则

- 答错：连续答对数清零，进入错题本，移出已掌握。
- 答对：连续答对数加一；达到 2 次移出错题本，达到 3 次进入已掌握。其他词条的作答不影响本词条。
- 筛选条件之间是“且”。搜索匹配中文、英文、释义，不区分大小写，去掉首尾空白（含 NBSP 与 U+FEFF）；公式检索忽略 `\( \)`、`_`、`^`、花括号并做 NFKC 归一（`H₀`／`H_0`／`h0` 等价）。空字符串科目等同“全部科目”。
- 出题：每个词条只出一次；干扰项优先同科目，并优先选显示文字不同的词条；同义词条太多时按编号补足三个干扰项，不少出题；不足四个不同词条时不出题。

## 有意保留的差异

这些差异不属于本契约，改动前需单独评估：

- 种子随机序列：Windows 与 Android 使用相同的 mulberry32 与洗牌调用顺序，结果逐位一致；macOS 使用 SplitMix64 和标准库洗牌，只保证不变量。
- 重复作答去重：Android 核心层忽略重复的作答 UUID；Windows 在存储层去重；macOS 不去重（界面每题只记录一次）。
- Android 独有的学习状态筛选（已检测、学习中、未检测等）和手动标记掌握／错题，桌面端没有对应功能。
- 重复题池条目：macOS 保留第一次出现的对象，Windows／Android 保留位置但取最后一次的值；正式词库编号唯一，不影响实际使用。

## 新增用例

1. 在 `rule-cases.json` 对应段落追加用例，必要时在 `terms` 末尾追加词条（不要改动已有编号）。
2. 三端分别运行上面的命令。某一端失败时，先判断是该端实现有误还是规则本身要改；规则变更需三端同步修改。
3. macOS 新增或改名夹具文件后需要 `xcodegen generate`，夹具会被平铺复制进测试 Bundle，文件名不能与已有资源重名。
