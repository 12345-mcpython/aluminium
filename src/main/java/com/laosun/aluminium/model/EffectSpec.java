package com.laosun.aluminium.model;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.JsonAdapter;
import com.google.gson.annotations.SerializedName;
import com.laosun.aluminium.trigger.Magnitude;
import com.laosun.aluminium.trigger.NumberProviders;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * One effect inside a trigger: "do this".
 *
 * <p>Every effect is a {@code (op, ...args)} pair. The {@code op} vocabulary is deliberately
 * restricted to <b>capabilities the engine already has</b> -- the trigger table is an interpreter
 * over existing engine operations, not a second engine. See
 * {@link com.laosun.aluminium.trigger.TriggerInterpreter} for the implemented ops - the rest are
 * still only planned.
 *
 * <p>Which fields an op reads depends on the op (for example {@code GAIN_ENERGY} uses
 * {@link #amount} while {@code APPLY_BUFF} uses {@link #buff}); unused fields stay
 * {@code null} in the JSON. The interpreter validates the required ones and reports the trigger's
 * origin when something is missing.
 */
@Getter
@ToString
@NoArgsConstructor
public class EffectSpec implements Magnitude {

    /**
     * A <b>deep-enough copy</b>: every field is carried over, so a caller can adjust one of them without touching the
     * compiled rule that the whole battle (and every other battle) shares.
     *
     * <p>Note: <b>Every field must be listed here.</b> A field added to this bean and forgotten in this method would be
     * silently dropped for exactly the firings that amend something -- a wrong number with no symptom. The guard is
     * {@code RuleEffectAmendmentTest.theCopyCarriesEveryField}, which compares all getters by reflection.
     */
    public EffectSpec copy() {
        EffectSpec copy = new EffectSpec();
        copy.op = this.op;
        copy.amount = this.amount;
        copy.amountFromAttr = amountFromAttr;
        copy.amountPercent = amountPercent;
        copy.amountFromResource = amountFromResource;
        copy.overflowOnly = overflowOnly;
        copy.amountPercentFromResource = amountPercentFromResource;
        copy.percentFromResource = percentFromResource;
        copy.skillParamCid = skillParamCid;
        copy.amountFromEvent = amountFromEvent;
        copy.amountFromPrevious = amountFromPrevious;
        copy.minEidolon = minEidolon;
        copy.always = always;
        copy.split = split;
        copy.weight = weight;
        copy.weightSteps = weightSteps;
        copy.elationFrom = elationFrom;
        copy.elationBoostFromOwnerIfHigher = elationBoostFromOwnerIfHigher;
        copy.countedLaughs = countedLaughs;
        copy.castCountedLaughs = castCountedLaughs;
        copy.asFollowUp = asFollowUp;
        copy.countedLaughsAtLeast = NumberProviders.copyOf(this.countedLaughsAtLeast);
        copy.amountFromMomentSpent = amountFromMomentSpent;
        copy.perSteps = perSteps;
        copy.perStepsCap = this.perStepsCap;
        copy.steps = steps;
        copy.amountCap = amountCap;
        copy.ordinary = ordinary;
        copy.perStack = this.perStack;
        copy.perStackCap = this.perStackCap;
        copy.scale = this.scale;
        copy.attribute = this.attribute;
        copy.percent = this.percent;
        copy.ratio = this.ratio;
        copy.turns = this.turns;
        copy.permanent = this.permanent;
        // The deferral must survive a copy, or a rule that is amended/copied silently loses it (the guard test says so).
        copy.defersDeath = this.defersDeath;
        copy.stackable = this.stackable;
        copy.coexist = this.coexist;
        copy.perStackLive = this.perStackLive;
        copy.maxStacks = this.maxStacks;
        copy.unboundedStacks = this.unboundedStacks;
        copy.repeatUntilFail = this.repeatUntilFail;
        copy.instance = this.instance;
        copy.stacks = this.stacks;
        copy.resource = this.resource;
        copy.resourceOptions = this.resourceOptions == null ? null : List.copyOf(this.resourceOptions);
        copy.sameOption = this.sameOption;
        copy.dotOptions = this.dotOptions == null ? null : new ArrayList<>(this.dotOptions);
        copy.extraCopyFromEidolon = this.extraCopyFromEidolon;
        copy.unitAmount = this.unitAmount;
        copy.maxPoints = this.maxPoints;
        copy.toMax = this.toMax;
        copy.unbounded = this.unbounded;
        copy.fixed = this.fixed;
        copy.unboosted = this.unboosted;
        copy.jointAttack = this.jointAttack;
        copy.afterZones = this.afterZones;
        copy.maxPerRound = this.maxPerRound;
        copy.payer = this.payer;
        copy.until = this.until;
        copy.buff = this.buff;
        copy.ticksOn = this.ticksOn;
        copy.target = this.target;
        copy.castTarget = this.castTarget;
        copy.skill = this.skill;
        copy.skills = this.skills == null ? null : new java.util.ArrayList<>(this.skills);
        copy.baseChanceFromSkillParam = this.baseChanceFromSkillParam;
        copy.randomOf = this.randomOf == null ? null : new java.util.ArrayList<>(this.randomOf);
        copy.damageParam = this.damageParam;
        copy.percentFromCastParam = this.percentFromCastParam;
        copy.percentFromSkillParam = this.percentFromSkillParam;
        copy.delayPercent = this.delayPercent;
        // The multi-base sum must survive a copy too: an amending rule that drops it would settle the FIRST term only.
        copy.parts = this.parts;
        copy.panelLess = this.panelLess;
        copy.blast = this.blast;
        copy.summonSpeed = this.summonSpeed;
        copy.requireState = this.requireState;
        copy.percentFrom = NumberProviders.copyOf(this.percentFrom);
        copy.value = NumberProviders.copyOf(this.value);
        copy.valueLive = this.valueLive;
        copy.percentPerAllyState = this.percentPerAllyState;
        copy.allyState = this.allyState;
        copy.allyStateCap = this.allyStateCap;
        copy.allyStates = this.allyStates == null ? null : new java.util.ArrayList<>(this.allyStates);
        copy.amountFromSkillParam = this.amountFromSkillParam;
        copy.amountFrom = NumberProviders.copyOf(this.amountFrom);
        copy.amountFromCastParam = this.amountFromCastParam;
        copy.percentFromSummonParam = this.percentFromSummonParam;
        copy.amountFromSummonParam = this.amountFromSummonParam;
        copy.memosprite = this.memosprite;
        copy.castCategory = this.castCategory;
        copy.damageLevel = this.damageLevel;
        copy.asAttack = this.asAttack;
        copy.rule = this.rule;
        copy.perTarget = this.perTarget;
        copy.times = this.times;
        copy.timesFrom = this.timesFrom;
        copy.stackCostBuff = this.stackCostBuff;
        copy.stackCostPerHit = this.stackCostPerHit;
        copy.stackCostRecord = this.stackCostRecord;
        copy.spendAll = this.spendAll;
        copy.control = this.control;
        copy.baseChance = this.baseChance;
        copy.speed = this.speed;
        copy.suspendsTurns = this.suspendsTurns;
        copy.blocks = this.blocks;
        copy.oncePerTurn = this.oncePerTurn;
        copy.memospriteName = this.memospriteName;
        copy.anotherInstance = this.anotherInstance;
        copy.critRate = this.critRate;
        copy.critDamage = this.critDamage;
        copy.element = this.element;
        copy.attacker = this.attacker;
        copy.kind = this.kind;
        copy.effectPercent = this.effectPercent;
        copy.effectPercentScale = this.effectPercentScale;
        copy.effectPercentFromResource = effectPercentFromResource;
        copy.effectTurns = this.effectTurns;
        copy.cooldownDelta = this.cooldownDelta;
        copy.targetWhen = this.targetWhen == null ? null : new java.util.ArrayList<>(this.targetWhen);
        copy.prefer = this.prefer == null ? null : new java.util.ArrayList<>(this.prefer);
        copy.when = this.when == null ? null : new java.util.ArrayList<>(this.when);
        copy.effectMaxStacks = this.effectMaxStacks;
        copy.effectAmount = this.effectAmount;
        copy.charges = this.charges;
        copy.cooldown = this.cooldown;
        copy.damageType = this.damageType;
        copy.minEnemies = this.minEnemies;
        copy.maxEnemies = this.maxEnemies;
        copy.overflowTo = this.overflowTo;
        copy.overflowMax = this.overflowMax;
        copy.scopeElement = this.scopeElement;
        copy.fromSelf = this.fromSelf;
        copy.remove = this.remove;
        copy.scaleByMissingHp = this.scaleByMissingHp;
        copy.whileState = this.whileState;
        copy.whileHolderState = this.whileHolderState;
        copy.countsAs = this.countsAs == null ? null : new java.util.ArrayList<>(this.countsAs);
        copy.countsAsRequires = this.countsAsRequires;
        copy.whileStacks = this.whileStacks;
        copy.whileStacksMin = this.whileStacksMin;
        copy.whileResource = this.whileResource;
        copy.whileResourceMin = this.whileResourceMin;
        copy.whileHpPercent = this.whileHpPercent;
        copy.whileHolderHpPercent = this.whileHolderHpPercent;
        copy.whileSummonCount = this.whileSummonCount;
        copy.capScale = this.capScale;
        copy.capPercent = this.capPercent;
        copy.capPercentFrom = NumberProviders.copyOf(this.capPercentFrom);
        copy.capAmount = this.capAmount;
        copy.capAmountFrom = NumberProviders.copyOf(this.capAmountFrom);
        copy.addToShield = this.addToShield;
        copy.scopeCategory = this.scopeCategory;
        copy.skillId = this.skillId;
        copy.nextUse = this.nextUse;
        copy.stance = this.stance;
        copy.ignoreWeakness = this.ignoreWeakness;
        // The insertion's own rider must survive a copy, or an amending rule drops it silently.
        copy.resistanceDown = this.resistanceDown;
        return copy;
    }


    /**
     * The same, with the value every {@code percent} read is raised by (see {@code MODIFY_RULE}).
     */
    public EffectSpec withPercent(Double delta) {
        EffectSpec copy = copy();
        if (copy.percent != null && delta != null) {
            copy.percent = copy.percent + delta;
        }
        return copy;
    }

    /**
     * The same, with {@code amount_percent} raised by {@code delta} (see {@code MODIFY_RULE}). It is the share a
     * {@code GAIN_RESOURCE} takes of the event ("record 12% of the damage"): 1406's Eidolon 1 raises the recorded value to
     * 150% of itself, which is 0.12 -> 0.18.
     */
    public EffectSpec withAmountPercent(Double delta) {
        EffectSpec copy = copy();
        if (copy.amountPercent != null && delta != null) {
            copy.amountPercent = copy.amountPercent + delta;
        }
        return copy;
    }

    /**
     * The same, with every {@code max_stacks} read raised by {@code delta} (see {@code MODIFY_RULE}).
     */
    public EffectSpec withMaxStacks(int delta) {
        EffectSpec copy = copy();
        if (copy.maxStacks != null) {
            copy.maxStacks = copy.maxStacks + delta;
        }
        return copy;
    }

    /**
     * The same, with the duration every {@code turns} read is raised by (see {@code MODIFY_RULE}).
     */
    public EffectSpec withTurns(Integer delta) {
        EffectSpec copy = copy();
        if (copy.turns != null && delta != null) {
            copy.turns = copy.turns + delta;
        }
        return copy;
    }

    /**
     * A copy whose {@code amount} is raised by {@code delta} ("本次叠加的层数额外 +1 层"). An effect that states no amount
     * at all is left alone: it means one layer, and inventing a number here would change what the rule says.
     *
     * @param delta the extra layers
     * @return the amended copy
     */
    public EffectSpec withAmount(Integer delta) {
        EffectSpec copy = copy();
        if (copy.amount != null && delta != null) {
            copy.amount = copy.amount + delta;
        }
        return copy;
    }


    /**
     * The operation name, e.g. {@code "GAIN_ENERGY"}.
     */
    @SerializedName("op")
    private String op;

    /**
     * Magnitude for numeric ops (energy, resource stacks, damage multiplier, ...).
     */
    @SerializedName("amount")
    private Double amount;
    /**
     * An amount read from an ATTRIBUTE instead of a literal, as in light cone/character 1505
     * Feixiao's talent "绯英获得等同于暴击伤容 <b>50%</b> 的欢愉度". The clause names a SHARE of a panel
     * value, which no literal can carry: a `GAIN_RESOURCE` rule can only add a fixed number, so
     * that sentence has no spelling at all.
     */
    private String amountFromAttr;
    /**
     * The share of {@link #amountFromAttr} to take (0.5 for "50%"). Null means the whole value.
     */
    private Double amountPercent;

    /**
     * An amount that IS a resource's value.
     *
     * <p>1415's time ode -- "长夜月施放战技/终结技后，额外获得 #2 点[亿质]". #2 lives in the memosprite's own row (unreachable later), so it is captured
     * into a resource while the ode is cast and handed over by name here.
     */
    @SerializedName("amount_from_resource")
    private String amountFromResource;

    /**
     * Spend only the OVERFLOW tier (114151's "召唤死龙时会消耗所有溢出[新蕊]").
     *
     * <p>A resource has a normal cap and an overflow above it; "消耗所有溢出" is the part above the cap, which `spendAll` (everything) and a stated `amount` (a
     * flat number) both fail to say.
     */
    @SerializedName("overflow_only")
    private Boolean overflowOnly;

    /**
     * The share of an EVENT's magnitude carried in a resource, in basis points.
     *
     * <p>1415's sky ode -- "提高数值等同于本次治疗数值的 #1%". `amount_percent` is a literal, and #1 runs with level AND lives in a
     * memosprite row that cannot be read later, so it is captured (in basis points) and read back here.
     */
    @SerializedName("amount_percent_from_resource")
    private String amountPercentFromResource;

    /**
     * A share CARRIED IN A RESOURCE, in basis points.
     *
     * <p>1415's odes -- a number that lives in an ode's own row cannot be read later (a memosprite's skill row is unreachable), so it is captured while the ode is cast and
     * read back through this spelling. {@code percent_from_resource: "充能"} means the resource's value over 10000, which is why the capture stores {@code percent: 10000} times the
     * share.
     */
    @SerializedName("percent_from_resource")
    private String percentFromResource;

    /**
     * Whose skill row a {@code skill_param:} / {@code percent_from_skill_param} share is read from, when it is NOT the rule owner's own.
     *
     * <p>1415's odes -- "提高数值等同于本次治疗数值的 #1%" (the value is in slot 19's row; the healing is Hyacine's),
     * the time ode's memosprite boost (value in slot 24; the damage is the memosprite's skill ), and the ocean ode's overflow sentence (value in slot 22; the attack is Hysilens's).
     *
     * <p>Note: It is a FIELD and not part of the spelling on purpose: measured, a cid inside the slot string is refused --
     * {@code Op MODIFY_ATTR scales off skill slot "1415|SKILL", which is not a SkillType}.
     */
    @SerializedName("skill_param_cid")
    private Integer skillParamCid;
    /**
     * Take the amount from the EVENT itself, as in 1505 Feixiao's talent "绯英获得能量时，
     * 将同步获得等值的[好活当赏]". The magnitude a rule reacts to -- energy credited, damage dealt -- is already on the
     * context ({@code TriggerContext.amount}); no op without this flag can spend it, so "as much as it just gained" has no spelling.
     */
    private Boolean amountFromEvent;

    /**
     * Per-effect Eidolon tiers, as in 1505's Eidolon 50%/100% and
     * 1415's second half, the tier-scaled penetration. The rule-level `min_eidolon`
     * can only turn off the whole rule, while here the point is to turn off just one of its effects.
     */
    @SerializedName("min_eidolon")
    private Integer minEidolon;

    /**
     * This effect is <b>not one of the rule's {@code one_of} picks</b>: it runs every time the rule triggers.
     *
     * <p>Reader: 1506 Silver Wolf LV.999's 【头号补给盲盒】 - 「造成 <b>90%</b> 的虚数属性欢愉伤害，由敌方全体均分，<b>并</b>随机触发 1 种效果：
     * 【超超超大剑】…／【爆爆爆炸蛋】…／【怪怪怪味豆】…」 - where the box's own damage is not one of the three that can be picked.
     *
     * <p><b>Why the box is one rule and not two.</b> The sentence gives the box ONE <b>fixed chance</b> that decays after
     * each successful trigger (「触发该效果的初始固定概率为 100%，成功触发后…降低至当前概率的 20%」). Split across two rules, the
     * two halves would roll separately - the damage landing without the pick, or the pick without the damage - and each
     * half would carry a decay of its own. One roll for the whole box needs one rule, and the damage needs a way to stay
     * out of the pool.
     *
     * <p>Note: Stating it on a rule that does not state {@code one_of} says nothing and reads exactly like a forgotten
     * field, so the loader refuses that pair - the same reason "pick one of one" is refused.
     */
    @SerializedName("always")
    private Boolean always;

    /**
     * The stated magnitude is the <b>TOTAL</b>, divided evenly among the units this effect resolves to: 「造成 90% 的虚数属性欢愉伤害，
     * <b>由敌方全体均分</b>」.
     *
     * <p><b>Why it needs its own field.</b> Every other magnitude in this DSL is per victim ("deal X to all enemies" settles X on
     * each). "由敌方全体均分" states one total and distributes it, so with N living victims each settles {@code magnitude /
     * N} - and the total is the same whether the enemy side has one unit or five. Writing the per-victim reading instead
     * multiplies the sentence by N, and N is exactly what a reader cannot see in the JSON.
     *
     * <p>The divisor is the number of <b>living</b> resolved victims (a corpse is not dealt to, so it must not absorb a
     * share that then never lands). An INVULNERABLE victim is counted: its share is simply not settled, the same way a
     * single-target attack on an invulnerable unit deals nothing - the total is not silently redistributed.
     *
     * <p>Reader: 1506 Silver Wolf LV.999's 【头号补给盲盒】, confirmed against the game's own wording rather than guessed;
     * its 【超超超大剑】 then reads {@code scale: "settled_damage_this_event"} - the settled total, which is what "本次总伤害值"
     * means and which the split is what makes equal to the stated 90%.
     */
    @SerializedName("split")
    private Boolean split;

    /**
     * How much of the {@code one_of} pick this effect gets, when the rule states weights: 「有概率触发 1 次…」 where the
     * chance is graded - 「【爆爆爆炸蛋】：恢复战技点（<b>战技点较少时，触发概率提高</b>…较多时降低）；【怪怪怪味豆】：获得笑点（【隐藏分】较少时…）」.
     *
     * <p>Reader: 1506 Silver Wolf LV.999's 【头号补给盲盒】, and the numbers are the game's own: its ability script rolls
     * {@code RandomConfig} over {@code [Item1Chance, Item2Chance, Item3Chance]}, where item 1 is never graded (1), item 2
     * is multiplied by 10 / 0.1 / 0.001 as 战技点 sits at 4 / at its cap, and item 3 by 10 / 0.1 / 0.001 as 隐藏分 sits below
     * 60 / at 120 / at 300.
     *
     * <p>Note: An effect that states no weight counts as {@code 1}, and a rule where NO effect states one keeps the
     * uniform pick it always had - so no shipped rule changes.
     */
    @SerializedName("weight")
    private Double weight;

    /**
     * Threshold additions to {@link #weight}: {@code "<resource>:<threshold>:<delta>"}, added when the resource is
     * <b>at or above</b> the threshold.
     *
     * <p><b>Why a step, and not the existing {@code self_attr_above} scale.</b> That one is the EXCESS over a threshold
     * ({@code percent x (value - threshold)}), i.e. a ramp. The grades here are steps - 10, then 1, then 0.1, then
     * 0.001 - and two steps reproduce a tier: {@code ["战技点:4:-0.9", "战技点:5:-0.099"]} is 1 at 0-3, 0.1 at 4, and
     * 0.001 from 5 up.
     */
    @SerializedName("weight_steps")
    private java.util.List<String> weightSteps;

    /**
     * The state whose holder's values this Elation instance is computed from: 「该次欢愉伤害使用【美学底本】的属性值计算」.
     *
     * <p><b>What is borrowed, and what is not - the author's reading of the formula card.</b> The Elation formula is
     * {@code 欢愉基础值(等级) × (1+欢愉度) × (1+增笑) × [1 + 5×好活/(好活+240)] × 暴击区 × 易伤区 × 减伤区 × 抗性区 × 防御区 × 倍率区}. The
     * UNDERLINED terms - the laugh factor, the six zones and the multiplier - 「各自吃各自的」, i.e. the instance's own;
     * the UN-UNDERLINED ones - the base (the level table's row), 欢愉度 and 增笑 - come from this state's holder. Notice what
     * is NOT in that list: <b>attack power</b>, which the formula does not contain at all. This project first read the
     * sentence as "【美学底本】's ATTACK" and wrote {@code holder_attr:美学底本:ATTACK} - wrong twice over, because the borrowed
     * values are the two boosts and the LEVEL, not an attack.
     *
     * <p>Reader: 1503 Pearl (真珠)'s enhanced-basic rider (60%) and Eidolon 6's (240%), both 「使用【美学底本】的属性值计算」.
     *
     * <p>Note: It requires {@code damage_type: "ELATION"} and {@code scale: "elation_base"} - there is no Elation formula to
     * redirect otherwise, and the base has to be the table's row for the holder's level.
     */
    @SerializedName("elation_from")
    private String elationFrom;

    /**
     * For an Elation instance triggered by another ally: use the higher of that TRIGGERING ATTACKER's Elation degree
     * and the rule OWNER's. Reader: 1502 Yaoguang's talent 「若攻击者欢愉度低于爻光，则该次欢愉伤害使用爻光欢愉度来计算」.
     * Only the Elation-degree factor is redirected; 增笑 and the laugh factor stay with the instance's dealer/source.
     */
    @SerializedName("elation_boost_from_owner_if_higher")
    private Boolean elationBoostFromOwnerIfHigher;

    /**
     * The laugh count THIS instance is folded with, when the text states one: 「固定计入 N 点【好活当赏】」.
     *
     * <p>⭐ Without it the Elation factor comes from the battle's snapshot of 【好活当赏】 (the party pool frozen when the
     * state arrived). With it the instance ignores the pool entirely and uses this number — which is what the sentence says:
     * 「本次造成的欢愉伤害**固定计入 99 点**【好活当赏】」.
     *
     * <p>Readers (12 hits across 10 files, scanned after stripping HTML — see GAPS): 1506's technique box (99), 1513's cast
     * (20), 8009/8010's triggered Elation skill (20). 1502's turn-level variant is a different surface and not this field.
     */
    @SerializedName("counted_laughs")
    private Double countedLaughs;

    /**
     * The laugh count the CAST this effect performs is settled with, when the sentence fixes one:
     * 「使其立即施放 1 次固定计入 20 笑点的欢愉技」.
     *
     * <p>Distinct from {@link #countedLaughs}, which is what ONE INSTANCE folds with ("this instance counts 99"): a
     * commanded cast settles damage out of the <b>skill's own row</b>, so there is no effect of ours to carry the
     * number, and the whole cast - its settlement and every rider firing on its own events - has to fold the same one.
     *
     * <p>Reader evidence before it was built (3 files): 8009's and 8010's ultimates, both 「固定计入 20 笑点」, and
     * 1513's trace. Casts that settle anything but Elation damage REFUSE it at run time rather than fold a number
     * nobody reads.
     */
    @SerializedName("cast_counted_laughs")
    private Integer castCountedLaughs;

    /**
     * {@code CAST_SKILL}: whether the commanded cast is a follow-up attack. The engine marks its normal damaging
     * instances as {@code ADDITIONAL} and announces FOLLOW_UP, without changing the cast category. Reader: 1507's
     * Talent extra Skill 「本次战技视为追加攻击」.
     */
    @SerializedName("as_follow_up")
    private Boolean asFollowUp;

    /**
     * 「至少计入等同于 X 的【好活当赏】」: a FLOOR for the laugh count this instance folds with.
     *
     * <p>{@link #countedLaughs} REPLACES the battle's snapshot with a fixed number (「固定计入 99 点」). This states the
     * opposite: whatever count the instance would fold with anyway - the snapshot, or a declared
     * {@code counted_laughs} - is raised to AT LEAST this much. It is a number provider, so the floor is spelled with
     * the same vocabulary every other magnitude uses ({@code {"type": "energy", "whose": "owner", "relation": "max"}}
     * for 「等同于能量上限」) instead of a new field per source.
     *
     * <p>Reader: 1505 Evanescia (绯英)'s talent 「终结技造成欢愉伤害时至少计入等同于能量上限的【好活当赏】」, on both of her
     * ultimate's Elation riders.
     *
     * <p>Only {@code DAMAGE} and {@code ADD_DAMAGE} fold a laugh count at all, and only into
     * {@code damage_type: ELATION}: stating it on any other op is refused at load, and an instance that settles as
     * anything but Elation refuses it at run time rather than reading a number nobody folds.
     */
    @SerializedName("counted_laughs_at_least")
    private NumberProvider countedLaughsAtLeast;

    /**
     * 「消耗爽点的 #1%」: the amount the last CLOSED 「阿哈时刻」 consumed, as a gain's amount. Only the moment's close knows
     * that number, so the clause cannot read a counter for it. Reader: 1511's ascended 爽点 refund.
     */
    @SerializedName("amount_from_moment_spent")
    private Boolean amountFromMomentSpent;

    /**
     * @return whether this effect's amount is the laugh points the last closed moment consumed
     */
    public Boolean getAmountFromMomentSpent() {
        return amountFromMomentSpent;
    }

    /**
     * How many times THIS effect repeats, written {@code "<counter>:<step>"} - 「每 120 隐藏分 1 个额外回合」 owes THREE extra
     * turns when the counter moves 400 in one event, and a per-event "if over 120, pay one" check silently under-pays.
     *
     * <p>floor(value / step) over the counter's value when the effect runs, and it only COUNTS: spending is a separate op,
     * because her sentence pays two effects per milestone (the extra turn and the charge) while the counter may be consumed
     * once. Absent means once, so every shipped effect is unchanged.
     */
    @SerializedName("per_steps")
    private String perSteps;

    /**
     * A cap on the stairs {@link #perSteps} pays - 「最多 10 层」.
     *
     * <p>Reader: relic 129 (闪耀功勋的魔法少女)'s 4-piece - 「我方每累计获得 5 点笑点，造成的欢愉伤害额外无视 1% 防御，最多 10 层」.
     * Without the cap the stair count would keep paying past the sentence's ceiling.
     */
    @SerializedName("per_steps_cap")
    private Integer perStepsCap;

    /**
     * The milestones a {@code SPEND_STEPS} gives up, written {@code "<counter>:<step>"} - the spelling
     * {@code per_steps} and the {@code steps:} scale already use, so one string means one thing wherever it appears.
     *
     * <p>floor(value / step) * step is taken out of the counter's own store in ONE go. It is a separate field rather than
     * a second reading of {@code per_steps}, because the two answer different questions about the same counter: this op
     * spends, and the counter it spends from is the counter it names - so there is no spelling that could count one
     * counter and consume another.
     */
    @SerializedName("steps")
    private String steps;

    /**
     * Note: from 1505's Eidolon "额外获得等同于本次获得的[好活当赏]50%/100%":
     * it reads <b>the amount the previous effect of this rule actually booked</b> (already truncated by the cap), not the raw event amount.
     * For the raw event amount use {@link #amountFromEvent}.
     */
    private Boolean amountFromPrevious;
    /**
     * A ceiling on a single conversion, as in 1505 Feixiao's "单次通过此方式计算的
     * [好活当赏]不超过 100 点". The clause bounds one conversion, not the resource: "获得一点能量\n     * 就得一点礼包，但一次最多给 100" is two different statements, and only the first has a spelling.
     */
    private Double amountCap;
    /**
     * Settle this {@code DAMAGE} effect as an ORDINARY instance rather than additional damage, as in
     * 1505 Feixiao's technique, "进入战斗后，对敌方全体造成等同于绯英 <b>100%</b> 攻击力的
     * <b>物理属性伤容</b>". The two are not the same thing and the difference is measurable: additional damage is
     * boostable-only-as-additional, does not count as an attack and credits the victim energy only on a kill, while the
     * sentence above describes an ordinary hit.\n
     */
    private Boolean ordinary;

    /**
     * What a {@code HEAL} / {@code SHIELD} amount is a <b>percentage of</b>, instead of a flat number.
     *
     * <p>The game states most heals and shields as a share of somebody's Max HP ("回复等同于 X% 生命上限的生命值"),
     * and the skill-side loader already carries that idea in {@code skill_effects.json}'s {@code scale} field.
     * Two spellings, and the set is closed:
     * <ul>
     *   <li>{@code "target_max_hp"} - a share of the <b>receiving</b> unit's Max HP (relic set 106's 4-piece:
     *       "restores HP equal to 8% of their Max HP");</li>
     *   <li>{@code "owner_max_hp"} - a share of the <b>rule owner's</b> Max HP, i.e. the healer's
     *       ({@code skill_effects.json} spells this one {@code healer_max_hp}).</li>
     * </ul>
     * Stated <b>instead of</b> {@link #amount}, and it requires {@link #percent}: a scale without a magnitude
     * would say "some share of a Max HP", which is not a number.
     *
     * <p>Note: <b>{@code GAIN_ENERGY} names one more</b>: {@code "target_max_energy"} - "恢复等同于 #1% <b>能量
     * 上限</b>的能量" (Sunday's ultimate). It is the same idea as the Max-HP ones (a share of a per-character maximum
     * that the rule cannot know), and it exists because the maximum is per character: Himeko 120 / Sunday 130 / Jade 140,
     * so any flat number would be wrong for every one of them.
     *
     * <p>Note: <b>{@code MODIFY_ATTR} has a third spelling</b>: {@code "self_attr:<ATTRIBUTE>"} - the
     * modifier's value is then <b>derived</b> from one of the <b>rule owner's</b> attributes
     * ({@code "scale": "self_attr:BREAKING_EFFECT"} + {@code percent} + optional {@code amount}), i.e.
     * "提高数值等同于大丽花 <b>#1% 的击破特攻 + #3%</b>". It is the same prefix the condition DSL uses for "my
     * own attribute" ({@code SelectorPrefix.SELF_ATTR_PREFIX}), deliberately: one reads it as a threshold, the other
     * as a magnitude, and both mean the rule owner. Two things follow from "the number was computed":
     * <ul>
     *   <li>the result is an <b>absolute</b> value in the target attribute's own units - even on a base
     *       attribute, where a literal {@code percent} would otherwise mean "a share of the target's base";</li>
     *   <li>it is computed once, when the rule fires, and then frozen inside an ordinary modifier (the engine's
     *       existing snapshot convention, §24.5), which is why {@link #amount} is the flat <b>addend</b> here and
     *       not a second magnitude.</li>
     * </ul>
     * An {@code amount} on {@code MODIFY_ATTR} <b>without</b> a scale is refused rather than ignored.
     */
    @SerializedName("scale")
    private String scale;

    /**
     * Attribute name for {@code MODIFY_ATTR}, matching {@code AttributeType} (e.g. {@code "ATTACK"}).
     *
     * <p>For {@code COMMAND_SUMMON} it names the attribute the commanded attack scales off <b>on the
     * summon</b> ({@code "HEALTH"} = "等同于忆灵 X% 生命上限"), which is the same question
     * {@code MODIFY_ATTR} asks of the unit it modifies: "which attribute is in play here". The multiplier
     * itself comes from the named {@code skill}'s parameter row, not from this file.
     */
    @SerializedName("attribute")
    private String attribute;

    /**
     * A percentage argument: the modifier for {@code MODIFY_ATTR} (0.5 = +50%), or the fraction for
     * {@code ADVANCE} (0.5 = skip half of the target's remaining time to act, matching
     * {@code Queue.advanceActionByPercent}, which requires 0.0-1.0).
     */
    @SerializedName("percent")
    private Double percent;
    /**
     * The control's <b>one-off action delay</b>, as a share of the target's action period ({@code 0.12} = "action delayed
     * by 12%").
     *
     * <p>Why it belongs to the effect rather than to {@code Constant.CONTROL_EFFECTS}: that table's delay is the BREAK
     * path's ({@code IMPRISON_EXTRA_DELAY} is a guess, TODO data), while a skill's own imprisonment states its own number -
     * 1004's CURRENT Ultimate says 12% and the old version said 40%. Without a per-application spelling the skill could
     * attach the state and the slow but never push the bar at all, which is what it did before this field existed.
     */
    @SerializedName("delay_percent")
    private Double delayPercent;

    /**
     * A <b>ratio attribute's</b> magnitude, spelled with the unit it means: {@code 5} = +500%, {@code 0.1} = +10%.
     *
     * <p>Only {@code MODIFY_ATTR}, and only when the target attribute is a ratio
     * ({@link com.laosun.aluminium.enums.AttributeType#isPercent} is true). It is numerically the same convention as
     * {@code percent}; the separate name exists so a file can say "this is a ratio" instead of leaving the reader to
     * infer it from the attribute.
     *
     * <p>Exactly one of {@code ratio} / {@code percent} / {@code value} may be stated. A flat attribute
     * ({@code ATTACK}, {@code SPEED}, ...) refuses {@code ratio} at load time - "raise ATTACK by 5 ratio" is not a
     * sentence the engine can read.
     */
    @SerializedName("ratio")
    private Double ratio;

    /**
     * A counter this modifier's magnitude is multiplied by: "每层[当品]额外使翡翠的攻击力
     * 提高0.50%" is a SHARE of the base per layer. Read from the effect's TARGET.
     */
    @SerializedName("per_stack")
    private String perStack;

    /**
     * The most layers {@link #perStack} may count: "每层 X%，该效果最多叠加 5 层" caps the MULTIPLIER, not the counter (the
     * counter itself may hold more). Reader: 1009 Asta's per-charge ATK aura, whose stacks can exceed 5 while the aura stops
     * at five of them.
     */
    @SerializedName("per_stack_cap")
    private Integer perStackCap;

    /*
     * Which <b>kind</b> of incoming damage this modifier is about, or {@code null} for "all damage".
     *
     * <p>"[酩酊]使目标受到的<b>击破伤害</b>提高 12.00%" (1301 Gallagher's talent) names one of the kinds the engine settles,
     * and the trap it has to avoid is on the other side of the same word: {@code BREAKING_EFFECT} is "how hard <b>I</b> break",
     * this is "how hard break damage hurts <b>me</b>". Spell it with {@code DamageType}'s own names; a typo is refused loudly.
     */
    /**
     * A derived <b>ceiling</b> on this effect's magnitude: {@code cap_scale} + {@code cap_percent}.
     *
     * <p>"受到等同于自身 24.00% 生命上限的…持续伤害，<b>最多不超过卢卡攻击力的 338%</b>" (1111 Luka's Skill) is a
     * {@code min_of_two}: the magnitude is the smaller of two derived values. Spell it as the primary value plus a ceiling --
     * {@code scale}/{@code percent} for the first, {@code cap_scale}/{@code cap_percent} for the second -- and the engine takes
     * the minimum.
     *
     * <p>Note: Only {@code APPLY_DOT} reads these today, and every other op <b>refuses</b> them rather than ignoring them: a field
     * that is silently dropped is the class of mistake this project keeps closing.
     */
    @SerializedName("cap_scale")
    private String capScale;

    /**
     * The ceiling's share, used with {@link #capScale} (both are required together).
     */
    @SerializedName("cap_percent")
    private Double capPercent;

    /**
     * A level-scoped or otherwise derived spelling of {@link #capPercent}, for a ceiling that follows the skill
     * row rather than a frozen number. Reader: 1414's shield cap is three times the CURRENT Skill row's shield
     * (20% ATK + 400 at Lv10; 21.2% + 445 at Lv12).
     */
    @SerializedName("cap_percent_from")
    private NumberProvider capPercentFrom;

    /**
     * A <b>constant</b> ceiling on this effect's magnitude: {@code cap_amount}.
     *
     * <p>{@code cap_scale}+{@code cap_percent} state a ceiling DERIVED from another value; "最多使造成的伤害提高 #4%" states a
     * plain number, and no scale spelling is a constant. Three cones need it (21039, 21034, 23018).
     */
    @SerializedName("cap_amount")
    private Double capAmount;

    /**
     * The provider spelling of {@link #capAmount}; see {@link #capPercentFrom}.
     */
    @SerializedName("cap_amount_from")
    private NumberProvider capAmountFrom;

    /**
     * Whether this shield <b>adds to the one already standing</b> instead of replacing it («护盾量可以叠加», 1414 Dan Heng •
     * Permansor Terrae (丹恒•腾荒)), with the {@code cap_*} fields bounding the total.
     *
     * <p><b>Why explicit.</b> {@code ShieldState} says it in one line: "a shield overwrites rather than stacks". That is the
     * default for every other shield in the corpus, so the exception is stated by the one sentence that asks for it.
     */
    @SerializedName("add_to_shield")
    private Boolean addToShield;

    /**
     * A skill <b>loader key</b> for a skill, used by {@code REPLACE_SKILL}.
     *
     * <p>Note: <b>The key is a SLOT, not a data row</b>: {@code data/skills.json} nests
     * {@code Map<cid, Map<key, Skill>>} with keys 1,2,3,4,6,,8 - slot 8 is the enhanced basic attack
     * (1301[酒花奔涌], 1111[直冲碎天拳]). A DATA ROW id loads nothing, which installs a no-op skill
     * that still passes every identity assertion; {@code EnhancedSkillDataProbeTest} guards both sides.
     * Note: The data row's last digit happens to equal the slot (130108 to 8) - a coincidence of the data, not a rule.
     */
    @SerializedName("skill_id")
    private Integer skillId;

    /**
     * {@code WAIVE_SKILL_COST} with this flag waives only the next cast of that data slot. The waiver is consumed
     * when the skill-point policy settles the cast, so it is spent even when the pool is full. Reader: 1306 Sparkle's
     * enhanced trace Artificial Flower (the next Skill costs no Skill Point).
     */
    @SerializedName("next_use")
    private Boolean nextUse;

    /**
     * {@code REPLACE_SKILL} with {@code "remove": true} takes the swap off the named slot instead of installing one,
     * putting back whatever was there before. Reader: 1111 Luka's 「当持有的【斗志】大于等于 2 层时，普攻强化为…」 - the
     * sentence also says what happens <b>below</b> two layers (the ordinary attack is back), and a swap that can only be
     * installed would keep the enhanced row forever, which is a wrong number with no symptom. The condition is the rule's
     * own ({@code when}), so content states it once per direction rather than inventing a second op.
     */
    @SerializedName("remove")
    private Boolean remove;

    /**
     * {@code REGISTER_HEAL_BONUS} with this flag makes {@code percent} a ceiling scaled by how hurt the recipient is:
     * {@code percent * (1 - hp%)}. Reader: 1217 Eidolon 4 - "the lower the target current HP, the more healing, up to 80%".
     */
    @SerializedName("scale_by_missing_hp")
    private Boolean scaleByMissingHp;

    /**
     * A modifier that lives only <b>while the rule owner holds this state</b>: 1217 Eidolon 1s "while Huohuo has Divine
     * Provision, all allies gain 12% SPEED". The buff is dropped when the state leaves (AbstractBuff.gateBroken), so the
     * word "while" is answered instead of approximated with a turn count.
     */
    @SerializedName("while_state")
    private String whileState;

    /**
     * A modifier that lives only <b>while the rule owner's counter is at least this many layers</b>:
     * 「天赋的蓄能层数大于等于 2 时，艾丝妲的能量恢复效率提高 15%」 (1009 Asta's Eidolon 4).
     *
     * <p>The sibling of {@link #whileState} for a threshold on a counter: `per_stack` scales CONTINUOUSLY, so it can express
     * "each layer gives 15%" but not "two layers or more give a flat 15%". The pair is read together — {@code while_stacks} without
     * {@code while_stacks_min} is refused at load time.
     */
    @SerializedName("while_stacks")
    private String whileStacks;

    @SerializedName("while_stacks_min")
    private Integer whileStacksMin;

    /**
     * 「当前生命值百分比大于等于 80% 时…」 — a LIVE gate on the owner HP bar (1209 Eidolon 4). The third gate of this
     * family, beside {@code while_state} and {@code while_stacks}: HP changes on almost every event, so the question is
     * asked at every turn boundary instead of once.
     */
    @SerializedName("while_hp_percent")
    private Double whileHpPercent;

    /**
     * 「充能大于等于 **7** 点时…造成的伤害提高 80%」 (1224 March 7th (三月七)'s talent): a LIVE gate on the owner's
     * <b>resource</b> value.
     *
     * <p><b>Why a resource needs its own gate.</b> {@code while_stacks} asks a counter that lives on the buff manager; a
     * resource lives on {@code ResourceManager} and may be any integer (a charge tally, a recorded value). The sentence's
     * own shape says the modifier ends when the tally drops below the threshold, which is exactly this gate.
     *
     * <p>⚠ Only {@code MODIFY_ATTR} attaches it today (the same asymmetry the other live gates have).
     */
    @SerializedName("while_resource")
    private String whileResource;

    /**
     * The least resource value that keeps the modifier alive ({@code null} = 1).
     */
    @SerializedName("while_resource_min")
    private Integer whileResourceMin;

    /**
     * 「为当前生命值百分比 **≤50%** 的我方目标提供治疗时」 (1110 Lynx (玲可) 星魂 1): the gate asks about the unit the modifier sits
     * on, not the rule owner - the sibling of {@code while_holder_state} for a HP bar.
     */
    @SerializedName("while_holder_hp_percent")
    private Double whileHolderHpPercent;

    /**
     * 「【浮元】**在场时**，使敌方全体全属性抗性降低 20%」 (1222 Lingsha (灵砂) 星魂 6): a LIVE gate on how many <b>living
     * summons the rule owner has on the field</b>.
     *
     * <p><b>Why it is its own field.</b> The other four gates ask about the owner's or the holder's <i>state</i>, <i>counter</i>
     * or <i>HP bar</i>; none of them can say "an entity of mine is on the field". The state/counter routes cannot stand in either:
     * a state stamped on summon is a second copy of the field fact, and a counter cannot be read on the enemies the modifier
     * sits on. Its value is the least number of living summons that keeps the modifier alive ({@code 1} for 「在场时」).
     *
     * <p>⚠ Only {@code MODIFY_ATTR} attaches it today (the same asymmetry {@code while_hp_percent} already has).
     */
    @SerializedName("while_summon_count")
    private Integer whileSummonCount;

    /**
     * A modifier that lives only <b>while the unit CARRYING it</b> holds this state: 「【揭露】状态下，敌方目标受到的伤害提高 25%」
     * (1307's Ultimate). The mirror of {@link #whileState}, which asks the RULE OWNER - the difference matters when the condition
     * and the modifier sit on the same unit rather than on the caster.
     */
    @SerializedName("while_holder_state")
    private String whileHolderState;

    /**
     * The state names the buff this effect creates <b>also answers to</b>: 「处于【奥迹】状态时，<i>也会</i>被视为陷入了风化
     * 状态」 (1307 Black Swan (黑天鹅)), read by {@code has_state} / {@code any_enemy has_state} / every other question
     * about a state.
     *
     * <p><b>Why an alias instead of a second buff.</b> 「被视为同时陷入了风化、裂伤、灼烧、触电状态」 is a statement about
     * <i>questions</i>, not about damage: applying four DOTs would tick four times a turn, which the sentence does not
     * say. The alias is stamped onto the created buff ({@link com.laosun.aluminium.buff.AbstractBuff#countsAs()}), so it
     * lasts exactly as long as that buff does.
     *
     * <p>⚠ Only the ops that create a <b>named</b> buff can state it - {@code APPLY_BUFF} (a state) and
     * {@code ADD_STACK} (a counter, whose name already answers {@code has_state}); anything else would be accepted and
     * never read.
     */
    @SerializedName("counts_as")
    private java.util.List<String> countsAs;

    /**
     * A state the holder must <b>also</b> carry for {@link #countsAs} to answer, or {@code null} for "always":
     * 1307's 终结技 says the four names hold of 【奥迹】 targets <i>while 揭露 is on them</i>, so a blanket grant to every
     * 揭露 target would be a wrong answer with no symptom.
     */
    @SerializedName("counts_as_requires")
    private String countsAsRequires;

    /**
     * The cast category of the instance a DAMAGE effect produces, spelled as {@code SkillCategory}.
     *
     * <p>1415's ode of passage, "缇宝施放追加攻击触发…时" -- the follow-up half has to be stated somewhere, and
     * `applyAdditionalDamage` fires `FOLLOW_UP` without one.
     */
    @SerializedName("cast_category")
    private String castCategory;

    @SerializedName("damage_type")
    private String damageType;

    /**
     * The lower enemy-count bound of 「场上敌方目标数量等于 3 或以上/2/1 名时」 (1401 Eidolon 6) - a window read AT THE
     * MOMENT the skill row is priced, so the tier follows the battlefield instead of freezing at battle start.
     *
     * <p>Only {@code RAISE_SKILL_MULTIPLIER} reads it; both bounds are optional and absent means "no bound".
     */
    @SerializedName("min_enemies")
    private Integer minEnemies;

    /**
     * The upper enemy-count bound; see {@link #minEnemies}.
     */
    @SerializedName("max_enemies")
    private Integer maxEnemies;

    /**
     * The counter that banks the layers the main counter could not take: 「雪衣会**累计溢出的【恶报】层数**，最多累计 6 层」
     * (1214 雪衣's trace 伺观中枢). Absent = the excess is dropped, which is what every other {@code ADD_STACK} does.
     *
     * <p>Why a field on {@code ADD_STACK} rather than an op: the overflow happens INSIDE the per-layer grant loop, at the
     * moment the counter is full (and after the roll), so a second op could not see it without replaying the accounting.
     */
    @SerializedName("overflow_to")
    private String overflowTo;

    /**
     * The ceiling of the bank named by {@link #overflowTo}; absent = no ceiling.
     */
    @SerializedName("overflow_max")
    private Integer overflowMax;

    /**
     * The one ELEMENT a damage-taken zone is about, e.g. "increases the Fire DMG the target takes".
     *
     * <p>⚠ A field of its own, NOT {@code element}: that one is what {@code DAMAGE}, {@code APPLY_DOT} and
     * {@code APPLY_CONTROL} read for the element of the thing they produce, and a zone's scope is a different fact. Reading the
     * same field for both meanings would make one of them wrong the first time a rule needed the other.
     *
     * <p>Read by {@code MODIFY_DAMAGE_TAKEN} only. {@code null} -- the state of every rule written before it -- means the zone
     * applies to every element, exactly as before.
     */
    @SerializedName("scope_element")
    private String scopeElement;

    /**
     * For a damage-taken zone: whether only the damage <b>caused by the rule's owner</b> is affected, e.g. 「受到装备者造成的
     * 击破伤害提高 24%」 (light cone 23025).
     *
     * <p>⚠ A scope of its own, like {@code scope_element}: the sentence narrows by <b>who dealt it</b>, which neither the
     * damage type nor the element can say. Read by {@code MODIFY_DAMAGE_TAKEN} only, and only on the zone arm (an
     * instance share already knows whose instance it is). {@code null} -- every rule written before it -- means any
     * attacker, exactly as before.
     */
    @SerializedName("from_self")
    private Boolean fromSelf;

    /**
     * For a damage-taken zone: the one CAST CATEGORY it applies to, e.g. 「受到的**终结技**伤害提高 8%」 (1308 Acheron (黄泉)
     * Eidolon 4) -- a scope of its own beside {@code scope_element}, because "which cast produced the hit" is neither the hit's
     * element nor its damage type.
     *
     * <p>Read by {@code MODIFY_DAMAGE_TAKEN} only; {@code null} means every category, as before.
     */
    @SerializedName("scope_category")
    private String scopeCategory;

    /**
     * Duration in turns, where the op needs one.
     *
     * <p>For {@code MODIFY_ATTR} this is <b>exactly one of</b> this field and {@link #permanent}: a
     * modifier either lasts N of the owner's turns or lasts until the battle ends ("for the rest of the
     * battle"), and the interpreter rejects a rule that states neither or both.
     */
    @SerializedName("turns")
    private Integer turns;

    /**
     * For {@code MODIFY_ATTR}: whether the modifier lasts <b>until the battle ends</b> rather than for a
     * number of turns.
     *
     * <p>Spelled as a flag on purpose. The alternative - a large {@code turns} value - would be a magic
     * number that the engine still counts down once per turn, so "unbounded" would only mean "longer
     * than the battle probably lasts". The buff is instead never ticked at all
     * ({@code AbstractBuff.isPermanent()}), which is what makes the duration exact.
     *
     * <p>Absent/{@code false} means "use {@link #turns}"; there is no default duration.
     */
    @SerializedName("permanent")
    private Boolean permanent;

    /**
     * For {@code MODIFY_ATTR}: how many copies of the modifier may <b>accumulate</b> ("this effect can
     * stack up to #N time(s)").
     *
     * <p>Absent or {@code 1} keeps the engine's historical replace-on-same-kind rule - re-applying the
     * same attribute modifier refreshes it instead of adding a second one
     * ({@code BuffManagerTest.sameKindBuffRefreshesInsteadOfStacking}). Above 1 the modifier becomes a
     * stack: every application adds another instance until the cap is reached, further applications
     * change nothing, and each stack is removable on its own
     * ({@code BuffManager.addStackable}).
     *
     * <p>{@code "stacks"} is accepted as an alias, because the game text says "stacking up to #N
     * time(s)" and an author writing the rule reads that word first.
     */
    @SerializedName("max_stacks")
    private Integer maxStacks;

    /**
     * "has no upper limit": the counter may hold any number of layers. Without it an {@code ADD_STACK} that states no
     * {@code max_stacks} holds exactly ONE layer - which is right for a marker and wrong for a resource-like counter whose
     * sentence never gives a ceiling (reader: 1308's 集真赤, whose stacks are capped by nothing at all).
     */
    @SerializedName("unbounded_stacks")
    private Boolean unboundedStacks;

    /**
     * For {@code ADD_STACK}: after a successful application, multiply the stated base chance by this factor and try
     * again; stop at the first failed roll (or after {@code 99} attempts). Reader: 1307 Black Swan's Technique
     * 「有150%的基础概率使敌方每个单体目标陷入1层【奥迹】…每次使目标陷入【奥迹】的基础概率等同于上一次成功…的50%」.
     *
     * <p>Absent = one roll per application, the old behaviour. The factor must lie strictly between 0 and 1; the
     * base chance itself is the effect's own {@link #baseChance} / {@link #baseChanceFromSkillParam}.
     */
    @SerializedName("repeat_until_fail")
    private Double repeatUntilFail;

    /**
     * Apply this modifier to the damage instance being settled instead of attaching a buff.
     *
     * <p>Only meaningful on {@code DEALING_DAMAGE}, the one event carrying a {@code Damage}. Opt-in on purpose: seven
     * shipped rules already use {@code MODIFY_ATTR} on that event and must keep attaching buffs.
     */
    @SerializedName("instance")
    private Boolean instance;

    /**
     * Alias of {@link #maxStacks}, from the wording of the effect text ("stacking up to N time(s)").
     * Stating both is rejected at load time rather than silently picking one.
     */
    @SerializedName("stacks")
    private Integer stacks;

    /**
     * "将笑点计入该状态": apply this state as a <b>stackable</b> one (1505's [好活当赏]).
     *
     * <p>A plain state REFRESHES when re-applied (its identity is its name, deliberately), so a count cannot ride on it;
     * this flag selects {@link com.laosun.aluminium.buff.StackableStateBuff}, whose instances accumulate and are
     * counted by name, while still being the `StateBuff` that announces its own end.
     */
    @SerializedName("stackable")
    private Boolean stackable;

    /**
     * {@code "coexist": true} -- this effect must not evict another effect of the same kind (1408's
     * trace "进入战斗或变身结束时攻击力提高 50%", which is in effect together with her transformation's +80%).
     */
    @SerializedName("coexist")
    private Boolean coexist;

    /**
     * `per_stack` resolved at READ time instead of when the modifier is attached.
     *
     * <p>"艾丝妲每拥有 1 层蓄能，会使我方全体攻击力提高 14.00%，最多 5 层": a sustained aura whose number has to follow the count.
     * A snapshot is right only at the instant it is taken, and re-attaching on every change would stack the buff
     * itself. Only the ctx-free forms of `per_stack` may be live, and the loader refuses the others rather than
     * silently keeping a snapshot.
     */
    @SerializedName("per_stack_live")
    private Boolean perStackLive;

    /**
     * Resource id for {@code GAIN_RESOURCE} / {@code SPEND_RESOURCE} / {@code ABSORB_DAMAGE} (e.g.
     * {@code "tribbie_charge"}).
     */
    @SerializedName("resource")
    private String resource;

    /**
     * Candidate resource ids for {@code GAIN_RANDOM_RESOURCE}: every draw picks one option uniformly.
     */
    @SerializedName("resource_options")
    private List<String> resourceOptions;

    /**
     * When true, {@code GAIN_RANDOM_RESOURCE} picks ONE option and gives all {@code amount} to it (same-suit draw).
     */
    @SerializedName("same_option")
    private Boolean sameOption;

    /**
     * Choices for {@code APPLY_RANDOM_DOT}: one is picked uniformly, preferring the holder's absent DoTs.
     */
    @SerializedName("dot_options")
    private List<DotOption> dotOptions;

    /**
     * For {@code APPLY_RANDOM_DOT}: with at least this Eidolon rank, apply a second copy of the chosen DoT.
     */
    @SerializedName("extra_copy_from_eidolon")
    private Integer extraCopyFromEidolon;

    /**
     * For {@code ABSORB_DAMAGE}: how much damage <b>one point</b> of {@link #resource} is worth.
     *
     * <p>1503 Pearl (真珠)'s talent is the reader: 「每点【好活当赏】等同于 #5 点抵御值」, #5 = 200. This is the exchange
     * rate between a counter of whole points and a damage amount, and it is what makes the spend computable: the
     * points a hit needs are {@code amount / unit_amount}.
     */
    @SerializedName("unit_amount")
    private Double unitAmount;

    /**
     * For a {@code self_attr_above:<ATTRIBUTE>:<threshold>} scale: the largest excess that may be counted.
     *
     * <p>Reader: 1506 Silver Wolf LV.999's trace - 「速度大于等于 160 时，使自身欢愉度提高 50%，之后每超过 1 点速度使自身欢愉度提高
     * 2%，<b>最多计入 100 点</b>超出的速度」. The sentence has a BASE share (50%, a separate flat effect), a per-point
     * share (2%) and a CEILING ON THE POINTS (100) - and the ceiling is the part no spelling could state, so the whole
     * clause could not be written without either dropping the bound (a silent wrong number at high Speed, 280% instead of
     * 200% at Speed 300) or approximating it.
     *
     * <p>Note: It bounds the POINTS, not the resulting share, and those are the same thing here because the share is the
     * points times a positive constant. Stating it on the points is what the document states, so a reader can check the
     * field against the sentence.
     */
    @SerializedName("max_points")
    private Double maxPoints;
    /**
     * For {@code GAIN_RESOURCE}: raise the counter to its declared maximum, however much it is short.
     *
     * <p>Reader: 1503 Pearl (真珠)'s 充能 - 「【深度学习】具有 3 点充能」. The counter IS the state's duration, so re-entering
     * the state has to put it back to the FULL three, not add three to whatever is left: a unit that used one charge and
     * then re-entered would otherwise be handed four, and the state would outlast the document by a turn.
     *
     * <p>Note: The sibling of {@code RAISE_ENERGY_TO}, which does the same for the energy bar. {@link #amount} still
     * bounds how much may be credited in one go (it is the cap on what "full" reaches), so the two can be stated
     * together when the ceiling is not the resource's own max.
     */
    @SerializedName("to_max")
    private Boolean toMax;

    /*
     * For {@code RAISE_RESOURCE_CAP}: widen the resource's OVERFLOW to <b>no limit at all</b>, instead of by a count.
     *
     * <p>Reader: 1408 Phainon (白厄)'s Eidolon 6 - 「【火种】的可溢出点数<b>不再拥有上限</b>」. The declaration states one
     * allowance ({@code "overflow": 3}), so the sentence has to remove it, and a count cannot state "removed": any number
     * written there is a cap the document denies, and the one number that would work in practice
     * ({@code Integer.MAX_VALUE - 3}) would overflow the allowance itself on the way in
     * ({@code getMaxOverflow() + raise} in {@code TriggerInterpreter.raiseResourceCap}).
     *
     * <p>Note: "No limit" here means <b>the largest cap the engine can hold</b>, which is the same convention the file
     * already uses for a resource the data gives no ceiling for ({@code characters/1408.json}'s 【毁伤】 declares
     * {@code "max": 2147483647} and says so). {@code Resource.absoluteMax()} saturates, so the value still cannot leave
     * {@code [0, max + overflow]}.
     */
    /**
     * For {@code GAIN_ENERGY}: restore the amount <b>as stated</b>, without the energy-regeneration rate.
     *
     * <p>The game says 「固定恢复 #2 点能量」 for exactly this - the number is not a base that the wearer's rate scales.
     * The model already had both kinds ({@code EnergyGain.normal} vs {@code EnergyGain.fixed}), but the rule vocabulary could
     * only reach the first one, so a "fixed" clause silently gained the rate on top (measured: +10 came out as +15 at a
     * 50% rate).
     *
     * <p>Reader: light cone 23055 「为装备者固定恢复 #2 点能量」; 1014 Saber (Saber)'s talent 「每消耗1点... 固定恢复 #5 点」.
     */
    @SerializedName("fixed")
    private Boolean fixed;

    @SerializedName("unbounded")
    private Boolean unbounded;

    /**
     * Whether the instance this effect settles takes <b>no damage boosts</b> - 「该伤害不受加成影响」 (light cone 23013's rider).
     *
     * <p>The sentence names a damage that is a share of a recorded number and explicitly exempts it from every boost, so the
     * instance must skip the boost zone rather than be multiplied twice.
     */
    @SerializedName("unboosted")
    private Boolean unboosted;

    /**
     * Whether the instance is a <b>joint attack</b> (连携攻击): multiple units attack in one action, as 1402 Aglaea
     * and the Garmentmaker do with 「孤锋千吻」. The game tags those instances {@code DamageTag 3:40}; the rule
     * {@code damage_is_joint_attack} reads this flag. Only the DAMAGE op sets it; the data-driven half of the
     * enhanced basic is recognised by its skill key instead.
     */
    @SerializedName("joint_attack")
    private Boolean jointAttack;

    /**
     * For {@code ADD_DAMAGE}: whether the amount is added <b>after every zone</b> instead of into the base layer.
     *
     * <p>Absent/false keeps the historical reading - 「伤害<b>值</b>提高，提高数值等同于…」 enters the base, so it crits and is
     * boosted like the skill multiplier ({@code Damage.addFlat}). {@code true} is the other sentence the corpus states:
     * 「终结技对指定敌方单体造成的**伤害额外提高**，提高数值等同于刃 150% 本场战斗中累计的已损失生命值」 (1205 Blade (刃)'s
     * Eidolon 1), where the raise is a number of its own added to the settled damage - it must not crit and must not be
     * multiplied by the DMG boost, defence or resistance zones ({@code Damage.addSettledFlat}).
     *
     * <p>Note: Read by {@code TriggerEffects.addDamageFlat} only; stating it on any other op would be silently ignored, so
     * {@code TriggerValidator} refuses it there.
     */
    @SerializedName("after_zones")
    private Boolean afterZones;

    /**
     * For {@code GAIN_RESOURCE}: how much may be gained <b>within one round</b>, across every gain of this resource by
     * this rule's owner.
     *
     * <p>1503 Pearl (真珠)'s trace is the reader: 「我方目标回合开始时，真珠获得 5 点【好活当赏】，最多获得 50 点
     * 【好活当赏】，真珠回合开始时重置可获得【好活当赏】数量」 - a per-ROUND allowance, not a cap on the counter itself
     * (the counter's own cap is 50 and lives in its declaration). The allowance is reset by
     * {@code RESET_RESOURCE_CAP}, which the document pairs with the owner's own turn starting.
     *
     * <p>Note: Distinct from {@link #amountCap}, which bounds ONE conversion. A per-round allowance bounds the sum of
     * many small conversions - five points per ally turn, up to fifty.
     */
    @SerializedName("max_per_round")
    private Double maxPerRound;

    /**
     * For {@code ABSORB_DAMAGE}: <b>whose</b> counter pays for the blocked damage, as a target selector.
     *
     * <p>Defaults to the rule's owner, which is the documented shape - the counter belongs to Pearl while the units
     * being protected are her allies (「真珠可消耗抵御值<b>为我方目标</b>抵挡」). Stated explicitly when the payer is
     * somebody else.
     */
    @SerializedName("payer")
    private String payer;

    /**
     * For {@code MODIFY_ATTR} / {@code APPLY_BUFF} / {@code MODIFY_DAMAGE_TAKEN}: the buff ends when its
     * <b>owner does something</b>, instead of after a number of turns ("持续到施放首次攻击后结束").
     *
     * <p><b>Why a lifetime and not a turn count.</b> The texts that need this say things like "for the
     * next attack" / "the next Skill" / "until after the wearer's first attack" - none of which is a
     * number of turns. Writing them as {@code turns: 1} would expire the buff on the wrong turn boundary
     * (and keep it through a turn in which nothing was attacked), and writing them as
     * {@code permanent: true} would leave it up for the rest of the battle: a wrong number with nothing
     * to see. So the lifetime names the <b>event</b> that ends it, and the set is closed:
     * <ul>
     *   <li>{@code "next_attack"} - after the owner finishes an attack that landed (basic attack, Skill or
     *       Ultimate; relic set 305's "持续到施放首次攻击后结束" and set 10's "for the next attack"). A
     *       <b>summon's</b> attack ends a buff on the <b>summon</b> the same way (a memosprite), and it does not
     *       end its summoner's: the notification asks {@code attacker == owner};</li>
     *   <li>{@code "next_skill"} - after the owner casts a Skill (set 122's "the next Skill");</li>
     *   <li>{@code "next_skill:<slot>"} - after the owner casts the row in that <b>data slot</b> (「下一次强化普攻」,
     *       1224 Eidolon 6: slot 8 is the enhanced basic). It exists because the two neighbours are both wrong there:
     *       {@code next_attack} also ends on a Skill, and {@code next_skill} also ends on any Skill - only the slot can
     *       say "that one row". The number is what a cast reports as {@code from_skill_id};</li>
     *   <li>{@code "next_ultimate"} - after the owner casts an Ultimate.</li>
     * </ul>
     *
     * <p><b>Several events may be named at once</b> - a list, and the buff ends at the <b>first</b> of them. The
     * game states durations as disjunctions ("持续至装备者下次施放<b>普攻或战技</b>后", relic set 12), and naming
     * only one of the two would be a wrong duration with nothing to see; two separate buffs would instead
     * <b>replace each other</b> (same kind, same target) and leave only the last one up. {@code "until"} is
     * therefore either one name or a list of them, and the set of names stays closed:
     * {@code ["until": "next_attack"]} and {@code ["until": ["next_attack", "next_skill"]]} are both a single
     * duration, not a fallback chain.
     *
     * <p>Note: Exactly one of {@code turns} / {@code permanent} / {@code until} may be stated; the interpreter
     * refuses two rather than picking one. Note: An attack that <b>hits nothing</b> does not consume it either: the
     * engine announces an attack only once a target has been hit. Note: A <b>follow-up attack does not consume</b>
     * it: derived hits (additional damage, true damage, DOT, break) are deliberately kept out of the
     * attack-level notification, which is what stops "additional damage kills to additional damage" from
     * recursing - registered rather than worked around.
     *
     * <p>Note: The event that <b>created</b> the buff does not consume it: the engine settles the landed attack
     * ({@code Battle.fireAfterAttack}) and the buff-level cast notification before it delivers the cast trigger
     * events that can create the buff, so "施放普攻后…持续至下次施放普攻后" lasts for a whole turn rather than
     * being granted and immediately taken away.
     */
    @SerializedName("until")
    @JsonAdapter(UntilNames.class)
    private List<String> until;

    /**
     * Reads {@code "until"} written either as one lifetime name or as a list of them.
     *
     * <p>Two shapes for one field, because both are natural to write and neither is wrong: a rule with a single
     * ending event says {@code "until": "next_attack"}, while a rule whose text is a disjunction says
     * {@code "until": ["next_attack", "next_skill"]}. Leaving the field a {@code String} would make the second
     * shape a parse failure of the whole file; a {@code String} that the interpreter split on commas would make
     * a typo ({@code "next_attak"}) into two lifetimes or none.
     *
     * <p>A {@link JsonDeserializer} rather than a {@code TypeAdapter}, because only reading has to bend - nothing
     * writes these files back.
     */
    static class UntilNames implements JsonDeserializer<List<String>> {
        @Override
        public List<String> deserialize(JsonElement json, Type type, JsonDeserializationContext context) {
            if (json == null || json.isJsonNull()) {
                return null;
            }
            if (json.isJsonPrimitive()) {
                return List.of(json.getAsString());
            }
            if (json.isJsonArray()) {
                List<String> names = new ArrayList<>();
                for (JsonElement element : json.getAsJsonArray()) {
                    if (!element.isJsonPrimitive()) {
                        throw new JsonParseException(
                                "\"until\" must name lifetimes, but one entry is " + element);
                    }
                    names.add(element.getAsString());
                }
                return names;
            }
            throw new JsonParseException("\"until\" must be a lifetime name or a list of them, e.g. "
                    + "\"next_attack\" or [\"next_attack\", \"next_skill\"], but is " + json);
        }
    }

    /**
     * Buff kind for {@code APPLY_BUFF}.
     */
    @SerializedName("buff")
    private String buff;

    /**
     * What the state this effect applies <b>suppresses</b> while it is on the holder - the engine's own vocabulary
     * ({@code advance_to_others}), validated at load.
     *
     * <p>Reader: 1512's ultimate, 「…且<b>无法使其他友方目标获得行动提前效果</b>，持续 2 回合」. A suppression is not an
     * attribute, so the state has to carry it and the op that would perform the action has to read it.
     */
    @SerializedName("blocks")
    private String blocks;

    /**
     * 「在任意目标回合<b>第一次</b>提供治疗/护盾时」 (1512's talent): the effect fires at most once per turn, keyed by this
     * word - the first use in a turn goes through and every later one is skipped, and the window resets at each turn
     * boundary ({@code Battle.firstThisTurn}).
     *
     * <p>An effect-level limit rather than a condition: "the first X this turn" is not a property of any unit, it is a
     * fact about what has happened in the turn so far.
     */
    @SerializedName("once_per_turn")
    private String oncePerTurn;

    /**
     * <b>Which</b> of the character's memosprites a {@code SUMMON} brings out, by the name its file states.
     *
     * <p>Reader: 1512 知更鸟•晴歌, whose 「晴空乐手」 are three (贝茜 / 啾米 / 派丁) summoned at gauge thresholds
     * (≥6 / ≥12). Without a name the op can only mean "the character's memosprite", which is the single-one shape her
     * kit does not have.
     *
     * <p>⚠ Not the existing {@code memosprite} boolean: that one already means "this summon IS a memosprite", a
     * different question.
     */
    @SerializedName("memosprite_name")
    private String memospriteName;

    /**
     * {@code SUMMON} brings <b>one more instance</b> of the character's memosprite instead of "the one".
     *
     * <p>Reader: 1512 知更鸟•晴歌, whose 「晴空乐手」 stand one, two and three at a time as the gauge crosses 6 and 12 -
     * 「当「晴空乐手」全员登台后…」 is a sentence about the COUNT of the same memosprite, not about several kinds.
     */
    @SerializedName("another_instance")
    private Boolean anotherInstance;

    /**
     * "暂时<b>延后</b>陷入无法战斗状态": the state this effect applies does not let its carrier die (140's Sanctuary of Mooncocoon (月茧之庇)).
     *
     * <p>Note: Only {@code APPLY_BUFF} reads it. The engine holds the death instead of committing it, and commits it at the
     * carrier's next turn if the state is still there -- so the state's own removal is what saves the carrier. See
     * {@link com.laosun.aluminium.buff.DeferredDeathBuff}.
     */
    @SerializedName("defers_death")
    private Boolean defersDeath;

    /**
     * Whose <b>turns</b> spend this buff's duration: {@code "self"} = the <b>rule owner's</b>. Absent =
     * the unit that receives the buff.
     *
     * <p><b>Why it has to be statable.</b> Sunday's [蒙福者] is granted to an ally and says "星期日自身每回合开始时
     * [蒙福者]状态持续回合减1" - the state sits on the ally while its clock is <b>his</b>. Left to itself the engine
     * counts a buff down on the turns of whoever carries it, so the same sentence would last a different number of
     * turns in every fight, with nothing to report.
     *
     * <p>Note: One value only, and it is the one a document asked for: {@code "self"}. The default (the carrier) is
     * spelled by saying nothing - an axis with one used value is an axis nobody has tested (the same call as
     * {@code self_attr:} having no {@code target_attr:} twin). Note: The anchor's <b>death</b> removes these buffs
     * ({@code Battle.releaseBuffsAnchoredToTheDead}): a clock that will never come again is a leak, not a duration.
     */
    @SerializedName("ticks_on")
    private String ticksOn;

    /**
     * Who the effect applies to: {@code "self"} (the default -- the character whose table fired),
     * {@code "target"} (the subject of the event: whoever lost HP, was healed, was hit, ...), or
     * {@code "attacker"} (whoever <b>caused</b> the event).
     *
     * <p>{@code "attacker"} is what a counter needs: "I was hit, so I hit the one who hit me".
     *
     * <p>Absent means {@code "self"}, which keeps "my own resource" rules terse -- they are the
     * overwhelming majority.
     */
    @SerializedName("target")
    private String target;

    /**
     * <b>Who a commanded cast is aimed at</b> - {@code CAST_SKILL} only.
     *
     * <p><b>Why a cast needs two names.</b> {@link #target} says <i>who performs the cast</i>, and this one says
     * <i>which unit that cast is aimed at</i>. The sentence that needed it states both, and they are different units:
     * 1414 Dan Heng - Permansor Terrae's technique says "下一次战斗开始时自动对<b>持有[同袍]的角色</b>施放 1 次战技" - <b>he</b> casts it
     * ({@code "target": "self"}), and it is aimed at <b>whoever holds [同袍]</b>
     * ({@code "cast_target": "holder_of:同袍"}). Folding the two into one field was not an option: with the aim
     * expressed as "the caster", the skill's own "使指定我方单体角色成为[同袍]" would re-designate the wrong ally.
     *
     * <p>It takes the same selector vocabulary as {@link #target} (a closed set plus the {@code holder_of:} prefix),
     * is validated at load time, and is <b>refused on every other op</b> - a field the engine ignores is the failure
     * mode this project ranks worst.
     *
     * <p>For a damaging cast the aimed unit becomes the main target (the one a single-target skill lands on, and the
     * centre of a blast); for a non-damaging one it is the unit the cast's own events name as its target, while the
     * effect still reaches the whole side.
     */
    @SerializedName("cast_target")
    private String castTarget;

    /**
     * Which skill slot a {@code DAMAGE} effect takes its attack from, by
     * {@link com.laosun.aluminium.enums.SkillType} name (e.g. {@code "TALENT"}).
     *
     * <p>The talent slot is the usual source for a follow-up attack: in the game the talent is the
     * passive that <b>releases</b> it, which is also why the talent's own {@code attack_type} is empty
     * (a passive is not a swing). Its data still carries the full attack payload -- effect shape,
     * element, toughness values and the per-level multiplier -- so the engine reads the attack from
     * there instead of duplicating numbers into the character file.
     */
    @SerializedName("skill")
    private String skill;

    /**
     * Several skill slots raised by one {@code RAISE_SKILL_LEVEL} effect - {@code ["COMMON", "SKILL", "ULTRA",
     * "TALENT"]} with one {@code amount}.
     *
     * <p><b>Why.</b> A file's level convention ("every slot is at Lv10") is ONE fact, but spelling it as four identical
     * effects repeated the amount four times: changing the convention meant editing four numbers, and missing one left
     * one slot at a different row with nothing to report. The list is the same statement in one place.
     *
     * <p>Exactly one of {@link #skill} and this is stated; {@code memosprite} rules keep {@code skill_id}, since a
     * memosprite's slots are data slots rather than {@code SkillType}s.
     */
    @SerializedName("skills")
    private List<String> skills;
    /**
     * A base chance READ from the owner's skill row: {@code "ULTRA:2"} is the third column of that row at its current
     * level. Reader: 1312 Misha's Ultimate, 「每段攻击前有 20% 的基础概率使目标陷入冻结」, where the column moves with
     * the level (0.12 at Lv1, 0.2 at Lv10).
     */
    @SerializedName("base_chance_from_skill_param")
    private String baseChanceFromSkillParam;

    /**
     * 「植入 1 个随机【缺陷】」: pick ONE of these state names with the battle's RNG when the effect applies.
     *
     * <p>Why a field rather than an op: the application path (lifetime, source, tick owner, target set) is identical to
     * {@code APPLY_BUFF}'s; only the NAME differs, and a second op would duplicate that path. Reader: 1006 Silver
     * Wolf's Eidolon 2 (强化后), 「给受到攻击的敌方目标植入 1 个随机【缺陷】」.
     */
    @SerializedName("random_of")
    private List<String> randomOf;

    /**
     * Which entry of the skill's per-level parameter row is the damage multiplier.
     *
     * <p>Note: This exists because <b>no single index works</b>. Basic attacks and skills happen to carry
     * their multiplier first, but for talents it moves around:
     * <ul>
     *   <li>Clara 110- {@code [1, 0.8, 0.1]} to index 1;</li>
     *   <li>Moze 1223 - {@code [0.15, 3, 0.8]} to index 2;</li>
     *   <li>Dahlia 1321 - {@code [0.15, 5, 1, 35, 0.3]} to index 2.</li>
     * </ul>
     * Guessing a fixed index would quietly compute the wrong number for a whole class of abilities, so
     * the parameter's meaning is stated per skill in the data instead.
     */
    @SerializedName("damage_param")
    private Integer damageParam;

    /*
     * The share itself, read from the parameter table of the skill that produced the event (zero-based index into its row), at the
     * caster's CURRENT level -- "等同于德谬歌生命上限的 <b>#1%</b>", where #1 runs with the level. Exactly one of this and
     * {@code percent} may be stated. Note: It exists because some sentences multiply a skill parameter BY an attribute
     * ({@code "scale": "summon_attr:HEALTH"}), and a single {@code scale} can only name one factor.
     */
    /**
     * The share itself, read from one of the RULE OWNER's OWN skills as {@code "<SKILLTYPE>:<index>"}.
     *
     * <p>The sibling of {@link #percentFromCastParam}: that one reads the skill that produced the event, this one reads a slot the rule names -- which is
     * what "造成 1 次等同于缇宝 #3% 生命上限的…附加伤害" needs, since #3 belongs to his ULTIMATE while the rider hangs on somebody else's attack.
     */

    @SerializedName("percent_from_skill_param")
    private String percentFromSkillParam;

    @SerializedName("percent_from_cast_param")
    private Integer percentFromCastParam;

    /**
     * Several base terms that SUM into ONE damage instance: 「100% 攻击力 + 150% 防御力」 (8003/8004 the Preservation Trailblazer's
     * Ultimate, whose own skill row states both shares as two cells of `param_list`).
     *
     * <p>A rider written as two separate {@code DAMAGE} effects would settle TWICE - the defence zone and the crit roll each
     * happen per instance - which is not what 「一发」 means. With {@code parts} the sum is formed <b>before</b> settlement, so
     * one instance carries the whole base.
     *
     * <p>Each part accepts the same spellings a top-level {@code DAMAGE} does for its base: {@code scale} plus a share
     * ({@code percent} or {@code percent_from_skill_param}).
     */
    @SerializedName("parts")
    private java.util.List<Part> parts;

    /**
     * {@code SUMMON}: the named entity has <b>no memosprite spec</b> - it inherits the character own panel (神君 / 阿哈 / 浮元).
     */
    @SerializedName("panel_less")
    private Boolean panelLess;

    /**
     * {@code DAMAGE}: a BLAST rider - the neighbours of the centre take this <b>fraction of the centre's magnitude</b>.
     *
     * <p>「同时对其相邻目标造成等同于**主目标** 25% 的雷属性伤害」 (1204 景元's 神君). Stated on the effect rather than as a second
     * {@code DAMAGE} rule because the centre is drawn inside the settlement: a separate rule cannot know which enemy was picked,
     * and `adjacent_enemies` would be asked for the neighbours of the rule owner instead.
     */
    @SerializedName("blast")
    private Double blast;

    /**
     * {@code SUMMON} with {@code panel_less}: the entity's own SPEED, in points.
     *
     * <p>「账账**初始拥有 80 点速度**」 (1112) - a stated ABSOLUTE, the same thing a memosprite spec says with {@code "flat"}.
     * Without it the summon inherits its master's speed, which is a different number and the one thing the sentence is explicit
     * about.
     */
    @SerializedName("summon_speed")
    private Double summonSpeed;

    /**
     * A target selector that needs a STATE name ({@code random_enemy_with_state}): which state the victim must be holding.
     *
     * <p>Reader: 1112 「对陷入【负债证明】状态下的敌方单体造成…」 - the sentence excludes every other enemy, and drawing from all of them
     * would be a wrong number with no symptom.
     */
    @SerializedName("require_state")
    private String requireState;


    /**
     * One term of a {@link #parts} sum.
     */
    public static class Part {
        @SerializedName("scale")
        private String scale;
        @SerializedName("percent")
        private Double percent;
        @SerializedName("percent_from_skill_param")
        private String percentFromSkillParam;

        /**
         * @return the scale spelling ({@code self_attr:ATTACK}, {@code owner_max_hp}, …)
         */
        public String getScale() {
            return scale;
        }

        /**
         * @return the literal share, or {@code null} when it is read from a row
         */
        public Double getPercent() {
            return percent;
        }

        /**
         * @return the slot whose row states this term's share ({@code ULTRA:1}), or {@code null}
         */
        public String getPercentFromSkillParam() {
            return percentFromSkillParam;
        }
    }

    /**
     * The same effect rewritten to state <b>one</b> of its {@link #parts} as an ordinary single-base effect, so the existing
     * magnitude readers can evaluate that term unchanged.
     *
     * @param part the term to evaluate
     * @return a copy whose base is that term and which has no {@code parts}
     */
    public EffectSpec forPart(Part part) {
        EffectSpec piece = copy();
        piece.parts = null;
        piece.scale = part.getScale();
        piece.percent = part.getPercent();
        piece.percentFromSkillParam = part.getPercentFromSkillParam();
        return piece;
    }

    /**
     * The FLAT part of a magnitude, read from the skill that produced the event at its current level - the sibling of
     * {@link #percentFromCastParam} for the constant term.
     *
     * <p>Reader: a <b>memosprite</b> whose sentence is 「等同于其 #1% 生命上限 + #2」 and whose #2 also runs with the
     * level. A character's constant can be spelled {@link #amountFromSkillParam} (it names its own slot), but a
     * memosprite's slot cannot be named by a {@code SkillType}, so a memosprite cast needs this spelling.
     */
    @SerializedName("amount_from_cast_param")
    private Integer amountFromCastParam;

    /**
     * A share read from the <b>rule owner's memosprite</b>, as {@code "<DATA SLOT>:<index>"}, at that skill's current
     * level - the memosprite half of {@link #percentFromSkillParam}.
     *
     * <p>Why a spelling of its own: a memosprite's skills live on {@code Summon.skillsByDataSlot} (they run to the
     * eighteen-plus slots the game's servant table uses), so no {@code SkillType} can address them. The prefix is the
     * same {@code summon_} the {@code summon_attr:} scale already uses for "the owner's memosprite".
     */
    @SerializedName("percent_from_summon_param")
    private String percentFromSummonParam;

    /**
     * The flat sibling of {@link #percentFromSummonParam}: {@code "<DATA SLOT>:<index>"} out of the rule owner's
     * memosprite, at that skill's current level.
     */
    @SerializedName("amount_from_summon_param")
    private String amountFromSummonParam;

    /**
     * A share that GROWS with how many of the owner's allies hold a named state: {@code percent + per x count}, capped.
     *
     * <p>Reader: 1415's Eidolon 2 - 「每有 1 名不同的我方角色获得德谬歌忆灵技的增益效果，我方目标通过战技的结界造成的真实伤害倍率
     * 提高 6%，最多提高 24%」. Measured on the 2026-10-30 fight: three allies held it (1409 / 1413 / 1415, and NOT 1512), and the
     * recorded rider reads 0.42 where the row says 0.24 - i.e. {@code 0.24 + 3 x 0.06}, additive, not multiplicative.
     */
    @SerializedName("percent_per_ally_state")
    private Double percentPerAllyState;

    /**
     * The state counted by {@link #percentPerAllyState}: one ally character counts once, however many stacks it has.
     */
    @SerializedName("ally_state")
    private String allyState;

    /**
     * Several states, <b>any</b> of which marks the ally - the faithful reading of 1415's Eidolon 2, whose 「增益效果」
     * is per character: 风堇 holds 「献予「天空」之诗」, 昔涟 「献予「真我」之诗」, 长夜月 「献予「岁月」之诗」, and an ally with no
     * ode of its own (知更鸟•晴歌) holds none - which is why the recorded fight counts three of four.
     */
    @SerializedName("ally_states")
    private java.util.List<String> allyStates;

    /**
     * The cap on the count above (the Eidolon states four allies = +24%).
     */
    @SerializedName("ally_state_cap")
    private Integer allyStateCap;

    /**
     * The <b>whole magnitude</b> as one expression: {@code {"type": "skill_param", ...}} or a composed provider
     * ({@code add} / {@code mul} / {@code attr} / ...).
     *
     * <p><b>Why this exists.</b> The older spellings split one number across three fields - {@code scale} (what it is a
     * share of), {@code percent} (how much of it) and {@code amount} (the constant) - and every op had to know which
     * combination it reads. A {@code value} is the number itself, resolved by {@link com.laosun.aluminium.trigger.NumberProviders}
     * through one reader ({@code TriggerMagnitudes.valueOf}). For a magnitude op it is already in the target attribute's
     * own units ({@code {"type": "const", "value": 50}} on SPEED is +50 points); for a share-only op it is the fraction
     * itself ({@code 0.1} = 10%).
     *
     * <p><b>Compatibility.</b> Exactly one spelling may be used: stating {@code value} beside {@code scale} / {@code
     * percent} / {@code amount} / any {@code *_from_*} magnitude field is refused at load time. The legacy fields keep
     * working unchanged, so this is a migration path rather than a break.
     *
     * <p><b>Where it is read.</b> The ops whose number goes through a magnitude reader: {@code DAMAGE},
     * {@code ADD_DAMAGE}, {@code HEAL}, {@code SHIELD}, {@code MODIFY_ATTR}, {@code APPLY_DOT},
     * {@code APPLY_CONTROL}'s per-turn damage, {@code GAIN_ENERGY}, {@code GAIN_RESOURCE},
     * {@code SPEND_RESOURCE}, {@code REMOVE_RESOURCE}, {@code CONSUME_HP}; the share readers
     * {@code MODIFY_DAMAGE_TAKEN}, {@code BOOST_DAMAGE}, {@code ADVANCE}, {@code BOOST_TOUGHNESS},
     * {@code SUPER_BREAK}, {@code TICK_DOT}, {@code RAISE_ENERGY_TO}, {@code ABSORB_DAMAGE}, {@code RESIST_DEBUFF};
     * and the count readers
     * {@code GAIN_SKILL_POINT}, {@code ADD_STACK}, {@code REMOVE_STACK}, {@code REMOVE_BUFF}, {@code DISPEL},
     * {@code RAISE_RESOURCE_CAP}, {@code RAISE_SKILL_HITS}, {@code RAISE_SKILL_POINT_CAP} (rounded to a whole count).
     * An op that reads no number (e.g. {@code MODIFY_RULE}) refuses {@code value} at load time rather than silently
     * ignoring it.
     */
    @SerializedName("value")
    private NumberProvider value;

    /**
     * Whether a {@link #value} expression is <b>live</b>: re-evaluated on every attribute read instead of frozen when
     * the rule fires.
     *
     * <p>Reader: 1310 Firefly (流萤)'s trace, whose Break Effect follows her current ATK - a sentence with no event that
     * would let a frozen modifier be re-attached when ATK changes. Only {@code MODIFY_ATTR} reads this flag; the value
     * must be a context-free provider (for example {@code attr}, {@code const}, arithmetic over them), because there is
     * no firing event to supply a target or a cast.
     */
    @SerializedName("value_live")
    private Boolean valueLive;

    /**
     * The <b>number provider</b> form of the share: {@code {"type": "skill_param", "skill": "SKILL", "index": 1}}.
     *
     * <p>Replaces the four legacy field spellings ({@code percent_from_skill_param} / {@code percent_from_cast_param} /
     * {@code percent_from_summon_param} / {@code percent_from_resource}) and adds composition ({@code add} / {@code mul}
     * / ...). Exactly one of them is stated; the loader refuses two. See {@code NumberProviders}.
     */
    @SerializedName("percent_from")
    private NumberProvider percentFrom;
    /**
     * The <b>number provider</b> form of the constant term: {@code {"type": "cast_param", "index": 2}}.
     *
     * <p>Replaces {@code amount} / {@code amount_from_skill_param} / {@code amount_from_cast_param} /
     * {@code amount_from_summon_param} and adds composition. Exactly one source is stated; the loader refuses two.
     */
    @SerializedName("amount_from")
    private NumberProvider amountFrom;
    /**
     * Whether {@code skill_id} names a <b>memosprite data slot</b> instead of a character slot, for
     * {@code RAISE_SKILL_LEVEL}.
     *
     * <p>Reader: 「忆灵技等级+1」 - the raise applies to the rule owner's <b>memosprite</b>, and the slot is one of its
     * data slots (1 / 3 / 5 …), which no {@code SkillType} names. Absent means the ordinary character spelling
     * ({@code skill} = a {@code SkillType}).
     */
    @SerializedName("memosprite")
    private Boolean memosprite;

    /**
     * The FLAT part of a magnitude, read from one of the RULE OWNER's OWN skills as {@code "<SKILLTYPE>:<index>"},
     * at that skill's CURRENT level - the sibling of {@link #percentFromSkillParam}, which does the same for the share.
     *
     * <p>Reader: March 7th (1001)'s Skill 「提供等同于三月七 #1% 防御力 + #4 的护盾」 - the share is #1 and the constant
     * is #4, and BOTH run with the Skill's level (190 at Lv1, 760 at Lv10). A literal {@code amount} pinned the constant
     * to whichever row the author happened to read, so the shield could not move with the level at all while its DEF
     * share would have; writing the share from the row and the constant as a literal would be a hybrid number that no
     * level produces.
     *
     * <p>Note: A single {@code amount} is either the literal or one of these spellings, never both - two answers to one
     * question is refused at load time (see {@code TriggerValidator.requireAmount}).
     */

    @SerializedName("amount_from_skill_param")
    private String amountFromSkillParam;

    /**
     * Which <b>level row</b> of the skill's parameter table the multiplier is read from; absent means the
     * skill's own level ({@code Skill.getLevel()}).
     *
     * <p>Note: This exists because a character's skills are all at <b>level 1</b> in this engine
     * ({@code Character.Builder} initialises every slot to 1 and nothing raises it), while the documents quote
     * their figures at <em>whatever level that skill's prose happens to be written at</em> - Cyrene's ultimate
     * quotes 200% (the Lv10 row) and its memosprite skill 1 quotes 50% (the Lv6 row). Reading "the skill's level" therefore
     * silently produces a different number from the text: her ultimate would deal 100% of the memosprite's Max HP
     * instead of 200%, with nothing to report. A rule that means the number the document states says which row
     * it read, exactly as it says which column ({@link #damageParam}).
     *
     * <p>{@code damage_param} picks the <b>column</b>, this picks the <b>row</b> - both are needed, and a level
     * outside the table is refused loudly when the effect fires (the rule does not know its owner's cid at load
     * time, so that is the earliest point at which the table is in hand).
     */
    @SerializedName("damage_level")
    private Integer damageLevel;

    /**
     * Whether a {@code DAMAGE} effect <b>counts as an attack</b>.
     *
     * <p>{@code true} - a follow-up attack: a real hit, so it participates in attack-level events and
     * the target's "on being hit" energy.
     * {@code false} - supplementary damage (the officially defined additional damage / true damage, which explicitly
     * "does not count as dealing 1 attack").
     *
     * <p>Absent means {@code false}: the conservative reading, and what the engine's existing
     * additional-damage path already implements.
     */
    @SerializedName("as_attack")
    private Boolean asAttack;

    /**
     * The <b>id of another rule</b> this effect amends - read only by {@code MODIFY_RULE}
     * ("天赋的反击效果每回合可触发的次数增加1次" / "施放终结技时，冻结敌方目标的基础概率提高15%").
     *
     * <p><b>Why a rule needs a name at all.</b> These sentences do not create anything: they raise a number that
     * <b>already exists</b> on another rule in the same file ("that counter", "that freeze"). Writing a second rule
     * with the raised number instead is a wrong answer that looks right - a second {@code per_turn: 3} rule would
     * <i>add</i> firings (2 + 3 = 5 per turn) rather than raise the cap to 3, and a second {@code base_chance: 0.65}
     * rule would roll twice (1 - 0.5  x  0.35 = 82.5% instead of 65%). So the target is named, and the reference is
     * checked at load time (it must exist in the same file, and must actually state the number being raised).
     *
     * <p>Note: The name is scoped to <b>one file</b>: ids are unique per table, and a reference that does not resolve
     * inside the same table is refused. That is deliberate - a relic rule shared by every wearer has no way to know
     * which character's rules it is being merged with, so "amend somebody else's rule" is not expressible by accident.
     */
    @SerializedName("rule")
    private String rule;

    /**
     * Whether {@link #amount} is <b>per target hit</b> rather than a flat total.
     *
     * <p>This distinction is not cosmetic - the game states both forms and they differ:
     * <ul>
     *   <li>Robin's talent: "after an ally attacks an enemy, restore <b>2</b> energy" - a flat 2 per
     *       attack, no matter how many targets it hit;</li>
     *   <li>Tribbie's trace: "for <b>each target hit</b>, restore <b>1.50</b> energy" - 1.5  x  the
     *       number of targets.</li>
     * </ul>
     * When {@code true}, the interpreter multiplies {@link #amount} by the event's hit count; when
     * absent or {@code false} the amount is used as-is. It is opt-in so that a rule which happens to
     * fire on an attack event does not silently start scaling.
     */
    @SerializedName("per_target")
    private Boolean perTarget;

    /*
     * How many times this effect settles, <b>each time re-resolving its targets</b> -- "额外造成 N 次伤害，
     * 每次对随机敌方单体", which nine shipped clauses are registered on (1009, 1214, 1302, 1312, 1513, 1505,
     * 1510, 8005, 1221). Only {@code DAMAGE} reads it.
     *
     * <p><b>Why it is not {@link #perTarget}.</b> That one multiplies <i>one</i> settlement by the event's
     * hit count ("hit three enemies, so  x 3"); this one makes N <i>independent</i> settlements, each drawing
     * its own target. Stating both would have two readings, so the pair is refused at load time -- the same
     * house rule that refuses {@code scale} next to {@code per_target}.
     */
    /*
     * How many times the effect repeats, read from the triggering EVENT instead of a constant;
     * the only value today is {@code "event_amount"} ("每消耗 1 点…额外 1 次"). {@code null} = use {@code times}.
     */
    /**
     * "消耗所有[X]": {@code SPEND_RESOURCE} takes whatever the holder has.
     * Mutually exclusive with {@code amount}, because "all of it" and "5 of it" are different claims.
     */
    @SerializedName("spendAll")
    private Boolean spendAll;

    @SerializedName("times_from")
    private String timesFrom;

    @SerializedName("times")
    private Integer times;

    /**
     * A named stack counter a repeating {@code DAMAGE} pays from <b>for every instance it actually delivers</b>.
     * Reads together with {@link #stackCostPerHit} and the optional {@link #stackCostRecord}. When stated on an
     * effect with no {@code times}/{@code times_from}, the repeat continues while a living target remains and the
     * attacker can afford the next payment; a lethal hit that changes the target is therefore paid by the next hit,
     * and a hit that never lands (no target / cannot pay) costs nothing. Reader: 1504 Ashveil (不死途)'s enhanced
     * Talent follow-up, which spends four Gluttony stacks per delivered 200% hit and stops when fewer than four remain.
     */
    @SerializedName("stack_cost_buff")
    private String stackCostBuff;

    /**
     * How many layers of {@link #stackCostBuff} one delivered instance costs. Required with that field and at least 1.
     */
    @SerializedName("stack_cost_per_hit")
    private Integer stackCostPerHit;

    /**
     * Optional counter that receives the number of layers <b>actually removed</b> by this effect, reset to zero
     * before its first hit. The next effect of the same rule reads it (e.g. to refund a percentage at Eidolon 2).
     */
    @SerializedName("stack_cost_record")
    private String stackCostRecord;

    /**
     * The <b>control state</b> this effect applies - the name the documents and the {@code has_state} condition
     * use (freeze / entanglement / imprisonment). Only {@code APPLY_CONTROL} reads it; the closed set is
     * {@code Constant.CONTROL_STATES}, and a name that is not in it is refused at load time.
     *
     * <p>What the state <i>does</i> (whether it blocks acting, how far it slows) is the engine's table, not the
     * rule's: a rule says "陷入冻结状态", and freeze is one thing. What the rule states is how long it lasts
     * ({@link #turns}) and how likely it is ({@link #baseChance}).
     */
    @SerializedName("control")
    private String control;

    /**
     * The <b>base chance</b> (base chance) that this effect lands, per target - "有 50% 基础概率陷入冻结状态" is
     * {@code 0.5}. Absent = it always lands.
     *
     * <p>Note: <b>Not the same thing as the rule's {@code chance}</b>, which is why the two are spelled with
     * different words:
     * <ul>
     *   <li>a rule's {@code chance} is a <b>fixed</b> probability (fixed chance) for the whole rule: one roll per
     *       firing, and nothing in the battle can change it;</li>
     *   <li>this is a <b>base</b> chance per target, which the engine runs through the real pipeline
     *       ({@code Battle.hitChance}: base  x  (1 + the applier's effect hit rate)  x  (1 - the victim's effect resistance)  x
     *       (1 - its specific resistance for this state)). "50% 基础概率" is 50% <i>before</i> those, exactly
     *       as the text means it, and the roll happens once per victim - three enemies can see three different
     *       outcomes, which a rule-level roll could never express.</li>
     * </ul>
     */
    @SerializedName("base_chance")
    private Double baseChance;

    /**
     * "固定拥有 90 点速度" -- the speed a {@code START_COUNTDOWN} countdown runs at.
     *
     * <p>Note: Its own field rather than a reused {@code percent}: a speed is an absolute number in the speed stat's units
     * (90, the same 90 that appears on a stat sheet), and folding it into a percentage field would make the reader
     * guess the base it is a percentage <i>of</i>.
     */
    @SerializedName("speed")
    private Double speed;

    /**
     * "该伤害暴击率固定为 100%" -- a damage instance that does not roll to crit.
     *
     * <p>Note: Only {@code 1.0} is a legal value, and that is the vocabulary being closed rather than lazy: a
     * <b>probabilistic</b> crit rate is the {@code CRIT_CHANCE} attribute and always has been, while this field says
     * "固定为" -- the outcome is not rolled at all (`Damage.fixedCrit`). A "fixed 50%" would be a third thing
     * nobody can read, so the loader refuses it by name.
     */
    @SerializedName("suspends_turns")
    private Boolean suspendsTurns;

    @SerializedName("crit_rate")
    private Double critRate;

    /**
     * "暴击伤害固定为 150%" -- the crit damage a {@code fixed_crit} instance uses instead of the
     * attacker's own crit damage stat (1.5 = 150%). Stated together with {@link #critRate}, never alone.
     */
    @SerializedName("crit_damage")
    private Double critDamage;

    /**
     * The <b>damage element</b> of the per-turn damage this effect attaches - {@code "Ice"} / {@code "Fire"} / ...
     * (the {@code DamageElement} spelling, the same one {@code memosprites/<cid>.json}'s {@code attack.element}
     * uses). Read by {@code APPLY_DOT}, and by {@code APPLY_CONTROL} for the state's own per-turn damage.
     *
     * <p>Note: Only the <b>element</b> is named in English; the <i>state</i> a DOT represents is spelled in Chinese
     * (burn / shock / bleed / wind shear) because that is what the documents and the {@code has_state} condition use - the
     * engine's one translation between the two is {@code BuffManager.DOT_STATES}, deliberately the only place that
     * knows they are the same thing.
     */
    @SerializedName("element")
    private String element;

    /**
     * <b>Whose</b> damage instance this is, when that is not the rule's owner. Two subjects are legal:
     * {@code "summon"} - "the rule owner's memosprite deals it" - and {@code "actor"} - "the unit the triggering event is
     * about deals it".
     *
     * <p><b>Why the owner is the wrong default.</b> A rule lives in a <b>character's</b> file, but the sentence it
     * encodes often says the damage is somebody else's: 1409 Hyacine (风堇)'s 忆灵技1 is 「小伊卡对敌方全体造成…」, and
     * everything hanging off "who deals it" then reads the wrong unit - the memosprite's own damage-dealt buffs (her
     * talent's +80%/layer) would not apply, while the summoner's would.
     *
     * <p>Reader of {@code "actor"}: 1202 Tingyun (停云)'s Skill - 「获得【赐福】的目标施放攻击后，会额外造成 1 次等同于
     * <b>其自身</b> 40% 攻击力的…附加伤害」. The instance belongs to the <b>blessed ally</b>, who is the actor of the
     * {@code ALLY_ATTACK} that fires the rule, and whose ATK the share must read.
     *
     * <p>⚠ Still not a general subject syntax: it names two relations (owner → its summon, event → its actor). A third
     * party that is neither - "the ally holding 【赐福】 deals it while <i>she</i> attacks" - has no spelling yet.
     */
    @SerializedName("attacker")
    private String attacker;

    /**
     * The <b>class</b> of negative state an effect is about - {@code "control"} (control class) or {@code "dot"} (damage-over-time class).
     * Read by {@code RESIST_DEBUFF}, whose sentence is about a whole family rather than one named state
     * ("抵抗<b>控制类</b>负面状态的概率提高35%").
     *
     * <p>The closed set is {@code DebuffClass}, and it is deliberately small: it holds the two classes the documents
     * name, and it grows when a third is quoted rather than when someone imagines one.
     */
    @SerializedName("kind")
    private String kind;
    /**
     * How much the amended rule's literal {@code percent} values are MULTIPLIED by: "damage multiplier increased by 15%" is
     * factor 1.15, while {@code effect_percent} adds percentage points. Reader: 1108 Eidolon 6 (the talent's windshear).
     */
    @SerializedName("effect_percent_scale")
    private Double effectPercentScale;

    /**
     * {@code MODIFY_RULE}: raise every {@code percent} read of the named rule's effects by this much
     * ("天赋的伤害提高效果额外提高 10%", 1215 Eidolon 6).
     */
    @SerializedName("effect_percent")
    private Double effectPercent;

    /**
     * The SIZE of an amendment, carried in a resource (114151's "每消耗 1% 溢出值，使…伤害倍率提高 #2%").
     *
     * <p>Like {@code effect_percent}, but the number is not a literal: it is the value of one of the OWNER's resources, in basis points (the convention {@code percent_from_resource} uses).
     */
    @SerializedName("effect_percent_from_resource")
    private String effectPercentFromResource;
    /**
     * {@code MODIFY_RULE}: raise every {@code turns} read of the named rule's effects by this many turns
     * ("终结技的持续时间额外增加 1 回合", 1215 Eidolon 4).
     */
    @SerializedName("effect_turns")
    private Integer effectTurns;

    /**
     * {@code MODIFY_RULE}: raise (positive) or lower (negative) the named rule's {@code cooldown} by this many of
     * the owner's turns ("天赋的冷却时间减少 1 回合", 1002 Dan Heng's Eidolon 2: 2 turns becomes 1).
     *
     * <p>Note: <b>A delta, not the new value.</b> The rule keeps stating its own {@code cooldown} - the number the
     * document's kit is written with - and the amendment is the correction an Eidolon makes to it, exactly the way
     * {@code effect_turns} amends a duration instead of restating it.
     *
     * <p>Note: The named rule must state a {@code cooldown}, and the result may not go below zero; both are checked
     * at load time by {@code TriggerTable.validateAmendments}, because "reduce the cooldown of a rule that has none"
     * would load, fire and change nothing.
     */
    @SerializedName("cooldown_delta")
    private Integer cooldownDelta;
    /**
     * <b>Per-target conditions</b>: the effect reaches only the units that satisfy these, tested one
     * candidate at a time with {@code target} bound to that candidate.
     *
     * <p>"对所有<b>触电状态下的</b>敌方目标造成…附加伤害" (1103's talent) is the sentence that needed it: a rule's own
     * conditions filter the <b>rule</b>, so "all shocked enemies" could only be spelled "the enemy I hit was shocked"
     * (which then also hit the unshocked ones) or not at all. The selector says <i>which units</i>; this says <i>which
     * of them qualify</i>.
     */
    @SerializedName("target_when")
    private List<String> targetWhen;

    /**
     * <b>Per-effect conditions</b>: the same condition language a rule's {@code when} uses (the rule's owner, actor,
     * target and this event), but read for THIS effect alone. Every condition must hold or the effect is skipped while
     * the rest of the rule still runs - so 「造成额外伤害并消耗全部 X；但在 Y 时不再消耗」 can put the condition on the
     * spend without switching off the damage beside it.
     *
     * <p>Reader: 1513's Eidolon 6 「在阿哈时刻外施放…造成额外伤害时不再消耗【热意】」 - the extra damage and its
     * {@code times_from} read must still happen, only the {@code SPEND_RESOURCE} is conditional.
     */
    @SerializedName("when")
    private List<String> when;

    /**
     * <b>A PREFERENCE, not a filter</b>: 「本次伤害<b>优先选择</b>韧性值大于0且有火属性弱点的目标」 (1222 Lingsha (灵砂)'s talent).
     * The conditions are tested one candidate at a time, exactly like {@code target_when}, but an empty preferred pool is <b>not</b>
     * "no target": the resolver falls back to the whole side. A filter excludes; a preference only orders.
     *
     * <p><b>Why the two need separate fields.</b> Reusing {@code target_when} would silently turn 「优先」 into 「只打」 - the
     * wrong number with no symptom: whenever no enemy carries the preferred property the clause would do nothing at all,
     * while the document says the attack still lands on somebody.
     *
     * <p>Read by the {@code random_enemy} selector only (refused elsewhere: a preference nothing consults is a field that
     * looks like a condition and behaves like a comment).
     */
    @SerializedName("prefer")
    private List<String> prefer;
    /**
     * "本次叠加的层数额外 +1 层": raises the LAYER COUNT an {@code ADD_STACK} application grants. Reader: 1218's
     * Eidolon 1, which raises the Talent's own one-layer application.
     */
    @SerializedName("effect_amount")
    private Integer effectAmount;

    /**
     * {@code MODIFY_RULE}: raise the <b>stack cap</b> of the named rule's effects by this many layers
     * ("天赋的效果可叠加上限提高 2 层", 1302 Eidolon 4).
     *
     * <p>Note: A cap is not a value: the difference only shows when the content *would* have exceeded the old limit, which is
     * why filing two extra stacks instead would be wrong (they cannot exceed 10).
     */
    @SerializedName("effect_max_stacks")
    private Integer effectMaxStacks;

    /**
     * {@code RESIST_DEBUFF}: how many debuff applications the shield may refuse before it goes on cooldown
     * ("抵抗 1 次负面效果", 1207's 襄尺). With this stated, the op builds a charge shield instead of a
     * percentage resistance, and {@code cooldown} says how many of the carrier's turns it stays down.
     */
    @SerializedName("charges")
    private Integer charges;

    /**
     * {@code RESIST_DEBUFF}: the turns between one charge being spent and the shield being ready again.
     */
    @SerializedName("cooldown")
    private Integer cooldown;

    /**
     * TOUGHNESS points this instance takes off ({@code "stance": 15}), or {@code null} for none.
     *
     * <p>"雪衣的天赋追加攻击…削减敌方韧性" (1214)：规则式 DAMAGE 历来**完全不碰韧性**，所以「让这一发削 N 点」
     * 没有写法。{@code ignore_weakness: true} 让它**无视弱点属性**也照削（同一句的两个读者：星魂 2 与终结技）。
     */
    private Double stance;

    /**
     * Whether {@link #stance} applies even when the element is not one of the target's weaknesses.
     */
    private Boolean ignoreWeakness;

    /**
     * {@code ADD_ELEMENTAL_WEAKNESS}: the matching element's resistance is lowered by this much <b>when the weakness is
     * really inserted</b> - 「且该弱点对应属性的抗性降低 20%，持续 2 回合」 (1006 Silver Wolf (银狼)'s Skill).
     *
     * <p><b>Why it lives on this op rather than beside it.</b> The sentence's own exception is 「若添加的是敌方目标原有属性
     * 的弱点，则不会触发对应属性的抗性降低效果」, so the reduction is a property of the INSERTION and not of the cast:
     * a second rule on {@code SKILL_CAST} would have to re-ask "did the weakness go in", which only this op knows. The
     * element is likewise dynamic (1006 inserts the party's first element), so the attribute
     * ({@code RESISTANCE_REDUCTION_WIND} and its six siblings) cannot be named in the rule text at all.
     *
     * <p>Read by {@code ADD_ELEMENTAL_WEAKNESS} only. The value is a share in the attribute's own direction, i.e. a
     * <b>positive</b> {@code 0.2} lowers the resistance by 20% - the same spelling the all-type constant uses.
     */
    @SerializedName("resistance_down")
    private Double resistanceDown;

    /**
     * The stack cap, whichever spelling the rule used.
     *
     * <p>Read by the interpreter <b>after</b> it has rejected "both spellings stated at once", so the
     * two can never disagree here. Returns {@code null} when the rule says nothing about stacking,
     * which is the "replace, do not stack" default.
     *
     * @return the declared stack cap, or {@code null}
     */
    public Integer stackCap() {
        return maxStacks != null ? maxStacks : stacks;
    }

    /**
     * A per-option copy for {@code APPLY_RANDOM_DOT}: sets the element/name and that option's magnitude.
     * The cap percent is resolved by the caller (it may come from a skill row).
     */
    public EffectSpec withDotOption(DotOption option, double resolvedCapPercent) {
        EffectSpec c = copy();
        c.element = option.getElement();
        c.buff = option.getBuff();
        c.scale = option.getScale();
        c.percent = option.getPercent();
        c.percentFromSkillParam = option.getPercentFromSkillParam();
        c.capScale = option.getCapScale();
        if (option.getCapScale() == null) {
            c.capPercent = option.getCapPercent();
        } else if (option.getCapPercent() != null) {
            c.capPercent = option.getCapPercent();
        } else {
            c.capPercent = resolvedCapPercent;
        }
        return c;
    }

    /**
     * A tiny copy whose percent spelling is a skill row, used to resolve an option's dynamic ceiling.
     */
    public EffectSpec withShareFromSkillParam(String scale, String skillParam) {
        EffectSpec c = copy();
        c.scale = scale;
        c.percent = null;
        c.percentFromSkillParam = skillParam;
        return c;
    }

}
