# 场景与本地语料（scenarios）

本目录只用于放置 **本机语料**，不随仓库分发。`.gitignore` 忽略了这里的 `*.json`、递归的 `**/*.json` 以及 `baseline/`；克隆仓库后这些文件都不会存在，需要使用者自行从游戏录制或本地运行提供。仓库只跟踪这份 README。

## 需要自行提供的语料

| 路径 | 内容 | 来源 |
|---|---|---|
| `baseline/*.txt` | `all` / `battle` / `driven` / `mechanics` / `technique` 五个 demo 的输出快照 | 运行 `gradlew captureDemoBaseline` 生成 |
| `capture-*.json` | 从真实战斗录制还原的整场对局：每次命中的公式快照、敌人面板、事件流程 | 用 `derive` 从 veritas 录制导出 |
| `replay-*.replay.json` | 按 cast 逐条驱动的整场回放计划 | 用 `derive --replay-plan` 从录制导出 |

这些是**输入语料，不是引擎能重造的数据**。仓库不包含它们，所以干净克隆上 `gate` 不会凭空变绿。

### 1. demo 基线：`baseline/*.txt`

`baseline/` 下是五个 demo 模式的期望输出，由 `gradlew captureDemoBaseline` 从**当前这棵树**重新抓取，`gradlew gate` 逐行比对。用途是证明重构没有偷偷改变引擎输出，不是可以手改的期望值。

```powershell
# 只有在你信任当前树的输出、并确认输出变化是有意的时候才重抓
gradlew captureDemoBaseline
gradlew gate
```

基线缺失时 `gate` 会失败（`scenarios/baseline/<mode>.txt is missing`），不会跳过；先运行 `captureDemoBaseline` 生成自己的本地基线。生成的基线**不要提交**，因为它只代表当时本机的引擎/数据状态。

### 2. 整场捕获：`capture-*.json`

一份 `capture-*.json` 保存真实战斗里每一下伤害的公式快照和整场流程，供捕获对比和严格回放验收。录制来自 veritas，默认位于：

```text
%LOCALAPPDATA%\veritas\captures\<id>\{manifest.json, events.jsonl.gz}
```

导出与核对：

```powershell
# 1. 从整场录制导出 scenario
gradlew run --args="derive <capture目录> --capture-json scenarios/capture-<id>.json"

# 2. 逐条复现
gradlew run --args="compare-capture scenarios/capture-<id>.json"

# 3. 校验并查看完整流程
gradlew run --args="battle-record scenarios/capture-<id>.json --check"
gradlew run --args="battle-record scenarios/capture-<id>.json --timeline --check"
```

`derive` 会拒绝不合格的录制：`complete != true`、`stopped_by_user`、`interrupted`、`dropped > 0`，或事件流缺 `OnBattleBegin` / `OnBattleEnd`。`gate` 会按文件名分派，自动对每个 `capture-*.json` 跑 `compare-capture`；没有捕获时这一项只是没有可跑的场景，不等于验证过。

### 3. 回放计划：`replay-*.replay.json`

```powershell
gradlew run --args="derive <capture目录> --replay-plan <archive.json> --out scenarios/replay-<id>.replay.json"
gradlew run --args="replay scenarios/replay-<id>.replay.json --derive --strict"
```

当前 `gateReplay` **按固定文件名**读取 `scenarios/replay-20261111_175421_840.replay.json` 并加 `--strict` 运行。如果你要提供的是别的录制，要么把本地计划放成这个文件名，要么同时改 `build.gradle` 的 `gateReplay` 参数。回放计划写队伍（level / eidolon / 光锥），cast 表、敌人面板和窗口前缀由 `--derive` 从载荷读出；`--strict` 下任何可比 cast 的 base 不一致都会让 gate 失败。

## 重新生成语料时的原则

- 不要为了变绿而改期望值。基线/damage payload 与引擎冲突时，先查清哪边错了。
- 重新抓基线前先确认这是**有意的输出变化**，并说明原因。
- 语料只留在本机，不提交；`HANDOFF.md`、日志和录制归档同样不入库。
- 新人/干净克隆请自备上述语料；仓库只负责引擎代码、内容数据与规则文档。
