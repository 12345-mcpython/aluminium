package com.laosun.aluminium.damage;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.model.DoubleValue.Modifier;
import com.laosun.aluminium.model.DoubleValue.Modifier.ModifierSource;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NonNull;

import java.util.*;

/**
 * One damage instance - always a single hit on a single target (it has carried its own
 * damage-zone system since the first version).
 *
 * <p>A skill that produces N hits builds N {@code Damage} objects; an instance is only
 * built when something actually has to be settled.
 *
 * <p><b>Zones.</b> Every zone is a subclass of {@link Area}: it takes exactly the
 * parameters it needs and outputs one multiplier. {@link #toValue()} walks
 * {@link #damageArea} and multiplies them together - that is the whole settlement.
 *
 * <p><b>Invariants</b> (violating one is a bug, not a style issue):
 * <ul>
 *   <li>{@link #skillBaseValue} stays out of every zone; it is only the starting
 *   point of the multiplication.</li>
 *   <li>Randomness does not live here. {@code Battle} rolls crit with its injected
 *   {@code Random} and hands the decided boolean to {@link #crit(boolean, double)};
 *   {@link CritArea} only keeps the books.</li>
 *   <li>Zone clamping (vulnerable cap, reduction floor, ...) is declared by the
 *   subclass's {@link Area#min()}/{@link Area#max()} and applied by the {@code final}
 *   {@link Area#getRate()}, so no subclass can bypass it.</li>
 *   <li>"This hit does not use that zone" (break damage is not boosted, DOT cannot
 *   crit) is declared by {@link Area#applies(DamageType)} - never by hoping the
 *   caller does not add the modifier.</li>
 * </ul>
 */
@Getter
public class Damage {
    /**
     * attacker who create the attack.
     */
    private final CanHit attacker;
    /**
     * defender who defend this attack.
     */
    private final CanHit defender;
    /**
     * the skill element.
     */
    @NonNull
    private final DamageElement element;

    @NonNull
    private final DamageType type;
    /**
     * the skill base value
     * eg: Deals Ice DMG equal to 140% of C's ATK to one enemy. ATK * 1.40 is the base value.
     */
    private final double skillBaseValue;

    /**
     * Which cast of the battle settled this instance - {@code 0} when it was settled outside any cast.
     *
     * <p>Why: a rule may schedule a second action that settles inside the first one's window (1415's ultimate leaves an
     * extra basic). A caller comparing a recorded cast against the engine needs to know which settlements were the cast's
     * own, and the number is the only place that says so.
     */
    private long castSequence;

    /**
     * Which kind of cast produced this instance - the fact behind "basic attack / Skill / Ultimate DMG Boost".
     *
     * <p>It cannot be derived from {@link #type}: a basic attack and a skill are both
     * {@code DamageType.NORMAL}, so "which scope does this instance belong to" has to be carried. Never
     * {@code null} - "not an in-battle cast" is {@link SkillCategory#UNSPECIFIED}, so no caller null-checks
     * and {@code assemble}'s lookup is a plain switch.
     */
    private final SkillCategory castCategory;

    /**
     * @see #castCategory
     */
    public SkillCategory getCastCategory() {
        return castCategory;
    }

    /**
     * Zone container: lazily filled, holds only the zones that were actually used
     * (a zone that never entered the list is equivalent to 1.0). Zones are pure
     * multipliers, so the iteration order does not matter.
     */
    @Getter(AccessLevel.NONE)
    private final List<Area> damageArea = new ArrayList<>();

    /**
     * True damage: skips every zone (controlled by {@link Constant#TRUE_DMG_SKIP_ZONES}).
     */
    private boolean trueDamage;
    /**
     * Whether this hit counts as an attack: additional / true damage segments are
     * {@code false} (energy gain and toughness reduction only look at this).
     */
    private boolean countsAsAttack = true;
    /**
     * Whether this instance counts as a follow-up attack even though it did not settle through the additional-damage
     * path - 「施放欢愉技造成伤害时，视为发动了追加攻击」 (1513's trace). It is a classification beside the damage
     * TYPE, not a replacement for it: {@link DamageType#ELATION} must stay so its base, boost fold and unboostable
     * zones keep their meaning. Read by {@link Battle#fireFollowUp} and the follow-up boost gate in
     * {@link BattleDamage}.
     */
    private boolean countsAsFollowUp;

    /**
     * Marks this instance as counting as a follow-up attack (see {@link #countsAsFollowUp}).
     */
    public Damage markAsFollowUp() {
        this.countsAsFollowUp = true;
        return this;
    }

    /**
     * Whether this segment's crit was fixed by the effect that created it (e.g. Robin's
     * additional damage fixes 100% crit rate / 150% crit DMG): {@code Battle.assemble}
     * will not roll again from the stat sheet.
     */
    private boolean critFixed;
    /**
     * Whether this segment's crit RATE was fixed by the effect that created it, leaving the crit DAMAGE to the
     * attacker's own sheet: {@code Battle.assemble} will not roll, but it reads the crit damage exactly as a rolled
     * crit reads it.
     */
    private boolean critRateFixed;
    /**
     * What the fixed rate decides: {@code true} = the segment always crits (rate 1.0), {@code false} = it never crits
     * (rate 0.0). Only meaningful once {@link #critRateFixed} is set.
     */
    private boolean critRateCrits;

    /**
     * Is this entity the defender in this damage segment?
     *
     * <p>{@code Battle.assemble} broadcasts the {@code DamageEvent} to both the attacker and
     * the defender (§2.2 requires it), so a buff that injects a zone MUST decide for itself
     * "which side am I attached to"; otherwise a vulnerability sitting on the enemy would also
     * boost that enemy's own outgoing damage. The check goes through here and only here -
     * do not write {@code damage.getDefender() == ...} separately in each buff.
     *
     * @param entity the entity to test ({@code null} to {@code false})
     * @return {@code true} = it is the defender of this segment
     */
    public boolean isOnDefenderSide(CanHit entity) {
        return entity != null && entity == defender;
    }

    /**
     * Is this entity the attacker in this damage segment (that is how attacker-side
     * debuffs such as weakness are judged)?
     *
     * @param entity the entity to test ({@code null} to {@code false})
     * @return {@code true} = it is the attacker of this segment
     */
    public boolean isOnAttackerSide(CanHit entity) {
        return entity != null && entity == attacker;
    }

    /**
     * The <b>toughness reduction this instance intends</b>, recorded by {@code SkillExecutor} before the instance is
     * settled.
     *
     * <p>"对处于弱点击破状态的敌方目标造成伤害后,会将本次伤害的<b>削韧值</b>转化为 1 次超击破伤害" (1321 Dahlia (大丽花)) needs a number
     * no rule could otherwise reach: the reduction is computed beside the damage and only {@code applyStanceDamage} ever
     * sees it. It travels on the instance for the same reason {@code addFlat} and {@code fixedCrit} do - the instance is
     * what a {@code DEALING_DAMAGE} rule is handed, and the settlement is still in progress.
     */
    @lombok.Getter
    private double stance;

    /**
     * The toughness this instance will ACTUALLY reduce from its target (after weakness/efficiency checks and capped
     * by the remaining bar), recorded before the damage settles. Reader: 1214 Xueyi's Ultimate
     * 「在本次攻击中，削减的韧性越多，造成的伤害越高」 through the {@code damage_stance} number provider, because the
     * damage is assembled before {@code applyStanceDamage} narrows the nominal value.
     */
    @lombok.Getter
    private double plannedStance;

    /**
     * Records the actual toughness reduction this hit is expected to take off the target.
     */
    public Damage setPlannedStance(double value) {
        this.plannedStance = value;
        return this;
    }

    /**
     * The skill key (the loader's slot) of the cast that produced this instance.
     *
     * <p>Why it rides on the instance: {@code DEALING_DAMAGE} is the only event that has BOTH a target and, with this, the
     * skill -- which is what "强化普攻命中后使目标..." needs, because {@code ALLY_ATTACK} deliberately carries no aim.
     */
    private int skillKey;

    /**
     * Which SEGMENT of its cast this instance is: {@code 0} for the first hit settled, {@code 1} for the second, and so
     * on. {@code -1} means "not from a settled cast" (a hand-built instance in a judge).
     *
     * <p><b>Why the instance carries it.</b> 「从<b>第 4 段攻击</b>开始每段攻击前获得一层…」 (1213) and 「终结技<b>首段</b>攻击前，
     * 使目标陷入冻结状态的基础概率提高 80%」 (1312's trace) are sentences about ONE hit of a multi-hit cast; the trigger
     * events already carry the skill, the aimed target and the hit SET, but not "which one of them is this". The ordinal
     * belongs to the same place because only the settlement loop knows it - {@code hit_count} is the number of TARGETS,
     * which is a different question.
     */
    private int hitIndex = -1;

    /**
     * @see #skillKey
     */
    public int getSkillKey() {
        return skillKey;
    }

    /**
     * @return which segment of its cast this instance is ({@code 0} = the first hit), or {@code -1} when it was not
     * settled by a cast
     */
    public int getHitIndex() {
        return hitIndex;
    }

    /**
     * @param hitIndex the segment ordinal, {@code 0} for the first hit of the cast
     */
    public void setHitIndex(int hitIndex) {
        this.hitIndex = hitIndex;
    }


    /**
     * @see #skillKey
     */
    public void setSkillKey(int skillKey) {
        this.skillKey = skillKey;
    }

    /**
     * For damage the engine <b>derived</b> from another instance (weakness break, super break): the cast of the instance
     * that produced it. {@code null} for an instance that IS a cast's own damage.
     *
     * <p><b>Why a second field instead of stamping {@link #getCastCategory()}.</b> The instance's own category is read by
     * the scoped DMG boost ({@code BattleDamage}) and by every {@code ADD_DAMAGE} / {@code BOOST_DAMAGE} reader - "damage
     * dealt by ultimates is raised by X%", "the ultimate's multiplier is raised by 120%". Break damage is <b>not</b> that
     * multiplier, so stamping it would inflate the break. But the <b>event</b> 「who caused this damage」 must still see the
     * chain: 1002 Dan Heng (丹恒)'s Eidolon 4 「施放终结技消灭敌方目标时」 fires when the ultimate breaks the target and
     * the <b>break damage</b> lands the killing blow.
     *
     * <p>Reader: {@code Battle.castOf(damage)}, which every cast-carrying event uses ({@code KILL} / {@code DEATH} /
     * {@code DAMAGE_SETTLED}).
     */
    private com.laosun.aluminium.enums.SkillCategory causedByCast;

    /**
     * The cast this instance was derived from - see {@link #causedByCast}.
     */
    public com.laosun.aluminium.enums.SkillCategory getCausedByCast() {
        return causedByCast;
    }

    /**
     * Records the cast that produced this derived instance.
     */
    public void setCausedByCast(com.laosun.aluminium.enums.SkillCategory causedByCast) {
        this.causedByCast = causedByCast;
    }

    /* Records the intended toughness reduction (fluent, like the other instance mutators). */
    /**
     * The targets hit by the attack that produced this instance.
     *
     * <p>Note: The engine's pattern for "a cast-level fact a rule must be able to read": the caller holds it and
     * <b>the instance carries the answer</b> (see {@code setSkillKey} / {@code setStance}). An EMPTY set means
     * "unknown" -- a hand-made or placeholder skill -- so a selector fails rather than guesses.
     */
    private java.util.Set<CanHit> hitTargets = java.util.Set.of();

    /**
     * Records the targets of the attack behind this instance. Immutable by construction.
     */
    public void setHitTargets(java.util.Set<? extends CanHit> targets) {
        this.hitTargets = java.util.Set.copyOf(targets);
    }

    /**
     * The targets of the attack behind this instance; empty means unknown.
     */
    public java.util.Set<CanHit> hitTargets() {
        return hitTargets;
    }

    public Damage setStance(double value) {
        this.stance = value;
        return this;
    }

    public Damage(CanHit attacker, CanHit defender, DamageElement element, DamageType type, double skillBaseValue) {
        this(attacker, defender, element, type, skillBaseValue, SkillCategory.UNSPECIFIED);
    }

    /**
     * The full constructor: the same instance, plus which kind of cast produced it.
     *
     * <p>The category is what makes a <b>scoped</b> DMG boost possible - "basic attack DMG Boost" must not
     * reach a skill, and the damage type cannot tell the two apart. Instances that are not an in-battle cast
     * (break, super break, DOT, additional/follow-up, true damage, a technique used outside battle) leave it
     * {@link SkillCategory#UNSPECIFIED}; follow-up damage has its own
     * {@code AttributeType.FOLLOW_UP_DAMAGE_BOOST}, gated on the damage type, so it must not also collect a
     * scoped cast boost.
     *
     * @param castCategory the category of the producing cast, or {@code null} for "not a cast" (normalised
     *                     to {@link SkillCategory#UNSPECIFIED}, so the field is never null)
     */
    public Damage(CanHit attacker, CanHit defender, DamageElement element, DamageType type,
                  double skillBaseValue, SkillCategory castCategory) {
        this.attacker = attacker;
        this.defender = defender;
        this.element = Objects.requireNonNull(element);
        this.type = Objects.requireNonNull(type);
        this.skillBaseValue = skillBaseValue;
        this.castCategory = castCategory == null ? SkillCategory.UNSPECIFIED : castCategory;
    }

    /**
     * Compatibility constructor: the damage type defaults to {@link DamageType#NORMAL}.
     */
    public Damage(CanHit attacker, CanHit defender, DamageElement element, double skillBaseValue) {
        this(attacker, defender, element, DamageType.NORMAL, skillBaseValue);
    }

    // ==================================================================
    // Zone accessors: lazily created, and only through here, guaranteeing
    // "at most one instance per zone"
    // ==================================================================

    @Getter(AccessLevel.NONE)
    private BoostArea boostArea;
    @Getter(AccessLevel.NONE)
    private VulnerableArea vulnerableArea;
    @Getter(AccessLevel.NONE)
    private ReductionArea reductionArea;
    @Getter(AccessLevel.NONE)
    private FatigueArea fatigueArea;
    @Getter(AccessLevel.NONE)
    private WeaknessArea weaknessArea;
    @Getter(AccessLevel.NONE)
    private CritArea critArea;
    @Getter(AccessLevel.NONE)
    private DefenceArea defenceArea;
    @Getter(AccessLevel.NONE)
    private ResistArea resistArea;
    @Getter(AccessLevel.NONE)
    private FinalBoostArea finalBoostArea;
    @Getter(AccessLevel.NONE)
    private ComboArea comboArea;
    @Getter(AccessLevel.NONE)
    private BaseMultiArea baseMultiArea;
    @Getter(AccessLevel.NONE)
    private MonsterTakenArea monsterTakenArea;

    /**
     * How much of this hit an element absorb eats, in the settled number's units. Subtracted after every
     * multiplier, floored at zero (see {@link #toValue()}).
     */
    private double absorbed;

    /**
     * Whether this instance SKIPS the damage-boost zone entirely.
     *
     * <p>「该伤害不受加成影响」 (light cone 23013's rider): the sentence states a damage that is a share of a recorded number and
     * explicitly takes no boosts, so folding it through the boost zone would report a number that is too high. Off by default -
     * every shipped instance is boosted - and opted into by the effect that creates it ({@code unboosted: true}).
     */
    private boolean skipsBoost;

    /**
     * @return whether this instance is exempt from the boost zone
     */
    public boolean skipsBoost() {
        return skipsBoost;
    }

    /**
     * @return this instance, marked exempt from the boost zone
     */
    public Damage skipsBoostZone() {
        this.skipsBoost = true;
        return this;
    }

    /**
     * The game's second additive DMG-boost factor (created if it does not exist).
     */
    public FinalBoostArea finalBoostArea() {
        if (finalBoostArea == null) {
            damageArea.add(finalBoostArea = new FinalBoostArea());
        }
        return finalBoostArea;
    }

    /**
     * The combo-attack boost (created if it does not exist).
     */
    public ComboArea comboArea() {
        if (comboArea == null) {
            damageArea.add(comboArea = new ComboArea());
        }
        return comboArea;
    }

    /**
     * The base-damage multiplier (created if it does not exist).
     */
    public BaseMultiArea baseMultiArea() {
        if (baseMultiArea == null) {
            damageArea.add(baseMultiArea = new BaseMultiArea());
        }
        return baseMultiArea;
    }

    /**
     * The monster's own vulnerability, outside the cap (created if it does not exist).
     */
    public MonsterTakenArea monsterTakenArea() {
        if (monsterTakenArea == null) {
            damageArea.add(monsterTakenArea = new MonsterTakenArea());
        }
        return monsterTakenArea;
    }

    /**
     * DMG boost zone (created if it does not exist).
     */
    public BoostArea boostArea() {
        if (boostArea == null) {
            damageArea.add(boostArea = new BoostArea());
        }
        return boostArea;
    }

    /**
     * Vulnerability zone (created if it does not exist).
     */
    public VulnerableArea vulnerableArea() {
        if (vulnerableArea == null) {
            damageArea.add(vulnerableArea = new VulnerableArea());
        }
        return vulnerableArea;
    }

    /**
     * Reduction zone (created if it does not exist).
     */
    public ReductionArea reductionArea() {
        if (reductionArea == null) {
            damageArea.add(reductionArea = new ReductionArea());
        }
        return reductionArea;
    }

    /**
     * Fatigue zone: 「虚弱」 scales the whole hit by {@code 1 - FatigueRatio}, floored by the defender's
     * {@code MinimumFatigueRatio} (the game's 0x540 / 0x508). Created only when a fatigue is stated, so an ordinary hit's
     * breakdown does not grow a row that is always 1.
     *
     * @param fatigue the attacker's fatigue ratio (0.3 = the hit loses 30%)
     * @param minimum the defender's floor for the multiplier, 0 for none
     * @return this damage
     */
    public Damage addFatigue(double fatigue, double minimum) {
        if (fatigue == 0) {
            return this;
        }
        fatigueArea().set(fatigue, minimum);
        return this;
    }

    /**
     * The fatigue zone (created if it does not exist).
     */
    public FatigueArea fatigueArea() {
        if (fatigueArea == null) {
            damageArea.add(fatigueArea = new FatigueArea());
        }
        return fatigueArea;
    }

    /**
     * Weakness zone (created if it does not exist).
     */
    public WeaknessArea weaknessArea() {
        if (weaknessArea == null) {
            damageArea.add(weaknessArea = new WeaknessArea());
        }
        return weaknessArea;
    }

    /**
     * Crit zone (created if it does not exist).
     */
    public CritArea critArea() {
        if (critArea == null) {
            damageArea.add(critArea = new CritArea());
        }
        return critArea;
    }

    /**
     * Defence zone (created if it does not exist).
     */
    public DefenceArea defenceArea() {
        if (defenceArea == null) {
            damageArea.add(defenceArea = new DefenceArea());
        }
        return defenceArea;
    }

    /**
     * Resistance zone (created if it does not exist).
     */
    public ResistArea resistArea() {
        if (resistArea == null) {
            damageArea.add(resistArea = new ResistArea());
        }
        return resistArea;
    }

    // ==================================================================
    // Assembly side: parameter semantics are nailed down here; Battle / Buff
    // only hand over numbers
    // ==================================================================

    /**
     * DMG boost zone: additive (0.3 = 30%). Break / super break / true damage does not
     * take this zone.
     */
    public Damage addBoost(double pct) {
        return addBoost(pct, ModifierSource.UNKNOWN, 0);
    }

    /**
     * DMG boost zone (with source): the source info makes it easy to revoke by source and
     * to debug.
     */
    public Damage addBoost(double pct, ModifierSource source, int roleId) {
        boostArea().add(pct, source, roleId);
        return this;
    }

    /**
     * The game's second DMG-boost factor ({@code Level_FinalDamageAddedRatio}): its own multiplier, applied after
     * the additive element/all-type/DoT sum. Kept separate because folding it in reads a different number whenever
     * both are non-zero ({@code HSR.md} §2.2 / §10.3).
     */
    public Damage addFinalBoost(double pct) {
        finalBoostArea().add(pct);
        return this;
    }

    /**
     * The combo-attack boost ({@code ComboDamageAddedRatio}): its own multiplier after the crit zone.
     */
    public Damage addComboBoost(double pct) {
        comboArea().add(pct);
        return this;
    }

    /**
     * The base-damage multiplier ({@code BaseDamageMultiRatio}), stored as a delta from 1.
     */
    public Damage addBaseMulti(double pct) {
        baseMultiArea().add(pct);
        return this;
    }

    /**
     * The defender's own vulnerability, applied as a multiplier <b>outside</b> the capped vulnerability zone.
     */
    public Damage addMonsterTaken(double pct) {
        monsterTakenArea().add(pct);
        return this;
    }

    /**
     * Element absorb: an absolute number subtracted from the settled damage after every multiplier
     * ("吸收是减法项", {@code HSR.md} §2.2). Not a zone: a subtraction cannot be expressed as a multiplier.
     */
    public Damage addAbsorb(double amount) {
        if (amount > 0) {
            absorbed += amount;
        }
        return this;
    }

    /**
     * A flat amount added to this instance's <b>base</b> - "伤害值提高,提高数值等同于三月七防御力的 30%".
     *
     * <p><b>Why it is not {@link #addBoost}.</b> The boost zone is multiplicative ({@code 1 + Σ}) and therefore
     * expresses "this hit deals X% more"; the documents also state an <b>absolute</b> increase ("提高数值等同于
     * &lt;某属性&gt; 的 Y%" in 12 of the 93 character files), and folding that number into a percentage zone is only
     * equal to the sentence when the instance's base happens to equal the attribute - otherwise it is a different
     * number that looks right.
     *
     * <p><b>Where it enters.</b> The <b>base layer</b>: {@code Battle.assemble} adds it before the first zone, so the
     * addition takes crit / DMG boost / defence / resistance exactly like the skill multiplier does. That is the
     * documented decision (the HSR.md §2 zone table) rather than an accident: "伤害<b>值</b>提高" names a
     * value, and a value that did not crit would be a different mechanic from the one the text describes.
     *
     * @param value the amount to add (may be negative, and the assembled total is still floored at 1)
     */
    public void addFlat(double value) {
        this.flatAddend += value;
    }

    /**
     * The absolute amount this instance carries on top of its skill multiplier ({@code 0} = none).
     */
    @Getter
    private double flatAddend = 0;

    /**
     * A flat amount added to this instance <b>after every zone</b> - the settled number's own addend.
     *
     * <p><b>Why {@link #addFlat} is not this.</b> {@code addFlat} enters the <b>base</b> layer, so the amount is
     * multiplied by crit, DMG boost, defence and resistance. The documents also state a raise that is <b>not</b> part of
     * the multiplier chain: 「终结技对指定敌方单体造成的伤害额外提高，提高数值等同于刃 150% 本场战斗中累计的已损失生命值」
     * (1205 Blade (刃)'s Eidolon 1). Folding that into the base would make it crit and be boosted - a different number
     * that looks right; and re-settling it as a second {@code DAMAGE} would roll a second crit, which is the other
     * spelling the same sentence refuses.
     *
     * <p><b>Where it enters.</b> {@link #toValue()} adds it after every zone and after the element absorb, so it is
     * exactly "the settled amount plus this number". The one-point floor stays at the settlement entry point
     * ({@code DamageService.assemble}), so a value of 0 here still settles as 1.
     *
     * @param value the amount to add (may be negative; the result is floored at 0 here)
     */
    public void addSettledFlat(double value) {
        this.settledAddend += value;
    }

    /**
     * The absolute amount this instance carries on top of its <b>settled</b> value ({@code 0} = none).
     *
     * @see #addSettledFlat
     */
    @Getter
    private double settledAddend = 0;

    /**
     * Whether this instance lands on the <b>designated</b> target of the cast that produced it.
     *
     * <p>Only a Blast (and the aimed slot of an area cast) distinguishes - the neighbours of a Blast are instances of
     * the same cast on other units. Reader: 1205 Blade (刃)'s Eidolon 1, whose raise is stated for 「指定敌方单体」 and
     * must not reach the neighbours. An instance built outside a cast (a hand-made probe, a DOT tick) answers
     * {@code false}, which is the reading that never pays a clause the sentence did not state.
     */
    private boolean mainTarget;

    /**
     * Whether this instance is one of the two <b>neighbour</b> hits of a Blast (they share the adjacent column while
     * the centre reads the main column). Read by {@code damage_is_adjacent_target} - reader: 1008 Arlan's Eidolon 6
     * 「对相邻目标的伤害倍率提高到与主目标相同」. Unlike "not the main target", this is true only for a BLAST's
     * neighbours, not for the non-aimed victims of an area skill or a bounce.
     */
    private boolean adjacentTarget;

    /**
     * Whether this instance is part of a <b>joint attack</b> (连携攻击). The game tags these instances
     * {@code DamageTag 3:40} - 1402's enhanced basic 「孤锋千吻」 carries it on both Aglaea's and the Garmentmaker's
     * instances; the talent's additional damage does not. Read by {@code damage_is_joint_attack}.
     */
    private boolean jointAttack;

    /**
     * Records whether this instance lands on the cast's designated target.
     *
     * @param value {@code true} for the centre of a Blast / the aimed target of a single-target cast
     */
    public void setMainTarget(boolean value) {
        this.mainTarget = value;
    }

    /**
     * Records whether this instance is a Blast's neighbour hit.
     *
     * @param value {@code true} only for BLAST's left/right instances
     */
    public void setAdjacentTarget(boolean value) {
        this.adjacentTarget = value;
    }

    /**
     * Marks this instance as part of a joint attack.
     *
     * @param value {@code true} when the game's {@code DamageTag 3:40} applies
     */
    public void setJointAttack(boolean value) {
        this.jointAttack = value;
    }

    /**
     * Whether this instance is part of a joint attack (see {@link #jointAttack}).
     *
     * @return {@code true} when the instance carries the game's joint-attack tag
     */
    public boolean isJointAttack() {
        return jointAttack;
    }

    /**
     * Vulnerability zone: additive; the cap is applied uniformly when the multiplier is read.
     */
    public Damage addVulnerable(double pct) {
        return addVulnerable(pct, ModifierSource.UNKNOWN, 0);
    }

    public Damage addVulnerable(double pct, ModifierSource source, int roleId) {
        vulnerableArea().add(pct, source, roleId);
        return this;
    }

    /**
     * Reduction zone: {@code r} is taken in [0,1]; after an internal clamp it enters the
     * multiplication as {@code -r} (coefficient = Π(1 - r)).
     */
    public Damage addReduction(double pct) {
        return addReduction(pct, ModifierSource.UNKNOWN, 0);
    }

    public Damage addReduction(double pct, ModifierSource source, int roleId) {
        reductionArea().add(pct, source, roleId);
        return this;
    }

    /**
     * Weakness zone: coefficient = 1 - Σ weakness.
     */
    public Damage addWeakness(double pct) {
        return addWeakness(pct, ModifierSource.UNKNOWN, 0);
    }

    public Damage addWeakness(double pct, ModifierSource source, int roleId) {
        weaknessArea().add(pct, source, roleId);
        return this;
    }

    /**
     * Crit zone: the dice are rolled outside ({@code Battle} uses its injected Random);
     * here we only record "did it crit, and how much crit DMG".
     */
    public Damage crit(boolean isCrit, double criticalDamage) {
        critArea().set(isCrit, criticalDamage);
        return this;
    }

    /**
     * Have the effect dictate this segment's crit pair (e.g. Robin's additional damage
     * fixes 100% crit rate / 150% crit DMG).
     *
     * <p>Difference from {@link #crit(boolean, double)}: this one sets {@code critFixed},
     * so {@code Battle.assemble} will not roll again from the attacker's stat sheet,
     * nor overwrite it with the sheet's crit DMG.
     *
     * @param isCrit         whether this segment crits
     * @param criticalDamage this segment's fixed crit DMG (0.5 = +50%)
     */
    public Damage fixedCrit(boolean isCrit, double criticalDamage) {
        critArea().set(isCrit, criticalDamage);
        this.critFixed = true;
        return this;
    }

    /**
     * Have the effect fix this segment's crit RATE only ("this damage's crit rate is fixed at 100%"), leaving the
     * crit damage to the attacker's own sheet.
     *
     * <p>Difference from {@link #fixedCrit(boolean, double)}: that one states BOTH numbers, so it sets
     * {@code critFixed} and the settlement never reads the sheet. This one must NOT resolve the crit damage here: it
     * is read in {@code Battle.assemble} after {@code DEALING_DAMAGE}, so an instance-level crit-damage rider still
     * applies - resolving it at construction would silently drop those riders.
     *
     * @param isCrit whether the fixed rate makes this segment crit ({@code true} = 100%, {@code false} = 0%)
     * @return this segment
     */
    public Damage fixedCritRate(boolean isCrit) {
        this.critRateFixed = true;
        this.critRateCrits = isCrit;
        return this;
    }

    /**
     * Whether the effect fixed this segment's crit RATE and left the crit damage to the sheet.
     *
     * @return {@code true} when the roll must not happen at all
     */
    public boolean isCritRateFixed() {
        return critRateFixed;
    }

    /**
     * What the fixed crit rate decides for this segment.
     *
     * @return {@code true} = always crits, {@code false} = never crits
     */
    public boolean fixedRateCrits() {
        return critRateCrits;
    }

    /*
     * Defence zone: (200 + 10  x  attacker level) / (effective DEF + 200 + 10  x  attacker level).
     *
     * @param attackerLevel   attacker level
     * @param defenderDefence defender's DEF
     * @param defenceIgnore   DEF-ignore ratio, clamped to [0,1]
     */
    /**
     * The energy the cast that produced THIS hit spent, or {@code 0} (the reader is light cone 23062).
     *
     * <p>Note: It rides on the instance for the same reason the extras below do: "每消耗 1 点能量值"
     * modifies the hit BEING SETTLED, and {@code DEALING_DAMAGE} is the only event that hands that instance over.
     * Note: Not a constructor parameter like {@code castCategory}: its value is only known after the damage is built
     * (Battle reads the energy just before zeroing it) and before the settlement.
     */
    private double castEnergySpent = 0;

    /**
     * Extra DEF-ignore carried by THIS hit, added by a rule firing on {@code DEALING_DAMAGE}.
     */
    private double extraDefenceIgnore = 0;

    /**
     * Extra CRIT CHANCE carried by THIS hit, added by a rule on {@code DEALING_DAMAGE}.
     */
    private double extraCritChance = 0;

    /**
     * Extra CRIT DAMAGE carried by THIS hit, same route.
     */
    private double extraCritDamage = 0;

    /**
     * Extra resistance penetration carried by THIS hit, added by a rule on {@code DEALING_DAMAGE}:
     * "发动【勘破•斩】或【勘破•灭】造成伤害时…物理属性抗性穿透提高20%" is a property of the hit, not a
     * permanent stat of the wearer (the same reasoning as {@link #extraDefenceIgnore}).
     */
    private double extraPenetration = 0;

    /**
     * Records how much energy the producing cast spent; the settlement reads it (light cone 23062).
     */
    public Damage withCastEnergySpent(double value) {
        this.castEnergySpent = value;
        return this;
    }

    /**
     * The energy the producing cast spent ({@code 0} for anything that is not an ultimate).
     */
    public double getCastEnergySpent() {
        return castEnergySpent;
    }

    /**
     * "对陷入负面效果的敌方目标造成伤害时暴击率提高 X%" is a property of the hit, not of the wearer.
     */
    public Damage addCritChance(double value) {
        this.extraCritChance += value;
        return this;
    }

    /**
     * "对陷入禁锢状态的敌方目标造成伤害时暴击伤害提高 X%".
     */
    public Damage addCritDamage(double value) {
        this.extraCritDamage += value;
        return this;
    }

    /**
     * The crit chance this hit adds beyond the attacker's attribute, as a fraction.
     */
    public double getExtraCritChance() {
        return this.extraCritChance;
    }

    /**
     * The crit damage this hit adds beyond the attacker's attribute, as a fraction.
     */
    public double getExtraCritDamage() {
        return this.extraCritDamage;
    }

    /**
     * Adds resistance penetration to THIS instance only.
     */
    public Damage addPenetration(double value) {
        this.extraPenetration += value;
        return this;
    }

    /**
     * The resistance penetration this instance carries beyond the attacker's attributes, as a fraction.
     */
    public double getExtraPenetration() {
        return this.extraPenetration;
    }

    /**
     * Whether this instance's crit roll came out as a hit - {@code false} when the instance has no crit zone at all (a
     * DOT, break damage, Elation damage: none of them can crit).
     *
     * <p>Why this accessor and not {@link #critArea()}: that one <b>creates</b> the zone on demand, so a caller that only
     * wants to read would silently add it to the settlement. Readers: a front end's per-instance line, and the guard
     * that counts how many chances a 「触发暴击时…」 clause got on a multi-segment skill (1002 Dan Heng (丹恒)'s Skill is
     * four instances, so four rolls).
     */
    public boolean isCrit() {
        return critArea != null && critArea.isCrit();
    }

    /**
     * Adds to the DEF-ignore this instance carries: "对&lt;某类目标&gt;造成伤害时无视其 X% 防御力" is a property of this hit,
     * not of the wearer. `Battle` fires `DEALING_DAMAGE` before it settles the defence zone, so this is read in time.
     */
    public Damage addDefenceIgnore(double value) {
        this.extraDefenceIgnore += value;
        return this;
    }

    /**
     * The DEF-ignore this instance carries beyond the attacker's attribute, as a fraction.
     */
    public double getDefenceIgnore() {
        return this.extraDefenceIgnore;
    }

    public Damage defence(int attackerLevel, double defenderDefence, double defenceIgnore) {
        defenceArea().set(attackerLevel, defenderDefence, defenceIgnore + extraDefenceIgnore);
        return this;
    }

    /**
     * Resistance zone: coefficient = 1 - clamp(RES - penetration, {@link Constant#RESIST_MIN}, {@link Constant#RESIST_MAX}).
     */
    public Damage resist(double resist, double penetration) {
        resistArea().set(resist, penetration + extraPenetration);
        return this;
    }

    public Damage trueDamage() {
        this.trueDamage = true;
        return this;
    }

    /**
     * Records which cast settled this instance.
     *
     * @param sequence the battle's cast sequence
     */
    public void stampCast(long sequence) {
        this.castSequence = sequence;
    }

    /**
     * The cast that settled this instance, or {@code 0}.
     *
     * @return the sequence number
     */
    public long castSequence() {
        return castSequence;
    }

    public Damage notCountsAsAttack() {
        this.countsAsAttack = false;
        return this;
    }

    // ==================================================================
    // Settlement
    // ==================================================================

    /**
     * Multiplies the base value by every zone that {@link Area#applies(DamageType) applies}
     * to this damage type.
     *
     * <p>Pure algebra: the minimum-damage clamp ({@code Math.max(1, …)}) stays in
     * {@code Battle.calculateDamage}.
     *
     * @return the final value of this hit
     */
    public double toValue() {
        // The base layer = the skill multiplier plus any absolute addend ("提高数值等同于...的 Y%"), so the
        // addition is multiplied by every zone below exactly like the multiplier is. Note: A true-damage instance skips
        // the zones, and it takes the addend the same way - a value is a value.
        double base = skillBaseValue + flatAddend;
        if (trueDamage && Constant.TRUE_DMG_SKIP_ZONES) {
            // No zones to come after, so "after every zone" is the same place as here - and a settled addend that was
            // silently dropped on true damage would be the "field no one reads" this project keeps refusing.
            return base + settledAddend;
        }
        double value = base;
        for (Area area : damageArea) {
            if (area.applies(type)) {
                value *= area.getRate();
            }
        }
        // Element absorb is a SUBTRACTION, not a multiplier ("吸收是减法项", HSR.md §2.2): it comes after every
        // multiplier and can take the hit to zero. Break / super break / true damage keep their own formulas and
        // never see it - the same gating the boost zone uses, because the absorb sits in the boost chain.
        if (absorbed > 0 && type.isBoostable()) {
            value = Math.max(0, value - absorbed);
        }
        // The settled addend comes after EVERY zone (and after the absorb): 「伤害额外提高，提高数值等同于…」 names a
        // number of its own, not a factor - see addSettledFlat. A true-damage instance took its value above and returns
        // earlier; a value is a value, and this one is added to whatever the zones produced.
        if (settledAddend != 0) {
            value = Math.max(0, value + settledAddend);
        }
        return value;
    }

    /**
     * Per-zone multiplier breakdown of this hit, for logs / UI (which zones multiplied this
     * hit out).
     *
     * @return an insertion-ordered map: {@code base} to each zone name to {@code final}
     */
    public Map<String, Double> breakdown() {
        Map<String, Double> breakdown = new LinkedHashMap<>();
        breakdown.put("base", skillBaseValue);
        if (flatAddend != 0) {
            breakdown.put("flat_addend", flatAddend);
        }
        for (Area area : damageArea) {
            if (area.applies(type)) {
                breakdown.put(area.getClass().getSimpleName(), area.getRate());
            }
        }
        if (absorbed > 0 && type.isBoostable()) {
            breakdown.put("absorb", -absorbed);
        }
        if (settledAddend != 0) {
            breakdown.put("settled_addend", settledAddend);
        }
        breakdown.put("final", toValue());
        return breakdown;
    }

    /**
     * A read-only snapshot of the zones used by this hit. For tests and logs only -
     * the settlement loop iterates the field directly.
     *
     * @return an immutable copy of the zone list, in creation order
     */
    public List<Area> getDamageArea() {
        return List.copyOf(damageArea);
    }

    // ==================================================================
    // The zone family: the abstract contract + two branches (accumulating zone /
    // computed zone)
    // ==================================================================

    /**
     * A damage zone: takes the parameters it needs, outputs one multiplier.
     *
     * <p>{@link #getRate()} is {@code final} on purpose - every zone's raw rate goes
     * through {@link #min()}/{@link #max()}, so a subclass cannot forget its cap
     * (vulnerable 3.5, reduction 0.01, ...).
     */
    public abstract static class Area {
        /**
         * The raw, un-clamped multiplier of this zone.
         */
        protected abstract double rate();

        /**
         * The final multiplier of this zone, clamped into [{@link #min()}, {@link #max()}].
         */
        public final double getRate() {
            return Math.clamp(rate(), min(), max());
        }

        /**
         * Lower bound of this zone's multiplier.
         *
         * <p>No policy by default, symmetric with {@link #max()}'s {@code +∞}:
         * the base class does not invent bounds. Every official floor is declared by the
         * zone that owns it - reduction 0.01 and weakness 0.2 (HSR.md §2.2), resistance
         * 0.1 (HSR.md §2.5), crit 1.0.
         */
        protected double min() {
            return Double.NEGATIVE_INFINITY;
        }

        /**
         * Upper bound of this zone's multiplier; no cap by default.
         */
        protected double max() {
            return Double.POSITIVE_INFINITY;
        }

        /**
         * Whether this zone applies to the given damage type.
         *
         * <p>Break damage is not boosted, DOT cannot crit, ... Declaring it here keeps the
         * rule in one place instead of relying on callers to skip the modifier.
         *
         * @param type the damage type of the hit being settled
         * @return {@code true} if this zone participates in {@link #toValue()}
         */
        public boolean applies(DamageType type) {
            return true;
        }

        @Override
        public String toString() {
            return getClass().getSimpleName() + "(x" + getRate() + ")";
        }
    }

    /**
     * A zone that accumulates modifiers: internally a {@link DoubleValue} whose base is
     * fixed at 1.0, so the zone is always a multiplier. Subclasses only decide how their
     * inputs enter the {@code DoubleValue} and how the result is bounded.
     */
    public abstract static class PercentArea extends Area {
        protected final DoubleValue value = DoubleValue.one();

        /**
         * Sanity floor, <b>not</b> a game rule: an accumulating zone never returns a
         * negative multiplier, because a negative factor would flip the sign of the whole
         * hit. There is no negative DMG boost / vulnerability in the game data; zones with an
         * <i>official</i> floor (reduction 0.01, weakness 0.2 - HSR.md §2.2) override this.
         */
        @Override
        protected double min() {
            return 0.0;
        }

        protected void addPercent(double pct, ModifierSource source, int roleId) {
            value.addModifier(Modifier.addPercent(pct, source, roleId));
        }

        protected void multiplyPercent(double pct, ModifierSource source, int roleId) {
            value.addModifier(Modifier.multiplyPercent(pct, source, roleId));
        }

        /**
         * The un-clamped accumulated value, for assertions and debugging.
         */
        public DoubleValue raw() {
            return value;
        }

        /**
         * Removes every modifier contributed by the given source (buff expiry / dispel).
         */
        public void removeModifiersFrom(ModifierSource source, int roleId) {
            for (Modifier modifier : value.filterBySource(source)) {
                if (modifier.getSourceRoleId() == roleId) {
                    value.removeModifier(modifier);
                }
            }
        }

        @Override
        protected double rate() {
            return value.get();
        }
    }

    /**
     * DMG boost zone: {@code 1 + Σ DMG boost}. Break / super break / true damage does not
     * take this zone.
     */
    public static final class BoostArea extends PercentArea {
        @Override
        public boolean applies(DamageType type) {
            return type.isBoostable();
        }

        public BoostArea add(double pct) {
            return add(pct, ModifierSource.UNKNOWN, 0);
        }

        public BoostArea add(double pct, ModifierSource source, int roleId) {
            addPercent(pct, source, roleId);
            return this;
        }
    }

    /**
     * The game's second additive DMG-boost factor ({@code Level_FinalDamageAddedRatio}): {@code 1 + delta}.
     *
     * <p>Gated like {@link BoostArea} - break / super break / true damage do not take the boost chain at all.
     */
    public static final class FinalBoostArea extends PercentArea {
        @Override
        public boolean applies(DamageType type) {
            return type.isBoostable();
        }

        public FinalBoostArea add(double pct) {
            addPercent(pct, ModifierSource.UNKNOWN, 0);
            return this;
        }
    }

    /**
     * The combo-attack boost ({@code ComboDamageAddedRatio}): {@code 1 + delta}, gated like {@link BoostArea}.
     */
    public static final class ComboArea extends PercentArea {
        @Override
        public boolean applies(DamageType type) {
            return type.isBoostable();
        }

        public ComboArea add(double pct) {
            addPercent(pct, ModifierSource.UNKNOWN, 0);
            return this;
        }
    }

    /**
     * The base-damage multiplier ({@code BaseDamageMultiRatio}): {@code 1 + delta} (delta from 1, see the attribute).
     */
    public static final class BaseMultiArea extends PercentArea {
        @Override
        public boolean applies(DamageType type) {
            // MULTIPLY_DAMAGE is an explicit per-instance "damage multiplier" amendment, not part of the additive
            // DMG-boost bucket. Elation has already folded its own formula into the base, so the factor still belongs
            // to its settled value (1505's slot 29 raises the next Ultimate and its Talent Elation riders by 150%).
            // Break and break-applied DoT use the game's pure-damage chain: they skip the additive boost / final boost
            // / fatigue, but BaseDamageMultiRatio is still multiplied in (capture 20261224_165717_154: a Break with
            // base_damage_multi_ratio 1.5 and a break-DoT tick with 2.0 both match only as engine x ratio).
            return type.isBoostable() || type == DamageType.ELATION
                    || type == DamageType.BREAK || type == DamageType.BREAK_DOT;
        }

        public BaseMultiArea add(double pct) {
            addPercent(pct, ModifierSource.UNKNOWN, 0);
            return this;
        }
    }

    /**
     * The defender's own vulnerability ({@code Monster_DamageTakenRatio}): {@code 1 + delta}, applied
     * <b>outside</b> {@link VulnerableArea}'s cap - so a target at the cap still takes this much more.
     */
    public static final class MonsterTakenArea extends PercentArea {
        public MonsterTakenArea add(double pct) {
            addPercent(pct, ModifierSource.UNKNOWN, 0);
            return this;
        }
    }

    /**
     * Vulnerability zone: {@code 1 + Σ vulnerability}, capped as a whole at
     * {@link Constant#VULNERABLE_CAP}.
     */
    public static final class VulnerableArea extends PercentArea {
        @Override
        protected double max() {
            return Constant.VULNERABLE_CAP;
        }

        public VulnerableArea add(double pct) {
            return add(pct, ModifierSource.UNKNOWN, 0);
        }

        public VulnerableArea add(double pct, ModifierSource source, int roleId) {
            addPercent(pct, source, roleId);
            return this;
        }
    }

    /**
     * Reduction zone: {@code Π(1 - r)} - each {@code r} is clamped to [0,1] on the way in,
     * and the product is then floored at {@link Constant#REDUCTION_MIN}.
     */
    public static final class ReductionArea extends PercentArea {
        @Override
        protected double max() {
            return 1.0;
        }

        @Override
        protected double min() {
            return Constant.REDUCTION_MIN;
        }

        public ReductionArea add(double r) {
            return add(r, ModifierSource.UNKNOWN, 0);
        }

        public ReductionArea add(double r, ModifierSource source, int roleId) {
            multiplyPercent(-Math.clamp(r, 0, 1), source, roleId);
            return this;
        }
    }

    /**
     * 「虚弱」: {@code clamp(1 - FatigueRatio, MinimumFatigueRatio, 1)}.
     *
     * <p>One place, like every zone: the attacker's number and the defender's floor meet here so no caller can apply the
     * fatigue without the floor, or the floor without the fatigue.
     */
    public static final class FatigueArea extends Area {
        private double fatigue;
        private double minimum;

        /**
         * Fatigue multiplies only the boostable direct-damage types. Capture
         * {@code 20261224_121633_776} sets {@code attacker_fatigue_ratio=0.1} on all
         * 491 events and it is present on the 145 direct hits (Basic/Skill/Ultimate/
         * Follow-Up/Technique), but absent from the 328 Elation, 5 Break and 3 DoT
         * events (whose residual is exactly the reduction zone, not 0.9 x that).
         */
        @Override
        public boolean applies(DamageType type) {
            return type.isBoostable();
        }

        FatigueArea set(double fatigue, double minimum) {
            this.fatigue = fatigue;
            this.minimum = minimum;
            return this;
        }

        @Override
        protected double min() {
            return 0.0;
        }

        @Override
        protected double max() {
            return 1.0;
        }

        @Override
        protected double rate() {
            return Math.clamp(1 - fatigue, Math.clamp(minimum, 0.0, 1.0), 1.0);
        }
    }

    /**
     * Weakness zone: {@code 1 - Σ weakness}, floored at {@link Constant#WEAKNESS_MIN}.
     */
    public static final class WeaknessArea extends PercentArea {
        @Override
        protected double min() {
            return Constant.WEAKNESS_MIN;
        }

        public WeaknessArea add(double w) {
            return add(w, ModifierSource.UNKNOWN, 0);
        }

        public WeaknessArea add(double w, ModifierSource source, int roleId) {
            addPercent(-w, source, roleId);
            return this;
        }
    }

    /**
     * Crit zone: {@code crit ? 1 + crit DMG : 1}. The dice live in {@code Battle}; here we
     * only keep the books.
     */
    public static final class CritArea extends Area {
        private boolean crit;
        private double criticalDamage;

        @Override
        public boolean applies(DamageType type) {
            return type.isCrittable();
        }

        public CritArea set(boolean isCrit, double criticalDamage) {
            this.crit = isCrit;
            this.criticalDamage = criticalDamage;
            return this;
        }

        /**
         * Whether this instance crit -- the reader {@code Battle} needs to fire {@code CRIT_DEALT}.
         */
        public boolean isCrit() {
            return crit;
        }

        @Override
        protected double min() {
            return 1.0;
        }

        @Override
        protected double rate() {
            return crit ? 1 + criticalDamage : 1.0;
        }
    }

    /**
     * Defence zone: {@code (200 + 10L) / (effDef + 200 + 10L)},
     * where {@code effDef = def  x  (1 - clamp(DEF ignore))}.
     */
    public static final class DefenceArea extends Area {
        private int attackerLevel = 80;
        private double defenderDefence;
        private double defenceIgnore;

        public DefenceArea set(int attackerLevel, double defenderDefence, double defenceIgnore) {
            this.attackerLevel = attackerLevel;
            this.defenderDefence = defenderDefence;
            this.defenceIgnore = Math.clamp(defenceIgnore, 0, 1);
            return this;
        }

        @Override
        protected double max() {
            return 1.0;
        }

        @Override
        protected double rate() {
            double effectiveDefence = Math.max(0, defenderDefence * (1 - defenceIgnore));
            double levelTerm = Constant.DEFENCE_CONST + Constant.DEFENCE_PER_LEVEL * attackerLevel;
            return levelTerm / (effectiveDefence + levelTerm);
        }
    }

    /**
     * Resistance zone: {@code 1 - clamp(RES - penetration, RESIST_MIN, RESIST_MAX)}.
     */
    public static final class ResistArea extends Area {
        private double resist;
        private double penetration;

        public ResistArea set(double resist, double penetration) {
            this.resist = resist;
            this.penetration = penetration;
            return this;
        }

        @Override
        protected double min() {
            return 1 - Constant.RESIST_MAX;
        }

        @Override
        protected double max() {
            return 1 - Constant.RESIST_MIN;
        }

        @Override
        protected double rate() {
            // Resistance zone = 1 - RES, RES ranges over [-1, 0.9] so resistance zone [0.1, 2.0]
            // (HSR.md §2.5, negative RES applies at full effect)
            double resolved = Math.clamp(resist - penetration, Constant.RESIST_MIN, Constant.RESIST_MAX);
            return 1 - resolved;
        }
    }
}
