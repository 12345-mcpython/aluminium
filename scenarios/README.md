# 场景（scenarios）

本目录在 **4.7 重构版本**里被清空后重建，只剩两样东西：

## `baseline/` —— 五个 demo 的输出快照

`gradlew captureDemoBaseline` 从**当前这棵树**重抓，`gradlew gate` 逐字节对比。这是「重构没有偷偷改数字」的机器判据，
不是可以手改的期望值：要改就必须先说明为什么新数字对，再重抓。

## 被删掉的捕获（本版本需要重新提供）

以下文件是**从游戏里抓下来的输入**，引擎无法重造，属于语料而不是代码：

| 文件 | 用途 |
|---|---|
| `veritas-085418.replay.json` | 整场回放（`gateReplay`、`BattleReplayTest`）|
| `1002-skill.json`、`capture-*.json` | `DamageComparator` 的对局捕获（`gateCompare`、`DamageComparatorTest`）|
| `*.derive.json` | 由捕获推导出的中间件 |

新版本要重新整一份：用当前语料抓新的捕获，放进本目录，再把上面两组测试的 `Assumptions` 换回硬断言。
在那之前，这些用例**跳过而不是失败** —— 它们不该因为一个没人提交的文件变红。

## 为什么删

旧的一套捕获与基线是在「基础等级 1 + 开战 +9」的假设下抓的：护盾与治疗读的是 **Lv1 行**，而伤害读的是有效等级（10 行）。
把口径搬进数据（`skill_levels`）以后，那些数字**按定义就变了**，把旧基线当「不得改变」的期望值只会把 bug 锁进测试里。
