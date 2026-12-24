# AGENT.md

## 行为总纲（最高优先级）

1. commit 一行英文，动词开头，不写会过时的数字（测试数、日期等）。
2. 项目里不加辅助脚本；必须加就放 `build/`，否则不入库。
3. 写 trigger 照游戏原文，未知数值/机制先查 turnbasedgamedata，或问用户。
4. 交接文档不入库。
5. 不回滚他人修改；项目因用户改动跑不起来先问。
6. 奇怪构建问题先重试，仍失败问用户。
7. 文档/javadoc 不写会过时的数字。
8. 本文档与其它文档冲突时以本文档为准，并告知用户。
9. 不堆砌文档；不过度测试。
10. 绝不自行 `git push`；提交完停下报告本地领先情况。
11. 目标是行为等价，不是照抄实现：验收看相同输入下的可观察结果；不要求内部事件/随机序列同构。
12. 回放只喂输入，结果由引擎算；不得把录制里的生命/韧性/护盾/能量/状态/伤害回填。
13. 一处规则只写一个地方；能查到的别抄，能链接的别复述。

## 零、五件事的顺序

### 0.1 写 trigger
- 先抄原文整句，再切从句：触发事件、条件门、数值来源。
- 数值按等级读，不写死（`percent_from_skill_param`、`skill`、`damage_param`、`value` 等）。
- 先查引擎词表；没有就登记缺口，不近似、不发明。
- `properties` 那一半不重写，避免读两倍。
- 同属性同身份修饰互相替换；"最多叠 N 层"用层缓冲。
- 每条规则写 `source` 与 `_note`，说明每个从句对应哪个词。
- 无队友门的事件（`KILL`/`ULT_CAST`/`SKILL_CAST`）对每个队友各发一次；"使装备者/本人"加 `actor == self` 或 `target == self`。

### 0.2 写 test
- 一次只钉一个性质，断言落在后果上。
- 先跑一次看读数，再把实测量写进断言。
- 判据要带反例半边（"只在 X 时生效"要断言"不是 X 时不生效"）。
- 读数不一致先怀疑读法（技能等级、实例修饰、分母、夹具前提）。
- 对照在独立战场里跑（各自 setup 或同档位前后差分）。
- 判据变红先查：目标活着吗、有该属性/抗性吗、战斗启动了吗。
- 改引擎先问"哪条用例会因此变红"。
- 测试要对齐实际游戏。

### 0.3 改引擎
- 先判"通用能力"还是"某角色句子"；后者回内容侧。
- 新增词同时做四件事：解析、执行、校验、引擎侧判据。
- 四道闸门：全量测试、demo 与基线内容级对比、捕获 compare 与 `replay --strict`、javadoc。
- 引擎与内容分开提交。
- 报告写清跑了什么/没跑什么。

### 0.4 写 commit
- 一行英文，动词开头；引擎/内容/判据/文档各一个提交。
- 提交前跑全量测试，红的绝不提交。
- 不提交构建产物、一次性探针、分析脚本。

### 0.5 写 doc
- 状态表每行写依据（读数或处置）；每个数字都要量过。
- 缺口登记必须回答：读者是谁、缺哪个词、缺口见证是哪条判据。
- 账本里不留行号、套件数、用例数。
- 代码里不要有非 ASCII 符号（字符串除外）。

### 0.6 状态与项目地图
- 状态现量脚本随交接给出、不入库；收尾三不变量为 0：`implemented ⇔ 无 ⛔`；`CONTENT-STATUS.md` 与 JSON 双向一致；每条规则有 `id`。
- 权威语料在仓库外 `<cid>_<角色名>.md`。
- 角色内容：`src/main/resources/game/characters/<cid>.json`；派生数据：`src/main/resources/data`；`skill_effects.json` 是生成物，重生成要保留手改项。
- 引擎：`src/main/java/com/laosun/aluminium/`；判据：`src/test/java/.../content/characters/<角色>/`。
- 沙箱：Gradle 要写 `~\.gradle`，workspace-write 会因 `.lck` 失败，需要 full access。

## 一、行为准则

1. 先量现象再解释；一次只改一个变量。
2. 每个结论说清证据来自哪一层；量不到就说没量。
3. 错了撤回并原地写 `CORRECTED`。
4. 对照实验本身也要被验证：变红 ≠ 注入成功。
5. 断言落在功能上，不落在仪器代理上；一处通过 ≠ 处处通过。
6. 诊断器默认做正事，结论必须能被数据推翻。
7. 读官方资料，不反编译字节码。
8. 先问清"你具体看到什么"，再动手。
9. 尊重用户环境：不杀进程、不关窗口、不提权。
10. 文档数字必须量过；"写不了"附出处。
11. 交付时说清没做什么。
12. 跑闸门先读 `UP-TO-DATE`；要真跑就 `--rerun-tasks`。
13. 变异绿有三种可能：判据弱 / 变量没动 / 变异写坏。
14. 穿过乘区就断言比值；探针打在构建真正读的文件上。
15. 同形只准有一条；有守卫的压成一行。
16. 不近似、不静默降级、不越权、不把绿当结论。
17. 一轮：读者计数 → 实现 → 判据 → 变异 → 文档 → 提交 → 四道闸门。
18. `{@code X.md}` 不是引用；文档指针靠巡检。

## 二、台账规矩（反增长）

- 不新建台账，不新开"第 N 轮"栏。
- 一个形状只有一条规矩；重复踩同一个坑就加计数器。
- 已有机器守卫的规矩压成一行 + 守卫名。
- 不写"现在是什么"的数字（套件/用例/文件/规则/提交数、行号、大小）。
- 实验读数可写但标日期。
- 不新开快照文档；引用任何读数前先现量。

## 三、改引擎

### 三条红线
1. 引擎不认角色：`Battle`/`SkillExecutor`/`Damage`/`CanHit` 不出现 `cid` 判断。
2. 能数据化就数据化。
3. 一个任务自带判据：没有测试的修复等于没修。

### 三层结构
- 引擎：通用能力，无 cid。
- 数据：触发器+条件+效果能写完就不写 Java。
- 逃生舱：跨系统状态机，一个 Java 类 + 登记。

验收：新增一个角色机制时，引擎目录一行都不用改。

### 四道闸门
1. 全量测试，带 `--rerun-tasks`，报套件/用例/失败数。
2. 五个 demo 输出与基线内容级对比，打印判定行。
3. 捕获 `compare` 与 `replay --strict`。
4. `javadoc`，警告当错。

跑绿不是结论：纯搬迁用"行多重集不变"证明；语义改动指名覆盖用例与变异是否红。

### 3.7 能力索引（写内容前先查，已有判据，不重复造）

- 条件/选择器：`target_buff_count`、`adjacent_enemies`、`lowest_stacks_enemy:<状态>`、`highest_stacks_enemy:<状态>`、`random_enemy_with_state`、`prefer`、`allies_of_path:`、`allies_with_path:`、`allies_with_cid:<cid,...>`、`other_ally_state_count:<STATE>`、`cid_in`、`lowest_ally_hp_percent`、`lowest_shield_ally`、`first_other_map_attacker`、`entrant`、`target_toughness_percent`、`is_debuffed`、`is_controlled`、`any_ally has_state`、`actor_cid`、`ally_eidolon:<cid>`、`self has_same_path_ally`、`!actor is_summon`、`is_panel_less_summon`、`damage_is_main_target`、`damage_is_joint_attack`、`damage_type_is`、`damage_is_adjacent_target`、`damage_is_dot`、`summon_attr:`/`actor_attr:`、`lowest_hit_enemy_hp_percent`、`target_hp_percent_before`、`self_resource_before:`、`self_resource_percent:`、`self_hp`、`enemy_with_state_else_first_enemy`、`ally_eidolon`、`from_category`。
- 数值/缩放：`floor`、`chance_from`、`const:`、`base_terms`（可带 resource/cap）、`parts`、`blast`、`DAMAGE.addSettledFlat`+`ADD_DAMAGE{after_zones:true}`、`RAISE_SKILL_MULTIPLIER`、`RAISE_RESOURCE_MAX`、`RAISE_RESOURCE_CAP`、`RAISE_STACK_MAX`、`RAISE_SKILL_LEVEL{skill_id}`、`per_stack_cap`、`per_stack_live`、`per_stack`、`toughness`、`while_resource`+`while_resource_min`、`hp_percent`、`value_live`、`effect_percent_scale`、`ElationDamage` 行、`skill_param`、`ex_param`、`shield`、`damage_stance`、`from_category`、`MULTIPLY_DAMAGE`、`BREAK_DAMAGE`、`EXTEND_BREAK`、`SUPER_BREAK`、`resource:`、`ENEMY_SKILL_CAST`。
- 事件/寿命：`STACK_GAINED`、`OVERHEAL`、`SUMMON_LEFT`、`WEAKNESS_ADDED`、`HEALED`、`ATTACK_FINISHED`（带 `from_skill_id`）、`SPEED_CHANGED`、`next_skill:<槽位>`、`until: cast_end/next_attack/next_skill/next_ultimate`、`while_state/while_holder_state/while_stacks/while_hp_percent/while_holder_hp_percent/while_summon_count/while_resource`、`SUMMON_ATTACK`、`FOLLOW_UP`、`on_any`、`effect 级 when`、`WAIVE_SKILL_COST`、`RESTORE_SKILL_POINTS_FROM_RESOURCE`。
- 动作/目标：`attacker: "summon"/"actor"/"holder_of:<状态>"`、`target_summon`、`random_ally`、`other_hit_enemies`、`lowest_hp_enemy`、`lowest_hp_attack_hit_below_half_else_lowest_hp_enemy`、`panel_less` 召唤、忆灵 `health_link`、`out_of_bounds`、`target_preference`、`attack.skill_slot`、`percent_from`/`flat_from`、`DAMAGE{joint_attack}`、`DISMISS_SUMMON`、`SUBLIMATED`、`blocks`、`REPLACE_SKILL{remove}`、`DISPEL{kind:control}`、`MODIFY_DAMAGE_TAKEN{damage_type:BREAK}`、`REDUCE_TOUGHNESS`、`BOOST_TOUGHNESS{buff}`、`ADD_ELEMENTAL_WEAKNESS`、`IMPLANT_RESTRICTED_WEAKNESS`、`scope_category`、`ADD_STACK amount_from_skill_param`、`SHIELD{add_to_shield,cap_*}`、`VulnerabilityBuff.stackCap`、`TAUNT{buff}`、`MODIFY_ATTR{instance:true}`（穿透槽）、`SET_HP`、`HP_CONSUMED`。
- 形态/资源：`ultra_modes`、`enhanced_skills`、`REPLACE_SKILL`（当前槽位技能表）、`resources[].paysSkillPoints`、`skill_effects.json{not_a_skill}`、`times_from:"counted_laughs"`、`base_terms.multiply_by`、`WAIVE_SKILL_COST`。
- 奇缘星魂：`data/ex_ranks.json`、`ex_ranks.json`、`Character.isExRank`、`ex_param`。
- 其它：`GAIN_RANDOM_RESOURCE`/`SPEND_LEAST_RESOURCE`、`DAMAGE{stack_cost_buff,stack_cost_per_hit,stack_cost_record}`、`times_from:"target_stacks:<计数器>"`、`AttributeType.ELATION_SKILL_DAMAGE_BOOST`、`DamageType.BREAK_DOT`、`DAMAGE{elation_boost_from_owner_if_higher}`、`skill_point_spent_this_cast`、`damage_as_elation`、`sys:immune_to_all_damage_except_dot`、`sys:elation_counts_as_follow_up`、`sys:elation_adds_ally_gifts`。

### 3.8 缺口六族（按机制排）
1. 召唤物/伙伴"行动"：`panel_less`、忆灵 attack 块、`target_preference` 已落地；缺按条件选技能与"行动值独立"建模。
2. 条件语言：布尔可否定、全队量词已有；缺"当前回合属于谁"。
3. 资源上限/持续/计数：`RAISE_RESOURCE_MAX` 已落；缺"按资源值自动失效"完整形态与 `CAST_COUNT` 一族。
4. 伤害时序：先削韧再结算、致死转伤链、叠层顺序；缺"一次行动的主目标"。
5. 形态/技能替换：`REPLACE_SKILL` 换行，换不了从句。
6. 阈值跨越：血量/资源有 before 变量；缺"刚刚跨过"的通用事件形态。

### 3.9 下一步按机制排
优先做"差一条小改动解锁 2–4 个登记"的能力，不是再实现一个角色：
1. 阈值跨越。
2. 按资源值自动失效。
3. "下一次"的修饰寿命。
4. 把修饰复制到另一个单位。
5. 按命途/元素分支。
6. 已结算实例上的绝对加算（已落地，可作范式）。
7. "下一次某个技能"的寿命（`next_skill:<槽位>` 已落地）。

## 四、做内容
1. 一个角色 = 先摘原文每条 → 逐条落地为规则或 `_gaps` → 写逐节判据。
2. "没有规则"三种可能：数据行驱动、引擎内置、真的漏了——先量再判。
3. 逐节判据写"小节 → 规则 id"映射；一句拆多条要逐条列出。
4. 机器关键词初筛假通过率高，真正确认靠手写映射。
5. 缺能力登记进规则 `_gaps` 或 §4.3；每条写清读者、缺的词、缺口见证。
6. 已落地能力不留缺口区，进能力索引。
7. 不用脚本批量改写叙述性字段；结构化数字可脚本改。
8. `_gaps` 只许三个开头：`✅` 落地、`⭐` 落地带取舍、`⛔` 未解；`implemented` 文件不得含 `⛔`。
9. 读旧 `⛔` 先去代码找那个词，别信登记。
10. 看见数字先问它是哪类：参数序号/显示序数/秒数/段数/真正层数。

## 五、收尾 / 交接
- 提交：一行英文；中文文档；两空格缩进；构建产物不入库；分析脚本放仓库外。
- 交付说清：跑了什么、没跑什么、哪些闸门不适用。
- 交接列：HEAD、树状态、闸门数字、脚本在哪、下一批守卫。
- 没量的事写"待核"，不许写成事实。
- 交接前 `--rerun-tasks` 真跑全量，报真实基线。
- `git add` 用具体路径，不要 `-A`。

## 六、核心教训与操作坑
- 先验证前提：目标活着吗、有该属性/抗性吗、战斗启动了吗。
- 技能等级读 `skillLevelBonus(slot)`/`skillLevel(skill)`，不读 `skill.getLevel()`。
- 实例修饰面板看不到，判据落在"这一发是否暴击/区值"。
- 分母要选对：武器份额、护盾、开局自带层数都可能让比值失真。
- `per_stack` 按层，`stacksOf` 按实例，两者不等价。
- 两条规则修饰同一属性会互相替换；不要同时写固定与按层修饰。
- 结算顺序即语义：同一事件规则按文件顺序执行。
- "加 buff 没效果"先问事件时机，再问能力；造成伤害"时"加攻击用 `CAST_SETUP`。
- 规则发的伤害先证明基础量非零，再证明放大系数生效。
- 说"引擎缺机制"前先数库里被用了多少次；先找近义词再登记具体字段。
- 写规则前先读已有规则，避免叠两层。
- 判据变红先怀疑夹具与读法，再怀疑引擎；撤回也要有证据。
- 角色 JSON 一律 LF；CRLF 会静默失配。
- 改 JSON 后用严格解析器验证；`ConvertFrom-Json` 太宽松。
- 改 `rules`/`_gaps` 前先探位置；结构改动走 `edit` 或 JSON 往返。
- `_status` 只改第一处；全局替换会改掉每条规则的 `_status`。
- 标记名别混拉丁字母，会被规范化。
- `alwaysRoll(0.0)` 是每次掷骰都成功，不是"不暴击"；80 级暴击率常 > 1。
- `applyDamage` 会被各区缩放；压血用小额循环。
- 三个 `gate_*` 字段都在回合边界扫，状态在两次边界间变化会晚一拍。
- `MODIFY_ATTR` 收 `ticks_on: self`；`SET_STACKS` 必须写 `scale`；`REMOVE_BUFF` 必须写 `amount`。
- `amountFromEvent` 的 DAMAGE 只准挂 `ATTACK_FINISHED`，且强制 `damage_type: TRUE`。
- `effect_percent_scale` 对字面 percent、行份额、number-provider 份额都是乘；`effect_percent` 才是加。
- 同一字段在不同 op 的 buff 类上未必都实现；写 `per_stack` 前确认那个类有没有读它。
- 改一个角色 kit 前先 grep 谁把它当中性载体；光锥/遗器判据常假设某角色面板安静。
- 给已有角色补新行为前先 grep 旧判据；它们可能把"尚未实现"当前提。
- 登记也要复核：不带对照量的"引擎坏了"只能当假设。
- 改文档段落后检查标题是否还在行首。

## 七、守卫清单
已有机器守卫：内容数字来源、技能行硬编码棘轮、等级口径覆盖、内容状态行一一对应；同文件重复规则、非法效果装载、同一数值效果抄进另一规则；星魂效应藏在非星魂规则、文件头、格式骨架、注解拼写、运行时注解剥离；参数行对账、`value` 表达式、`times` 重复效果、`chance_from`、`STACK_GAINED`；伤害乘区形状、速度与行动条、终结技插入、无头驱动收费/技能点/破韧；类型化载荷、`TriggerContext` 形状、`CanHit` 组合化、引擎不打印、`GameData` 注入；台账不写"现在是什么"的数字、账本行与 JSON 对账、缺口标记硬规则、已实现文件无 `⛔`；`CastDamageDeliveryInventoryTest`、`BlastAdjacentColumnTest`、`GapMarkerTest`。

只靠散文无守卫的重点：三条引擎红线（尤其引擎不认角色）；禁止 `Math.random()`；夹具前提不许被抽走；提交纪律；"同形只准有一条"；四道闸门有 `gate` 一条命令但无机器判据强制跑过。

## 八、缺口登记格式
每条必须回答：①读者是谁（哪条内容要它）；②缺的到底是什么词/事件/字段；③缺口见证（钉住"今天读数"的判据，能力落地时它红）。
没有见证就把今天的样子钉住。

## 九、构建与环境
- 唯一入口：`.\gradlew.bat gate --console=plain`。
- 必须看到 `GATE: PASS tests=... failures=0 suites=... ; demos=... ; scenarios=... ; replay --strict ; javadoc`。
- 已配阿里云 Maven/Gradle 镜像；慢主要来自"改主源后全量重编译测试类"。
- 改主源后第一次闸门读套件数，别只看 `PASS`；编译通过 ≠ 该类被编译过。
- 提交历史已统一截成一句话；旧历史没有留在本地标签里。