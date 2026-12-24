# AGENT.md

## 行为总纲

1. commit 必须按照 0.4 来写，概况为一句英文，无会过时的数字 (比如测试个数、日期等)。
2. 不要添加 **任何** 辅助脚本在项目，如果添加请放在 build 文件夹下，如果实在不能放在 build 文件夹的**不要提交到 git**。
3. **一定**要按照游戏内原文来写 trigger，如果有未知数值或机制不知道怎么实现的先看 turnbasedgamedata，也可以向用户提问。
4. 交接文档不要提交到 git。
5. 发现不是你修改的文件请**不要**回滚，如果项目因用户的修改无法运行请先询问用户。
6. 项目如果出现奇怪的问题 (比如 Gradle 明明应该运行成功却提示类不存在等问题) 请重试，如果还是无法解决问题请向用户提问。
7. 不要在文档 (javadoc 提交的 markdown) 写任何会过时的数字 (见 1)。
8. 此文档为最优先的行动纲要，如果与其他文档的纲要冲突请以此为主，并向用户提及该冲突。
9. 不要堆砌文档。
10. 不要过度测试。
11. **绝不自行推送**：只有用户明确要求时才执行 git push；提交完就停下并报告本地领先情况，由用户决定。
12. **目标是重写原游戏的行为，不是照抄它的内部实现**：录制与捕获是黑盒语料和验收标准。验收看相同输入下的可观察结果（行动、目标、伤害、生命、韧性、资源、状态、召唤、阶段、胜负等）；不要求随机调用序列、内部事件或脚本结构、中间量同构，引擎用自己的随机、规则与状态实现达到行为等价。
13. **整场回放只喂输入，结果由引擎算**：录制只提供真实配置、行动选择和必要的高层随机决定，不得把录制中的生命、韧性、护盾、能量、状态或伤害结果回填后当作复现。不一致要暴露并修引擎或内容。

## 零、五件事的动手顺序

### 0.1 写 trigger

1. 先抄数据文件里的原文整句，不凭记忆。
2. 把句子切成从句：触发事件、条件门、数值来源。
3. 数值能按等级读就不写死：`percent_from_skill_param`、`skill`、`damage_param`、`value` 等。
4. 先查引擎词表；没有就登记缺口，不近似、不发明词。
5. `properties` 那一半不要重写，避免读成两倍。
6. 同属性同身份的修饰会互相替换；“最多叠 N 层”用层缓冲。
7. 每条规则写 `source` 与 `_note`，说明每个从句对上哪个词。
8. 事件没有队友门：`KILL`、`ULT_CAST`、`SKILL_CAST` 等对每个队友各发一次；“使装备者/本人”要加 `actor == self` 或
   `target == self`。

### 0.2 写 test

1. 一次只钉一个性质，断言落在后果上。
2. 先跑一次看读数，再把实测量写进断言；不要先编期望值。
3. 判据要有反例半边：“只在 X 时生效”要同时断言“不是 X 时不生效”。
4. 两条读数不一致时，先怀疑自己的读法：技能等级、实例修饰、分母、夹具前提。
5. 对照要在独立战场里跑；A 与 B 各建一份 setup，或用同一档位前后差分。
6. 判据变红先查三件事：目标还活着吗、目标有该属性/抗性吗、战斗启动了吗。
7. 改引擎先问“哪条用例会因此变红”；一条都不红说明没把守。
8. 登记会过时，引用前先量。
9. 测试要对齐实际游戏。

### 0.3 改引擎

1. 先判断是“通用能力”还是“某个角色的句子”；后者回内容侧。
2. 新增词要同时做四件事：解析、执行、校验、引擎侧判据。
3. 改完过四道闸门：全量测试、demo 与基线内容级对比、捕获 `compare` 与 `replay --strict`、`javadoc`。
4. 引擎与内容分开提交。
5. 报告写清“跑了什么 / 没跑什么”。
6. 引擎要以实际游戏为主。

### 0.4 写 commit

1. 一行英文，动词开头。
2. 引擎 / 内容 / 判据 / 文档各一个提交。
3. 提交前跑全量测试，红的绝不提交。
4. 不提交构建产物、一次性探针、分析脚本。
5. 提交信息不写会腐烂的数字；提交历史已统一截成一句话。

### 0.5 写 doc

1. 一条规矩只写一个地方；能查到的别抄，能链接的别复述。
2. 状态表每行写依据：读数或处置。
3. 每个数字都要量过；量不到就写“这一层我没量”。
4. 缺口登记必须回答：读者是谁、缺的到底是什么词、缺口见证是哪条判据。
5. 账本里不留行号、套件数、用例数。
6. 代码里不要有非 ASCII 符号 (字符串除外)。

### 0.6 量状态与项目地图

- 状态现量脚本随交接给出、不入库；三个不变量收尾时必须为 0：
  ① `implemented ⇔ 无 ⛔`；② `CONTENT-STATUS.md` 与 JSON 双向一致；③ 每条规则都有 `id`。
- 权威语料在仓库外：`E:\aluminium_texts\<cid>_<角色名>.md`，读 `.md`。
- 角色内容：`src/main/resources/game/characters/<cid>.json`。
- 派生数据：`src/main/resources/data`；`skill_effects.json` 是生成物，部分被跟踪，重生成时要保留手改项。
- 引擎：`src/main/java/com/laosun/aluminium/`；判据：`src/test/java/.../content/characters/<角色>/`。
- 沙箱：Gradle 要写 `~\.gradle`；workspace-write 会因 `.lck` 失败，需要 full access。

## 一、行为准则

1. 先量现象，再解释为什么；一次只改一个变量。
2. 每个结论说清证据来自哪一层；量不到就说没量。
3. 错了就撤回，并在原地写 `CORRECTED`。
4. 对照实验本身也要被验证：变红 ≠ 注入成功。
5. 断言落在功能上，不落在仪器代理上。
6. 一处通过 ≠ 处处通过。
7. 诊断器默认做正事，结论必须能被数据推翻。
8. 读官方资料，不反编译字节码。
9. 先问清“你具体看到什么”，再动手。
10. 尊重用户环境：不杀进程、不关窗口、不提权。
11. 文档里的数字必须量过；“写不了”必须附出处。
12. 交付时说清没做什么。
13. 跑闸门先读 `UP-TO-DATE`；要真跑就 `--rerun-tasks`。
14. 变异绿有三种可能：判据弱 / 变量没动 / 变异写坏。
15. 穿过乘区就断言比值；探针打前提，打在构建真正读的文件上。
16. 同形只准有一条；有守卫的压成一行。
17. 不近似、不静默降级、不越权、不把绿当结论。
18. 一轮：读者计数 → 实现 → 判据 → 变异 → 文档 → 提交 → 四道闸门。
19. `{@code X.md}` 不是引用；文档指针靠自己的巡检。

## 二、台账规矩（反增长）

- 不要再新建台账；不新开“第 N 轮”栏。
- 一个形状只有一条规矩；第十次踩同一形状时加计数器，不写长叙述。
- 已有机器守卫的规矩压成一行 + 守卫名；只靠散文的规矩才需要完整叙述。
- 不写“现在是什么”的数字：套件 / 用例 / 文件 / 规则 / 提交数、行号、大小。
- 实验读数可以写，但要标日期；它描述“那一次”，不描述“现在”。
- 不新开快照文档；逐棒日志随提交走，引用任何读数前先现量。

## 三、改引擎

### 三条红线

1. 引擎不认角色：`Battle`、`SkillExecutor`、`Damage`、`CanHit` 里不出现 `cid` 判断。
2. 能数据化就数据化：先补引擎能力，再数据化角色。
3. 一个任务自带判据：没有测试的修复等于没修。

### 三层结构

- 引擎：通用能力，不得出现 cid。
- 数据：触发器 + 条件 + 效果能写完，就不写 Java。
- 逃生舱：跨系统状态机，一个 Java 类 + 登记。

验收标准：新增一个角色机制时，引擎目录下应该一行都不用改。

### 四道闸门

1. 全量测试，必须带 `--rerun-tasks`，报套件数 / 用例数 / 失败数。
2. 五个 demo 输出与基线内容级对比；对比脚本要打印判定行。
3. 捕获 `compare` 与 `replay --strict`。
4. `javadoc`，现在警告也当错。

跑绿了不是结论：纯搬迁用“行多重集不变”证明；语义改动要指名哪条用例覆盖、变异后会不会红。

### 3.7 能力索引（已落地，新增条目）

以下能力已有判据与首个读者；写内容前先查，不要重复造：

- 条件/选择器：`target_buff_count`、`adjacent_enemies`、`lowest_stacks_enemy:<状态>`、`highest_stacks_enemy:<状态>`、
  `random_enemy_with_state`、`prefer`、`allies_of_path:`、`allies_with_path:`、`allies_with_cid:<cid>,<cid>`、`other_ally_state_count:<STATE>`（我方除规则主人外的角色状态数，召唤物不计）、`cid_in`（实体谓词：Character 的 id 在列表内）、`lowest_ally_hp_percent`、`lowest_shield_ally`（存活且可选中我方中当前护盾值最低者，平手按名册顺序；排除无血条的 panel-less 召唤物；读者 1414 天赋行迹峥嵘）、`first_other_map_attacker`（除规则主人外、按声明顺序的第一位存活开战队友，至多一人；读者 1321【共舞者】报名的 `MaxNumber=1`；`other_map_attackers` / `first_other_map_attacker` / `map_attacker_count` 统一读 `Battle.battleStarters()`，地图普攻与秘技入场都算）、`entrant`（开战瞬间实际入场的队友：`Battle.declareEntrant(unit, EntryMethod.TECHNIQUE | MAP_ATTACK)`；只声明地图普攻时由 `declareMapAttack` 的首位攻击者给出 `MAP_ATTACK`。`Battle.entryMethod()` 给方式，`Battle.battleStarters()` 给全体开战队友。读者 1414/1412 的秘技标记与自动战技，判据 `TechniqueEntrantTest`）、
  `target_toughness_percent`、`is_debuffed`、`is_controlled`（只认控制类 `ControlBuff`，可否定；读者 1413 梦技施放门槛）、`any_ally has_state`、`actor_cid`（事件发起者的角色 id）、`ally_eidolon:<cid>`（我方该角色的最高星魂）、`self has_same_path_ally`、`!actor is_summon`（布尔可否定）、
  `is_panel_less_summon`（无面板召唤物；布尔可否定）、
  `damage_is_main_target`、`damage_is_joint_attack`（`DAMAGE { joint_attack: true }` / 数据技能识别出的连携攻击实例）、`damage_type_is`、
  `summon_attr:<属性>` / `actor_attr:<属性>`（条件变量：读规则主人的忆灵 / 事件 actor 的属性，对象不存在判假）、
  `lowest_hit_enemy_hp_percent`（**本次攻击命中的敌方**里最低的当前生命比例；被击杀的命中目标读 0，读者 1102 的自动战技）、
  `target_hp_percent_before`、`self_resource_before:<名>`、`self_resource_percent:<名>`（自己的资源 ÷ 当前 Max HP，0..1；读者 1205 终结技的 90% 累计上限）、
  `self_hp`（**原始**当前生命值，配 `hp_percent` 用；「HP ≤ 1」这类句子只能用它）。
  算术比较（`+` 连接变量项）的另一侧可以是数字字面量（如 `allies_with_path:记忆 + allies_with_cid:... >= 2`）。
- 数值/缩放：`floor`、`chance_from`、`const:`、`summon_attr:`/`actor_attr:` 作 DAMAGE 基数与条件变量、`base_terms`（可带 `resource` 项与
  `cap`）、`parts`（一发多基数；每段取 SingleAttack / AoEAttack / `Bounce`（每发重抽一个随机目标））、`blast`（主目标幅度溅射）、`DAMAGE.addSettledFlat` + `ADD_DAMAGE{after_zones:true}`
  （已结算实例上的绝对加算）、`RAISE_SKILL_MULTIPLIER`（按行份额的倍率，可带敌人数窗口）、`RAISE_RESOURCE_MAX`（抬声明上限，区别于抬溢出额度的
  `RAISE_RESOURCE_CAP`）、`per_stack_cap`、`per_stack_live`、`per_stack: target_debuff_count`（`MODIFY_DAMAGE_TAKEN` 上也生效）、
  `toughness`（number-provider：`whose` = owner/target/actor、`relation` = max/current，读敌人的韧性上限或当前值）、`while_resource` + `while_resource_min`、`hp_percent`（number-provider，读规则主人或目标当前生命比例）、`value_live`（`MODIFY_ATTR` 的 `value` provider 在每次属性读取时重算）；`MODIFY_RULE effect_percent_scale` 同时乘 `percent_from` number-provider 份额
  （与字面 `percent`、行份额同一个乘口径）。`attack_type: ElationDamage` 的技能行与规则 `scale: elation_base` 同用欢愉等级表作基数
  （`ELATION_DAMAGE_BOOST` / `ELATION_DAMAGE_AMP` / 笑点系数照乘，攻击力不参与；读者 1505 槽 20，判据 `ElationSkillRowBaseTest`）。
  `ElationDamage` 行的列布局不是 8009/8010 那种 `[次数, 每段份额, 末段份额]` 时，在 `skill_effects.json` 写 `damage_parts`
  并列入 `skill_effects_rules.json`（读者 1501/1502/1505/1506/1511/1513，判据 `ElationDamageRowCuratedTest`）；提取参数不完整的强化行可写 `param_slot` 在同有效等级别名另一数据槽（1507 强化战技槽9 → 槽2，原始 Skill21/Skill02 hashes 相同；判据 `MortenaxCompletionTest`）。
  效果级 `when`（与规则同一 DSL、对该效果单独判定；读者 1513 E6 的 `SPEND_RESOURCE`，判据 `EffectWhenGuardTest`）与数值变量
  `aha_moment_already_open`（本次施放开启阿哈时刻前是否已有该状态，1/0/NaN）。
  `damage_is_adjacent_target`（只对 BLAST 的两侧实例为真）、`MULTIPLY_DAMAGE`（`DEALING_DAMAGE` 上乘 `BaseDamageMultiRatio` 层，不是 `BOOST_DAMAGE` 的加算增伤桶；显式逐实例也乘 ELATION，普通增伤桶仍跳过 ELATION，读者1505槽29）与
  `sys:immune_to_all_damage_except_dot`（持有者的非 DOT 入伤在 `DamageService.assemble` 归零）；读者 1008 星魂 6 / 行迹 抗御，判据 `ArlanTest`。
  `NumberProvider.shield`（`whose`: owner/target/actor/holder_of:<状态>，读实时护盾值；读者 1415 大地之诗交给 1414 的护盾量附加伤害，判据 `DanHengPTCompletionTest`）；`SHIELD` 的 `cap_scale` 可配 `cap_percent_from` / `cap_amount_from` 让上限随当前技能行移动（读者 1414，判据 `DanHengPTCompletionTest`）。
  `enemy_with_state_else_first_enemy`（配 `require_state`；`CAST_SKILL.cast_target` 用，持有标记的敌人优先，无存活持有者时回落名册第一个存活敌人；读者 1404 终结技标记的下一次【弑神登神】）。
  `CAST_SKILL.as_follow_up: true`（命令施放的NORMAL伤害逐发改报ADDITIONAL并播FOLLOW_UP，保留施放类别；读者1507天赋额外战技）；`MortenaxCompletionTest`。
  `BREAK_DAMAGE`（按 `BreakDamageCalculator.build` 用规则主人的等级 / 击破特攻结算；`value` 是标准 30 点击破的份额）、
  `EXTEND_BREAK`（给敌人的当前弱点击破状态加 `turns`）与 `BREAK_RECOVERING`（`BreakService.handleBrokenTurn` 在最后一回合倒计时前发）；读者 1303 阮•梅 天赋 / 星魂 6 / 终结技【残梅绽】，判据 `RuanMeiTest`。
  数值提供器 `damage_stance`（读 `Damage.plannedStance`：本次伤害实际将削减的韧性，考虑弱点 / 无视弱点 / 削韧效率 / 剩余韧性条 cap；供 1214 终结技增伤），
  `from_category` 现已覆盖 `TOUGHNESS_REDUCED`（供 1214 自身削韧叠层时排除追击的 TALENT/UNSPECIFIED）。
  `GAIN_RANDOM_RESOURCE` / `SPEND_LEAST_RESOURCE`（`resource_options` 均匀随机加资源 / 从正数最少资源扣；`same_option` 一次选一个花色加满）读者 1201 青雀三花色琼玉牌。
- 事件/寿命：`STACK_GAINED`、`OVERHEAL`、`SUMMON_LEFT`、`WEAKNESS_ADDED`、`HEALED`（携带 `fromCast`，可写
  `from_category`；`from_skill` 仍不可写，因为事件不带技能槽位）、`ATTACK_FINISHED`（带 `from_skill_id` 槽位，但
  `fromCast` 是 null ⇒ 只能按槽位筛，不能写 `from_skill`/`from_category`；读者 1205 行迹 无尽形寿的 slot 3）、
  `SPEED_CHANGED`（速度修饰施加/移除或 `setAttribute` 真正改值时发，与行动条重排同一时刻；`actor` = `target` = 速度变化的单位、`amount` = 改后速度；读者 1406 行迹 神行宝鞋）、
  `next_skill:<槽位>`（下一次指定技能）、
  `until: cast_end` / `next_attack` / `next_skill` / `next_ultimate`、`while_state` / `while_holder_state` /
  `while_stacks` / `while_hp_percent` / `while_holder_hp_percent` / `while_summon_count` / `while_resource`；
  `SUMMON_ATTACK` 也由**规则发的** `DAMAGE { attacker: summon / actor }` 发出（一次攻击一次，挂在它上面的增伤 rider 不再发第二次），且携带**命中集合**（`target: all_hit_enemies` 可用）。
  ELATION 技能行实例在施放者带 `sys:elation_counts_as_follow_up` 时有 `Damage.countsAsFollowUp`，不改类型、结算后发 `FOLLOW_UP`（读者 1513 行迹 纵享惊涛，判据 `ElationCountsAsFollowUpTest`）。
  `sys:elation_adds_ally_gifts` 标记的伤害归属者在普通合并【好活当赏】快照之外，再计入其他持有者的冻结笑点一次（技能行与规则 `DAMAGE` / `ADD_DAMAGE` 同口径；读者 1511 星魂 4，判据 `ElationAllyGiftBonusTest`、`AhaEidolonsTest`）。
- 动作/目标：`attacker: "summon"` / `"actor"` / `"holder_of:<状态>"`、`target_summon`、`random_ally`（存活且可被选中的
  我方单位，含规则主人；每发独立抽）、`other_hit_enemies`、
  `lowest_hp_enemy`（存活敌方中当前生命值最低者，平手按名册顺序；读者 1504 的【饲饵】转标）、
  `lowest_hp_attack_hit_below_half_else_lowest_hp_enemy`（本次攻击命中集合中仍存活且 ≤50% 的当前生命最低者；没有则回落全场最低生命的存活敌人，读者 1102）、`panel_less`
  召唤（含 `summon_speed`）、忆灵 spec 的 `health_link`（当前生命值百分比跟随主人；读 HP 时直接同步，不发治疗/伤害事件）、
  `out_of_bounds`（界外：双方主动选目标时跳过，映射到 `untargetable`；`Battle.targetableOpponents/targetableSide` 过滤）、
  忆灵 spec 的 `target_preference`（自动行动优先攻击带这些状态的目标；`AutoPolicy` 只在有候选命中时收窄，无命中回落到普通抽签）、
  `attack.skill_slot`（该忆灵攻击的份额按这个技能槽的当前等级读）、面板条目的 `percent_from` / `flat_from`（按主人技能行当前等级的
  `index` 读 share/flat，读者 1402 的 TALENT:4/5）；`DAMAGE { joint_attack: true }` 给实例盖连携攻击章，
  `DISMISS_SUMMON`、`SUBLIMATED` 控制状态、`blocks: "skill,ultimate"`、
  `REPLACE_SKILL { remove: true }`、`DISPEL { kind: control }`、`MODIFY_DAMAGE_TAKEN { damage_type: BREAK }`、
  `REDUCE_TOUGHNESS`（固定点数削韧、不产生伤害实例；`value` 可读 `toughness`，`ignoreWeakness`/`element` 走 `Battle.reduceToughness`）、`BOOST_TOUGHNESS { buff }`（同名刷新而非叠加，未命名仍相加；读者 1321 结界的全队弱点击破效率）、`ADD_ELEMENTAL_WEAKNESS { element: "holders_of:<状态>" }`（按规则主人一侧存活持有者各自的属性逐个植入，去重且已有弱点不重插；读者 1321【败谢】）、
  `scope_category`、`ADD_STACK amount_from_skill_param`、`SHIELD` 的 `add_to_shield` + `cap_*`、`BOOST_TOUGHNESS` 的
  `per_stack`、`VulnerabilityBuff.stackCap` / `setPerDebuffStackCap`、`ADD_ELEMENTAL_WEAKNESS { resistance_down }`
  （植入时按**真插进去的元素**减抗，且「原有弱点」时不触发）；`IMPLANT_RESTRICTED_WEAKNESS { resistance_down }`
  （1506 E6【禁限弱点】：永久全属性弱点，正基础抗性归0、零基础抗性改−N，`Enemy.baseResistanceAgainst` 单点供 DamageService；判据 `SilverWolfForbiddenWeaknessTest`）。
  秘技入场的默认固定削韧读槽 7 `stance_list.single`（对全体弱点相符的敌人；内容显式 `DAMAGE.skill: TECHNIQUE` + `stance` 或单目标 `REDUCE_TOUGHNESS`/`stance` 时不叠默认，判据 `TechniqueOpeningToughnessTest`）；忆灵面板的 `resource:<名>` 读该队伍资源上限（不是当前值，判据 `CastoriceTechniqueTest`）。
  奇缘星魂是独立于普通星魂/强化星魂的装备：`data/ex_ranks.json`（生成自 `AvatarExRankConfig`，按角色 id）给名称、描述、原始参数与养成成本；`CharacterFactory.create(..., exRank=true)` 只并入 `game/ex_ranks/<cid>.json` 的规则/资源，`Character.isExRank` 随组装携带。规则用 `NumberProvider {type:"ex_param", index}` 读该行参数；`RAISE_STACK_MAX` 抬活层数上限（含无层时待生效、首层消费）；规则级 `pick` 接受 `highest_stacks_enemy:<状态>`。读者 1204/1213/1308，判据 `JingYuanExRankTest`、`DanHengExRankTest`、`AcheronExRankTest`、`ExRankDataTest`。
  `DAMAGE` 的 `stack_cost_buff` + `stack_cost_per_hit`（无 `times`/`times_from` 时按当前层数和存活目标逐发续打，每发真正命中前才扣层）+ `stack_cost_record`（清零后累加实际扣层，供后续返还读）；读者 1504 强化天赋逐发耗 4 层【婪酣】、击杀转标续打（判据 `StackCostDamageTest`、`AshveilChainTest`）。
  `DAMAGE` 的 `times_from: "target_stacks:<计数器>"`：对每个候选目标分别按它自己的层数重复结算（不与 split/stack_cost 同用）；读者 1410 海瑟音结界报复 DoT（判据 `TargetStacksDamageTest`、`HysilensBarrierRetaliationTest`）。
  `RAISE_SKILL_LEVEL { skill_id }`（不带 `memosprite`）可提升角色自己没有 `SkillType` 命名的数据槽位（1506 E3 的强化普攻与盲盒子技能8/10/12/18）；`CanHit.skillLevel` 对 Character 同时读该 per-battle 数据槽等级，命中同一行时优先数据槽、不与 SkillType raise 相加（判据 `SilverWolfLV999EidolonLevelsTest`）。
  `NumberProvider { type:"skill_param", slot:<角色数据槽>, index }` 是上述任意数据槽的读取端（与具名 `skill` 二选一）；无 SkillType 的槽从角色通常基础等级起算并应用数据槽 `RAISE_SKILL_LEVEL.skill_id`，已命名槽仍走原等级路径；可选 `base_level` 指定未命名槽的基础等级（1505槽29=Lv1，阿哈2魂由 `RAISE_SKILL_LEVEL.skill_id:29` +1 到Lv2）。读者1408 `ult_transformation` 的槽5 ATK/HEALTH 0.8/2.7（E5后0.88/2.97，实际增量×1.1，判据 `PhainonEidolonsTest.eidolonFiveUsesRaisedSlotFiveRowForTheTransformationBlock`）。
  `AttributeType.ELATION_SKILL_DAMAGE_BOOST`：仅对 `SkillExecutor` 结算的真实 `ElationDamage` 技能行在欢愉公式之后再乘 `(1+属性)`，不触碰其他欢愉实例；`DamageType.ELATION` 不吃普通增伤/基础倍率/终伤桶，E4的「原伤害150%」需此独立槽（1502，判据 `YaoGuangEidolonFourTest`）。
  `DamageType.BREAK_DOT`：弱点击破附带的持续伤害（`DotBuff.markBreakDot()`；`damage_is_dot` / `damage_type_is DOT` 同时认它，`damage_type_is BREAK_DOT` 只认它）。每跳基数 = 该次击破伤害的 base（含 `1+击破特攻` 与目标韧性系数），持续 `Constant.DOT_TURNS=2`；不吃普通增伤桶也不吃 `FatigueArea`（`FatigueArea.applies` 只对 `isBoostable()` 类型为真）。技能/规则 `APPLY_DOT` 产生的普通 `DOT` 仍可增伤并吃 fatigue。判据 `DotTest.breakDotSkipsBoostAndFatigueLikeBreakDamage` / `breakingWithFireAttachesABurn`、`DamageTypeTest`，capture 20261224 的 3 条 DoT。
  `DAMAGE { elation_boost_from_owner_if_higher: true }`：规则主人结算的欢愉实例，比较**触发事件 actor（攻击者）**与规则主人的 `ELATION_DAMAGE_BOOST`，取较高者的欢愉度因子；实例仍由规则主人造成，增笑/笑点等其余项不改。读者 1502 天赋「若攻击者欢愉度低于爻光，则使用爻光欢愉度计算」（判据 `YaoGuangHigherElationTalentTest`）。
  `skill_point_spent_this_cast` 数值变量（1=本次请求真实支付过战技点，0=未支付如普攻/被waive的战技，施放外NaN）：`Battle.onSkillPointSpent` 记录正数支付，`beginCast` 带入 PendingCast。读者 1502 天赋实际消耗战技点额外触发一次（判据 `YaoGuangSpentSkillPointTalentTest`）。
  `skill_effects.json` 条目的 `damage_as_elation:true`：curated `damage_parts` 的实例保留原 ATK/row 乘区但在 `SkillExecutor.hit` 按 `DamageType.ELATION` 结算；1506强化普攻槽8用 `times:100` + `ratios:[0.01]` 把 Lv10总336%均分100段（旧自动读成101 NORMAL段）。判据 `SilverWolfEnhancedBasicDamageTest`；同条目第二段 AoEAttack {index:3, split:true} 是最后全体一击，按当前存活敌人数动态均分（判据同测试的第二条）；盲盒按段插入/再施放仍未做。转换型Elation实例不吃普通增伤，专用 `ELATION_CONVERTED_DAMAGE_BOOST` 由 `hit` 乘入（1506隐藏分ramp）；其规则须在 `CAST_SETUP` 预先重挂并对四个 `self_attr_above` 项 `max_points:1`，实测60/180隐藏分给×1.15/×1.30。curated Bounce的韧性同普通BOUNCE分支按 instances 均分（single列为整段总削韧；1506强化普攻100段此前每段误扣30合计3000，现总30；最后AoE段不再额外削韧，300韧性靶余270，判据同测试 toughness 条）。
  `WAIVE_SKILL_COST { skill_id }` 按数据槽免除战技点，在施放前生效（`CastService` 结算技能点之前）；带 `next_use: true`
  只免该行下一次实际结算（策略消费后即失效，池满也消费），读者 1306 强化后行迹 人造花。`RESTORE_SKILL_POINTS_FROM_RESOURCE { resource }`
  按战技点缺口从资源补点、只扣实际补入量，读者 1306 溢出记录（判据 `SkillPointFlowTest`）。非永久 `StackBuff` 的 `turns`
  现在真的在持有者回合末递减，读者 1306【幻相】。`SUPER_BREAK` 取事件 actor 的攻击者面板，以 `SUPER_BREAK` 伤害类型结算。
- HP 设置：`SET_HP` 把一个单位的当前生命直接设为数值（`scale` + `percent` 或 `value`；不低于 1 点）。
  **降低**会发 `HP_CONSUMED`（所以 1205 的天赋充能、累计损失生命和星魂 4 都看得到这次“把当前生命设为 50%”），
  **升高静默**——它不是 `HEAL`，不吃受疗加成、不触发行迹的受疗转化。读者：1205 终结技「将刃的当前生命值转化为生命上限的 50%」。
- 多模式终结技：角色文件顶层 `ultra_modes`（槽号列表，如 `[8, 9]`）；`CanHit.ultraModes()` 按终结技当前有效等级
  解析这些行；`SkillPolicy` 返回其中任一行即玩家选择，`Battle.castUltra(user, targets, mode)` / `CastService` 走终结技
  能量与可施放门；`AutoPolicy` 默认取第一行；声明了 `ultra_modes` 的角色若返回未声明的 Ultra 行会被拒绝而不是当成
  普通技能。读者：8001/8002。
- 当前（强化后）技能行：角色文件顶层 `enhanced_skills: true` 让 `CharacterFactory` 用 `enhanced_skills.json` 的
  **当前**技能行替换该角色的基座行（1102 首个迁移读者；战技 360%、终结技 720%）；未声明者继续用 `skills.json`，
  用 `GameData.skillsFor(cid, true)` 问一个没有强化行的角色会装载期报错。不要默认全局切换——文档里仍有角色按旧版写。
  `REPLACE_SKILL` 装上的替换技能用当前槽位的技能表（`Skill.atSlot`），所以 `enhanced_skills` 角色的强化普攻/强化技能
  也读当前行；构造裸 `DefaultSkill` 会退回基座行（1205 强化普攻 130% 生命上限时抓到）。
  `ENEMY_SKILL_CAST` 事件：敌方主动施放技能时在全部命中结算前发一次（`EnemySkill.execute`，`actor` 是施放技能的敌人，
  目标是被瞄准者）；无论是否命中、是否攻击规则主人都发，区别于只报命中攻击的 `ENEMY_ATTACK`。读者 1221 星魂 6
  （判据 `EnemySkillCastEventTest`、`YunliCompletionTest`）。
  `TAUNT` 支持 `buff` 名：名字写在 `TauntBuff` 上，可由 `REMOVE_STATE` 摘除；目标与规则主人同侧时直接挂标记、
  不过效果命中/抵抗掷点（把嘲讽标记挂在嘲讽者自己身上，使敌方单体/扩散攻击只能选她）。读者 1221 终结技
  （判据 `TauntOpTest.aNamedTauntOnTheOwnSideIsPlacedWithoutAResistRoll`、`YunliCompletionTest`）。
  `MODIFY_ATTR` 的 `instance: true` 在 `DEALING_DAMAGE` 上新增 `DAMAGE_PENETRATION` / `DAMAGE_PENETRATION_<元素>`
  实例槽（`Damage.addPenetration`，叠加在 `resist` 之前只影响当前这一发）；读者 1221 星魂 6 的物理属性抗性穿透
  （判据 `InstancePenetrationModifierTest`、`YunliCompletionTest`）。
  `on_any` 只把**该规则自己**编译出的条件/效果复制到额外事件，不再把同一主事件桶里的其他规则一起搬过去；一条监听两个事件的规则每个事件各触发一次（读者 1321 星魂 6，判据 `OnAnyFiresOncePerEventTest`）。
  `ADD_STACK` 的 `base_chance` 对一批 `amount` 层只掷一次骰（成功整批落下，失败一层不落）；可选 `repeat_until_fail`（0..1）在一次成功后把基础概率乘以该系数继续施加、首次失败即停（至多 99 次），读者 1307 秘技的 150%→75%→…链，判据 `RepeatUntilFailStackTest`。
  `resources[]` 的 `paysSkillPoints: true`（驼峰键）让这个计数器代替持有者自己的战技点支付（扣它 1 点、照常播报 `SKILL_POINT_SPENT` 并记入 `skill_point_spent_this_cast`，同发 `RESOURCE_CHANGED` −1）；`skill_effects.json` 的 `not_a_skill: true` 让该行不播 `SKILL_CAST`（类别 `UNSPECIFIED`，仍收费/回能）；`times_from: "counted_laughs"` 按当前计入笑点数重复（规则 `times` 是上限）；`base_terms` 的 `multiply_by` 把比例属性项再乘上施放者的面板属性（1501 终结技的 `0.6×欢愉度×攻击力`）。读者都是 1501 火花，判据 `SparxieTest`、`AhaEndExtraTurnTest`。

### 3.8 最新缺口六族（按机制排，不按角色）

1. 召唤物/伙伴的“行动”：`panel_less` 已跑通；忆灵的 `attack` 块、`target_preference`（自动攻击优先状态）以及按等级读攻击/生命已落地（读者 1402），仍缺按条件选技能与通用的“行动值独立”建模。
2. 条件语言可表达性：布尔可否定、全队量词已有；仍缺“当前回合属于谁”。
3. 资源的上限/持续/计数：`RAISE_RESOURCE_MAX` 已落；仍缺“按资源值自动失效”的完整形态与 `CAST_COUNT` 一族。
4. 伤害时序：先削韧再结算、致死转伤链、叠层顺序；引擎按实例结算，缺“一次行动的主目标”。
5. 形态/技能替换：`REPLACE_SKILL` 换行，换不了从句。
6. 阈值跨越：血量有 `target_hp_percent_before`，资源有 `self_resource_before:`；仍缺“刚刚跨过”的通用事件形态。

### 3.9 下一步按机制排

优先做“差一条小改动解锁 2–4 个登记”的能力，而不是再实现一个角色：

1. 阈值跨越（1513 星魂 1/2、1224 类）。
2. 按资源值自动失效（1224 充能 <7、1407 上限）。
3. “下一次”的修饰寿命（1224 星魂 6、1205 清空后重算）。
4. 把修饰复制到另一个单位（1407 的“扩散至死龙”）。
5. 按命途/元素分支（1224 星魂 2、1308 星魂 2 前半）。
6. 已结算实例上的绝对加算（1205 星魂 1/6 已落地，可作范式）。
7. “下一次某个技能”的寿命（`next_skill:<槽位>` 已落地，可接 1213 星魂 6）。

## 四、做内容

1. 实现一个角色 = 先摘原文每条 → 逐条落地为规则或 `_gaps` → 写逐节判据。
2. “没有规则”有三种可能，先量再判：数据行驱动、引擎内置、真的漏了。
3. 逐节判据要写“小节 → 规则 id”的映射；一句话拆成多条规则必须逐条列出。
4. 机器关键词初筛假通过率高，真正确认靠手写映射。
5. 缺能力时登记进规则 `_gaps` 或 §4.3；每条登记写清读者、缺的词、缺口见证。
6. 已落地能力不留在缺口区，进能力索引。
7. 不要用脚本批量改写叙述性字段；结构化数字可以脚本改，人类可读说明一条条改。
8. 写 `_gaps` 只许三个开头：`✅` 落地、`⭐` 落地但带取舍/不建模、`⛔` 未解；`implemented` 文件不得含 `⛔`。
9. 读旧 `⛔` 时先做一件事：去代码里找那个词，不要相信登记。已出现多次“引擎早就有”的过期登记。
10. 看见数字先问它是哪一类：参数序号 / 显示序数 / 秒数 / 段数 / 真正的层数。

## 五、收尾 / 交接

- 提交：一行英文；中文文档；两空格缩进；构建产物不入库；分析脚本放仓库外。
- 交付说清：跑了什么、没跑什么、哪些闸门不适用。
- 交接列：HEAD、树状态、闸门数字、脚本在哪、下一批守卫。
- 没量的事写成待核，不许写成事实。
- 交接前 `--rerun-tasks` 真跑全量，报真实基线。
- `git add` 用具体路径，不要 `-A`。

## 六、核心教训与操作坑

- 先验证前提：目标活着吗、有该属性/抗性吗、战斗启动了吗。
- 技能等级读 `skillLevelBonus(slot)` / `skillLevel(skill)`，不读 `skill.getLevel()`。
- 实例修饰在面板上看不到，判据落在“这一发是否暴击 / 区值”。
- 分母要选对：武器份额、护盾、开局自带层数都可能让比值失真。
- `per_stack` 按层，`stacksOf` 按实例，两者不等价。
- 两条规则修饰同一属性会互相替换；不要同时写固定修饰与按层修饰。
- 结算顺序即语义：同一事件上的规则按文件顺序执行；先读的状态可能被另一条规则改掉。
- “加 buff 没效果”先问事件时机，再问能力；造成伤害“时”加攻击用 `CAST_SETUP`。
- 规则发放的伤害先证明基础量非零，再证明放大系数生效。
- 说“引擎缺机制”之前，先数它在库里被用了多少次；先找近义词，再登记缺具体字段。
- 写规则前先读文件里已有规则，避免重复规则叠两层。
- 判据变红先怀疑夹具与读法，再怀疑引擎；撤回也要有证据。
- 角色 JSON 一律 LF；CRLF 会让字符串替换静默失配。
- 改 JSON 后用严格解析器验证：`[System.Text.Json.JsonDocument]::Parse(...)`；`ConvertFrom-Json` 太宽松。
- 改 `rules` / `_gaps` 前先探位置；别用 `LastIndexOf("\n  ]")`；结构改动走 `edit` 或 JSON 往返，不要按行号手术。
- `_status` 只改第一处；全局替换会改掉每条规则的 `_status`。
- 标记名别混拉丁字母，会被规范化。
- `alwaysRoll(0.0)` 是每次掷骰都成功，不是“不暴击”；80 级暴击率常 > 1，造不出“不暴击”对照组。
- `applyDamage` 会被各区缩放；压血用小额循环。
- 三个 `gate_*` 字段都在回合边界扫，状态在两次边界间变化会晚一拍。
- `MODIFY_ATTR` 收 `ticks_on: self`（全队修饰的钟挂在规则主人的回合上；阮•梅结界 / 知更鸟战技）；
  `SET_STACKS` 必须写 `scale`；`REMOVE_BUFF` 必须写 `amount`。
- `amountFromEvent` 的 DAMAGE 只准挂 `ATTACK_FINISHED`，且强制 `damage_type: TRUE`。
- `effect_percent_scale` 对字面 `percent`、行份额（`damage_param` / `*_from_skill_param` 等）和 number-provider
  `percent_from` 份额都是乘；`effect_percent` 才是加。被它修正的规则保留字面值。
- 同一字段在不同 op 的 buff 类上未必都实现；写 `per_stack` 前确认那个 op 的 buff 类有没有读它。
- 改一个角色的 kit 前，grep 谁把它当“中性载体”；光锥/遗器判据常假设某角色面板安静。
- 给已有角色补新行为时，先 grep 那个角色的旧判据；它们可能把“尚未实现”当成了前提。
- 登记也要复核：一条“引擎坏了”的登记如果不带对照量，只能当假设。
- 改文档段落后检查标题是否还在行首。

## 七、守卫清单（摘要）

已有机器守卫包括：

- 内容数字来源、技能行硬编码棘轮、等级口径覆盖、内容状态行一一对应。
- 同文件重复规则、非法效果装载、同一数值效果抄进另一条规则。
- 星魂效应藏在非星魂规则、文件头、格式骨架、注解拼写、运行时注解剥离。
- 参数行对账、`value` 表达式、`times` 重复效果、`chance_from`、`STACK_GAINED`。
- 伤害乘区形状、速度与行动条、终结技插入、无头驱动收费/技能点/破韧。
- 类型化载荷、`TriggerContext` 形状、`CanHit` 组合化、引擎不打印、`GameData` 注入。
- 台账不写“现在是什么”的数字、账本行与 JSON 对账、缺口标记硬规则、已实现文件无 `⛔`。
- `CastDamageDeliveryInventoryTest`（这一发伤害归谁：交接 or 额外一击，两个方向都查）。
- `BlastAdjacentColumnTest`（`adjacent_param` / `main_param` 与文档列对照）。
- `GapMarkerTest`（无标记未解项必须为 0）。

只靠散文、没有守卫的重点：

- 三条引擎红线，尤其“引擎不认角色”。
- 禁止 `Math.random()`。
- 夹具前提不许被抽走。
- 提交纪律。
- “同形只准有一条”。
- 四道闸门有 `gate` 任务一条命令跑齐（§九），但没有任何机器判据强制它跑过。

## 八、缺口登记格式

每条登记必须能回答：

1. 读者是谁：哪条内容要它。
2. 缺的到底是什么词 / 事件 / 字段。
3. 缺口见证：一条钉住“今天读数”的判据，能力落地时它红。

没有见证就把今天的样子钉住；否则下一个人只能重新推导。

## 九、构建与环境

- 唯一入口：`.\gradlew.bat gate --console=plain`。
- 必须看到 `GATE: PASS  tests=... failures=0 suites=... ; demos=... ; scenarios=... ; replay --strict ; javadoc`。
- 已配阿里云 Maven/Gradle 插件镜像；慢主要来自“改主源后全量重编译测试类”，不是启动。
- 改主源后第一次闸门读套件数，别只看 `PASS`；编译通过 ≠ 该类被编译过。
- 提交历史已统一截成一句话；旧历史没有留在本地标签里。
