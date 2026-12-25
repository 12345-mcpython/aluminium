package com.laosun.aluminium.entity;

import com.laosun.aluminium.data.GluttonyRules;
import com.laosun.aluminium.enums.Camp;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.AttributeBuilder;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.laosun.aluminium.enums.AttributeType.*;

/**
 * An enemy combatant in the action queue.
 *
 * <p>Enemies are typically aligned with {@link Camp#ENEMY}; their attributes are scaled by
 * level / instance / elite-group multipliers in {@code EnemyScaler} and assembled by
 * {@code EnemyFactory}.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class Enemy extends CanHit {

    /**
     * Per-element resistance (0.2 = 20% RES). An element missing from the table has no
     * resistance. Filled from {@code monster_config.json}'s {@code damage_resistance}.
     */
    private Map<DamageElement, Double> damageResist = Map.of();

    /**
     * Specific debuff resistance: the key is a {@code STAT_*} string from the data,
     * the value is the mitigation ratio.
     *
     * <p>Example: Ice Edge {@code {"STAT_CTRL_Frozen": 1}} = fully immune to freeze
     * (1 = 100% resistance). It participates as the last factor {@code (1 - specific)}
     * of {@code Battle.hitChance}.
     *
     * <p>Measured against the data: 999 of the 2649 monsters carry this column; the keys
     * that occur include
     * {@code STAT_CTRL_Frozen / STAT_CTRL / STAT_Confine / STAT_Entangle /
     * STAT_DOT_Burn / STAT_DOT_Electric / STAT_DOT_Poison} and so on.
     */
    private Map<String, Double> debuffResist = Map.of();

    /**
     * Weakness elements (from {@code stance_weak} in {@code monster_config.json}). Empty by
     * default = no weakness (102 entries in the data lack this item).
     *
     * <p>This is data: hitting a weakness element allows toughness reduction; the
     * judgement and the toughness-reduction mechanic live in the damage-settlement code.
     */
    private Set<DamageElement> stanceWeak = Set.of();

    /**
     * Weaknesses an EFFECT inserted, which EXPIRE: element so turns still to run.
     * Note: A second table on purpose, not a replacement: {@link #stanceWeak} is DATA (from
     * {@code monster_config.json}) and never expires, so every existing reader keeps its meaning.
     * Note: Counted in the TARGET's own turns, matching {@code TURN_END} where it is ticked.
     */
    private final java.util.Map<DamageElement, Integer> timedWeak = new java.util.LinkedHashMap<>();

    /**
     * Silver Wolf LV.999's 【禁限弱点】: every element is weak to the enemy for the rest of the battle, and its
     * immovable base resistance is overwritten by the rules the implant states. Unlike {@link #timedWeak}, this is
     * not a turn countdown; it persists until the Battle ends.
     */
    private boolean restrictedWeakness;

    /**
     * The reduction applied where the base resistance was already zero. Positive in the attribute's direction,
     * so 0.2 means "base zero becomes -20% resistance". Supplied by {@code IMPLANT_RESTRICTED_WEAKNESS}.
     */
    private double restrictedResistanceDown;

    /**
     * Current toughness (toughness reduction decreases it; the value is given by
     * {@code EnemyScaler}: template  x  level group  x  instance multiplier).
     */
    private double stance;

    /**
     * Max toughness (= the initial {@link #stance}).
     */
    private double maxStance;

    /**
     * Number of toughness bars (multi-bar toughness, from the template's {@code stance_count}).
     */
    private int stanceCount;

    /**
     * This monster's own toughness element (template {@code stance_type}).
     */
    private DamageElement stanceType;

    /**
     * This monster's summon roster: the monster ids it may bring onto the field, straight from
     * {@code monster_config.json}'s {@code summon_id} (non-positive entries already dropped at load).
     *
     * <p>An empty roster is the norm (195of 2649 monsters) and means "this monster summons nothing".
     * Keeping the roster on the instance rather than looking the config up again at summon time means the
     * <b>caller</b> can decide when, without also having to know which table the data came from - the same
     * split as {@link #phases} (data here, timing in the caller).
     */
    private List<Integer> summonIds = List.of();

    /**
     * Whether it is in the broken state (set on break, cleared on recovery).
     */
    private boolean broken;

    /**
     * The element of this break (used by break damage and the DOT type).
     */
    private DamageElement brokenElement;

    /**
     * Remaining turns of the broken state (turn skipping / action delay is maintained by the
     * break handling; this class only keeps the field).
     */
    private int brokenRemainTurns;

    /**
     * Phase table: a skill that becomes the active one once the enemy is at or below an HP ratio,
     * kept in <b>ascending</b> threshold order.
     *
     * <p>{@link #activeSkill()} reads the current HP every time it is asked, so a phase change needs no
     * bookkeeping at all - no flag to flip, no transition to schedule.
     *
     * <p>This threshold skill table is <b>not</b> the multi-HP-bar state. The bars live in {@link #hpBars}:
     * they are the source's {@code PhaseMaxHPRatio} rows, drained one at a time. A skill threshold is read
     * against the bar that is current right now.
     */
    private final List<PhaseSkill> phases = new ArrayList<>();

    /**
     * The maximum HP of each HP bar, in order: the source's {@code PhaseMaxHPRatio} times the same scaled
     * base HP. Empty means the ordinary single pool.
     *
     * <p>A bar is not a heal or a shield: when damage empties the current bar the unit stays on the field,
     * the next bar is opened at its own ceiling, and the excess of that one hit is not carried into it.
     * The ceiling of every bar is written into the HEALTH attribute as its base, so max-HP modifiers on
     * the enemy keep applying to whichever bar is current.
     */
    private List<Double> hpBars = List.of();

    /** Zero-based index of the bar currently being depleted (0 for a single-pool enemy). */
    private int hpBarIndex;

    /** 贪饕侵蚀 state, or {@code null} for an ordinary monster. Installed by {@link #installGluttony}. */
    @Getter(lombok.AccessLevel.NONE)
    @Setter(lombok.AccessLevel.NONE)
    private GluttonyHp gluttony;

    /**
     * The kit's allowance of extra actions appended to this enemy's ordinary turn ({@code OneMorePerTurn}).
     * Reset when the ordinary turn opens; an extra turn continues the same allowance and does not reset it.
     */
    private int extraActionsPerTurn;

    /** Extra actions still available in the current turn chain. */
    private int extraActionsRemaining;

    /** Whether this enemy actually cast a skill in the turn currently running. */
    private boolean actedThisTurn;

    /**
     * Authored normal-turn actions. The default battle policy takes the next entry on each enemy
     * turn; an empty list keeps the old single {@code COMMON} skill behaviour.
     */
    private List<EnemySkill> actionRotation = List.of();

    /** How many entries of {@link #actionRotation} have already been handed to the policy. */
    private int actionRotationIndex;

    /** Counter-gated sequences from the kit; empty keeps the ordinary rotation. */
    private List<com.laosun.aluminium.model.EnemyKitMode> actionModes = List.of();
    /** Every authored move by its raw skill row id, used when a mode selects a sequence. */
    private Map<Integer, EnemySkill> actionMoves = Map.of();
    /** Which mode currently owns the sequence, and how far that mode has advanced. */
    private String activeActionMode;
    private int activeActionModeIndex;

    /**
     * Sourced, enemy-owned mechanics. Unlike the reference action rotation above this table is
     * delivered by the ordinary trigger bus, with the monster itself as the rule owner.
     */
    private TriggerTable triggerTable = TriggerTable.EMPTY;

    /**
     * One phase: at or below {@code hpRatio} of max HP, {@code skill} is what this enemy acts with.
     */
    public record PhaseSkill(double hpRatio, Skill skill) {
    }

    /**
     * Registers a phase. Thresholds are kept sorted, so they may be added in any order.
     *
     * @param hpRatio the HP ratio (0.5 = half) at or below which {@code skill} takes over
     * @param skill   the skill to act with from that point on
     */
    public void setPhaseSkill(double hpRatio, Skill skill) {
        if (skill == null) {
            return;
        }
        phases.add(new PhaseSkill(hpRatio, skill));
        phases.sort(java.util.Comparator.comparingDouble(PhaseSkill::hpRatio));
    }

    /**
     * How many phases are registered (0 = no phase behaviour, which is every enemy today).
     */
    public int phaseCount() {
        return phases.size();
    }

    /**
     * The skill to act with <b>right now</b>, or {@code null} when no phase applies.
     *
     * <p>The <b>lowest</b> registered threshold the enemy is at or below wins, which is what makes the list
     * ascending: the first match is the tightest one, so a boss at 20% uses its 20% phase and not its 80%
     * one. {@code null} means "no phase behaviour applies" and the caller should use the enemy's ordinary
     * {@code COMMON} skill - returning {@code null} rather than that skill keeps this class from having to
     * know which slot the fallback lives in.
     */
    public Skill activeSkill() {
        double maxHp = getMaxHp();
        double ratio = maxHp <= 0 ? 1.0 : getCurrentHp() / maxHp;
        for (PhaseSkill phase : phases) {
            if (ratio <= phase.hpRatio()) {
                return phase.skill();
            }
        }
        return null;
    }

    /**
     * Installs the per-bar HP ceilings (the scaled base HP times each phase's ratio), puts the HEALTH
     * attribute on the first bar and fills it.
     *
     * <p>The factory calls this from the source's {@code PhaseMaxHPRatio}; a judge may use it to state a
     * small bar shape directly. A single-element list is the ordinary pool and behaves like no list at all.
     *
     * @param maxima the ceiling of each bar in order; positive and non-empty
     */
    public void installHpBars(List<Double> maxima) {
        if (maxima == null || maxima.isEmpty()) {
            throw new IllegalArgumentException("an enemy needs at least one HP bar");
        }
        List<Double> copy = new ArrayList<>();
        for (Double each : maxima) {
            if (each == null || !(each > 0) || !Double.isFinite(each)) {
                throw new IllegalArgumentException("every HP bar needs a positive finite ceiling: " + maxima);
            }
            copy.add(each);
        }
        hpBars = List.copyOf(copy);
        hpBarIndex = 0;
        getAttribute(HEALTH).base(hpBars.getFirst());
        setCurrentHpForEffect(getMaxHp());
    }

    /**
     * @return how many HP bars this enemy has (1 for an ordinary single-pool enemy)
     */
    public int getHpBarCount() {
        return Math.max(1, hpBars.size());
    }

    /**
     * @return the zero-based index of the bar currently being depleted
     */
    public int getHpBarIndex() {
        return hpBarIndex;
    }

    /**
     * @return whether another HP bar is waiting behind the current one
     */
    public boolean hasNextHpBar() {
        return hpBarIndex + 1 < hpBars.size();
    }

    /**
     * Opens the next HP bar after the current one was emptied: it becomes current at its own ceiling and is
     * filled to it. The HEALTH attribute's base is the new ceiling; modifiers that were on the attribute
     * keep applying, so "max HP down" does not silently come off at a bar change.
     *
     * <p>Does nothing unless the current bar is really empty and a next one exists. The caller (damage
     * settlement) is the one that prevents the empty bar from meaning death, and announces the change.
     *
     * @return whether the bar advanced
     */
    public boolean advanceHpBar() {
        if (getCurrentHp() > 0 || hpBarIndex + 1 >= hpBars.size()) {
            return false;
        }
        hpBarIndex++;
        getAttribute(HEALTH).base(hpBars.get(hpBarIndex));
        setCurrentHpForEffect(getMaxHp());
        return true;
    }

    /**
     * Gives this enemy a 贪饕侵蚀 life: an extra bar that opens after the first mortal hit, extra
     * HP loss converted from damage, and an execution threshold. See {@link GluttonyHp} for the
     * exact model. The rule is independent of the existing HP-bar list; it runs on top of whichever
     * bar is current.
     *
     * @param params      the five invasion parameters
     * @param activePhase 0 = this enemy's last phase, otherwise an exact 1-based monster phase
     * @throws IllegalStateException when the enemy already has such a rule
     */
    public void installGluttony(GluttonyRules.Params params, int activePhase) {
        if (gluttony != null) {
            throw new IllegalStateException("enemy already has a gluttony rule");
        }
        gluttony = new GluttonyHp(this, params, activePhase);
    }

    /** @return whether this enemy carries a 贪饕侵蚀 rule */
    public boolean hasGluttony() {
        return gluttony != null;
    }

    /** @return this enemy's 贪饕侵蚀 state, or {@code null} when it has no such rule */
    public GluttonyHp getGluttony() {
        return gluttony;
    }

    /**
     * Opens one of this enemy's own turns.
     *
     * @param extraTurn {@code true} for an extra / inserted turn (the allowance is carried over),
     *                  {@code false} for an ordinary turn (the allowance is reset to the kit's quota)
     */
    public void beginEnemyTurn(boolean extraTurn) {
        if (!extraTurn) {
            extraActionsRemaining = Math.max(0, extraActionsPerTurn);
        }
        actedThisTurn = false;
    }

    /**
     * Records that this enemy really cast a skill in the turn currently running. A skipped turn (broken,
     * controlled, or a policy that declined) never calls this, so it does not earn an extra action.
     */
    public void noteActionTaken() {
        actedThisTurn = true;
    }

    /**
     * @return whether the turn just acted out has both a real action and allowance left for one more
     */
    public boolean wantsExtraAction() {
        return actedThisTurn && extraActionsRemaining > 0;
    }

    /**
     * Spends one unit of the per-turn extra-action allowance.
     */
    public void consumeExtraAction() {
        if (extraActionsRemaining > 0) {
            extraActionsRemaining--;
        }
    }

    /**
     * Takes the next authored action, advancing the rotation.
     *
     * @return the next skill, or {@code null} when this enemy has no authored rotation
     */
    public EnemySkill nextActionSkill() {
        if (actionModes != null && !actionModes.isEmpty()) {
            for (var mode : actionModes) {
                boolean applies = true;
                for (var required : mode.whileAtLeast().entrySet()) {
                    if (getResources().value(required.getKey()) < required.getValue()) {
                        applies = false;
                        break;
                    }
                }
                if (!applies) {
                    continue;
                }
                if (!mode.id().equals(activeActionMode)) {
                    activeActionMode = mode.id();
                    activeActionModeIndex = 0;
                }
                EnemySkill next = actionMoves.get(mode.rotation().get(
                        activeActionModeIndex % mode.rotation().size()));
                activeActionModeIndex++;
                actionRotationIndex++;
                return next;
            }
            activeActionMode = null;
            activeActionModeIndex = 0;
        }
        if (actionRotation == null || actionRotation.isEmpty()) {
            return null;
        }
        EnemySkill next = actionRotation.get(actionRotationIndex % actionRotation.size());
        actionRotationIndex++;
        return next;
    }

    public Enemy(String name, Camp camp, DoubleValue[] attributes) {
        super(name, camp, attributes);
    }

    public Enemy(String name, DoubleValue[] attributes) {
        super(name, Camp.ENEMY, attributes);
    }

    public static Enemy fromAttributes(String name, double health, double defence, double attack, double speed) {
        AttributeBuilder attributeBuilder = new AttributeBuilder();
        attributeBuilder.setBase(HEALTH, health);
        attributeBuilder.setBase(DEFENCE, defence);
        attributeBuilder.setBase(ATTACK, attack);
        attributeBuilder.setBase(SPEED, speed);
        return new Enemy(name, attributeBuilder.build());
    }

    /**
     * Whether the given element is one of this enemy's weaknesses.
     *
     * <p>This is the single judgement point for "weakness toughness reduction" -
     * do not reach for {@link #stanceWeak} directly any more, or a future change to the
     * judgement rule will miss the call sites.
     *
     * @param element the damage element of an incoming hit ({@code null} to {@code false})
     * @return {@code true} if the element is a weakness
     */
    public boolean isWeakTo(DamageElement element) {
        return element != null && (restrictedWeakness || stanceWeak.contains(element) || timedWeak.containsKey(element));
    }

    /**
     * Adds an element to this enemy weaknesses ("为指定敌方单体添加 X 属性弱点",; readers 1315, 1310).
     * Goes through the setter, as the note above asks. Note: No LIFETIME: the documents say "持续 2 回合",
     * and a set has no expiry -- that half stays registered.
     */
    public void addWeakness(DamageElement element) {
        if (element == null || stanceWeak.contains(element)) {
            return;
        }
        java.util.Set<DamageElement> widened = new java.util.HashSet<>(stanceWeak);
        widened.add(element);
        setStanceWeak(widened);
    }

    /**
     * "添加…弱点，持续 N 回合" (1006 - 1405 - 1310 - 1315): the same insertion, but it expires.
     * Note: A repeat call REFRESHES the count rather than being ignored -- the text says the weakness lasts N
     * turns, and re-inserting an existing one is still that clause firing (unlike {@code WEAKNESS_ADDED},…)
     * which the caller guards separately.)
     */
    public void addWeakness(DamageElement element, int turns) {
        if (element == null || turns <= 0) {
            return;
        }
        timedWeak.put(element, turns);
    }

    /**
     * Whether this enemy carries a weakness an <b>effect</b> inserted - as opposed to one its data gave it.
     *
     * <p>The distinction is the engine's already: {@link #stanceWeak} is DATA from {@code monster_config.json} and never
     * expires, while {@code timedWeak} holds exactly the weaknesses a rule added. Reader: light cone 23041's 「若敌方目标拥有
     * <b>装备者添加的</b>弱点」, where "added" is the only thing the sentence needs - a data weakness is not added by anyone.
     *
     * @return {@code true} when at least one effect-inserted weakness is still running
     */
    public boolean hasAddedWeakness() {
        return restrictedWeakness || !timedWeak.isEmpty();
    }

    /**
     * Installs Silver Wolf LV.999's 【禁限弱点】. Permanent for this battle: the enemy is weak to every element and
     * its base resistance is treated as zero where it was positive; where it was already zero it becomes
     * {@code -resistanceDown} instead. A repeat implant leaves the first one's numbers alone.
     *
     * @param resistanceDown positive reduction used only where the base resistance is zero
     */
    public void implantRestrictedWeakness(double resistanceDown) {
        if (!(resistanceDown > 0)) {
            throw new IllegalArgumentException("restricted weakness needs a positive fallback resistance reduction");
        }
        if (!restrictedWeakness) {
            restrictedResistanceDown = resistanceDown;
        }
        restrictedWeakness = true;
    }

    /**
     * Whether 【禁限弱点】 is installed on this enemy.
     *
     * @return {@code true} after a successful implant, for the rest of this battle
     */
    public boolean hasRestrictedWeakness() {
        return restrictedWeakness;
    }

    /**
     * The resistance BEFORE combat reduction attributes, after applying 【禁限弱点】 to the data's base value.
     * This is the one number DamageService starts from, so the implant cannot silently disagree with the damage
     * formula.
     *
     * @param element damage element
     * @return effective base resistance (positive resists, negative amplifies)
     */
    public double baseResistanceAgainst(DamageElement element) {
        double base = element == null ? 0.0 : damageResist.getOrDefault(element, 0.0);
        if (!restrictedWeakness) {
            return base;
        }
        return base > 0.0 ? 0.0 : base - restrictedResistanceDown;
    }

    /**
     * One of the target's own turns has ended: run every timed weakness down, dropping the expired.
     */
    public void tickTimedWeaknesses() {
        if (timedWeak.isEmpty()) {
            return;
        }
        java.util.Map<DamageElement, Integer> left = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<DamageElement, Integer> each : timedWeak.entrySet()) {
            if (each.getValue() > 1) {
                left.put(each.getKey(), each.getValue() - 1);
            }
        }
        timedWeak.clear();
        timedWeak.putAll(left);
    }

    /**
     * How many elements this one is weak to.
     *
     * <p>The enemy's own data is the answer (its {@code stance_weak} list); no new state is tracked, and a unit with no
     * weakness bar (a character, a summon) is not this class at all, so asking one is a type question the caller answers.
     */
    public int weaknessCount() {
        if (restrictedWeakness) {
            return DamageElement.values().length;
        }
        java.util.Set<DamageElement> both = new java.util.HashSet<>(stanceWeak);
        both.addAll(timedWeak.keySet());
        return both.size();
    }

    /**
     * Whether it has a toughness bar ({@code maxStance > 0}).
     *
     * <p>The toughness-reduction / break judgement goes through here uniformly - do not
     * reach for {@link #maxStance} directly: the data really does contain monsters with 0 toughness.
     *
     * @return {@code true} if this enemy can be broken at all
     */
    public boolean hasToughnessBar() {
        return maxStance > 0;
    }

    /**
     * The toughness bar's ceiling ({@code maxStance}), for a sentence that scales by it.
     *
     * <p>Reader: 1321 The Dahlia's Eidolon 1, whose fixed toughness reduction is 「等同于其韧性上限 25%」. It is a
     * READER of the bar and not a second way to change it: {@link #reduceStance(double)} stays the only way points
     * leave the bar.
     *
     * @return the maximum toughness (0 when the monster has no bar at all)
     */
    public double maxToughness() {
        return maxStance;
    }

    /**
     * The points still on the toughness bar ({@code stance}) - the same quantity {@link #reduceStance(double)} drains.
     *
     * @return the current toughness (0 once broken, or when the monster has no bar)
     */
    public double currentToughness() {
        return stance;
    }

    /**
     * Toughness reduction (called once per damage segment).
     *
     * <p><b>Reaching zero does not break automatically</b> - the break judgement has to
     * distinguish weakness break from non-weakness toughness reduction, so
     * this method is only responsible for deducting and clamping at 0. A target that is
     * already broken is no longer reduced before it recovers (the toughness bar is empty).
     *
     * <p><b>Returns the amount actually consumed</b>: break damage must be settled on
     * "how much did this segment really shave off", not on the skill's nominal toughness
     * reduction - 10 points of toughness left taking a 30-point skill means only 10 counts.
     * Callers must also note: super break uses the excess {@code amount - consumed},
     * so the return value of this method and the nominal value the caller holds are needed
     * together; do not keep only one of them.
     *
     * @param amount toughness reduction points (the skill's {@code stance_list} value  x
     *               weakness / non-weakness coefficient)
     * @return the points actually deducted from the toughness bar (0 = nothing shaved off:
     * already broken / non-positive / bar already empty)
     */
    public double reduceStance(double amount) {
        if (broken || amount <= 0 || stance <= 0) {
            // stance <= 0: the toughness bar is already empty (normally that coincides with
            // broken, but this guard must not assume the caller always goes in order). Only by
            // blocking it explicitly is the return value guaranteed to mean min(amount,
            // remaining toughness); otherwise super break would compute "excess = amount - 0 =
            // the whole hit" and conjure a super break out of an empty toughness bar.
            return 0;
        }
        double consumed = Math.min(stance, amount);
        stance -= consumed;
        return consumed;
    }

    /**
     * Enter the broken state (called when toughness reaches zero).
     *
     * @param element the element that caused the break ({@code null} = unknown, not asserted)
     */
    public void breakEnemy(DamageElement element) {
        broken = true;
        brokenElement = element;
        stance = 0;
    }

    /**
     * Leave the broken state and refill the toughness bar (called when the broken
     * duration in turns ends).
     *
     * <p>Bar-by-bar consumption for multi-bar toughness ({@link #stanceCount} {@code > 1})
     * is left to the break handling; this method only restores the value to full.
     */
    public void recoverFromBroken() {
        broken = false;
        brokenElement = null;
        brokenRemainTurns = 0;
        stance = maxStance;
    }
}
