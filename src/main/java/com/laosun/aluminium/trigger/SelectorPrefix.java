package com.laosun.aluminium.trigger;

/**
 * Every selector / scale / condition prefix the trigger layer spells, declared once.
 *
 * <p><b>Why one table.</b> Measured before this class existed: the thirty distinct prefixes were declared across
 * seven files (TriggerConditionParser eleven, TriggerTable six, TriggerInterpreter five, TriggerTargets four,
 * TriggerVocabulary three, TriggerMagnitudes two, TriggerLifetimes one) and read from ten. Two of the thirty-two
 * declarations were aliases pointing at a constant declared in another file, which is what a second spelling of
 * the same wire format looks like before anyone notices. The parser, the interpreter and the validator now read
 * one declaration.
 *
 * <p><b>No prefix is a prefix of another.</b> All thirty-one values carry exactly one colon and it is the last
 * character, so no value can be a proper prefix of another and a startsWith chain over them is order-independent.
 * Four pairs would collide if that colon were ever dropped (self_attr / self_attr_above, self_resource /
 * self_resource_before, party_resource / party_resource_before, allies_of_path / allies_of_path_except), so the
 * colon is load-bearing and must not be trimmed.
 *
 * <p><b>Why the members keep their original visibility.</b> Twenty-eight of the thirty-one are package-private where
 * they used to live and three were public. Keeping each one exactly as it was means the move changes no
 * accessibility at all, and it keeps the doc comments of the package-private half out of the javadoc task the
 * same way they were before it.
 */
final class SelectorPrefix {

    private SelectorPrefix() {
    }

    /**
     * The prefix of one parameterised numeric variable: {@code self_attr:SPEED}.
     *
     * <p>Why the subject is fixed at {@code self} and not a general {@code <subject>_attr:<TYPE>}: every
     * attribute threshold in the shipped data is about the wearer ("the wearer's speed / crit rate / break effect / Max HP ..."),
     * and an axis with one used value is an axis nobody has tested. Adding {@code target_attr:} later is a
     * few lines in the same place once some content actually needs it.
     *
     * <p>Note: Package-private rather than private because {@code TriggerInterpreter} spells the <b>same</b> prefix for
     * an effect's {@code "scale"} ("raises the value by X% of <my own attribute>"): the condition's "read my attribute"
     * and the effect's "derive from my attribute" are one concept, and two literals would be able to drift.
     */
    static final String SELF_ATTR_PREFIX = "self_attr:";

    /**
     * The prefix of a parameterised numeric variable counting OUR side: {@code allies_with_path:<PATH>} -
     * "how many characters of that Path are on my team".
     *
     * <p><b>Why it was needed.</b> The Elation characters scale their own kits by how many Elation characters
     * stand with them: 1503 Pearl's Ultimate advances its target by 10%/15%/30% at 1/2/3 such allies and grants
     * an extra turn at 4, her Eidolon 1 raises the team's Elation by 10%/20%/60% at 2/3/4, and her Elation skill
     * adds 10%/15%/20%/40% damage at 1/2/3/4. The DSL could ask whether ONE unit has a Path ({@code has_path})
     * but not how many do, so none of those tiers could be written.
     *
     * <p>The Path name is validated with the same {@code requirePath} the {@code has_path} keyword uses, so a
     * typo is refused at load time rather than counting zero.
     */
    static final String ALLIES_WITH_PATH_PREFIX = "allies_with_path:";

    /**
     * The prefix of a parameterised numeric variable counting OUR side's characters whose cid is in an explicit
     * comma-separated roster: {@code allies_with_cid:1403,1404,...}.
     *
     * <p><b>Reader.</b> 1415 Cyrene's trace 岁月的旅人 counts "1/2/3 other Golden Heirs or Remembrance-path
     * characters". The Path half is {@link #ALLIES_WITH_PATH_PREFIX}; the other Golden Heirs are a named roster, not a
     * Path, so the trace adds a cid count to the Path count and compares the sum with the stated tier.
     *
     * <p>The roster is read and validated at load time (empty pieces and non-numeric ids are refused), and the count is
     * the same census as {@code allies_with_path:}: characters on our side, summons excluded. Like {@code ally_cid:},
     * a cid that is not in the party simply contributes nothing.
     */
    static final String ALLIES_WITH_CID_PREFIX = "allies_with_cid:";

    /**
     * The Eidolon rank of a named allied character: {@code ally_eidolon:1511 >= 2}. A series skill is unlocked at
     * Lv1 by owning the granting character and at Lv2 by that ally's second Eidolon; the rule owner's own
     * {@code eidolon} cannot answer a question about the granter. Absent or non-character matches read 0.
     */
    static final String ALLY_EIDOLON_PREFIX = "ally_eidolon:";

    /**
     * The prefix of a whole-field count: {@code enemy_state_count:<STATE>} - "how many living enemies are in
     * that state right now".
     *
     * <p><b>Why it had to exist.</b> The corpus states conditions about the battlefield rather than about one
     * unit: 1206 Sushang's trace 破敌 reads "施放普攻或战技后，<b>若场上有敌方目标处于弱点击破状态</b>，则素裳的行动提前
     * 15%", and 1503 Pearl's Eidolon 1 states its Elation bonus over "队伍中欢愉命途角色数量". The DSL could ask
     * whether ONE named party is in a state ({@code <who> has_state <name>}), and could count the enemy camp as a
     * whole ({@code enemy_count}), but nothing could count <b>how many enemies satisfy a state</b> - so the
     * sentence had no spelling at all, and the honest options were to register it or to approximate it.
     *
     * <p>A COUNT rather than a boolean on purpose: "any enemy is broken" is {@code >= 1}, and the same variable
     * also spells "two enemies are broken" or "each broken enemy", which the corpus will ask for. The gain over a
     * boolean is free; the risk it adds is none, because the reader is one line.
     *
     * <p>The state name is resolved by the <b>same</b> {@code BuffManager.hasState} the {@code has_state}
     * keyword calls, so {@code target has_state 弱点击破} and {@code enemy_state_count:弱点击破 >= 1} cannot
     * disagree about what "in that state" means - including the engine's own aliases such as
     * {@code BuffManager.BROKEN_STATE}.
     *
     * <p>Note: The ally-side mirror ({@code ally_state_count:}) is deliberately NOT added. Every whole-field
     * count in the shipped data is about the enemy camp, and an axis with one used value is an axis nobody has
     * tested (§3.1) - add the sibling spelling when a sentence needs it.
     */
    static final String ENEMY_STATE_COUNT_PREFIX = "enemy_state_count:";

    /**
     * The prefix of a teammate-side state count: {@code other_ally_state_count:<STATE>} - "how many living allied
     * characters other than the rule owner are in that state". First reader: 1224 March 7th (三月七)'s technique
     * 「若三月七在队伍中，每当队友施放 1 次秘技，下一次战斗开始时三月七获得 1 点充能，最多获得 3 点」.
     *
     * <p>The census follows {@link #ALLIES_WITH_PATH_PREFIX}: characters on our side, summons excluded. It is not the
     * self-inclusive {@code ally_state_count:} mirror of {@link #ENEMY_STATE_COUNT_PREFIX} that the note below keeps
     * out until a sentence names it; this is the "other than the rule owner" count the sentence actually states.
     */
    static final String OTHER_ALLY_STATE_COUNT_PREFIX = "other_ally_state_count:";

    /**
     * The same resource <b>before this event change</b>: 「【热意】达到 20 点时」 is a CROSSING ("was below 20, now is
     * not"), not "is at or above 20" - the latter fires again on every later gain.
     *
     * <p>The value is {@code current - the event amount}, which is exact on {@code RESOURCE_CHANGED}: that event carries
     * the delta, and the change has already happened when the rules read it. On any other event, or on a change of a
     * <b>different</b> resource, it answers {@code NaN} (and a comparison against NaN is false) - the same "unreadable"
     * convention {@code target_hp_percent_before} follows.
     *
     * <p>Reader: 1513 Aventurine · Waveflair Eidolon 1, whose 10/20/30 tiers are three crossings of one counter.
     */
    static final String SELF_RESOURCE_BEFORE_PREFIX = "self_resource_before:";

    /**
     * The same party counter <b>before this event's change</b> - the CROSSING spelling, the party-side twin of
     * {@link #SELF_RESOURCE_BEFORE_PREFIX}: 「笑点首次达到 40 点」 is "was below 40, is not now", while a bare
     * `>= 40` fires on every later gain as well. Answers {@code NaN} on any other event, or on a change of a
     * different resource.
     */
    static final String PARTY_RESOURCE_BEFORE_PREFIX = "party_resource_before:";

    /**
     * A resource read off the rule owner's <b>summon</b> (1141526's [故事], which the sentence puts on the memosprite: "使德谬歌获得 1 点[故事]").
     *
     * <p>Why the actor will not do: `RESOURCE_CHANGED` is raised with the RULE'S OWNER as both actor and target (measured in `fireResourceChanged`: `CanHit holder = ctx.owner()`), and its
     * delta is measured on that owner's store. So a condition about the summon's own counter has to reach through the owner -- this prefix is that reach.
     */
    static final String SUMMON_RESOURCE_PREFIX = "summon_resource:";

    /**
     * The two counter spellings, shared with the interpreter's {@code scale} family: a condition says
     * "I have 3 layers", and a scale says "the number is a share of how many layers I have" -- one wording, and making
     * them public is what keeps the two from drifting (the same reason {@link #SELF_ATTR_PREFIX} is not private).
     */
    public static final String SELF_STACKS_PREFIX = "self_stacks:";

    /**
     * The counter of the unit that CAUSED the event (cone 23061's "我方任意角色在自身同一回合内累计消耗 >= 4 点战技点").
     *
     * <p>The third subject, and it was missing: {@code self_stacks:} reads the rule's OWNER and {@code target_stacks:}
     * the event's target, but "any of our characters spends" puts the counter on the SPENDER -- a unit that is neither.
     * With {@code SKILL_POINT_SPENT} naming its spender as the actor ({@code onSpent(user, amount)}), a rule owned by
     * the light cone's wearer can finally read it.
     */
    public static final String ACTOR_STACKS_PREFIX = "actor_stacks:";

    public static final String TARGET_STACKS_PREFIX = "target_stacks:";

    /**
     * The prefix that reads a counter on the rule owner's memosprite (see {@code perStackCount}).
     */
    static final String SUMMON_STACKS_PREFIX = "summon_stacks:";

    /**
     * "when SPD is greater than or equal to X ... for each 1 point of SPD above that ...": {@code self_attr_above:<ATTRIBUTE>:<threshold>}.
     *
     * <p>Like {@link TriggerInterpreter#SELF_MAX_ENERGY} - the same shape, with the threshold stated instead of implied by the
     * energy cap - and, like it, not an {@code AttributeType}.
     */
    static final String ABOVE_PREFIX = "self_attr_above:";

    /**
     * {@code self_resource:<id>} - a share of <b>one of the rule owner's own counters</b> (its {@code self_resource:} is:
     * the counter belongs to the unit the sentence is about, not to the battle).
     *
     * <p><b>Why it had to exist.</b> A counter could already be GAINED, SPENT and read in a <b>condition</b>
     * ({@code self_resource:X >= 1}), and a battle-PARTY counter could already be a magnitude
     * ({@code party_resource:X}) - but there was no spelling for "the damage is X% of <b>this unit's</b> counter".
     * The reader is 1409 Hyacine (风堇)'s 忆灵技1: 「造成等同于<b>本场战斗风堇与小伊卡累计治疗数值</b> #1% 的风属性伤害并清空
     * 累计治疗数值的 <b>50%</b>」- the same spelling also buys the "clear half of it" half, because a share of a counter is
     * exactly what {@code percent} means on a {@code scale} ({@code scale: self_resource:tally, percent: 0.5} on
     * {@code REMOVE_RESOURCE}).
     *
     * <p>⚠ Not an {@link com.laosun.aluminium.enums.AttributeType}: the question "which attribute does this name" has no
     * answer, which is why every reader returns before the attribute family (see
     * {@link com.laosun.aluminium.trigger.TriggerMagnitudes}).
     */
    static final String SELF_RESOURCE_PREFIX = "self_resource:";

    /**
     * {@code self_resource_percent:<id>} - one of my own counters as a fraction of my CURRENT Max HP.
     *
     * <p>Reader: 1205 Blade (刃)'s Ultimate tally 「最高不超过刃生命上限的 90%」 - a cap that moves with Max HP
     * (his Eidolon 4 raises it), so the comparison cannot be against a fixed max. The bare
     * {@code self_resource:} gives the absolute tally and {@code self_attr:HEALTH} the current ceiling; the numeric
     * condition language supports only {@code +} arithmetic, so the division needs its own variable.
     */
    static final String SELF_RESOURCE_PERCENT_PREFIX = "self_resource_percent:";

    /**
     * {@code party_resource:<id>} - a share of a counter that belongs to the SIDE, so it lives on the {@code Battle}.
     * The sibling of {@link #SELF_RESOURCE_PREFIX}: same arithmetic, different owner.
     */
    static final String PARTY_RESOURCE_PREFIX = "party_resource:";

    /**
     * {@code steps:<COUNTER>:<N>} - "every N points of a counter", as the number of WHOLE steps: {@code floor(value / N)}.
     *
     * <p>Reader evidence gathered before building it (the house rule is to count readers first): 6 places across 5 files -
     * both Trailblazer documents 「每累计恢复 10 点能量」, GLOSSARY_EXTRA 「每累计损失 30% 生命值」, RELICS 「每累计获得 5 点笑点，造成的
     * 欢愉伤害…」 and two WEAPONS entries.
     *
     * <p>⚠ Being a FLOOR is the whole point: 1506's Eidolon 2 pays 「每使【隐藏分】提高 120 点…获得 1 个额外回合」, and a single gain
     * of 400 is THREE milestones - which a per-event ">= 120, then spend 120" check silently reports as one.
     */
    static final String STEPS_PREFIX = "steps:";

    /**
     * The lifetime spelling that names a <b>slot</b>: {@code next_skill:<n>} - 「下一次强化普攻」 (1224 Eidolon 6), where
     * {@code next_skill} would end on any Skill and {@code next_attack} on any attack.
     *
     * <p>The number is the data slot the cast reports ({@code Skill.getSkillSlot()}), the same one {@code from_skill_id}
     * reads: 8 for the enhanced basic rows, 20/21 for the two Elation rows of 1513.
     */
    static final String NEXT_SKILL_SLOT_PREFIX = "next_skill:";

    /**
     * The scale spelling that reads the biggest stack count among the enemies: {@code max_enemy_stacks:<NAME>}.
     */
    static final String MAX_ENEMY_STACKS_PREFIX = "max_enemy_stacks:";

    /**
     * The spelling that reads the biggest value OUR side holds: {@code max_party_resource:<NAME>}.
     */
    static final String MAX_PARTY_RESOURCE_PREFIX = "max_party_resource:";

    /**
     * {@code summon_attr:<ATTRIBUTE>} -- the rule owner MEMOSPRITE's own attribute (Demiurge (德谬歌)), as a magnitude: "等同于德谬歌生命上限的 #1%"
     * (1415 memosprite skill 10, data slot 13). The sibling of {@link SelectorPrefix#SELF_ATTR_PREFIX}, one subject further out.
     */
    static final String SUMMON_ATTR_PREFIX = "summon_attr:";

    /**
     * {@code actor_attr:<ATTRIBUTE>} -- the ACTOR's own attribute, as a magnitude: "提高数值等同于德谬歌生命上限的 #1%", where Demiurge (德谬歌) is the unit
     * casting (1415 memosprite skill 10). The sibling of {@link SelectorPrefix#SELF_ATTR_PREFIX} (the owner) and {@link #SUMMON_ATTR_PREFIX} (the owner's
     * memosprite), one subject across: this one is whoever the event is about.
     */
    static final String ACTOR_ATTR_PREFIX = "actor_attr:";

    /**
     * {@code holder_attr:<STATE>:<ATTRIBUTE>} -- the own attribute of the unit <b>holding a state</b>, as a magnitude.
     *
     * <p>The fourth subject in this family, and the one the three above cannot name: "该次欢愉伤害使用【美学底本】的属性值计算"
     * (1503 Pearl (真珠)'s enhanced basic and her Eidolon 6) states that the instance's magnitude is read off the ally her
     * ultimate marked as the Aesthetic Archetype (美学底本) -- a unit chosen in combat, not a slot in the roster, so neither
     * {@link SelectorPrefix#SELF_ATTR_PREFIX} (the owner), {@link #SUMMON_ATTR_PREFIX} (the owner's memosprite) nor {@link #ACTOR_ATTR_PREFIX}
     * (whoever the event is about) can reach it.
     *
     * <p>It is the magnitude-keeping counterpart of the {@code holder_of:<STATE>} <b>target</b> selector
     * ({@link TriggerInterpreter}), resolved through the same lookup - so "who holds it" has one answer in the engine
     * whether the sentence is about where an effect lands or about which number it reads.
     *
     * <p>The state name can contain a colon, so the split is on the LAST colon. Note: the attribute is mandatory here
     * (unlike the target selector, where the holder itself is the whole answer): "use [美学底本]'s stats" does not say
     * which stat, and defaulting to one would silently invent the game's own choice.
     */
    static final String HOLDER_ATTR_PREFIX = "holder_attr:";

    /**
     * {@code cast_skill_param:<index>} -- a parameter of the skill that produced the event, at its CURRENT level: "等同于德谬歌生命上限的 #1%"
     * (1415 memosprite skill 10). The damage path reads the same row through {@code multiplierOf}.
     */
    static final String CAST_SKILL_PARAM_PREFIX = "cast_skill_param:";

    /**
     * {@code skill_param:<SKILLTYPE>:<index>} -- a parameter of one of the RULE OWNER's OWN skills, at its current level.
     *
     * <p>Its reader is 1403 Tribbie (缇宝)'s ultimate, whose zone rider deals "等同于缇宝 #3% 生命上限" damage on somebody else's attack. `cast_skill_param:` reads the skill
     * that PRODUCED the event (the attack), which is the wrong one; this names the slot instead.
     */
    static final String SKILL_PARAM_PREFIX = "skill_param:";

    /**
     * The effect-side spelling for "how many targets <b>this cast really applied</b> that state to"
     * ("终结技每冻结1个目标，为三月七恢复6点能量") - {@code "scale": "cast_applied:冻结"}.
     *
     * <p>It sits beside {@link SelectorPrefix#SELF_ATTR_PREFIX} for the same reason that one exists: the content, the interpreter's
     * resolver and the loader's validator all have to spell one prefix, and a second literal would be able to drift
     * from this one. Note: Unlike {@code self_attr:} this is <b>not</b> a condition variable - a condition asks whether
     * something is true about a unit, while this is a derived <i>magnitude</i> (a count) used by an amount, and only
     * inside a cast's own events (the loader refuses it elsewhere).
     */
    static final String CAST_APPLIED_PREFIX = "cast_applied:";

    /**
     * The prefix of a selector that names an ally outright by cid:
     * {@code "target": "ally_cid:1006"}.
     *
     * <p>Unlike the closed set of role selectors, this is a parameterised family: the part after the colon is the
     * character's cid, read as written. A cid that is not in the party resolves to nobody — the plural path answers
     * an empty list, while the single-target path reports it through {@code require}.
     */
    static final String ALLY_CID_PREFIX = "ally_cid:";

    /**
     * A second selector FAMILY, admitted by prefix (reader: 1141518 "raise the ATK of all 'Erudition' path characters"):
     * every ALLY on the named path.
     *
     * <p>The name may be the path's Chinese name ("智识") or the enum's own ("ERUDITION"), because the selector is
     * lowercased on the way in and neither spelling is the other's.
     */
    static final String ALLIES_OF_PATH_PREFIX = "allies_of_path:";

    /**
     * ONE living ally of one of the named paths, drawn with the battle's seeded RNG:
     * {@code random_ally_of_path:<path>[,<path>...]}.
     *
     * <p>Used as a rule's {@code pick} (for example "at the start of each round, choose one of our Hunt or
     * Erudition allies"). Unlike {@code allies_of_path:} this resolves to a single unit and consumes no RNG when
     * nobody qualifies (the rule simply has no pick to run).
     */
    static final String RANDOM_ALLY_OF_PATH_PREFIX = "random_ally_of_path:";

    /**
     * The same family with an <b>exclusion list</b>: {@code allies_of_path_except:<PATH>:<WHO>,<WHO>}.
     *
     * <p>Reader: 1503 Pearl (真珠)'s Eidolon 2 - 「使除真珠和【美学底本】外的其他我方「欢愉」命途角色也触发行动提前效果」 - "the
     * allies of that Path OTHER THAN these two". The plain {@code allies_of_path:} cannot say it, and neither can a
     * condition: the exclusion is about <b>which units the effect reaches</b>, which is what a target selector is for.
     *
     * <p>The names after the path are the same subjects the identity conditions use ({@code self} = the rule's owner,
     * {@code target} = what the event happened to), so a clause that says "other than me and the one I aimed at" reads
     * the same way as the conditions around it.
     */
    static final String ALLIES_OF_PATH_EXCEPT_PREFIX = "allies_of_path_except:";

    /**
     * The enemy side filtered by a STATE: "对所有被标上【X】的敌方目标". Reader: 1107 Clara and Svarog.
     */
    static final String ENEMIES_WITH_STATE_PREFIX = "all_enemies_with_state:";

    /**
     * {@code random_enemies_without_state:<STATE>:<count>}: up to {@code count} distinct living
     * opponents that do not carry the named state. The count is a positive whole number. The
     * state suffix is read from the original (case-preserving) target spelling.
     */
    static final String RANDOM_ENEMIES_WITHOUT_STATE_PREFIX = "random_enemies_without_state:";

    /**
     * The prefix of the <b>state-holder</b> selector: {@code "target": "holder_of:同袍"} - "the character holding [同袍]"
     * (1414 丹恒-腾荒's trace 神秀, and the aim of his technique's auto-cast).
     *
     * <p><b>Why a parameterised selector had to exist.</b> The engine can already ask "I am in state X"
     * ({@code has_state}, a condition) and it can name a fixed <i>role</i> ({@code target} = the unit this cast was
     * aimed at, {@code attacker}, {@code summon}, {@code party_first}...), but it has no way to say <b>the unit that
     * carries a state</b> - and 1414's kit is built on exactly that: the skill marks one ally as [同袍], and both
     * the trace that buffs it and the technique that re-aims the skill speak about whoever holds it, not about a
     * slot in the roster. A condition cannot do this job: conditions decide whether a <b>rule</b> runs, not which
     * units an effect reaches.
     *
     * <p>Note: <b>How many may hold it.</b> The marker is read on the <b>owner's own camp</b> and the <b>first</b> living
     * holder answers. Keeping it to one is the content's job, and it already has the spelling for it:
     * {@code REMOVE_STATE} over {@code all_allies} followed by {@code APPLY_BUFF} on the new one ("order is meaning",
     * the same two lines 1414's own skill rule uses).
     *
     * <p>Note: <b>Nobody holding it is not an error</b> - it is a legal state of the world for these clauses ("if there
     * is a Bondmate (同袍), buff them"). So the selector answers <b>nobody</b>: a list op reaches nobody, and a single-target op
     * reports it through {@code require} like every other missing party. This is deliberately <i>not</i> the
     * {@code summon} treatment, which throws: a rule whose whole subject is the summon contradicts itself when there
     * is none, whereas these clauses are conditional by nature.
     *
     * <p>The prefix is spelled lower-case (it is <b>not</b> the data): the state name after it is read exactly as
     * written, because a state's name is data (`has_state` makes the same promise).
     */
    static final String HOLDER_OF_PREFIX = "holder_of:";

    /**
     * "The living enemy carrying the FEWEST layers of {@code <state>}" — 「场上存活的…层数最低的敌人」.
     *
     * <p>Reader: 1218 Jiaoqiu's Eidolon 6, 「敌方目标被消灭时，其持有的【烬煨】会叠加给场上存活的【烬煨】层数最低的敌人」. The ranking
     * quantity is a COUNTER, not a panel — which is why {@code lowest_hp_ally} (our side, by health) cannot stand in, and
     * why this is a prefix rather than a fixed name (the state is data, read exactly as written).
     *
     * <p>Note: Ties keep roster order, and "nobody on the other side" answers {@code null} (the single-target op reports it
     * through {@code require}), the same convention {@code holder_of:} follows.
     */
    static final String LOWEST_STACKS_ENEMY_PREFIX = "lowest_stacks_enemy:";

    /**
     * The enemy carrying the MOST of a named state («为【集真赤】最多的敌方附上 1 层», 1308 Acheron (黄泉) Eidolon 2):
     * the mirror of {@link #LOWEST_STACKS_ENEMY_PREFIX}, written as {@code highest_stacks_enemy:<state>}.
     */
    static final String HIGHEST_STACKS_ENEMY_PREFIX = "highest_stacks_enemy:";

}
