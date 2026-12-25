# 触发器规则格式（trigger）

> 这是**规则语言的规范**，不是台账。引擎的架构、取舍和踩坑记录在 `AGENT.md`；游戏侧的公式在 `HSR.md`。
>
> **“现在是什么”的权威是代码**：字段名来自 `model/TriggerSpec.java` / `model/EffectSpec.java`，事件来自
> `enums/TriggerEvent`，op 来自 `op/TriggerOperator`，条件变量和前缀来自 `trigger/TriggerConditionParser`。
> 本文只回答“规则怎么写”，不复制每个 op 的参数表 —— 每个 op 接受什么由 `op/` 包里它自己的 handler 声明（`parse` / `validate`），复制一份就会和源分叉。

---

## 0. 写一条新规则的顺序

1. **抄原文**进规则的 `source`，标出 `#N` 与参数表的对应。
2. **定事件**：看句子的时间点（§4，尤其 §4.1 的时序）。
3. **定条件**：句子的前提（§3）；注意 `self` / `actor` / `target` 的区别。
4. **拆效果**（§5）：只用语料里已有的 op；缺能力就**登记**，不要近似。
5. **写注解**：`_note` 写逐句映射、为什么选这个词、哪部分写不了；新文件用 `_` 前缀，旧文件继续用 `note`。
6. **加判据**，两半都要：不满足条件时**什么都不发生**；满足时**数字对**。
7. **跑全套**：`gradlew gate`。

⚠ 第 6 步的两半是硬要求：只有“有效果”的用例，会在“门根本没接上”时也通过。

---

## 1. 规则写在哪里

| 位置 | 内容 |
|---|---|
| `src/main/resources/game/characters/<cid>.json` | 一个角色的全部规则（光锥/遗器/忆灵也有各自的目录） |
| 顶层 `rules` | 规则数组；有些文件顶层直接就是数组 |
| 顶层 `resources` | 该角色声明的计数器（可选） |

一条规则 = **一个事件** + **一组条件** + **一串效果**。

```json
{
  "on": "SKILL_CAST",
  "id": "skill_shield",
  "when": [
    { "type": "entity", "entity": "actor", "json": { "same_as": "self" } }
  ],
  "do": [
    {
      "op": "SHIELD",
      "value": {
        "type": "add",
        "inputs": [
          { "type": "mul", "inputs": [
              { "type": "attr", "attribute": "DEFENCE", "whose": "owner" },
              { "type": "skill_param", "skill": "SKILL", "index": 0 } ] },
          { "type": "skill_param", "skill": "SKILL", "index": 3 } ]
      },
      "turns": 3,
      "target": "target"
    }
  ],
  "source": "1001 三月七 战技 可爱即是正义 (100102): 「为指定我方单体提供…等同于三月七#1[i]%防御力+#4[i]伤害的护盾，持续#2[i]回合。」",
  "_note": "逐句映射：…；⚠ 未写：…"
}
```

### 1.1 两种顶层形状

```json
[ { "on": "BATTLE_START", "do": [ … ] } ]
```

```json
{
  "schema": 1,
  "character": 1001,
  "resources": [ { "id": "充能", "max": 3 } ],
  "rules": [ { "on": "BREAK", "do": [ … ] } ]
}
```

- 裸数组仍然合法；需要文件头或 `resources` 时用对象。
- 对象形式**必须有** `rules`；写错键（`"trigger"`）会在装载期拒绝，而不是变成“没有规则”。
- `schema` 可选。省略 = 旧文件；写了必须是 **1**。别的值装载期报错 —— 新格式的文件不会被旧引擎静默读错。
- `character` 可选。写了必须等于文件名里的 cid；复制到别的 cid 下的规则集会装载期被拒。
- 出货的角色文件**都**写 schema: 1 + character: <cid>；光锥 / 遗器的同一套文件头见 §1.1a，三者由 ContentFileHeaderTest 逐文件把守。

### 1.1a 光锥 / 遗器的文件头（2026-10-31 定形）

光锥文件按**叠影档**分键（`"1"`..`"5"`），遗器文件按**件数**分键（`"2"` / `"4"`）。文件头就写在**这些键旁边**，不把行包进
`"ranks": {...}` —— 包一层只会把 229 个文件整体重排、不增加任何信息，而「元数据与行并列」在光锥的 `resources` 上已有先例。

```json
{ "schema": 1, "light_cone": 23055, "1": [ … ], … , "5": [ … ] }
{ "schema": 1, "relic_set": 101,   "2": [ … ], "4": [ … ] }
```

- 键名就是内容种类：角色 `character` / 光锥 `light_cone` / 遗器 `relic_set`。写**别的种类**的键 = 未知键，装载期拒绝 ——
  这样把一个角色文件复制成光锥文件不会“看起来能读”。
- 两个键在装载器里都**可选**（旧文件照读），但**出货内容必须都有**：`ContentFileHeaderTest` 扫三个目录里的每一个文件；
  漏一个、写错 id、写成别的种类，都会红。
- `schema` 写了必须是 **1**，`light_cone` / `relic_set` 必须是文件名里的 id。
- 顶层允许的键是：数字键（档位/件数）、该种类的元数据键、以及 §1.2 的注解。**其余一律拒绝** —— 在此之前光锥装载器
  对未知顶层键是**静默忽略**，遗器装载器则把它当件数解析（报一个看不懂的错）。
- 光锥额外允许 `rules`（所有档共用一份，见装载器）与 `resources`；遗器两者都没有。
- 文件级 `_status` / `_gaps` **现在允许但还没要求**（`ContentFileHeaderTest` 只查 `schema` + 归属键）；要不要逐件标状态
  是下一步的政策决定，不是格式缺口。

⚠ 光锥/遗器的规则数组现在也走**与角色文件同一套**词表守卫（规则键 / 效果键 / 条件键 / 状态注解）：
`TriggerTables.requireRuleVocabulary`。以前这两个装载器直接把规则交给 Gson，拼错的键（`_notee`）在那里是**静默丢弃**的。

### 1.2 注解与注释

这些键可以出现在**文件 / 规则 / 效果**三层，装载器接受，但**不会进入任何 bean**：

```
_note  _source  _status  _gaps  _divergences  _changelog  _literal_reason  _comment
```

- 只认这八个确切名字；`_notee` 和别的拼错一样在装载期报错。
- 旧的 `source` / `note` 仍然可读；`source` 是运行期保留的 provenance 字段，`note` 只作为注解、**不进 bean**。新注解用下划线形式。
- **构建期剥离**：源文件保留注解；`processResources` 只给触发规则目录（`characters` / `light_cones` / `relic_sets`）的运行时副本剥掉注解，`source` 保留 ✓；`memosprites` 的 `note` 是运行期字段，不剥；资源声明的 `note` 也是 `ResourceSpec` 字段，不剥。
- **参数行对账**：参数行写在 `source` 对象里（`skill` / `row` / `params`），`ParamAnnotationReconciliationTest` 拿它跟 `data/skills.json` 的对应行逐项比较；独立的 `_params` 注解已移除。它不是运行时字段，构建期同样剥掉。
- **结构化状态**：`_status` 的闭集是 `implemented` / `partial` / `registered` / `unmodelled`；`_gaps` / `_divergences` 是字符串数组；非空 gap 必须配 `_status`，且 `implemented` 不能带非空 gap、其余状态必须带一条。未知状态装载期拒绝。状态可写在**规则**上，也可写在**对象形式的文件顶层**：全部 95 个角色文件都有文件级 `_status`（12 个 `implemented`，83 个 `partial` + `_gaps`）。光锥 / 遗器暂未要求文件级状态，见 §1.1a。
- `//` 与 `/* … */` 注释可以写；**尾逗号不行**（Gson 的 lenient 模式只放过注释）。

### 1.3 `source` 与注解不是装饰

- `source` 是**运行期保留**的 provenance：写原文与参数表，并标明 `#N` 对应参数表的第几个；装载失败时它会被引用。
  它可以是**字符串**，也可以是**对象**：
  ```json
  "source": { "text": "1001 三月七 战技…「…」", "skill": "SKILL", "row": 10,
              "params": { "#1": 0.57, "#2": 3, "#4": 760 } }
  ```
  引擎只保留 `text`（错误信息用）；结构化字段供读者和参数对账（`source.params`），装载期校验未知键 / 缺 `text` / 坏 `row` / 坏 `params`。1001 的 5 条参数规则已全部用 `source.params`。
- `_note`（旧拼法 `note`）写**逐句映射**：句子的每个子句 → 哪个 op / 哪个字段；**写不了的部分必须登记**。它是注解，不进运行时 bean。
  **全部主内容已迁到 `_note`**（角色 95 / 光锥 169 / 遗器 62，共 2309 条规则）；`resources[].note` 仍是 `note`（`ResourceSpec` 运行期字段）。
- 过时的注记比缺失的注记更坏：缺失让人去查，写错让人去**造**。
- 数字以参数表/规则字段为准；注记里手抄的数字不参与执行，也不能拿来当真相。

---

## 2. 规则级字段

### 2.1 基本字段

| 字段 | 类型 | 作用 |
|---|---|---|
| **`on`** | string | 触发事件（§4）。必填 |
| **`on_any`** | string[] | 附加事件：`on` 必填；本条规则在 `on` 与 `on_any` 列出的**每个事件上各触发一次**（同文件里别的规则不会被带进来）。`on_any` 不得重复 `on`，装载期拒绝 |
| **`when`** | array | 条件（§3）。每一项是 DSL 字符串**或**谓词对象；全部满足才触发；省略 = 无条件 |
| **`id`** | string | 规则名。`MODIFY_RULE` / `RESET_RULE_CHANCE` / `RESET_TRIGGER_LIMIT` 靠它点名 |
| **`do`** | object[] | 效果（§5）。必填 |
| **`source`** | string 或 object | 见 §1.3；运行期保留 `text`，结构化字段供读者 / 参数对账。注记用 `_note`（旧拼法 `note`），不进 bean |

### 2.2 触发上限（“每回合只能触发 N 次”）

| 字段 | 含义 |
|---|---|
| **`per_turn`** | 按【规则持有者自己的回合】计数，最多 N 次 |
| **`per_subject`** | 计数按谁算：`self`（默认）/ `actor` / `target` |
| **`cooldown`** | 触发后冷却 N 回合（按持有者的回合递减） |
| **`once_per_battle`** | 一场战斗只触发一次 |
| **`once_per_wave`** | 每波一次 |
| **`once_per_attack`** | 同一个攻击窗口内只触发一次；新施放在 `CAST_SETUP` 前开新窗口（含施放前付款），攻击结束后的事件另起窗口 |
| **`per_attack`** | 同一个攻击窗口内最多 N 次；窗口边界与 `once_per_attack` 相同 |
| **`chance`** | 这条规则本身的触发概率（不是效果命中）|
| **`chance_from`** | 概率**在掷骰那一刻**算出来（提供器，钳到 [0,1]）；有它时**覆盖** `chance`。读者：1305 天赋「目标每有 1 个负面效果，概率提高 20%」|
| **`chance_decay`** | 每次触发后概率的衰减因子 |
| **`chance_rolls`** | 一次开火独立掷几次 `chance`（默认 1） |

⚠ `cooldown` 可被 `MODIFY_RULE` + `cooldown_delta` 修改；被点名的规则必须自己写着 `cooldown`，否则装载期拒绝。
⚠ `chance: 0` 和 `per_turn: 0` 这类“永远不会发生”的值会被拒绝；省略字段才是“不限”。
⚠ `per_turn` 与 `cooldown` 不能同时写；“每回合最多 2 次”和“每两回合一次”是两个意思。

### 2.3 星魂 / 变体

| 字段 | 含义 |
|---|---|
| **`min_eidolon`** | 星魂 ≥ N 才生效 |
| **`max_eidolon`** | 星魂 ≤ N 才生效 |
| **`one_of`** | 整组效果里随机取一条 |
| **`one_of_no_repeat`** | 同上，但不重复取上一次的；值是共享记忆的名字 |
| **`defer_until_wave`** | 触发时若敌方全灭，延到下一波再结算 |
| **`pick`** | 规则级**一次抽签**：写一个单选选择器（如 `random_enemy`），效果的 `target` 写 `pick` 就共用这一次抽签（读者：1111 卢卡秘技「随机单体」伤害 + 同一目标的裂伤）|

---

## 3. 条件

### 3.1 一个 `when`，两种项

`when` 的每一项可以是：

- **DSL 字符串**：`"actor == self"`、`"target has_shield"`；
- **谓词对象**：`{ "type": "entity", … }`、`{ "type": "any_of", … }`。

两种项编译成同一个 `Condition`，由同一套执行器判定。`when_predicates` 是**已移除的旧拼法**：主内容已于 2026-10-31 全部迁移到 `when`，装载器不再接受旧键；`ContentConditionSpellingTest` 防止它重新进入主内容。

### 3.2 DSL 语法

```
<主语> <谓词|运算符> [<值>]
```

数组里每一项都必须是真（AND）。没有括号、没有 `and` / `or`；要 OR/嵌套，用谓词对象（§3.6）。

```json
"when": ["actor == self", "self_stacks:白花之刻 >= 2"]
```

### 3.3 主语

| 主语 | 指的是 |
|---|---|
| **`self`** | 规则持有者（写这条规则的角色） |
| **`actor`** | 本次事件的发起者（可能是别人） |
| **`target`** | 本次事件的目标 |

`from_skill` / `from_skill_id` / `from_category` 不是主语，是关于“这次施放”的谓词，写在 `actor` 上最常用。

### 3.4 运算符与谓词

**比较**（对数值）：`==` `!=` `>` `>=` `<` `<=`

⚠ **两侧都可以是算术式**：一项可以是 `变量` 或 `变量 * 数字`，多项之间用 `+` 连接；另一侧可以是变量，也可以是**一个数字**。**没有括号、没有优先级**（解析器原话：*term = variable [* literal], joined by +*）。数字不能作为 `+` 的一项（`2 + ...` 仍不支持）。
例（1014 Saber 的战技与「否则」分支就是靠它写的）：

```
"self_energy + self_stacks:炉心共鸣 * 8 >= self_max_energy"     # 「消耗后能回满能量」
"self_energy + self_stacks:炉心共鸣 * 8 <  self_max_energy"     # 同一条件的取反（`!` 只否定读队伍的条件）
"allies_with_path:remembrance + allies_with_cid:1403,1404 >= 2" # 命途数 + 指定 cid 数，对档位字面量（1415 行迹 岁月的旅人）
```

⚠ 取反**不要**用 `!` 前缀：数值条件取反会把 `NaN` 翻成「成立」（解析器注释里有原话）。

**状态 / 身份**：

| 写法 | 含义 |
|---|---|
| `X has_state <名字>` | 是否持有某状态（`冻结` / `触电` / `结界` / `秘技` …） |
| `X has_shield` | 是否有护盾（可加 `from_rule <id>` / `from_provider self\|actor\|target`） |
| `X is_slowed` | 是否处于减速（`SPEED` 上有负修饰，不是“净速度低于基础值”） |
| `X is_controlled` | 是否带有控制类负面状态（只认 `ControlBuff`：冻结/纠缠/禁锢等；减速、易伤、持续伤害不算；可否定，`!self is_controlled` 用于「不处于控制状态」） |
| `X has_path <命途>` | 命途 |
| `X has_skill <技能槽>` | 是否拥有某槽位的技能 |
| `any_ally has_cid <角色id>` | 我方是否有该 cid 的存活角色（含装备者自己）—— 光锥 22009 的「星神★阿哈在场时」 |
| `X has_weakness` | 是否有弱点击破 |
| `X is_ally` / `X is_other_ally` | 是否我方 / 是否除我以外的我方 |
| `X is_summon` | 是否是召唤物（忆灵或无面板召唤物） |
| `X is_my_summon` | 是否是「主人是本规则持有者」的召唤物（可否定：`!actor is_my_summon` = 别人家的忆灵；读者 8007/8008 星魂 2「除迷迷以外」） |
| `X is_panel_less_summon` | 是否是无面板召唤物（神君 / 账账 / 浮元 / 阿哈：有行动条但没有自己的面板，不是可被选中的「我方目标」；可否定；读者 1112 战技「我方目标回合开始」） |
| `state_ended` | 状态结束（`X state_ended <名字>`）|
| `stack_added` | **某计数器刚增加一层**（`X stack_added <名字>`；每层发一次，读者 1111 行迹 循环制动）|

**“这一次施放”的谓词**：

| 写法 | 含义 |
|---|---|
| `from_skill ULTRA` | 这次来自哪个技能槽（`COMMON` / `BPSKILL` / `ULTRA` / `TALENT`） |
| `from_skill_id <id>` | 这次来自哪个具体技能 |
| `from_category <类别>` | 按技能类别 |
| `damage_is_attack` | 这一发算不算一次攻击 |
| `damage_is_attack_or_follow_up` | 这一发是不是攻击（含规则结算的追加攻击），DoT／击破／真伤不算 |
| `damage_did_not_crit` | 这一发**没有暴击**（只在 `DAMAGE_SETTLED` 上，掷骰已发生）|
| `damage_is_additional` | 这一发是不是追加伤害 |
| `damage_is_true` | 这一发是不是真实伤害（需要携带 Damage 实例；`damage_is_true` 为假时仍可能是未携带实例的手填 payload） |
| `damage_is_not_true` | 这一发不是真实伤害（「非真实伤害」；无实例的手填 payload 也视为非真实） |
| `damage_is_main_target` | 这一发是不是打在**指定目标**上（Blast 的**中心**为真、相邻为假；随机/弹射为假）|
| `damage_is_adjacent_target` | 这一发是不是 **Blast 的相邻目标**（只有两侧实例为真；AoE 的其他受击者、弹射目标不算；读者 1008 星魂 6）|
| `damage_is_joint_attack` | 这一发是不是**连携攻击**的一部分（`DAMAGE { joint_attack: true }`；数据技能那一半由 `damage_skill_key` 认，读者 1402 星魂 6）|
| `damage_type_is <类型>` | 这一发的伤害类型（`NORMAL` / `ADDITIONAL` / `TALENT` / `DOT` …；规则自己用 `damage_type` 盖的章也算） |
| `damage_has_no_cast` | 这一发没有施放来源 |
| `damage_element_is_self` | 这一发的属性 = 我自己的属性 |

⚠ `from_skill` / `from_skill_id` 只在那几个“携带施放”的事件上为真；挂到别的事件会在装载期报错。
⚠ `DAMAGE_SETTLED` 不沿伤害链；`KILL` 会沿链（击破/超击破致死的施放也算）。
⚠ `ATTACK_FINISHED` 虽属“携带施放”一族，但它的 `fromCast` 是 null：只带技能槽（`from_skill_id`），不带施放类别。
“某个技能打完之后”请写 `from_skill_id == <槽位>`，不要写 `from_skill <类别>`（读者 1205 行迹 无尽形寿的槽 3）。
⚠ `DOT` 在引擎里分两种：`DOT` 是技能/规则施加的可增伤持续伤害，`BREAK_DOT` 是弱点击破附带的持续伤害
（每跳基数就是那次击破伤害的 base，持续 2 回合；不吃普通增伤桶，也不吃 `fatigue`）。`damage_is_dot` 和
`damage_type_is DOT` 对两者都为真；`damage_type_is BREAK_DOT` 只匹配击破持续伤害。

### 3.5 数值变量

下表中的变量可以直接写在 DSL 的比较里（`hp_percent < 0.5`）。拼错的名字在装载期报错，不会“当假”。

| 变量 | 读什么 |
|---|---|
| `hp_percent` | 自己当前生命百分比 |
| `lowest_ally_hp_percent` | **队伍中生命百分比最低的那个角色**（只数角色，不含召唤物）—— 「队伍中**有** HP% ≤ N 的角色」就写成 `lowest_ally_hp_percent <= N`（读者 1222 行迹 遗爇）|
| `lowest_hit_enemy_hp_percent` | **本次攻击命中的敌方**里最低的当前生命百分比（被击杀的命中目标读 0%；读不到命中集合时为 NaN）—— 读者的 1102 自动战技就靠它判断「命中集合中有人 ≤50%」，而不是只看主目标 |
| `target_hp_percent` / `actor_hp_percent` | 目标 / 事件发起者的生命百分比 |
| `target_hp_percent_before` | 掉血【之前】的目标生命百分比；只在会掉血的事件上有意义 |
| `self_hp` | 规则拥有者的**原始当前生命值**（不是百分比）；`hp_percent` 在「HP ≤ 1」这类句子上读不出来 |
| `target_toughness_percent` | 目标**当前韧性 ÷ 韧性上限**（0..1 的分数）；没有韧性条的敌人答 NaN ⇒ 比较为假（1214 行迹 摧锋轴承） |
| `self_energy_percent` / `self_max_energy` / `self_energy` | 自己的能量百分比 / 能量上限 / **当前能量** |
| `actor_max_energy` | **事件发起者**的能量上限（忆灵这类没有能量条的单位答 0）—— 「能量上限为 0 的我方目标施放技能时」（8007/8008 星魂 4） |
| `hit_count` / `weakness_hit_count` / `target_weakness_count` | 命中数 / 弱点命中数 / 目标弱点数 |
| `target_debuff_count` / `target_dot_count` | 目标身上的负面数 / 持续伤害数 |
| `target_buff_count` | 目标身上**可被解除的增益**数（不含永久加成与负面状态，与 `REMOVE_BUFF` 同一个谓词）；写「解除增益效果时…」用它 |
| `target_dots_from_self` | 目标身上由规则拥有者施加的持续伤害数 |
| `event_amount` | 触发事件自带的数值（如 `HP_CONSUMED` 的实际消耗） |
| `resource_overflow_amount` | 本次 `GAIN_RESOURCE` 请求中，被资源上限拒绝的部分（`event_amount` 仍是实际入账的 delta，封顶时为 0）。读者 1514 行迹 潜水状态：「达到上限后每额外获得 1 点咬合力，行动提前 10%，每回合至多两次」 |
| `event_amount_percent` | 同一个数值**占规则主人生命上限的比例**（0..1）—— 「单次消耗自身生命值超过**最大生命值的 25%**」：门槛是比例、上限随等级变，而比较只认字面量 ⇒ 必须有这个按比例读的名字（读者：光锥 21038） |
| `hp_lost_this_action_percent` | 规则主人**本次行动**内**累计**掉的血 ÷ 生命上限（`DamageMarks` 在同一个「本次行动」边界清空）—— 「单次受到攻击中**累计**损失的生命值超过最大生命值的 25%」：`event_amount` 只带**一笔**，句子问的是**几笔之和**（读者：光锥 21038） |
| `self_summon_count` / `target_summon_count` | 召唤物数量 |
| `enemy_count` / `ally_count` | 场上敌我数量 |
| `map_attacker_count` | 除装备者外、本场「开战」的队友数（`Battle.battleStarters()`：地图普攻或秘技入场）|
| `last_elation_skill_id` | 自己上一次**施放完成的欢愉技**的槽位（0 = 还没施放过）；与 `from_skill_id` 比较可写「与上一次不同」|
| `self_cid` / `actor_cid` | 自己的 / 事件发起者的角色 id（光锥里写「某角色装备时」的门；`actor_cid` 让一个角色的规则只响应指定角色发动的事件，读者1505槽29：阿哈 `ULT_CAST` 开启升格）|
| `skill_point_max` / `skill_point` | 战技点上限 / 当前战技点 |
| `eidolon` | 星魂等级 |
| `from_skill_id` / `damage_skill_key` | 技能 id / key |
| `counted_laughs` | 【笑点】计数 |
| `ELATION_SKILL_DAMAGE_BOOST` | 仅 `ElationDamage` 技能行实例的独立最终倍率（与增笑/普通增伤桶相区分；1502 E4 的指定阿哈额外回合 ×1.5，`SkillExecutor.hit` 读取，作用于真实欢愉技行） |
| `self_performance_order` / `actor_performance_order` | 参演编号（阿哈时刻里欢愉技的出场顺序，编号越小越先）—— 规则主人 / 事件发起者的那个数，写在角色文件头 `performance_order`；比较两个单位写 `actor_performance_order < self_performance_order`（读者 1505 行迹 瞰众乐）。不是角色、或文件没声明编号（1511 阿哈「无视参演编号」）答 NaN ⇒ 判假 |
| `hit_index` | 这一发是**本次施放的第几段**（0 起；不在施放里为 −1）⇒ 「终结技首段」= `hit_index == 0`、「从第 4 段起」= `hit_index >= 3` |
| `aha_moment_already_open` | 本次施放在**开启自己的阿哈时刻之前**，是否已经有存活队友持有 `elation:aha_instant`（1 = 是，0 = 否，不在施放里为 NaN）。⚠ `SkillExecutor` 在 `CAST_SETUP` 之前就给施放者补上这个状态，所以单看 `self has_state elation:aha_instant` 分不出「刚开启」与「本来就在时刻里」；读者 1513 星魂 6「在阿哈时刻外施放时不再消耗【热意】」|
| `skill_point_spent_this_cast` | 本次施放的请求是否**真实支付过**战技点（≥1，0=没有，不在施放里为 NaN）。`Battle.onSkillPointSpent` 记录成功的正数支付，`beginCast` 将其带入当前 Cast；被 WAIVE_SKILL_COST 等免点的战技类别仍是 BPSKILL 但读0。读者 1502 天赋「本次攻击若消耗战技点，则额外触发1次【大吉大利】」|

**带参数的变量**（写法是 `前缀:参数`）：

| 前缀 | 例 |
|---|---|
| `self_attr:` | `self_attr:ATTACK >= 1000` |
| `summon_attr:` / `actor_attr:` | `summon_attr:SPEED > 160`（规则主人的忆灵）/ `actor_attr:SPEED >= 100`（事件发起者）；对象不在场或事件没有 actor 时判假 |
| `self_stacks:` / `actor_stacks:` / `target_stacks:` | `self_stacks:白花之刻 >= 2` |
| `self_resource:` / `self_resource_before:` / `self_resource_percent:` / `summon_resource:` | `self_resource:充能 >= 3` / `self_resource_before:热意 < 20`（**这一次变化之前**的值；只在 `RESOURCE_CHANGED` 且资源同名时可读，否则判假）/ `self_resource_percent:累计损失生命 > 0.9`（自己的资源 ÷ 当前 Max HP，0..1；读者 1205 终结技的 90% 上限） |
| `party_resource:` / `party_resource_before:` | 全队计数器（如 `party_resource:elation:punchline >= 40`）/ 它**在这次变化之前**的值（阈值跨越用，读者 1511 天赋「我方笑点首次达到 40 点」） |
| `allies_with_path:` | 按命途数我方 |
| `allies_with_cid:` | `allies_with_cid:1403,1404 >= 2`（我方拥有这些 cid 之一的人物数；名单在装载期校验；读者 1415 行迹 岁月的旅人） |
| `ally_eidolon:` | `ally_eidolon:1511 >= 2`（我方存活角色中该 cid 的最高星魂；无人时0；读者1505槽29：阿哈2魂解锁Lv2） |
| `enemy_state_count:` | `enemy_state_count:冻结 >= 1` |
| `other_ally_state_count:` | `other_ally_state_count:sys:technique >= 1`（我方**除规则主人外**、处于该状态的角色数；召唤物不计；读者 1224 秘技的队友秘技计数） |
| `other_ally_buff_source_count` | 当前挂在规则主人身上的**可解除增益**里，有多少个**不同的**其他我方单位（角色或召唤物）是来源；自己的装备/规则不算，负面状态不算。读者 1514 行迹 漫游模式（每有 1 名队友提供增益 → +64% 暴伤，最多 2 名） |

⚠ `target_hp_percent_before` 只在会掉血的事件上有效；在别的事件上是 `NaN`。
⚠ `has_shield` 的 `from_provider` 问的是盾是谁给的，`from_rule` 问的是哪条规则造的。

### 3.6 谓词对象：OR、嵌套、具名复用

```json
"when": [
  "actor is_ally",
  { "type": "any_of", "terms": [
      { "type": "entity", "entity": "actor", "json": { "same_as": "self" } },
      { "type": "ref", "ref": "ally_shielded_by_wearer" } ] },
  { "type": "not", "term": { "type": "entity", "entity": "target", "json": { "has_shield": true } } }
]
```

| `type` | 字段 | 语义 |
|---|---|---|
| `all_of` / `any_of` | `terms` | 全部 / 任一成立 |
| `not` | `term` | 取反；对 party 条件，“没有这一方”仍然判否 |
| `entity` | `entity` + `json` | 实体谓词：`entity` 是 `self` / `actor` / `target`，`json` 是子谓词 → 值 |
| `event` | `json` | 这次施放的事实（`from_skill` / `from_skill_id` / `from_category` / `damage_is_attack`） |
| `ref` | `ref` | `data/predicates.json` 里的具名谓词 |

**实体子谓词**（`json` 的键）：

| 键 | 值 | 读什么 |
|---|---|---|
| `is_ally` / `is_enemy` | `true`/`false` | 阵营 |
| `is_dead` / `is_summon` / `is_my_summon` / `is_panel_less_summon` / `has_shield` | `true`/`false` | 死亡 / 是召唤物 / 是自家的召唤物 / 是无面板召唤物 / 有护盾 |
| `shield_from` | `self`/`actor`/`target` | 盾是谁给的 |
| `hp` / `max_hp` / `energy` / `shield` / `level` / `cid` / `speed` | 数字（= ≥）或 `{"min"/"max"}` | 绝对量；两端都是闭区间 |
| `eidolon` | 同上 | 星魂数 |
| `cid_in` | 整数数组（任一成员） | 角色 id 列表；只对 Character 生效（召唤物不算）。用 `not` 包住可表达「不在这些角色中」（读者 1415 技能 2 的黄金裔排除） |
| `skill_level` | `{"name": "SKILL", "min"?: n, "max"?: n}` | 某个槽位的等级 |
| `hp_pct` / `shield_pct` | 同上 | 百分比 |
| `state_turns` | `{"name": "充能", "min"?: n, "max"?: n}` | 剩余回合 |
| `camp` | `PLAYER` / `ENEMY` / `NEUTRAL`（或数组） | 阵营 |
| `summon_count` / `enemy_count` | 数字或 `{"min"/"max"}` | 该单位在场召唤物数 / 敌人存活数 |
| `resource` | `{"name": "追忆", "min"?: n, "max"?: n}` | 该单位的计数器 |
| `energy_pct` | 同上 | 能量百分比 |
| `debuff_count` | 同上 | 负面效果数 |
| `same_as` | `self` / `actor` / `target` / `summon` | 同一性 |
| `team` | `own` / `other` | 相对规则主人的阵营 |
| `attribute` | `{"name": "SPEED", "min"?: n, "max"?: n}` | 任意属性 |
| `attribute_reduced` | `{"name": "DEFENCE"}` | 该单位的这个属性**当前被压低**（身上至少有一条负修饰）—— 「处于防御力降低状态」「被减速」这类句子问的是**修饰**而不是净值（同时 +20% 与 −12% 仍算「被压低」）。⚠ 引擎里**没有**名叫「防御力降低」的状态：防御降低**就是**一条 `DEFENCE` 修饰（读者：遗器 132 四件套的两句） |
| `stacks` | `{"name": "充能", "min"?: n, "max"?: n}` | 层数 |
| `state` / `path` / `element` | 字符串或字符串数组（数组 = 任一） | 状态 / 命途 / 属性 |

⚠ 缺主语就判否：`BATTLE_START` 没有 target，`{"entity":"target", …}` 一律失败；`not` 不会把它翻成通过。
⚠ 装载期拒绝：未知 `type`、空 `json`、未知子谓词、值形状不对、未知属性/阵营/槽位、空 `terms`、缺 `term`、未声明的 `ref`、具名谓词成环。
⚠ 谓词是**判定**（是否执行），不是**数值**（用哪个数）；后者用 §5.3 的数值来源。

### 3.7 效果级局部条件：`when` 与 `target_when`

效果级的 `target_when` 筛选受术者（“生命值 ≥50% 的那些”），是本效果的局部条件，不改变整条规则的门。
效果级的 `when` 是**规则作用域**的局部条件：同一套条件语言、在效果执行前对本次触发判定一次，不成立只跳过**这一个效果**，
同一条规则里排在它前后的其它效果照常执行（读者 1513 `fervor_extra_hit_per_point` 的 `SPEND_RESOURCE`：只在 E6 且不在时刻内
时跳过花费，同一条的 `DAMAGE` 仍照常结算）。写法：`{"op": "SPEND_RESOURCE", ..., "when": ["eidolon + aha_moment_already_open * -6 < 6"]}`；
装载期用与规则条件相同的解析器，错拼会装载期报错。

---

## 4. 事件（共 51 个）

| 分类 | 事件 |
|---|---|
| 战斗流程 | `BATTLE_READY` `BATTLE_START` `WAVE_START` `ROUND_START`（一个新轮开始，开战为第 1 轮） `TURN_START` `TURN_END` `EXTRA_TURN_STARTED` `EXTRA_TURN_ENDED` `COUNTDOWN_TURN` |
| 施放 | `CAST_SETUP` `SKILL_CAST` `BASIC_ATTACK` `ULT_CAST` `INSERTED_CAST_END` `ATTACK_FINISHED` |
| 攻击与受击 | `ALLY_ATTACK` `ENEMY_ATTACK` `ENEMY_HIT`（怪物动作的每一段实际命中结算后一次，`target` 为该段受害者，`from_skill_id` 为真实技能行） `ENEMY_SKILL_CAST`（敌方主动施放技能，命中前一次，无论是否命中） `SUMMON_ATTACK` `TAKING_HIT` `DEALING_DAMAGE` `DAMAGE_SETTLED` `FOLLOW_UP` `CRIT_DEALT` |
| 伤害与生命 | `HP_LOST` `HP_CONSUMED` `LETHAL_DAMAGE` `HEALED` `OVERHEAL` `SHIELD_GRANTED` `DEATH` `KILL` `ENEMY_PHASE_CHANGED`（多血条敌人打空当前一条、进入下一条且未死；`actor` = `target` = 该敌人，`amount` = 新血条的 1 起编号）|
| 击破与控制 | `BREAK` `BREAK_RECOVERING`（击破的敌人只剩最后一回合、即将恢复前） `TOUGHNESS_REDUCED` `WEAKNESS_ADDED` `DEBUFF_APPLIED` `STATE_ENDED` |
| 资源 | `ENERGY_GAINED` `SKILL_POINT_GAINED` `SKILL_POINT_SPENT` `SKILL_POINT_OVERFLOWED` `RESOURCE_CHANGED` `STACK_GAINED`（层名随事件走）`ELATION_GIFT_GAINED`（某单位**到手**【好活当赏】；`actor` = 拿到的那位，点数在 amount 里）|
| 召唤 | `SUMMONED` `SUMMON_LEFT` |
| 属性 | `SPEED_CHANGED`（某单位的速度属性被改动；`actor` = `target` = 该单位，`amount` = 改动后的当前速度） |
| 入场 | `ENEMY_ENTERED`（敌方单位**开战后**加入名册时；`actor` = 新来的；开战前摆好的名册不算）|

⚠ `SUMMON_LEFT` 是“忆灵离场”，不等于“死亡”；那种消失 `DEATH` 收不到，只有它收得到。收到它的是还活着的规则持有者，所以条件写 `actor is_summon`，不要用 `target == summon`。

⚠ `SPEED_CHANGED` 与行动条重排同一时刻发出（`MODIFY_ATTR` 等速度修饰的施加/移除，以及 `setAttribute(SPEED, ...)` 真正改值时）：规则挂在 `SPEED_CHANGED` 上读当前速度即可即时响应，不必等 `TURN_START`。玩家侧各表都能收到，所以“自己的速度”要写 `actor == self`。原地重读的 live 修饰改值不发通知（与行动条刷新同一口径）。

### 4.1 一次施放的时序（选错事件常常没有报错）

| 顺序 | 事件 | 相对什么 | 关键事实 |
|---|---|---|---|
| 1 | `CAST_SETUP` | 命中结算之前 | 带 `from_skill_id`；要“施放时给这一发加伤”，挂这里 |
| 2 | `DEALING_DAMAGE` | 在 assemble 内、各 zone 之前 | 可以改写这一发 |
| 3 | `TAKING_HIT` | HP 已经扣完之后 | 受害者是 `target`，出手方是 `actor` |
| 4 | `HP_LOST` | 同上，仅当实际掉血 > 0 | 实际掉血量在事件的 amount |
| 5 | `DAMAGE_SETTLED` | 结算完毕 | 追加伤害/真伤骑手读它 |
| 6 | `DEATH` / `KILL` | 目标阵亡时 | `KILL` 带击杀者当 `actor` |
| 7 | `ULT_CAST` / `SKILL_CAST` / `BASIC_ATTACK` | 所有命中都结算完之后 | 带 `hits` 列表与命中数 |

⚠ `AFTERMATH` 一类（`ATTACK_FINISHED` / `ALLY_ATTACK`）在全部命中之后，适合“这一发打完了再付”。
⚠ `BATTLE_START` 的效果在任何回合开始之前结算；前端要单独处理这一段。
⚠ `HP_CONSUMED` 由 `CONSUME_HP` 自己发；它目前不是可靠入口，写之前先做探针。

---

## 5. 效果

### 5.1 引擎能执行的 op（wired 闭集，共 79 个）

```
ABSORB_DAMAGE            ADD_DAMAGE               ADD_ELEMENTAL_WEAKNESS   ADD_STACK
ADVANCE                  APPLY_BUFF               APPLY_CONTROL            APPLY_DOT
APPLY_RANDOM_DOT
APPLY_REGEN              BOOST_DAMAGE             BOOST_DOT                BOOST_TOUGHNESS
CAST_SKILL               COMMAND_SUMMON           CONSUME_HP               CREDIT_LAUGH_POINTS
DAMAGE                   DELAY                    DELEGATE_DAMAGE          DEPART
DISMISS_SUMMON           DISPEL                   DRAW_ENERGY_BANK         EXTEND_BUFF
EXTRA_TURN               GAIN_ENERGY              GAIN_RESOURCE            GAIN_SKILL_POINT
HEAL                     IGNORE_WEAKNESS          IMPLANT_RESTRICTED_WEAKNESS INSERT_ACTION       MODIFY_ATTR
MODIFY_DAMAGE_TAKEN      MODIFY_RULE              RAISE_ELATION_GIFT_TURNS RAISE_ENERGY_BANK
MULTIPLY_DAMAGE
BREAK_DAMAGE            EXTEND_BREAK
GAIN_RANDOM_RESOURCE
SPEND_LEAST_RESOURCE
RAISE_ENERGY_TO          RAISE_RESOURCE_CAP       RAISE_RESOURCE_MAX       RAISE_SKILL_HITS
RAISE_STACK_MAX
RAISE_SKILL_LEVEL        RAISE_SKILL_MULTIPLIER   RAISE_SKILL_POINT_CAP    REGISTER_HEAL_BONUS
REMOVE_BUFF              REMOVE_COUNTDOWN         REMOVE_RESOURCE          REMOVE_STACK
REMOVE_STATE             REPLACE_SKILL            RESERVE_MAX_HP           RESET_RESOURCE_CAP
RESET_RULE_CHANCE        RESET_TRIGGER_LIMIT      RESIST_DEBUFF            RESTORE_SKILL_POINTS_FROM_RESOURCE
RETURN
SET_HP                   SET_STACKS               SHARE_DAMAGE             SHIELD
SPEND_RESOURCE           SPEND_STEPS              START_COUNTDOWN          SUMMON
REDUCE_TOUGHNESS
SUMMON_SERVANT           SUPER_BREAK              TAUNT                    TICK_DOT
WAIVE_SKILL_COST
```

- **`DEPART` / `RETURN`**：「**离场**」与它精确的反向 - `DEPART` 把目标设为**不可被选为目标**（`CanHit.setUntargetable`）并从**行动序列**移除（`Queue.removeCombatant`）；`RETURN` 把两件事都撤回（`Queue.addCombatant`，按引擎「中途加入」的规则**排一整周期之后**）。读者：1223 貊泽 天赋「场上存在【猎物】时进入【离场】状态」。⚠ 这正是 §6 那条：**一次性动作**必须成对写，读时活门（`while_state`）管不了它。
- **`IMPLANT_RESTRICTED_WEAKNESS { resistance_down }`**：【禁限弱点】——该敌人本场拥有七元素全部弱点，且基础抗性被重写：原基础抗性 >0 的元素归 0，原基础抗性 =0 的元素改为 `−resistance_down`（0.2 = 20% 减抗；实付由 `DamageService` 以 `Enemy.baseResistanceAgainst(element)` 作为 rawResist，再叠加战斗减抗）。它不是回合状态，重复植入不覆盖第一次的 fallback；成功首次植入只发一次 `WEAKNESS_ADDED`。读者：1506 星魂6（判据 `SilverWolfForbiddenWeaknessTest`）。
- **`WAIVE_SKILL_COST`**：`{ "skill_id": 9 }` 让指定**数据行**的战斗内战技点价格归零，在施放前生效；施放后再退点既不能让零战技点的施放发生，也会留下一次不该有的花费事件。加 `next_use: true` 则是**一次性**免点：只免掉该行下一次实际结算的施放，结算时消费，即使池子本来是满的也消费；不加仍永久。读者：1310 星魂 1；1306 强化后行迹 人造花。
- **`RESTORE_SKILL_POINTS_FROM_RESOURCE`**：`{ "resource": "char:1306/sp_overflow" }` 按队伍战技点缺口从命名资源补点，只消耗**实际补入**的数量；池满不扣资源、资源不够就补到空。没有独立 amount（量由缺口与资源上限共同决定）。读者：1306 强化后终结技的溢出记录在任意我方角色回合结束后回填。
- **技能点支付资源（资源声明里的 `paysSkillPoints: true`，键名是驼峰）**：这个计数器可以代替队伍战技点支付**持有者自己**的 BPSKILL 消耗。`StandardSkillPointPolicy` 在免点之后、扣队伍池之前先看施放者有没有这样的资源且值 >0：有就扣它 1 点，并按「消耗战技点」照常播报 `SKILL_POINT_SPENT` / 记入 `skill_point_spent_this_cast`，同时发一条 `RESOURCE_CHANGED`（−1）让「每消耗 1 点…」的规则读到。读者：1501 火花【爆点】（`char:1501/thrill`，她的星魂 2 据此叠暴伤）。
- **`skill_effects.json` 的 `not_a_skill: true`**：「施放本技能不视为使用战技」。该数据行仍是 `BPSKILL`、仍扣/退它自己的战技点（内容可用规则退点），但 `SkillExecutor` 不播报 `SKILL_CAST`，载荷里的类别是 `UNSPECIFIED`（`load`/`damage` 的其他事件照旧；`CAST_SETUP` 仍可按 `from_skill_id` 命中）。读者：1501 的直播连线战技（槽 2）与【互动陷阱】（槽 9）。
- **`times_from: "counted_laughs"`**：重复次数 = 当前**计入**的【笑点】数（`countedLaughPoints()`），规则自己的 `times` 是**上限**（与 `target_debuffs` 同形）。读者：1501 星魂 6「欢愉技每计入 1 个笑点使其造成的额外伤害次数增加 1 次，最多增加至 40 次」。
- **`base_terms` 的可选 `multiply_by`**：这一项的比例属性再乘上施放者的某个面板属性。读者：1501 终结技「等同于火花（0.60*欢愉度+50.00%）攻击力」= `{main:1, attribute:"ATTACK"}` + `{main:2, attribute:"ELATION_DAMAGE_BOOST", multiply_by:"ATTACK"}`（欢愉度是比率读法，但其份额是攻击力的百分比）。
- **`CAST_SKILL` 的 `as_follow_up: true`**：命令施放仍走技能自己的行、类别与全部事件，但这次命令施放结算的 NORMAL 伤害改报 `ADDITIONAL` 并逐发播 `FOLLOW_UP`（ELATION 保持自己的类型与折算式）；只在该次 `skill.execute` 调用内有作用。读者：1507 天赋「额外施放1次战技，本次战技视为追加攻击」，判据 `MortenaxCompletionTest`。
- **`CAST_SKILL` 在角色身上也能点数据槽**：`{ "skill": "COMMON", "skill_id": 18, "target": ... }` 以 `skill` 命名槽的**基础等级**为 `skill_id` 那一行的起点（`Skill.atSlot`），再由 `skillLevel` 应用该数据槽自己的 `RAISE_SKILL_LEVEL.skill_id` 升级；`skill_id` 是 `skills.json` 内层槽号，不是完整技能 id。读者：1514 零号连线的数据槽 18/12、1515 的高歌与共舞；有 `skill_id` 时**优先**走数据槽（同名 `skill` 只提供等级来源，即使它此刻被 `REPLACE_SKILL` 换过也不影响）。
- **`skill_effects.json` 的 `param_slot`**：某个强化数据行的提取 `param_list` 不完整时，声明在同一有效等级从同角色另一数据槽读参数表与 `damageBaseAttribute` 描述（原槽仍决定技能id/元素/削韧）。读者：1507 强化战技槽9 → 槽2（官方 Skill21/Skill02 的伤害/代价动态哈希完全相同），判据 `MortenaxCompletionTest`。
- **`SET_HP`**：把一个单位的**当前生命直接设为**给定数值（`scale` + `percent` 或 `value`，不低于 1 点）。**降低**会发
  `HP_CONSUMED`（1205 的天赋充能、累计损失生命和星魂 4 都据此读到“把当前生命设为 50%”），**升高静默**——它不是 `HEAL`，
  不吃受疗加成、不触发「接受治疗后」的转化。读者：1205 终结技。
- **`REDUCE_TOUGHNESS`**：**固定点数**削韧，**背后没有伤害实例**（「额外造成 20 点火属性固定削韧」）。数值照常写 `amount` / `scale`+`percent` 或 `value` 提供器（「等同于其韧性上限 25%」= `toughness` 读者）。它走 `Battle.reduceToughness`，所以弱点判定、击破与击破伤害和技能自带的削韧**同一条口径**；`element` 缺省取攻击者自己的属性，`ignoreWeakness: true` 则不看弱点照削。攻击者是事件的 `actor`（条款挂在别人攻击上时），没有则规则主人。读者：1321 行迹「弃旧，恋新」与星魂 1。
- **`RAISE_STACK_MAX`**：把 `target` 上**具名 `StackBuff` 计数器**的 `maxStacks` 抬高到 `value`/`amount` 给出的**目标上限**（不是增量；读者 1204 奇缘星魂：神君段数上限 10→30；1213 奇缘星魂：逆鳞 3→4，二者都写成「基础 + `ex_param`」）。对一个已经存在的计数器，同步抬高其所有已附加层；在还没有层时先记目标上限，首次落层取声明上限与目标的较大者并消费目标，不会重复叠加。之后带旧上限的 `ADD_STACK` 取「声明上限与现有层上限的较大者」，所以旧内容不用逐条改写。
- **秘技开场的默认削韧**：`markTechniqueUsed` 的每个角色在 `startBattle()` 里按槽 7 的 `stance_list.single` 对全体存活且弱于该元素的敌人做一次固定削韧（走同一个 `reduceToughness` / `SkillCategory.MAZE`）。内容已经用 `DAMAGE { skill: "TECHNIQUE", stance: ... }` 显式写出该次秘技削韧，或该秘技只命中随机单体并由内容自行写 `REDUCE_TOUGHNESS` / `DAMAGE.stance` 时，以内容为准，不再叠加默认（判据 `TechniqueOpeningToughnessTest`、`TechniqueOpeningDamageTest`）。读者：1005/1205/1206/1214/1218/1301/1308/1317/1408/1414/1505 等秘技入场。
- **忆灵面板的 `source: "resource:<名字>"`**：读该队伍资源的**上限**（`Battle.partyResourceMaxValue`：声明的 `max` 加上战斗内抬升），不是当前值；因此 1407 的死龙在【新蕊】仍为 0 的秘技开场也有【新蕊】上限 100% 的生命上限。读者：`memosprites/1407.json` 的 HEALTH 条目；判据 `CastoriceTechniqueTest`。
- **`BOOST_TOUGHNESS` 的 `buff`**：可选具名身份。同名加成再次施加时**刷新**而不是相加，未命名仍保持不同来源相加；读者：1321 战技与秘技共用 `char:1321/zone_efficiency`，重复开启结界不把全队 50% 效率叠成 100%，大丽花倒下时也按该名撤掉。
- **`ADD_ELEMENTAL_WEAKNESS` 的元素来源**：除元素名外还有 `party_first`、`random_absent` 与 **`holders_of:<状态>`** —— 规则主人一侧**存活的**该状态持有者各自的属性（去重、按站位顺序）；没有人持有时**什么都不加**（不报错）。读者：1321 终结技【败谢】「添加所有【共舞者】属性的弱点」。
- **`SHARE_DAMAGE`**（只在 `DEALING_DAMAGE` 上）：`{"percent": 0.65, "target": "self"}` 表示「这一发的 65% **由目标承担**」—— 本发只保留 35%，并按**同元素/同攻击者/同 65% 基数**给 `target` 另开一发（走它自己的防御/抗性区，结算在当次之后）。读者：1208 符玄【穷观阵】。
- `REPLACE_SKILL` 有两个方向：**装上**（`skill` + `skill_id` + 一个寿命）与 **`"remove": true`**（把该槽位的替换取下、恢复原来的行；不带 `skill_id`、不带寿命）。重复装上**同一**替换是 no-op（否则第二个会把强化行记成「原始」，卸下时反而装回去）。替换技能沿用**当前槽位的技能表**（`Skill.atSlot`）——`enhanced_skills` 角色的强化普攻读当前行；构造裸 `DefaultSkill` 会退回基座行。读者：1111 卢卡「≥2 层时强化 / <2 层时恢复」、1205 强化普攻。
- **`RAISE_SKILL_MULTIPLIER`**：把**某个槽位的技能行份额**乘上去（`{ "skill": "ULTRA", "percent": 2.4 }` ⇒ 那一行的倍率 ×3.4）—— 句子的形状是「终结技的**伤害倍率**提高 240%」，它既不是增伤区（`BOOST_DAMAGE` 会与元素/全属性增伤**相加**，实测落在错的区里）也不是规则（`MODIFY_RULE` 只改规则，而这一发伤害来自**技能行**）⇒ 只有**结算处**能乘。可选 `min_enemies` / `max_enemies` 是**敌方数量窗口**，在**读行份额的那一刻**求值 ⇒ 「3+/2/1 名时分别提高 140%/250%/400%」用三条**互斥窗口**写。读者：1412 星魂 4、1401 星魂 6 后半。
- **`RAISE_ENERGY_BANK` / `DRAW_ENERGY_BANK`**：能量条的**溢出池**。`RAISE_ENERGY_BANK { amount | value }` 把「最多积攒 N 点溢出能量」的**额度**设为 N（池子默认 0 ⇒ 其它单位的溢出照旧丢弃；`amount: 0` 清额度并把已存超出新额度的部分裁掉，读者1505槽29升格窗口关闭）；`DRAW_ENERGY_BANK` 把池里的量倒回能量条并清空（**没有** `amount` —— 量就是池里剩多少；倒回不越过上限，且**不**乘回能效率，「恢复相应的能量值」是那个数本身）。⚠ 为什么不是「把上限调大」：那会让**下一次**终结技开场就充好，而句子说的是这一发放完**倒回去**。读者：1014 Saber 行迹 湖之祝福（120 / 星魂 6 的 200）＋ `ULT_CAST` 上的 `DRAW_ENERGY_BANK`。
- **`RAISE_RESOURCE_MAX`**：把角色**声明**的资源上限抬高（`{ "resource": "热意", "amount": 20 }`）—— 与 **`RAISE_RESOURCE_CAP`** 不同：后者抬的是**溢出额度**（`max + maxOverflow` 那一层）。读者：1513 星魂 2「【热意】上限提高至 50 点」。
- **`RAISE_ELATION_GIFT_TURNS`**：「X 的【好活当赏】持续时间增加 N 回合」（`{ "turns": 1 }`）—— 只改**一个单位**收到的礼物，且在**开场**声明（那时礼物还不存在，所以不是 `EXTEND_BUFF`）。⚠ 礼物有**两层**（状态 + 冻结笑点计数），引擎两处读**同一个**加成；只加一处会让状态与它的计数活成不同寿命。读者：1505 星魂 6、1513 天赋。
- **`sys:elation_adds_ally_gifts`**：给伤害归属者挂的永久标记；带标记者的 ELATION 实例在普通合并的【好活当赏】冻结计数之外，再把**队友**（不含自己）持有的冻结笑点计一次（「额外计入队友持有的总和的100%」）。技能行、规则 `DAMAGE` 与 `ADD_DAMAGE` 三个折算式同口径；结算他人归属的伤害不读规则主人的标记。读者：1511 星魂 4，判据 `ElationAllyGiftBonusTest`、`AhaEidolonsTest`。
- **`ADD_DAMAGE`**（只在 `DEALING_DAMAGE` 上）：加的是一个**数值**（不是百分比）。默认进**基数层**（「伤害**值**提高」⇒ 会被暴击/增伤/防御/抗性放大）；`scale: elation_base` 的份额支持所有 `percent*` 拼法（`percent_from_skill_param` 等，不再只认字面 `percent`；读者 1501 天赋的 40% / 20% 火伤欢愉 rider）；**`"after_zones": true`** 改成在所有区**之后**加（「伤害**额外提高**，提高数值等同于…」⇒ 不暴击、不被任何区放大）。读者：1001 星魂 4（基数层）、1205 星魂 1 / 星魂 6（`after_zones`）。
- **`MULTIPLY_DAMAGE`**（只在 `DEALING_DAMAGE` 上）：把这一发的**伤害倍率本身**乘上去（`BaseDamageMultiRatio` 那层，`1 + percent` 或 `value`）；与 `BOOST_DAMAGE`（进加算增伤桶）不同，`BOOST_DAMAGE percent: 1.0` 会被已有增伤加算稀释。读者：1008 星魂 6「对相邻目标的伤害倍率提高到与主目标相同」= `value: ULTRA:0 ÷ ULTRA:1 − 1`；1505槽29「下一次终结技的伤害倍率及本次终结技通过天赋造成的欢愉伤害倍率提高原倍率的150%」——显式逐实例乘区也作用于已折入公式的 ELATION 实例（普通 `BOOST_DAMAGE` / 全属性增伤仍跳过 ELATION）。
- **`BREAK_DAMAGE`**：按 `BreakDamageCalculator.build` 结算一发**击破伤害**（不是 ATK 份额的 `DAMAGE`）；`value`/`percent` 是「标准 30 点击破」的份额（`1.2` = 120%），`element` 必填，伤害用**规则主人**的等级 / 击破特攻。读者：1303 阮•梅 天赋「120% 冰属性击破伤害」与星魂 6 的 +200 个百分点、终结技【残梅绽】50%。
- **`EXTEND_BREAK`**：给敌人的当前弱点击破状态加 `turns` 回合。读者：1303【残梅绽】在 `BREAK_RECOVERING` 上 `turns: 1`，之后正常倒计时 ⇒ 多跳过一回合。
- **`GAIN_RANDOM_RESOURCE`**：`resource_options` 里等概率随机选一个未满资源加 `amount`（不给满的）；`same_option: true` 则只选一个选项，把 `amount` 全加给它。读者：1201 青雀三花色琼玉牌（每次抽牌独立随机 / 终结技四张同花色）。
- **`APPLY_RANDOM_DOT`**：`dot_options` 每项有 element/buff/scale/percent（或 percent_from_skill_param）/cap_scale/cap_percent（或 cap_percent_from_skill_param）；对每个目标先筛掉它已拥有的状态，在剩余里均匀随机选一个，若全有则从全部选项选；`turns`、`base_chance`、`max_stacks` 共用；`extra_copy_from_eidolon` 为整数 N 时，施放者星魂≥N 则主 DoT 成功后再施加一份同型、可共存的副本。读者：1410 海瑟音天赋四选一 DoT + 优先不同状态（E1 额外同型一份）。
- **`SPEND_LEAST_RESOURCE`**：从 `resource_options` 中**正数最少**的资源扣 `amount`（每次扣1、按选项顺序破平手；0 不当候选）。读者：1201 青雀普攻「使用1张当前花色最少的琼玉牌」。
- **`SHIELD` 的动态上限**：`cap_scale` + `cap_percent` 是静态字面量；`cap_percent_from` / `cap_amount_from` 可放 NumberProvider，让叠加上限按当前技能行或实时值计算（读者 1414：300% 当前战技护盾量在 E5 升到 Lv12 后随行移动）。
- **每个 op 的参数以 `op/` 包里它自己的 handler 为准**（`parse` / `validate` 声明它接受什么），本文不复制；op 闭集是 `TriggerOperator` 的 wired 常量。

### 5.2 目标（`target`）

| 分类 | 选择器 |
|---|---|
| 自己人 | `self` `target` `attacker` `actor` `entrant` `all_allies` `party` `other_allies` `next_ally` `party_first` `lowest_hp_ally` `lowest_shield_ally` `random_ally_below_half_energy` `other_map_attackers` `first_other_map_attacker` `highest_break_effect_ally` `allies_with_summons` |
| 敌人 | `all_enemies` `random_enemy` `random_hit_enemy` `random_hit_enemy_else_random_enemy` `highest_hp_enemy` `lowest_hp_enemy` `target_else_random_enemy` `random_adjacent_enemy` `adjacent_enemies` `lowest_hp_attack_hit_below_half_else_lowest_hp_enemy` |
| 召唤物 | `summon`（规则主人自己的忆灵）`all_summons` `target_and_summon`（被指定者**与其**召唤物）`target_summon`（**只有**被指定者的召唤物；没有则空集）`target_master`（**被指定者的主人**；被指定者不是忆灵则空集）|
| 按标记找人 | `holder_of:<状态>` `lowest_stacks_enemy:<状态>`（敌方中该状态层数**最低**的一个，平手按名册顺序）`enemy_with_state_else_first_enemy`（`require_state` 的持有者优先；没有存活持有者时回落名册第一个存活敌人；读者 1404 的下一次【弑神登神】`cast_target`） |
| 按命途 / id | `allies_of_path:<命途>` `allies_of_path_except:<命途>:<名单>` `random_ally_of_path:<命途>[,<命途>...]`（抽一名该命途的我方，无人时规则跳过） `ally_cid:<id>` |
| 按波次 | `wave_monster` `wave_monsters` |
| 特殊 | `all_allies_lethally_hit_this_action` `highest_hp_attack_hit` |
| 规则抽签 | `pick`（引用本规则 `pick` 字段解析出的那一个单位）|

⚠ `entrant` 是**开战瞬间实际入场的队友**：用 `Battle.declareEntrant(unit, EntryMethod.TECHNIQUE)` 声明秘技入场，或用 `Battle.declareEntrant(unit, EntryMethod.MAP_ATTACK)` 配合 `Battle.declareMapAttack(unit, enemy)` 声明地图普攻入场；只调 `declareMapAttack` 时首位攻击者即入场者。入场的队友不必等于施放秘技的角色；入场为 `TECHNIQUE` 时该队友必须同时被声明用过秘技，否则 `startBattle()` 装载前拒绝。读者：1414/1412 的秘技标记 `APPLY_BUFF ... target: entrant`；地图普攻入场始终削减对应弱点韧性。

⚠ `other_map_attackers` 是**除装备者外**、本场之前开战的队友（`Battle.battleStarters()`：地图普攻 `Battle.declareMapAttack` 或秘技入场 `Battle.declareEntrant(..., TECHNIQUE)`）；没有就是空集。`first_other_map_attacker` 取其中声明顺序的第一位存活者，至多一人；没有就是空集（读者：1321 的【共舞者】报名上限 `MaxNumber=1`）。`highest_break_effect_ally` 是**除装备者外**击破特攻最高的存活队友（并列取名册顺序）；没有别的队友就是空集（不报错）。`allies_with_summons` 是**拥有至少一个忆灵**的存活队友（读者：23051）。

⚠ 选择器是闭集；拼错的 `target` 装载期拒绝（曾经会静默当成 `self`，那是没有症状的错误）。

`lowest_hp_attack_hit_below_half_else_lowest_hp_enemy` 是 1102 自动战技的**命中集合**选择器：在本次攻击
实际命中的存活敌人里取 ≤50% 当前生命最低者；如果符合条件的目标都已死亡，才回落到全场当前生命最低的存活敌人。
它和数值变量 `lowest_hit_enemy_hp_percent` 一起用（条件先确认这次命中确实跨过 50%，否则选择器不会被调用）。

#### 5.2b `target_when`（过滤）与 `prefer`（优先）

| 字段 | 语义 | 空集时 |
|---|---|---|
| `target_when: [...]` | 目标**必须**满足其中每条条件（逐候选判定，`target` 绑到该候选） | = 一个也不打（**排除**） |
| `prefer: [...]` | `random_enemy` 抽签时**优先**从满足条件的候选里抽 | = 退回全体照抽（**只是优先**） |

⚠ `prefer` 只被 `random_enemy` 读：写在别的选择器上装载期拒绝（没有抽签可收窄，那个字段就成了注释）。读者 1222 天赋「本次伤害**优先选择**韧性值大于0且有火属性弱点的目标」= `prefer: ["target has_weakness Fire", "target_toughness_percent > 0"]` —— ⚠ 这两条**不能**写成 `target_when`：没有火弱点敌人时 `target_when` 会让这一发**一个目标都没有**，而句子说的是「优先」。

### 5.3 数值

#### 5.3.1 旧三件套：`scale` + `percent` / `amount`

```
数值 = percent × <scale 读出来的数> + amount
```

| `scale` | 读的是 |
|---|---|
| `self_attr:<属性>` | 持有者的属性（`self_attr:ATTACK` 最常见） |
| 裸属性名 | 等价于 `self_attr:<属性>` |
| `owner_attack` / `owner_def` / `owner_max_hp` | 持有者的攻击 / 防御 / 生命上限 |
| `target_max_hp` / `target_current_hp` / `target_lost_hp` | 目标的 |

#### 5.3.1b 多个基数项：`parts`

「造成等同于 **100% 攻击力 + 150% 防御力** 的伤害」= **一次结算**、基数由若干项相加：

```json
{ "op": "DAMAGE", "element": "Fire", "target": "all_enemies",
  "parts": [
    { "scale": "self_attr:ATTACK",  "percent_from_skill_param": "ULTRA:0" },
    { "scale": "self_attr:DEFENCE", "percent_from_skill_param": "ULTRA:1" } ] }
```

- 每一项用它自己的 `scale` + 份额（`percent` 或 `percent_from_skill_param`），相加**在结算之前**发生 ⇒ **一个实例**（一次暴击、一次防御区）；
- 与 `scale` / `percent` 互斥（`parts` 就是基数）—— 装载期会拒；
- 与「两条 `DAMAGE`」的区别正是要点：那会是**两个实例**（各自暴击），期望值相近但语义不同。判据 `MultiBaseDamageTest`。
| `actor_max_hp` / `actor_attr:<属性>` | 事件发起者的 |
| `self_stacks:<名字>` / `target_stacks:<名字>` | 层数 |
| `party_resource:<名字>` | 全队计数器 |
| `self_resource:<名字>` / `self_resource_before:<名字>` / `self_resource_percent:<名字>` | 持有者自己的计数器 / 它**在这次变化之前**的值（阈值跨越用，读者 1513 星魂 1）/ 它占持有者当前 Max HP 的比例（0..1，读者 1205 终结技的 90% 上限） |
| `self_max_energy` / `owner_max_energy` | 能量上限 |
| `elation_base` | 欢愉体系的基础值 |
| `original_damage` | 触发这一发本身的伤害 |
| `settled_damage_this_event` | 本次事件已结算的总伤害 |
| `cast_applied:<状态>` | 本次施放实际施加了该状态的次数 |
| `cast_skill_param:<n>` / `skill_param:<n>` | 技能参数表的第 n 项 |
| `self_attr_above:<阈值>` | 属性超出阈值的那部分 |
| `steps:<n>` | 按步长分段 |

⚠ **量纲**：`HEAL` 的 `percent: 0.04` 是 4%；`MODIFY_ATTR` 改 ratio 属性时优先写 **`ratio`**（`ratio: 5` = +500%），`percent` 是旧拼法。
`ratio` 只允许 `MODIFY_ATTR` + ratio 属性（`CRIT_CHANCE` / `DAMAGE_BOOST` / `AGGRO_ADDED_RATIO` …），与 `percent` / `value` / `amount` 互斥；平属性写 `ratio` 会在装载期拒绝。
新内容也可以统一用 §5.3.2 的 `value`。

#### 5.3.1a `DAMAGE` 的两个削韧字段（2026-10-31）

规则式 `DAMAGE` 历来**完全不碰韧性**。两句「让这一发削韧」的句子（1214 雪衣的星魂 2 与终结技）因此没有写法，现在补上：

| 字段 | 含义 |
|---|---|
| `"stance": 15` | 这一发**削掉 15 点韧性**（走 `reduceToughness`，会发 `TOUGHNESS_REDUCED`、可能触发击破） |
| `"ignore_weakness": true` | 即使元素**不是**目标的弱点也照削（正文「无视弱点属性」） |

⚠ 不写 `stance` ⇒ 行为与过去完全一致（不削韧）。⚠ `ignore_weakness` 只影响**削不削**，不影响伤害与击破元素。

#### 5.3.1a′ `DAMAGE` 的连携攻击章：`joint_attack`

`{ "op": "DAMAGE", ..., "joint_attack": true }` 给这一实例盖上**连携攻击**章，给 `damage_is_joint_attack` 读。
规则自己生成的那一半（1402 衣匠在【孤锋千吻】里的 200%/90%）需要显式写；**数据技能结算的那一半**
（阿格莱雅自己的槽 8 行）由 `damage_skill_key == 8` 认，因为引擎没有给数据技能打这个章。
它是一枚伤害章，不是增伤区：要给它加伤害的规则仍写 `BOOST_DAMAGE` / `MODIFY_DAMAGE_TAKEN`，并按读者自己的条件收窄。

#### 5.3.1a″ `DAMAGE` 按实际命中的每一发付层数：`stack_cost_buff` / `stack_cost_per_hit` / `stack_cost_record`

`DAMAGE` 可选写 `stack_cost_buff`（具名层计数器）与 `stack_cost_per_hit`（每发实际打出的实例先扣多少层）；两者必须成对且每次至少扣一层。有它而没写 `times` / `times_from` 时，循环检查**当前**层数是否够付、并每发重新解析目标：够且有存活目标才先扣层、记数、结算这一发；付不起或没有目标立即停，未打出的次数不扣层。可选 `stack_cost_record` 指向一个持有者计数器：每次效果开始先清零，只累加实际扣掉的层数，供同条后续效果读（如按实际花费返还百分比）。读者：1504 不死途强化天赋「每消耗4层…额外造成1次200%…对目标造成致命攻击时继续对新的【饲饵】造成伤害，直至婪酣小于4层」，击杀给的层会即时影响下一发能否继续。判据 `StackCostDamageTest`、`AshveilChainTest`。

#### 5.3.1b `IGNORE_WEAKNESS`：让**这一次施放**无视弱点（2026-10-31）

规则式 `DAMAGE` 用 `stance` / `ignoreWeakness` 处理「这一发」；而**技能自身**的削韧走 `SkillExecutor`，需要另一个开关：

```json
{ "op": "IGNORE_WEAKNESS", "amount": 1, "target": "self" }
```

挂在 `CAST_SETUP` + `from_category ULTRA`（或任何施放前的事件）上 ⇒ 这一发**无视弱点属性**照削韧性；`SkillExecutor` 在把名义削韧变成实际削韧时**读一次并消耗一次** ✓（只影响这一发，不会整场生效）。

#### 5.3.2 一个表达式：`value`（优先）

`value` 把整条数值写成一个**数值提供器**，求出来的数**已经是属性自己的单位**：

```json
"value": {
  "type": "add",
  "inputs": [
    { "type": "mul", "inputs": [
        { "type": "attr", "attribute": "DEFENCE", "whose": "owner" },
        { "type": "skill_param", "skill": "SKILL", "index": 0 } ] },
    { "type": "skill_param", "skill": "SKILL", "index": 3 } ]
}
```

（1001 的护盾：DEFENCE × 战技 #1 + 战技 #4。）

- `value` 与 `scale` / `percent` / `amount` / `percent_from` / `amount_from` / 所有 `*_from_*` / `skill` 行字段 / `spendAll` / `overflowOnly` **互斥**；同时写装载期报错。
- **量纲按 op 自己的单位**：magnitude 类 op 的 `value` 是绝对值（属性自己的单位）；share 类 op 的 `value` 是**份额本身**（`0.1` = 10%）。
- 支持的范围：
  - **magnitude**：`DAMAGE` / `ADD_DAMAGE` / `HEAL` / `SHIELD` / `MODIFY_ATTR` / `APPLY_DOT` / `APPLY_CONTROL`（每回合伤害）/ `GAIN_ENERGY` / `GAIN_RESOURCE` / `SPEND_RESOURCE` / `REMOVE_RESOURCE` / `CONSUME_HP`；
  - **share**：`MODIFY_DAMAGE_TAKEN` / `BOOST_DAMAGE` / `ADVANCE` / `BOOST_TOUGHNESS` / `SUPER_BREAK` / `TICK_DOT` / `RAISE_ENERGY_TO` / `ABSORB_DAMAGE` / `RESIST_DEBUFF`（字面 `value` 必须在 `(0, 1]`，否则装载期拒绝）；
  - **count**：`GAIN_SKILL_POINT` / `ADD_STACK` / `REMOVE_STACK` / `REMOVE_BUFF` / `DISPEL` / `RAISE_RESOURCE_CAP` / `RAISE_RESOURCE_MAX` / `RAISE_SKILL_HITS` / `RAISE_SKILL_POINT_CAP`（求值后四舍五入成整数）。
- `GAIN_ENERGY` 的 `value` 仍受 `fixed` 控制：写 `fixed: true` 就是固定恢复，不写就走能量恢复效率。
- 不读数值的 op（`MODIFY_RULE` 等）拒绝 `value`，不会静默忽略。
- ratio 属性写 `{"type":"const","value":5}` 就是 +500%；速度写 `50` 就是 +50 点。

#### 5.3.3 数值提供器（`value` 和 `*_from` 的表）

`percent_from` / `amount_from` 以及 `value` 共用这张表：

| `type` | 字段 | 读什么 |
|---|---|---|
| `const` | `value` | 字面量 |
| `skill_param` | `skill` + `index`，或 `slot` + `index` | 规则主人自己某个命名槽位、当前等级那一行的第 index 项；`slot` 是任意角色数据槽（如1408的槽5变身天赋，按角色等级惯例+数据槽升级读取）；`slot` 形式可选 `base_level` 指定该无名数据槽的基础等级（系列技能槽29为1，否则按角色常驻技能最高等级约定；`RAISE_SKILL_LEVEL.skill_id` 仍在其上叠加，读者1505槽29） |
| `cast_param` | `index` | 产生这次事件的技能当前等级那一行 |
| `summon_param` | `slot` + `index` | 规则主人忆灵某个数据槽位 |
| `ex_param` | `index` | 规则主人**已装备的奇缘星魂** `data/ex_ranks.json` 参数行第 index 项（0 起，对应描述 #N−1）；未装备或越界在读取时报错。读者：1204/1213/1308 奇缘星魂全部条件数值 |
| `resource` | `resource`（+ `basis_points`） | 规则主人的资源 |
| `add` / `mul` / `min` / `max` / `avg` | `inputs` | 逐项求值后归约（`add` 空表=0、`mul` 空表=1；`min`/`max`/`avg` 空表拒绝） |
| `sub` / `div` | `left` + `right` | 二元运算 |
| `negate` / `abs` / `floor` | `input` | 相反数 / 绝对值 / **向下取整**（「每超过 15%」这种**整台阶**计数用它，读者 1218 行迹 举炊） |
| `attr` | `attribute`（+ `whose` / `above`） | 单位属性；`whose: target` 读事件目标，`above` 只算超出部分 |
| `stacks` | `buff`（+ `whose`：`owner` / `target` / **`highest_enemy`**） | 层数（`highest_enemy` = 敌方中该状态层数的**最大值**） |
| `original_damage` | — | 触发这一发本身的伤害 |
| `settled_damage_this_event` | — | 本次触发已结算的总伤害 |
| `event_amount` | — | 事件本身携带的量（如这次 `HP_LOST` 实际掉的血）；`GAIN_RESOURCE` 的 `value` 因此能写「每损失 1% 生命积攒 1 点」 |
| `resource_overflow_amount` | — | 本次资源获取被上限拒绝的点数（封顶时 `event_amount` 是 0）；只在该次 `RESOURCE_CHANGED` 的触发里有意义 |
| `damage_stance` | — | 本次伤害实例**实际将削减**的韧性（已在伤害前按弱点/无视弱点、削韧效率、当前韧性条剩余量 cap；读者 1214 终结技增伤） |
| `elation_base` | — | 欢愉体系的基础值 |
| `cast_applied` | `state` | 本次施放实际施加了该状态的次数 |
| `party_resource` | `resource` | 战利品级的队伍计数器 |
| `energy` | `whose`（+ `relation`） | 能量条：`current`（默认）/ `max` |
| `toughness` | `whose`（`owner` / `target` / `actor`）+ `relation` | 敌方**韧性条**：`max`（默认，韧性上限）/ `current`（当前剩余）；读到非敌方单位报错 |
| `shield` | `whose`（`owner` / `target` / `actor` / `holder_of:<状态>`） | 该单位的实时护盾值；`holder_of:` 查存活持有者，找不到则报错 |
| `skill_point` | — | 战技点 |
| `steps` | `counter` + `step` | 阶梯计数 `floor(值 / 步长)` |
| `uniform` | `min` + `max` | 区间内均匀随机 |
| `weighted_list` | `distribution: [{weight, value}]` | 按权重随机 |

⚠ 装载期拒绝：未知 `type`、缺必填字段、`uniform` 缺边界、`weighted_list` 没有正权重、`steps` 缺 counter/正 step、`energy` 的 `relation` 不是 `current`/`max`，以及与对应的旧拼法同时写。
⚠ `MODIFY_RULE` 改不了 provider 份额：`effect_percent` 只能加在字面 `percent` 上；provider 规则没有“被改大”的语义。
⚠ 两个「提高」要分开：**`effect_percent`** = 加百分点（0.52 → 0.67）；**`effect_percent_scale`** = 乘比例（「倍率提高 15%」= 1.15 ⇒ 0.52 → 0.598）。读者：1215 星魂 6 用前者、1108 星魂 6 用后者。

#### 5.3.4 技能等级与槽位

- `RAISE_SKILL_LEVEL` 的 `skill` 一次只改一个槽位；同额多槽位用 `skills`：
  ```json
  { "op": "RAISE_SKILL_LEVEL", "skills": ["COMMON", "SKILL", "ULTRA", "TALENT"], "amount": 9 }
  ```
  `skill` 与 `skills` 互斥；空表、重复槽位、未知槽位装载期拒绝。角色**自己的数据槽位**（`SkillType` 没有命名的强化/替换行，如 1506 的槽 8/10/12/18）用 `skill_id`（槽位数，不是完整技能编号）单独提升；忆灵用 `memosprite: true` + `skill_id`。`skill_id` 不能与 `skill`/`skills` 同用；角色按数据槽提升与按 SkillType 提升命中同一行时**取数据槽值而不相加**（替换后的槽8仍能经 COMMON map key 查到，不能把原普攻 +1 再叠一次）。判据 `SilverWolfLV999EidolonLevelsTest.eidolonThreeRaisesTheEnhancedBasicAndThreeBoxRowsByOneLevel`。
- 文件级等级约定写成一条 `BATTLE_START` 规则，放在会读技能行的规则**之前**（同事件按文件顺序执行）。
- 一个数只有一种来源：字面量与 `*_from_*` 同时写会装载期拒绝。

### 5.4 持续时间与生命周期

| 字段 | 含义 |
|---|---|
| `turns` | 持续 N 回合 |
| `permanent` | 整场战斗，且不被回合边界递减 |
| `until` | 由事件结束（如 `next_attack`；**`next_skill:<槽位>`** = 只由**那一行**的施放结束，读者 1224 星魂 6）；与 `turns` 二选一 |
| `ticks_on` | 时长按谁的回合递减：`self` = 持有者 |

⚠ `turns` / `permanent` / `until` 三选一；`until` 时不能写 `turns`。
⚠ 状态“一直不消失”常常是 `ticks_on` 指向了不会被推进的回合。

### 5.5 层数、概率与筛选

| 字段 | 含义 |
|---|---|
| `max_stacks` / `cap_amount` | 层数上限 / 数值上限 |
| `stackable` / `coexist` | 是否可叠加 / 是否可共存 |
| `instance` | 每次施加算独立实例 |
| `stacks` | 一次施加几层 |
| `per_stack` / `per_stack_live` | 每层的增量 / 是否实时跟随层数 |
| `SET_STACKS` | 把计数器**设为**给定层数（加点/减点到达，与只会加的 `ADD_STACK` 相对）；值来自 `scale`，例如 `max_enemy_stacks:烬煨` |
| `RESERVE_MAX_HP` | **占据目标的属性上限**：生命上限减去给定点数，且「被占掉的那部分当前生命值立即流失」（`amount` = 点数 / `percent` = 目标上限的份额 / `scale` + `percent` = 乘积，`cap_scale` + `cap_percent` 封顶）。⚠ 它**不是伤害**：不过减伤区、不判定死亡、当前生命值不低于 1。读者：4.7 的【欢愉负债】 |
| `CREDIT_LAUGH_POINTS` | 「**固定计入 N 点笑点**」：把一个**写明的**笑点数冻结到目标身上（`amount` = 点数，`turns` = 持续几个**自身**回合，默认 1），**不动池子**。与 `GAIN_RESOURCE 好活当赏` 的分界：后者冻结的是**当前池子**的值（`noteElationGift` 读 `value(笑点)`），而这一条冻结的是句子里的**数字**。读者：1511 秘技「固定计入 20 点笑点的额外回合」；升级它的内容见游戏文本「固定计入笑点数提高至 #N 个」 |
| `all_enemies_with_state:<状态>` | 敌方全体里**带该状态**的那些（空集合是合法答案）；读者 1107 克拉拉战技 |
| `unbounded_stacks` | 计数器**没有上限**（`ADD_STACK` 不带 `max_stacks` 时默认只存 1 层，这个字段取消该默认）|
| `per_stack_cap` | 「最多叠加 N 层」：封**这份加成**用的层数（计数器本身可以更多）|
| **`base_chance`** | 基础概率，会被效果抵抗削减；100% 不是保证 |
| `when` | 效果级局部条件（与规则条件同一 DSL，判定的是规则作用域）；不成立只跳过本效果，邻居效果仍执行 |
| `target_when` | 筛选受术者的条件 |
| **`counts_as`** / `counts_as_requires` | 这个效果**创建出来的那层 buff** 还回答哪些**别的状态名** / 仅在持有者也有某状态时才回答（读者 1307 强化后：【奥迹】的每一层 ⇒ 风化/裂伤/灼烧/触电四态；`counts_as_requires` 的读者是带前置状态的别名）|
| **`repeat_until_fail`** | `ADD_STACK` 专用：一次成功施加后把基础概率乘以这个系数（严格 0..1）再试，首次失败即停（最多 99 次）；须与 `base_chance` / `base_chance_from_skill_param` 同写。读者 1307 秘技「重复此效果直到未能成功…每次的基础概率等同于上一次成功时的 50%」，判据 `RepeatUntilFailStackTest` |

⚠ 不写 `base_chance` = 直接附着、不判定；写了就一定会被抵抗削减。引擎无法表达“100% 基础概率且仍可抵抗”。
⚠ `ADD_STACK` 的 `base_chance` 对一批 `amount` 层**只掷一次骰**（成功则整批落下，失败则一层都不落）；`repeat_until_fail` 的每一次重试也只掷一次。
⚠ `per_stack` 在 `MODIFY_ATTR` 上是每层增量，`self_stacks:` / `target_stacks:` 读的是层数。

⚠ **`counts_as` 是「问题的答案」，不是第二个 buff**：「处于【奥迹】状态时，**也会被视为**陷入了风化状态」不能写成 `APPLY_DOT` —— 那会真的每回合多结算一次风伤。别名**挂在创建出来的那一层上**（只有 `APPLY_BUFF` 与 `ADD_STACK` 能写，其它 op 装载期拒绝），所以**层数清零它就答「否」**；`has_state` / `any_enemy has_state` / `all_enemies_with_state:` 这些问状态的判词都会读到它，而 `stacksOf` **不**读（层数仍是层数）。`counts_as_requires` 是给「**同时**处于某状态才算」准备的：没有它，别名的授权范围会从「有【奥迹】的【揭露】目标」放大成「所有【揭露】目标」，而那种错**没有症状**。⚠ 别名链有深度上限（4 层），成环的数据答「否」而不是死循环。

### 5.6 常用字段

`attribute`（`MODIFY_ATTR` 改哪个属性）、`buff`（状态名，`REMOVE_STATE` 靠它点名）、`resource`（资源名）、
`control`（控制名，如 `冻结`）、`element`（这一发的属性）、`damage_type`（`DOT` / `BREAK` / `ADDITIONAL` / `ULTRA` …）、
`skill`（技能槽）、`damage_param`（参数表第几项）、`crit_rate` / `crit_damage`（固定暴击：`crit_rate: 1` 不掷骰、必暴；`crit_damage` 可省，省略时暴伤仍取攻击者自身面板；只写 `crit_damage` 会被拒）、`times`（这个效果执行几次）、
`rule`（`MODIFY_RULE` 点名的规则 id）。

`per_steps` 是「按步长分段」的修饰量：`"<计数器>-<阈值>:<步长>"`（如 `"SPEED-100:10"`、`"max_energy-120:10"`），`per_steps_cap` 封顶段数；计数器可以是属性名、`max_energy`、自身/队伍计数器或战技点。N 段会折成一条 `percent × N` 的修饰（同属性同身份会互相替换，所以**不能**写成两条无名修饰再加）。⚠ `times` / `times_from` 重复的是**整个效果**，不只是伤害：`DAMAGE` 在自己的循环里逐次重抽目标；`times_from: "target_stacks:<计数器>"` 对 `DAMAGE` 是**逐目标各自的层数**（每个目标按自己持有的该计数器层数结算那么多次，不与 `split`/`stack_cost_buff` 同用；读者 1410 海瑟音结界按每个敌人累积的 DOT 次数报复），其他效果则读事件 `target` 的层数。判据 `TargetStacksDamageTest`。
其余 op 由解释器的效果循环重复（`EffectTimesTest`）。所以「每击中 1 个敌方目标获得 1 层」现在可以写成
`ADD_STACK` / `MODIFY_ATTR` + `times_from: "hit_count"`。`times: 0` 在装载期拒绝。

⚠ **六个「当…时持续生效」的门槛字段**（都是修饰的**生命周期**，不是条件）：
- `while_state`：**规则主人**持有该状态时修饰才在（读者 1217 星魂 1）；
- `while_stacks` + `while_stacks_min`：**规则主人**的计数器 ≥ N 时（读者 1009 星魂 4「蓄能 ≥2 层」）——`per_stack` 是**连续**缩放，说不了门槛；
- `while_holder_state`：**修饰的持有者自己**持有该状态时（读者 1307 终结技「【揭露】下受到的伤害 +25%」）；
- `while_hp_percent`：**规则主人**的生命百分比 ≥ 该值时（读者 1209 星魂 4「当前生命 ≥80% ⇒ 冰抗穿透 +12%」）—— 生命几乎每个事件都在变，所以它与 `while_stacks` 一样是**活**门槛；
- `while_holder_hp_percent`：**载体自己**的生命百分比 ≥ 该值时（读者 1110 星魂 1「为 ≤50% 生命的目标提供治疗时治疗量 +20%」）—— 与 `while_holder_state` 同族；
- `while_summon_count`：**规则主人**场上**活着的召唤物** ≥ 该值时（读者 1222 星魂 6「【浮元】**在场时**，使敌方全体全属性抗性降低 20%」）—— 修饰挂在**敌人**身上，门槛问的是主人有没有召唤物；这四问（状态 / 层数 / 生命 / **在场实体**）彼此都替代不了。只被 `MODIFY_ATTR` 挂载，值必须 ≥ 1（0 在装载期拒绝：那是永不开的门槛）。


它们都在**回合边界**被扫（`AbstractBuff.gateBroken`，按**修饰所在单位**的边界），所以状态/层数/召唤物在两次边界之间变化时，修饰**晚一拍**才跟上。因此不要在一个状态落下之前就挂上依赖它的 `while_state` 修饰（会提前生效到下一个边界）；1102 的增幅修饰与状态在同一个事件里一起落下。⚠ `while_stacks` 与 `while_stacks_min` 必须成对，缺一个会在装载期报错。
⚠ `element` 与 `damage_type` 是两个问题：前者是火/冰/雷，后者是 DoT/击破/追加；可以同时出现。
⚠ `scope_element` 只被 `MODIFY_DAMAGE_TAKEN` 读，是另一个字段，不是复用 `element`。
⚠ 实例路径的 `MODIFY_DAMAGE_TAKEN` 也收**负** `percent`：负 = 这一发**减伤**（进 Reduction 区），正 = 易伤（读者：光锥 24002）。
⚠ 易伤区（正 `percent`、非实例）可加 **`from_self: true`**：只对**规则拥有者造成**的伤害生效（读者：光锥 23025）；它与 `damage_type` / `scope_element` 叠加收窄。负份额不接受它（减伤区没有来源过滤，装载期拒绝）。

---

## 6. 校验：写错了会怎样

| 时机 | 行为 |
|---|---|
| 装载期 | 不认识的事件 / op / 条件变量 / `target` / `scale` / 属性 ⇒ 抛异常并列出合法值 |
| 装载期 | `schema` 不是 1 / `character` 与 cid 不符 / 未知注解键 / `when` 项既不是字符串也不是对象 ⇒ 报错 |
| 装载期 | `value` 与旧字段同时写、`value` 用在只读 share 的 op、provider 形状不对 ⇒ 报错 |
| 装载期 | 条件变量拼错 ⇒ 报错（不再是“当假”） |

⚠ 设计目标是“没有症状的错误一个都不留”：**拒绝一条规则**远好于**接受它并静默算出错误的数**。

---

## 7. 完整例子（1001 三月七·战技护盾）

```json
{
  "schema": 1,
  "character": 1001,
  "rules": [
    {
      "on": "SKILL_CAST",
      "id": "skill_shield",
      "when": [
        {
          "type": "entity",
          "entity": "actor",
          "json": {
            "same_as": "self"
          }
        }
      ],
      "do": [
        {
          "op": "SHIELD",
          "value": {
            "type": "add",
            "inputs": [
              {
                "type": "mul",
                "inputs": [
                  {
                    "type": "attr",
                    "attribute": "DEFENCE",
                    "whose": "owner"
                  },
                  {
                    "type": "skill_param",
                    "skill": "SKILL",
                    "index": 0
                  }
                ]
              },
              {
                "type": "skill_param",
                "skill": "SKILL",
                "index": 3
              }
            ]
          },
          "turns": 3,
          "target": "target"
        }
      ],
      "source": "1001 三月七 战技 可爱即是正义 (100102): 「为指定我方单体提供能够抵消等同于三月七#1[i]%防御力+#4[i]伤害的护盾，持续#2[i]回合。」 param Lv10 = [0.57, 3, 0.3, 760, 5]",
      "_note": "① 「指定我方单体」= target: target；② 「#1% 防御力 + #4」= value 的 DEFENCE × SKILL:0 + SKILL:3；③ 「持续 #2 回合」= turns: 3。⚠ 未写：该目标生命 ≥30% 时的仇恨提高（见 skill_soft_aggro）。"
    }
  ]
}
```

| 句子 | 写法 |
|---|---|
| 「施放战技时」 | `on: SKILL_CAST` |
| 「指定我方单体」 | `target: "target"` |
| 「#1% 防御力 + #4」 | `value` 的 `attr DEFENCE × skill_param SKILL:0 + skill_param SKILL:3` |
| 「持续 #2 回合」 | `turns: 3` |
| 「由三月七施放」 | `when` 的 `actor same_as self` |
| 「生命 ≥30% 时仇恨提高」 | 另一条规则 `skill_soft_aggro`（同事件、同门） |

---

## 8. 常见错误

| 症状 | 原因 |
|---|---|
| 规则永不触发 | 条件变量拼错 / 事件选错 / `from_skill` 挂在不能携带施放的事件上 |
| 触发了但数字不对 | `scale` / `value` 读错了对象（`owner_` / `target_` / `actor_`） |
| 护盾或治疗不随等级动 | 只读了字面量，没让份额与常数都读技能行 |
| 「降到 50%」每次都触发 | 用了 `target_hp_percent`，要用 `target_hp_percent_before` |
| 规则偶尔不生效 | `base_chance` 被效果抵抗削了 |
| 状态一直不消失 | `ticks_on` 指向了不会被推进的回合 |
| 施放时加伤没赶上这一发 | 挂在 `SKILL_CAST`，应挂 `CAST_SETUP` 或 `DEALING_DAMAGE` |
| `value` 写了却没生效 | 该 op 只读 share，装载期应已拒绝；检查 op 是否在支持列表 |
| 效果从不出现在日志 | 事件发生在第一个回合开始之前（`BATTLE_START`），前端要单独处理 |

---

## 9. 相关文档

| 文件 | 内容 |
|---|---|
| `AGENT.md` | 引擎架构、红线、决策理由、已知缺口、踩坑记录 |
| `HSR.md` | 游戏侧公式与属性表 |
| `CONTENT-STATUS.md` | 逐角色/光锥/遗器的实现状态 |
| `README.md` | 项目入口 |





**`countdown`** 选择器（2026-10-31）：规则主人放下的倒计时单位 —— `START_COUNTDOWN` 造、`COUNTDOWN_TURN` 看到期，而 `DELAY`/`ADVANCE` 现在能作用于它（读者：1507 星魂 1「使【无量忿怒】倒计时行动延后 15%」）。
