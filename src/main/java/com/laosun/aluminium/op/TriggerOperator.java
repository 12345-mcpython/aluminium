package com.laosun.aluminium.op;

import lombok.Getter;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The closed set of trigger-effect ops: every spelling an effect's {@code "op"} may carry.
 *
 * <p><b>Why an enum, and what it buys.</b> {@code TriggerValidator} rejects an unknown op at load
 * time by asking whether the name is in a set, and the effect paths then dispatch on the same name.
 * With the vocabulary written down as strings, the compiler can only ever catch a typo inside a
 * {@code switch} arm that has already been reached: a misspelt {@code case} silently becomes
 * unreachable, which is the failure the project's whole closed-set discipline exists to prevent.
 * As constants, a misspelt name does not compile, and a {@code switch} over the enum can be
 * exhaustive.
 *
 * <p>Note: {@code wired} marks whether the engine can actually perform the op. An op that is
 * declared but whose prerequisite phase has not landed is <b>listed here on purpose</b> rather than
 * treated as a typo, so the load-time error can say <i>why</i> it is refused instead of claiming the
 * name does not exist. {@link com.laosun.aluminium.trigger.TriggerVocabulary} derives its {@code WIRED} and {@code PLANNED} sets
 * from this flag, so the two can no longer drift -- which is the one thing a second copy of the
 * vocabulary always eventually does.
 *
 * <p>Note: {@code @Getter} sits on the {@code wired} field rather than on the enum, so what it
 * generates is exactly {@code isWired()} -- the accessor this class has always exposed -- and nothing
 * else. It stays a hand-written-looking API on purpose: {@code enums.ResourceScope} and
 * {@code enums.TriggerEvent} carry the same flag under the same name.
 */
public enum TriggerOperator {

    ABSORB_DAMAGE(true),
    ADD_DAMAGE(true),
    ADD_ELEMENTAL_WEAKNESS(true),
    ADD_STACK(true),
    /**
     * 「【神君】攻击段数上限提高 N 层」: raises the ceiling of existing marks of a named
     * {@link com.laosun.aluminium.buff.StackBuff} counter on every target. Reader: 1204's EX rank.
     */
    RAISE_STACK_MAX(true),
    ADVANCE(true),
    APPLY_BUFF(true),
    APPLY_CONTROL(true),
    APPLY_DOT(true),
    /**
     * Applies one uniformly random DoT option per target, preferring states the target does not already hold.
     */
    APPLY_RANDOM_DOT(true),
    APPLY_REGEN(true),
    BOOST_DAMAGE(true),
    /**
     * 「对相邻目标的伤害倍率提高到与主目标相同」 (1008 Arlan's Eidolon 6): scale the instance's damage multiplier itself
     * (the game's {@code BaseDamageMultiRatio} factor, {@link com.laosun.aluminium.damage.Damage#addBaseMulti}), not
     * the additive DMG-boost bucket {@code BOOST_DAMAGE} feeds. {@code BOOST_DAMAGE percent: 1.0} would be swallowed
     * by the existing boost total instead of doubling the hit (measured 1.61x, not 2x).
     */
    MULTIPLY_DAMAGE(true),
    /**
     * Deals an extra weakness-break-formula hit, not a normal ATK-based one (1303 Ruan Mei's Talent and 【残梅绽】).
     * The magnitude is the share of a standard 30-point break, e.g. {@code 1.2} = 120% of her Ice Break DMG.
     */
    BREAK_DAMAGE(true),
    BOOST_TOUGHNESS(true),
    CAST_SKILL(true),
    COMMAND_SUMMON(true),
    CONSUME_HP(true),
    DAMAGE(true),
    DELEGATE_DAMAGE(true),
    DELAY(true),
    DEPART(true),
    /**
     * "本次攻击无视弱点属性削减敌方的韧性" (1214 Ultimate): the cast still reports throw, but the weakness gate stops
     * refusing it. Read by SkillExecutor where a nominal reduction becomes a settled one.
     */
    IGNORE_WEAKNESS(true),
    /**
     * Silver Wolf LV.999 E6: implant all-element weakness and rewrite the victim's base resistance.
     */
    IMPLANT_RESTRICTED_WEAKNESS(true),
    DISMISS_SUMMON(true),
    DISPEL(true),
    EXTEND_BUFF(true),
    /**
     * Extends the current weakness-break state of an enemy by the stated turns (1303's 【残梅绽】).
     */
    EXTEND_BREAK(true),
    EXTRA_TURN(true),
    /**
     * 「固定计入 N 点笑点的额外回合」 (1511's technique): freeze an EXPLICIT laugh count onto the target, instead of the
     * count the party pool happens to hold.
     *
     * <p>The gap this closes: every existing 〈好活当赏〉 grant reads the pool at the moment it is applied
     * ({@code noteElationGift} freezes {@code value(笑点)}), so a clause that credits a NUMBER - 「固定计入 20 点」 - had no
     * spelling. The game's own text shows that number is raisable by other content (a light cone: 「终结技触发的阿哈的额外
     * 回合固定计入笑点数提高至 #2[i] 个」), so it is a value of its own rather than a restatement of the pool.
     *
     * <p>Reads {@code amount} (the count) and {@code turns} (how many of the holder's turns it lasts, default 1).
     */
    CREDIT_LAUGH_POINTS(true),
    /**
     * 「绯英的【好活当赏】的持续时间增加 1 回合」 (1505's Eidolon 6, and the same sentence in 1513's talent): lengthen
     * the gift ONE unit receives, before it is handed out.
     *
     * <p><b>Why {@code EXTEND_BUFF} cannot say it.</b> That op lengthens a state the unit ALREADY holds, and the gift
     * is granted by the Aha moment (the engine), not by a rule that this one could fire beside. And the gift has a
     * second layer - the frozen laugh count - whose duration is a constructor argument, so lengthening only the state
     * would make the state outlive its own count.
     *
     * <p>Reads {@code turns} (how many turns to add).
     */
    RAISE_ELATION_GIFT_TURNS(true),
    GAIN_ENERGY(true),
    GAIN_RESOURCE(true),
    /**
     * Grants resource points to a uniformly random one of ``resource_options`` (Qingque's three jade suits).
     */
    GAIN_RANDOM_RESOURCE(true),
    /**
     * Spends from the least-positive one of ``resource_options`` (Qingque's basic takes the fewest-suited tile).
     */
    SPEND_LEAST_RESOURCE(true),
    GAIN_SKILL_POINT(true),
    /**
     * Refill the party's skill points from one of the owner's resources: consume the smaller of what is missing and
     * what the resource holds. Reader: 1306 Sparkle's overflow recovery after an ally's turn.
     */
    RESTORE_SKILL_POINTS_FROM_RESOURCE(true),
    HEAL(true),
    INSERT_ACTION(true),
    MODIFY_ATTR(true),
    MODIFY_DAMAGE_TAKEN(true),
    MODIFY_RULE(true),
    /**
     * 「施放终结技后清空并恢复相应的能量值」 (1014 Saber's trace 湖之祝福): empty the overflow bank into the energy bar.
     *
     * <p>It is a separate op from {@code GAIN_ENERGY} because the amount is not stated anywhere - it is what the unit
     * happened to bank - and separate from {@code RAISE_ENERGY_TO} because that one names a target value.
     */
    DRAW_ENERGY_BANK(true),
    RAISE_ENERGY_TO(true),
    /**
     * 「可积攒最多 120 点溢出能量」 (1014: the trace, and its Eidolon 6 raising it to 200): raise the overflow allowance.
     *
     * <p>Distinct from {@code RAISE_RESOURCE_CAP}, which widens a <em>resource</em>'s overflow - this one is about the
     * energy bar, and the two must not share a spelling.
     */
    RAISE_ENERGY_BANK(true),
    RAISE_RESOURCE_CAP(true),
    RAISE_RESOURCE_MAX(true),
    RAISE_SKILL_MULTIPLIER(true),
    RAISE_SKILL_HITS(true),
    RAISE_SKILL_LEVEL(true),
    RAISE_SKILL_POINT_CAP(true),
    /**
     * A heal bonus whose applicability is decided per heal rather than per unit: "when I heal a target below
     * 30% HP, my healing is raised by 50%".
     *
     * <p>It exists because neither of the two obvious spellings is correct. A stat on the healer cannot see who
     * is being healed, so it would raise every heal; and no rule can raise it just before a heal, because there
     * is no pre-heal event. The condition travels in the effect's {@code target_when} and is evaluated by
     * {@code Battle.calculateHeal}, which is the only place holding the healer, the recipient and the battle.
     */
    REGISTER_HEAL_BONUS(true),
    /**
     * Take a FIXED number of points off a target's toughness bar, dealing no damage: 「额外造成 20 点火属性固定削韧」
     * (1321 The Dahlia's trace) and 「额外造成等同于其韧性上限 25% 的固定削韧」 (her Eidolon 1).
     *
     * <p><b>Why it is not {@code DAMAGE} with a {@code stance}.</b> That pairing settles a damage instance AND
     * reduces toughness; these sentences reduce toughness and deal nothing, so writing them as damage would add a
     * number the text never states. It goes through {@code Battle.reduceToughness}, so the weakness gate, the break
     * judgement and the break damage are the engine's own.
     */
    REDUCE_TOUGHNESS(true),
    REMOVE_BUFF(true),
    REMOVE_RESOURCE(true),
    REMOVE_STACK(true),
    REMOVE_STATE(true),
    REPLACE_SKILL(true),
    RESET_RESOURCE_CAP(true),
    RESET_RULE_CHANCE(true),
    RESET_TRIGGER_LIMIT(true),
    /**
     * 「欢愉负债会占据生命上限，占据部分若包含当前生命值，则该部分当前生命值立即流失。」 (glossary, 4.7.0's Elation system):
     * the target's <b>maximum</b> HP drops by the stated amount, and any current HP that the new ceiling no longer covers is
     * lost at once.
     *
     * <p><b>Why this cannot be {@code MODIFY_ATTR HEALTH}.</b> A {@code HEALTH} modifier does lower {@code getMaxHp()}
     * (that is how max-HP debuffs are spelled), but nothing in the engine brings the CURRENT value down with it - measured:
     * a target at full HP kept every point of it while its ceiling fell, so "the occupied part of the current HP is lost"
     * had no spelling at all. The clamp is the whole op; the modifier is what makes it stick.
     *
     * <p>Note: The reservation is <b>not damage</b>. It does not settle through the zones, it does not roll a death, and it
     * never takes the target below 1 HP (the same floor {@code CONSUME_HP} uses) - a stat change that kills would be a death
     * nobody threw.
     */
    RESERVE_MAX_HP(true),
    RESIST_DEBUFF(true),
    RETURN(true),
    /**
     * 「她施加的灼烧状态的**伤害倍率提升 40%**」 (1210 Guinaifen (桂乃芬) 星魂 2): multiplies the per-settlement damage of the DoTs
     * already on the target, which {@code APPLY_DOT} cannot do (it fixes an amount once).
     */
    BOOST_DOT(true),
    SHIELD(true),
    SPEND_RESOURCE(true),
    SPEND_STEPS(true),
    START_COUNTDOWN(true),
    /**
     * The other half of {@link #START_COUNTDOWN}: take a named countdown off the action bar - "解除结界" when the zone is
     * dispelled before its clock's turn (1507's lethal blow).
     */
    REMOVE_COUNTDOWN(true),
    SUMMON(true),
    SUMMON_SERVANT(true),
    SUPER_BREAK(true),
    TAUNT(true),
    TICK_DOT(true),
    /**
     * 「强化战技不消耗战技点」 (1310 Firefly (流萤)'s Eidolon 1): waive the skill-point cost of one DATA slot for this
     * character. The cost is settled before the cast, so a refund after the fact would neither let a cast from zero
     * points happen nor avoid the spend event.
     *
     * <p>Reads {@code skill_id} (the data slot, e.g. 9), not a {@code SkillType}: the enhanced Skill is a row of its
     * own, and the normal Skill shares its {@code SkillType}.
     */
    WAIVE_SKILL_COST(true),

    /**
     * "a share of the damage the ally takes is borne by me": the instance being settled keeps only its own share
     * ({@code percent} is removed from it) and the same share, element and type is settled against the named unit through
     * ITS zones. Reader: 1208 Fu Xuan 穷观阵 - the ally takes 35% and Fu Xuan takes 65% of the pre-shield amount.
     */
    SHARE_DAMAGE(true),

    /**
     * "把敌方目标的层数统一设置为场上最高值": the counter is SET to a stated number - layers are added or removed until it
     * matches, unlike {@code ADD_STACK}, which only ever adds. Reader: 1218 Jiaoqiu's Ultimate.
     */
    SET_STACKS(true),

    /**
     * 「将刃的当前生命值转化为生命上限的 50%」 (1205 Blade's Ultimate): set the unit's current HP to a target value.
     * A decrease is announced as {@code HP_CONSUMED} (the engine's self-inflicted HP-loss event) so the Talent,
     * Eidolon 4 and the Ultimate's own tally see it; an increase is silent because a direct set is not a heal.
     */
    SET_HP(true);

    /**
     * Whether the engine can perform this op today. {@code false} is a statement about the ENGINE,
     * not about the data: a rule naming such an op is refused while its table is compiled, and the
     * error names the prerequisite phase rather than claiming the name does not exist.
     *
     * <p>The accessor is Lombok's, and it must keep being named {@code isWired}: the enums
     * {@code ResourceScope} and {@code TriggerEvent} spell the same flag the same way. Note: Written
     * as {@code isWired()} rather than as a {@code {@link}} on purpose -- the method is generated, so
     * a link to it resolves to nothing. {@link #isPlanned()} is the mirror, named for the reader that
     * asks the opposite question.
     */
    @Getter
    private final boolean wired;

    TriggerOperator(boolean wired) {
        this.wired = wired;
    }

    /**
     * The mirror of {@code isWired()}, named for the reader that asks this question.
     */
    public boolean isPlanned() {
        return !wired;
    }

    /**
     * Every op the engine can perform.
     *
     * <p>Returned as a set of <b>names</b> rather than of constants because that is what the
     * character files hold, and what the load-time check compares against. Deriving it here is the
     * point: the vocabulary has one spelling of the list, and this is a view of it.
     */
    public static Set<String> wiredNames() {
        return names(true);
    }

    /**
     * Every op declared but not yet performed -- see {@code isWired()}.
     */
    public static Set<String> plannedNames() {
        return names(false);
    }

    private static Set<String> names(boolean wired) {
        return java.util.Arrays.stream(values())
                .filter(op -> op.wired == wired)
                .map(Enum::name)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * The op an effect's {@code "op"} names, or {@code null} when nothing matches.
     *
     * <p>Lenient about case and surrounding whitespace, because the reading code has always been:
     * the spellings are data, and the shipped files are upper-case but nothing guarantees it. Case
     * folding is {@link Locale#ROOT} so a Turkish locale cannot turn {@code INSERT_ACTION} into a
     * different word.
     *
     * <p>Note: Returns {@code null} rather than throwing so the caller can say <i>which</i> kind of
     * wrong this is -- an unknown name is a typo, a known-but-unwired one is a phase that has not
     * landed, and those are different messages for the author.
     */
    public static TriggerOperator parse(String written) {
        if (written == null) {
            return null;
        }
        String name = written.trim().toUpperCase(Locale.ROOT);
        if (name.isEmpty()) {
            return null;
        }
        for (TriggerOperator op : values()) {
            if (op.name().equals(name)) {
                return op;
            }
        }
        return null;
    }
}
