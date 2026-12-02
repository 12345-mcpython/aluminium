# 场景（scenarios）

本目录在 **4.7 重构版本**里被清空后重建。现在有两样东西：

## `baseline/` —— 五个 demo 的输出快照

`gradlew captureDemoBaseline` 从**当前这棵树**重抓，`gradlew gate` 逐字节对比。这是「重构没有偷偷改数字」的机器判据，
不是可以手改的期望值：要改就必须先说明为什么新数字对，再重抓。

## `capture-*.json` —— 从录制还原的整场对局

**这是引擎能复现游戏的唯一机器判据。** 一份文件就是一次真实战斗里**每一下伤害的公式快照**
（`{"damage_events": [<每条 OnDamage 的 payload>]}`），由 `compare-capture` 逐条喂给引擎，逐区对照。

### 怎么从录制生成

```powershell
# 1. 录制在 %LOCALAPPDATA%\veritas\captures\<id>\{manifest.json, events.jsonl.gz}
gradlew run --args="derive <capture目录> --capture-json scenarios/capture-<id>.json"

# 2. 逐条复现
gradlew run --args="compare-capture scenarios/capture-<id>.json"

# 3. gate 会自动跑它（build.gradle 按文件名分派：capture-* → compare-capture，其余 → compare）
gradlew gate
```

`derive` 会**拒绝**不合格的录制：`complete != true`、`stopped_by_user`、`interrupted`（中途离开，属于窗口不是整场）、
`dropped > 0`，以及事件流里缺 `OnBattleBegin` / `OnBattleEnd` 的。这类录制看起来像数据，其实不是证据。

### 当前这一份的数

`capture-20261111_175421_840.json`（547 条伤害事件）：

```
reproduced: 547 / 547 (skipped 0)
RESULT: every event reproduces
```

其中 13 条一开始**差 30%**，全是**虚弱/贪饕疲劳**（`attacker_fatigue_ratio = 0.3` ⇒ 游戏乘 `1 - 0.3 = 0.7`）：
`veritas/docs/damage_formula.md` 的公式表里这一区叫「削弱/疲劳（FatigueRatio / MinimumFatigueRatio）」。
现在引擎有了这个区（`Damage.FatigueArea` + `FATIGUE_RATIO` / `MINIMUM_FATIGUE_RATIO` 两个属性，
判据 `FatigueZoneTest`），13 条全部复现，一条不跳。

## 还缺的捕获（新版本重新提供）

以下三样是**从游戏抓下来的输入**，引擎无法重造，属于语料而不是代码：

| 文件 | 用途 |
|---|---|
| `veritas-*.replay.json` | 整场回放（`gateReplay`、`BattleReplayTest`）|
| `1002-skill.json` 之类 | 手写的单场景（`DamageComparator`）—— 现在可以由 `derive` 从录制生成，不必手抄 |
| `*.derive.json` | 由捕获推导的中间件 |

在那之前，依赖它们的用例**跳过而不是失败** —— 它们不该因为一个没人提交的文件变红。

## 为什么删掉旧的一套

旧捕获与基线是在「基础等级 1 + 开战 +9」的假设下抓的：护盾与治疗读的是 **Lv1 行**，而伤害读的是有效等级（10 行）。
把口径搬进数据（`skill_levels`）以后，那些数字**按定义就变了**，把旧基线当「不得改变」的期望值只会把 bug 锁进测试里。
