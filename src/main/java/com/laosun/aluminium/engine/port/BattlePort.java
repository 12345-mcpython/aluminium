package com.laosun.aluminium.engine.port;

import com.laosun.aluminium.buff.AbstractBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.energy.EnergyGain;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Queue;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.*;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.DebuffClass;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skillpoint.SkillPointPolicy;
import com.laosun.aluminium.state.Resource;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;

import java.util.List;
import java.util.Random;

/**
 * Everything a trigger rule may ask of the battlefield, as one fat interface.
 *
 * <p><b>Why this exists.</b> Before it, every op handler held a {@link Battle} - the whole runtime, 159 public methods
 * - so an op could reach anything, and no op could be exercised without standing up a real battle. This interface is
 * the <b>union</b> of what the trigger package actually calls (74 names, 87 declarations once overloads are counted),
 * extracted from {@code Battle} rather than designed: the point is that the dependency is now a list, and the list can
 * be shortened. Splitting it into narrow ports ({@code Roster}, {@code TurnOrder}, {@code TriggerSink},
 * {@code RngSource}, ...) is the next step; a fat port first means the handlers never have to be touched twice.
 *
 * <p><b>What is deliberately absent.</b> Nothing is here "for completeness": a method belongs to this interface only
 * because a rule path calls it. {@code Battle} implements it with no body changes, which is the other half of the
 * argument - the seam is new, the behaviour is not.
 *
 * <p><b>Note:</b> {@code TriggerTable.TriggerContext} still holds the concrete {@link Battle}. That is deliberate for
 * now: a handler passes {@code ctx.battle()} (a {@code Battle}) into the helpers, and a {@code Battle} is assignable
 * to this interface, so the ripple stops at the handler boundary instead of reaching into the condition machinery.
 */
public interface BattlePort {

    /**
     * The concrete engine behind this port.
     *
     * <p><b>Why an escape hatch exists at all.</b> Two call sites hand the battlefield to a {@code Skill} or an
     * {@code AttackSequence}, whose {@code execute} still takes a {@link Battle} - they are the next layer to be
     * ported, and changing them now would drag the skill, enemy and battle packages into this commit. Keeping the cast
     * here rather than in each handler means there is <b>one</b> place to delete it from, and grepping for
     * {@code engine()} finds every caller.
     *
     * @return this port's engine
     */
    Battle engine();

    public Battle.PendingCast currentCast();

    public Battle.StanceResult reduceToughness(CanHit attacker, Enemy enemy, DamageElement element, double stanceDamage, SkillCategory fromCast, boolean ignoreWeakness);

    public Battle.StanceResult reduceToughness(CanHit attacker, Enemy enemy, DamageElement element, double stanceDamage, SkillCategory fromCast);

    public Battle.StanceResult reduceToughness(CanHit attacker, Enemy enemy, DamageElement element, double stanceDamage);

    public boolean delayMovePercent(CanHit target, double percent);

    public boolean firstThisTurn(String key);

    public boolean grantExtraTurn(CanHit actor);

    public boolean insertAction(CanHit actor);

    public boolean rollChance(double chance);

    public boolean singleUseLeft(Skill skill);

    public boolean tryApplyDebuff(CanHit caster, CanHit target, AbstractBuff buff, double baseChance, String specificResistKey);

    public CanHit currentRulePick();

    public CanHit randomAdjacentEnemy(CanHit center);

    public CanHit randomOpponent(CanHit owner);

    public DebuffClass lastAppliedDebuffClass();

    public Resource partyResource(String id);

    public Countdown startCountdown(CanHit owner, String name, double speed);

    public Countdown startCountdown(String name, double speed);

    public double applyAdditionalDamage(CanHit attacker, CanHit target, DamageElement element, double base, Double fixedCritRate, Double fixedCritDamage, DamageType type, SkillCategory castCategory, boolean unboosted);

    public double applyAdditionalDamage(CanHit attacker, CanHit target, DamageElement element, double base, Double fixedCritRate, Double fixedCritDamage, DamageType type, SkillCategory castCategory, boolean unboosted, boolean jointAttack);

    public double applyAdditionalDamage(CanHit attacker, CanHit target, DamageElement element, double base, Double fixedCritRate, Double fixedCritDamage, DamageType type, SkillCategory castCategory);

    public double applyAdditionalDamage(CanHit attacker, CanHit target, DamageElement element, double base, Double fixedCritRate, Double fixedCritDamage, DamageType type);

    public double applyAdditionalDamage(CanHit attacker, CanHit target, DamageElement element, double base, Double fixedCritRate, Double fixedCritDamage);

    public double applyAdditionalDamage(CanHit attacker, CanHit target, DamageElement element, double base);

    public double applyDamage(CanHit target, Damage damage);

    public double applyEnergyGain(CanHit target, EnergyGain gain);

    public double applyTrueDamage(CanHit attacker, CanHit target, DamageElement element, double base);

    public double elationLaughMultiplier();

    public double elationLaughMultiplier(CanHit dealer);

    /**
     * The extra laugh points a marked dealer folds in addition to the ordinary merged count ("teammates' frozen
     * gifts", 1511's Eidolon 4). Zero for every dealer that does not carry the marker.
     */
    public int elationExtraAllyGiftPoints(CanHit dealer);

    /**
     * The laugh POINTS a settlement of Elation damage folds with right now: the cast's own count while that cast is
     * being resolved (「固定计入 20 笑点」 is a fact about the CAST), and otherwise the merged 【好活当赏】 snapshot.
     *
     * <p>Separate from {@link #elationLaughMultiplier()} because a rule may state a FLOOR for the count
     * (「至少计入等同于能量上限的【好活当赏】」): a floor is compared against the POINTS, never against the factor.
     *
     * @return the points the fold would use ({@code 0} when nothing is counted)
     */
    public double elationLaughPoints();

    /**
     * The laugh-point curve of Elation damage: {@code 1 + 笑点×5/(笑点+240)}.
     *
     * <p>The one reader of the curve, so the three settlement sites - a cast's own fold, a rule's {@code DAMAGE} and
     * its {@code ADD_DAMAGE} - cannot drift apart.
     *
     * @param laughs the laugh points the instance counts ({@code >= 0})
     * @return the factor
     */
    static double laughCurve(double laughs) {
        return 1 + laughs * 5.0 / (laughs + 240);
    }

    public double grantEnergy(CanHit target, double amount);

    public double grantShield(CanHit provider, CanHit target, double amount, String ruleId);

    public double grantShield(CanHit provider, CanHit target, double amount);

    public double grantShield(CanHit target, double amount);

    public double heal(CanHit healer, CanHit target, double baseAmount);

    public double heal(CanHit healer, CanHit target, double baseAmount, SkillCategory fromCast);

    public double setHp(CanHit target, double value);

    public double hpLostThisAction(CanHit unit);

    public double hpLostInLastInstance(CanHit unit);

    public double settledDamageThisEvent();

    public double tickDotStateNow(CanHit target, DamageElement element, double percent);

    public int attackSequence();

    public int castAppliedCount(String stateName);

    public int countedLaughPoints();

    public int fire(TriggerPayload.Cast payload);

    public int fire(TriggerPayload.ResourceChanged payload);

    public int fire(TriggerPayload.Simple payload);

    public int fireForAlly(TriggerPayload.AllySubject payload);

    /**
     * Announces 「the summon attacked」 ({@code SUMMON_ATTACK}), once per ATTACK rather than once per rider.
     *
     * <p><b>Why it is a port method and not a bare {@code fire}.</b> A {@code DAMAGE} effect attributed to a summon IS that
     * summon's attack, so it announces itself like a cast does (1204's 「【神君】行动后…」, 1505's 行裁断, light cone 23042's
     * "the memosprite's next attack"). But content also hangs DAMAGE riders on {@code SUMMON_ATTACK} itself, and a rider is
     * not a second attack: without the guard the cone's own rider re-entered itself until the recursion limit tripped
     * (measured on the replay gate). The counter lives here, where the announcement is made.
     *
     * @param summon the summon that attacked
     * @param target the unit its attack was aimed at
     */
    public void fireSummonAttack(CanHit summon, CanHit target, java.util.List<CanHit> hitTargets);

    public int getSkillPointMax();

    public int getSkillPoints();

    public int partyResourceValue(String id);

    public int summonCountOf(CanHit master);

    public int waveSequence();

    public List<? extends CanHit> getOpponents(CanHit self);

    public List<? extends CanHit> getSideOf(CanHit self);

    public List<CanHit> adjacentEnemies(CanHit center);

    public List<CanHit> allies();

    public List<CanHit> enemies();

    public List<CanHit> lethallyHitThisAction();

    public List<CanHit> lostHpThisAction();

    public List<CanHit> mapAttackers();

    /**
     * Every teammate who opened the battle, through either a map basic attack or a technique entry.
     */
    public List<CanHit> battleStarters();

    /**
     * The teammate who actually entered the battle, or {@code null} when no entrance was stated.
     */
    public CanHit entrant();

    public List<CanHit> waveMonsters();

    public List<Character> characters();

    public List<Countdown> countdowns();

    public List<Countdown> countdownsOf(CanHit owner);

    /**
     * Takes a named countdown off the action bar - the other half of {@code startCountdown}.
     *
     * @param owner the unit that placed it
     * @param name  its log name
     * @return how many were removed
     */
    public int removeCountdown(CanHit owner, String name);

    public List<Enemy> enemyUnits();

    public List<Signal> getQueueSnapshot();

    public List<Summon> summonsOf(CanHit master);

    public Queue queue();

    public SkillPointPolicy getSkillPointPolicy();

    public String getLastStackGainedName();

    public String getLastStateEndedName();

    public String lastChangedResource();

    public double lastResourceOverflow();

    public Summon memospriteOf(CanHit master);

    public Summon placePanelLessSummon(Character master, String name, Double speed);

    public Summon placePanelLessSummon(Character master, String name);

    public Summon summonAnotherMemosprite(Character master);

    public Summon summonMemosprite(Character master, String name);

    public Summon summonMemosprite(Character master);

    public Summon summonOf(CanHit master);

    public Summon summonServant(Character master);

    public void announceControl(CanHit applier, CanHit target, String name);

    public void announceRuleFired(CanHit owner, String op);

    public void beginRulePick(CanHit pick);

    public void deferSharedDamage(CanHit attacker, CanHit receiver, double base, com.laosun.aluminium.enums.DamageElement element);

    public void deferUntilWave(TriggerTable.CompiledRule rule, TriggerTable.TriggerContext context);

    public void endRulePick();

    public void fireStackGained(CanHit carrier, String stackName);

    public void gainSkillPoint(int n);

    public void markNextCastCountedLaughs(int laughs);

    public void noteElationGift(CanHit holder, int turns);

    /**
     * Announces that a unit has just RECEIVED 【好活当赏】, carrying how many points it was given
     * ({@link com.laosun.aluminium.enums.TriggerEvent#ELATION_GIFT_GAINED}).
     *
     * <p>Every entry point that hands the gift to a unit calls this, so 「当…获得【好活当赏】时」 has one moment
     * whichever spelling granted it: the moment's close, a rule's {@code GAIN_RESOURCE}, and
     * {@code CREDIT_LAUGH_POINTS}.
     *
     * @param holder the unit that received the gift
     * @param points how many points it was given (the event's amount); a non-positive count announces nothing
     */
    public void fireElationGiftGained(CanHit holder, int points);

    /**
     * 「【好活当赏】的持续时间增加 N 回合」 for one unit - the STATE layer and the frozen count both read it.
     *
     * @param holder the unit whose gift lasts longer
     * @param turns  how many turns to add
     */
    public void raiseElationGiftTurns(CanHit holder, int turns);

    /**
     * The gift's duration as the number of the holder's turn-ends its frozen count survives.
     *
     * @param holder the unit receiving the gift
     * @return the count of turn-ends {@link #noteElationGift(CanHit, int)} should be given
     */
    public int elationGiftTurnEnds(CanHit holder);

    /**
     * The same, counting a STATED number of laugh points instead of the party pool's.
     *
     * @param holder the unit the count is frozen onto
     * @param count  the laugh points it counts
     * @param turns  how many of its own turns it lasts
     */
    public void noteElationGift(CanHit holder, int count, int turns);

    /**
     * The 笑点 the last CLOSED 「阿哈时刻」 consumed - the number 「消耗爽点的 #1%」 is a share of.
     *
     * <p>Only the moment's close knows it: by the time the clause runs the pool is already empty, so no counter can answer.
     *
     * @return the amount consumed, or 0 when no moment has closed
     */
    public int lastAhaMomentSpent();

    public void recordCastApplied(String stateName);

    Random getRng();
}
