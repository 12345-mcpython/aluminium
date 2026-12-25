package com.laosun.aluminium.battle;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.damage.BattleDamage;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.GluttonyHp;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.trigger.TriggerPayload;

import java.util.List;

/**
 * Damage assembly and settlement.
 *
 * <p><b>Why this is separate.</b> The zone arithmetic lives in {@link BattleDamage}; this is the
 * ordered settlement around it - assembly, absorption, HP/lethal/death facts, energy and the final
 * observer hand-off. The one rule that shapes the order is that {@code DEALING_DAMAGE} must sit between
 * the zone halves, because a rule answering it can mutate the instance every later zone reads.
 */
public final class DamageService {

    /**
     * Which energy gains one instance may settle.
     */
    public enum EnergyGrant {
        /**
         * The main instance of an attack: hit energy and kill energy.
         */
        ALL,
        /**
         * A derived instance (break / DOT / additional): kill energy only.
         */
        KILL_ONLY,
        /**
         * No energy at all.
         */
        NONE
    }

    /**
     * Announces HP loss.
     */
    @FunctionalInterface
    public interface HpLossSink {
        /**
         * @param target the victim
         * @param before HP before
         * @param after  HP after
         * @param source the attacker
         * @param amount the HP lost
         */
        void accept(CanHit target, double before, double after, CanHit source, double amount);
    }

    /**
     * Announces a kill.
     */
    @FunctionalInterface
    public interface KillSink {
        /**
         * @param attacker the killer
         * @param victim   the killed unit
         */
        void accept(CanHit attacker, CanHit victim);
    }

    private final Battle battle;
    private final TriggerBus bus;
    private final DamageMarks marks;
    private final EnergyService energy;
    private final BattleObservers observers;
    private final HpLossSink hpLossSink;
    private final KillSink killSink;

    /**
     * @param battle     the battle owning the units
     * @param bus        the trigger bus
     * @param marks      the per-action damage marks
     * @param energy     the energy crediting service
     * @param observers  the observer registry
     * @param hpLossSink announces HP loss
     * @param killSink   announces a kill
     */
    public DamageService(Battle battle, TriggerBus bus, DamageMarks marks, EnergyService energy,
                         BattleObservers observers, HpLossSink hpLossSink, KillSink killSink) {
        this.battle = battle;
        this.bus = bus;
        this.marks = marks;
        this.energy = energy;
        this.observers = observers;
        this.hpLossSink = hpLossSink;
        this.killSink = killSink;
    }

    /**
     * Settles one hit as the main instance of its attack.
     *
     * @param target the combatant taking the hit
     * @param damage the hit
     * @return the settled damage, or {@code 0} if the target was already dead
     */
    public double applyDamage(CanHit target, Damage damage) {
        return applyDamage(target, damage, EnergyGrant.ALL);
    }

    /**
     * Settles one hit with an explicit energy grant.
     *
     * @param target the combatant taking the hit
     * @param damage the hit
     * @param grant  which energy gains this instance may settle
     * @return the settled damage
     */
    public double applyDamage(CanHit target, Damage damage, EnergyGrant grant) {
        if (target.isDeath() || target.isInvulnerable()) {
            return 0;
        }
        double settled = assemble(damage);
        settled = BattleDamage.absorbsInto(battle, target, settled);
        bus.addSettledDamage(settled);
        double hpBefore = target.getCurrentHp();
        if (target instanceof Enemy gluttonyTarget) {
            var gluttony = gluttonyTarget.getGluttony();
            if (gluttony != null && gluttony.isActive()) {
                return settleUnderGluttony(target, gluttony, damage, settled, grant, hpBefore);
            }
        }
        boolean lethal = settled >= hpBefore;
        boolean died;
        boolean advancedBar = false;
        if (lethal) {
            target.takeDamage(settled, false);
            marks.markLethal(target);
            bus.fireForAlly(TriggerPayload.AllySubject.of(TriggerEvent.LETHAL_DAMAGE, target, target, 0));
            // The mode's HP lock (贪饕's LockTargetHP): a lethal blow may overkill, but the bar is clamped to the floor
            // and the unit is NOT dead. The capture keeps hitting 万色返空主 at 1 HP (and lets the same cast's later
            // riders land on it); without this the first lethal instance marked it dead and every later one was forfeited.
            if (target.getHpFloor() > 0 && target.getCurrentHp() < target.getHpFloor()) {
                target.setCurrentHpForEffect(target.getHpFloor());
            }
            // A multi-HP-bar enemy (PhaseMaxHPRatio): a bar that empties is not a death while another bar waits.
            // The next bar is opened at its own ceiling and full; this hit's excess is NOT carried into it. The HP
            // floor above runs first, so a locked bar is not opened by a blow the lock kept from emptying it.
            if (target.getCurrentHp() <= 0 && target instanceof Enemy enemy && enemy.advanceHpBar()) {
                advancedBar = true;
                bus.fire(TriggerPayload.Simple.of(TriggerEvent.ENEMY_PHASE_CHANGED, target, target, 0,
                        enemy.getHpBarIndex() + 1));
            }
            died = target.getCurrentHp() <= 0 && !target.getBuffManager().defersDeath();
            if (died) {
                target.perish();
            }
        } else {
            died = target.takeDamage(settled);
            if (target.getHpFloor() > 0 && target.getCurrentHp() < target.getHpFloor()) {
                target.setCurrentHpForEffect(target.getHpFloor());
            }
        }
        // On a bar change the HP has been refilled to the next bar's ceiling. What THIS hit took away is only
        // the remainder of the drained bar, not "before minus the new, larger current value".
        double hpLoss = advancedBar ? hpBefore : hpBefore - target.getCurrentHp();
        double shieldAbsorbed = target.getLastShieldAbsorbed();
        // Every settled instance writes the per-instance loss, including the fully-shielded one (0): a rule that asks "how
        // much did THIS hit take off" must not be able to read the previous hit's number.
        marks.recordInstanceLoss(target, hpLoss);
        bus.fireForAlly(TriggerPayload.AllySubject.of(TriggerEvent.TAKING_HIT, damage.getAttacker(), target,
                settled));
        if (hpLoss > 0) {
            marks.markLostHp(target, hpLoss);
            // The "after" reported with the loss is the end of the drained bar. A refill that opens the next bar
            // is a bar change, not healing, so HP_LOST's before - after = amount stays true across it.
            hpLossSink.accept(target, hpBefore, hpBefore - hpLoss, damage.getAttacker(), hpLoss);
            bus.fireForAlly(TriggerPayload.AllySubject.of(TriggerEvent.HP_LOST, damage.getAttacker(), target,
                    hpLoss));
        }
        bus.fire(TriggerPayload.DamagePayload.of(TriggerEvent.DAMAGE_SETTLED, damage.getAttacker(), target,
                settled, damage, damage.getCastCategory(), 0, List.of()));
        if (died) {
            killSink.accept(damage.getAttacker(), target);
            bus.fire(TriggerPayload.DamagePayload.of(TriggerEvent.DEATH, target, target, 0.0, damage,
                    damage.getCastCategory(), 0, List.of()));
            bus.fire(TriggerPayload.Subject.of(TriggerEvent.KILL, damage.getAttacker(), target, 0, castOf(damage)));
        }
        grantHitAndKillEnergy(target, damage, died, grant);
        double applied = shieldAbsorbed + hpLoss;
        for (Battle.DamageObserver observer : observers.damageObservers()) {
            observer.onDamageSettled(damage, applied, hpLoss, shieldAbsorbed, died);
        }
        return applied;
    }

    /**
     * Settles a hit against a monster whose 贪饕 lock is live. The ordinary part is always taken
     * without committing death first; {@link GluttonyHp} then decides
     * whether the hit is converted into grey-HP progress, stopped by the lock, or allowed to kill.
     *
     * <p>The ordinary shield and the observer/HP_LOST book-keeping stay the same as the ordinary
     * path. The converted loss is part of the victim's HP loss (but not of the damage instance's
     * settled number); the remaining HP is what the loser actually lost after any rescue heal.
     */
    private double settleUnderGluttony(CanHit target, GluttonyHp gluttony,
                                       Damage damage, double settled, EnergyGrant grant, double hpBefore) {
        boolean lethal = settled >= hpBefore;
        target.takeDamage(settled, false);
        if (lethal) {
            marks.markLethal(target);
            bus.fireForAlly(TriggerPayload.AllySubject.of(TriggerEvent.LETHAL_DAMAGE, target, target, 0));
        }
        gluttony.afterOrdinaryDamage(hpBefore, isElationDamage(damage));
        boolean advancedBar = false;
        if (target.getCurrentHp() <= 0 && target instanceof Enemy enemy && enemy.advanceHpBar()) {
            advancedBar = true;
            bus.fire(TriggerPayload.Simple.of(TriggerEvent.ENEMY_PHASE_CHANGED, target, target, 0,
                    enemy.getHpBarIndex() + 1));
        }
        double hpLoss = advancedBar ? hpBefore : Math.max(0, hpBefore - target.getCurrentHp());
        boolean died = target.getCurrentHp() <= 0 && !target.getBuffManager().defersDeath();
        if (died) {
            target.perish();
        }
        double shieldAbsorbed = target.getLastShieldAbsorbed();
        marks.recordInstanceLoss(target, hpLoss);
        bus.fireForAlly(TriggerPayload.AllySubject.of(TriggerEvent.TAKING_HIT, damage.getAttacker(), target,
                settled));
        if (hpLoss > 0) {
            marks.markLostHp(target, hpLoss);
            hpLossSink.accept(target, hpBefore, hpBefore - hpLoss, damage.getAttacker(), hpLoss);
            bus.fireForAlly(TriggerPayload.AllySubject.of(TriggerEvent.HP_LOST, damage.getAttacker(), target,
                    hpLoss));
        }
        bus.fire(TriggerPayload.DamagePayload.of(TriggerEvent.DAMAGE_SETTLED, damage.getAttacker(), target,
                settled, damage, damage.getCastCategory(), 0, List.of()));
        if (died) {
            killSink.accept(damage.getAttacker(), target);
            bus.fire(TriggerPayload.DamagePayload.of(TriggerEvent.DEATH, target, target, 0.0, damage,
                    damage.getCastCategory(), 0, List.of()));
            bus.fire(TriggerPayload.Subject.of(TriggerEvent.KILL, damage.getAttacker(), target, 0, castOf(damage)));
        }
        grantHitAndKillEnergy(target, damage, died, grant);
        double applied = shieldAbsorbed + hpLoss;
        for (Battle.DamageObserver observer : observers.damageObservers()) {
            observer.onDamageSettled(damage, applied, hpLoss, shieldAbsorbed, died);
        }
        return applied;
    }

    private static boolean isElationDamage(Damage damage) {
        return damage != null
                && (damage.getType() == DamageType.ELATION || castOf(damage) == SkillCategory.ELATION_DAMAGE);
    }

    /**
     * Assembles and settles one hit's zones.
     *
     * @param damage the hit
     * @return the final damage, floored at 1
     */
    public double assemble(Damage damage) {
        CanHit attacker = damage.getAttacker();
        CanHit defender = damage.getDefender();

        // 「阿兰可以抵抗除持续伤害外的所有伤害」 (1008's trace 抗御, gated at battle start by HP <= 50%): a
        // zero-settled hit, not the 1% reduction floor. The caller still fires TAKING_HIT (so an attack lands and the
        // trace's own removal rule sees it), but no HP is lost and no damage events are raised for a resisted hit.
        if (defender.getBuffManager().hasState(Battle.IMMUNE_TO_ALL_DAMAGE_EXCEPT_DOT_STATE)
                && !damage.getType().isDot()) {
            return 0.0;
        }

        BattleDamage.applyZones(battle, damage);

        // The announcement sits between the halves: a rule may mutate this instance, and every zone
        // below must read the mutated numbers.
        bus.fire(TriggerPayload.DamagePayload.of(TriggerEvent.DEALING_DAMAGE, attacker, defender,
                damage.getSkillBaseValue(), damage, damage.getCastCategory(), damage.getSkillKey(), List.of()));

        if (damage.getType().isCrittable() && !damage.isCritFixed()) {
            double critDamage = attacker.getAttribute(AttributeType.CRIT_ATTACK).get() + damage.getExtraCritDamage()
                    + defender.getAttribute(AttributeType.CRIT_DAMAGE_TAKEN).get();
            if (damage.isCritRateFixed()) {
                // "The crit rate is fixed at 100%": the roll does not happen at all, and the crit damage is the
                // sheet's own number - the same expression a rolled crit uses, read HERE (after DEALING_DAMAGE) so
                // that an instance-level crit-damage rider is included.
                damage.crit(damage.fixedRateCrits(), critDamage);
            } else {
                double critRate = attacker.getAttribute(AttributeType.CRIT_CHANCE).get() + damage.getExtraCritChance();
                boolean isCrit = critRate > 0 && battle.getRng().nextDouble() < critRate;
                damage.crit(isCrit, critDamage);
            }
        }
        if (damage.critArea().isCrit()) {
            bus.fire(TriggerPayload.Subject.of(TriggerEvent.CRIT_DEALT, attacker, defender, 0,
                    damage.getCastCategory()));
        }

        damage.defence(attacker.getLevel(),
                defender.getAttribute(AttributeType.DEFENCE).get(),
                attacker.getAttribute(AttributeType.DEFENCE_IGNORE).get());

        if (defender instanceof Enemy toughnessHolder && toughnessHolder.hasToughnessBar()
                && (!toughnessHolder.isBroken() || damage.getType() == DamageType.BREAK)) {
            damage.addReduction(Constant.TOUGHNESS_DAMAGE_REDUCTION);
        }

        double rawResist = defender instanceof Enemy enemy
                ? enemy.baseResistanceAgainst(damage.getElement())
                : 0.0;
        rawResist -= defender.getAttribute(AttributeType.RESISTANCE_REDUCTION).get();
        // "the WIND resistance of a target in 风化 drops by 25%" (1307 Eidolon 1): the same subtraction, per element, from the
        // constant that names it. Read HERE because this is the one place where the instance's element and the victim meet.
        rawResist -= defender.getAttribute(AttributeType.resistanceReductionFor(damage.getElement())).get();
        rawResist += defender.getAttribute(AttributeType.ALL_TYPE_RESISTANCE).get();
        // …and the attacker-side twin, per element: 「自身与衣匠的雷属性抗性穿透提高 20%」 (1402 Eidolon 6). ADDED to the
        // all-type penetration, not instead of it - a unit can carry both, and the sentence only adds one element.
        damage.resist(rawResist, attacker.getAttribute(AttributeType.DAMAGE_PENETRATION).get()
                + attacker.getAttribute(AttributeType.penetrationFor(damage.getElement())).get());

        attacker.onDamage(battle, damage);
        defender.onDamage(battle, damage);

        return Math.max(1, damage.toValue());
    }

    private void grantHitAndKillEnergy(CanHit target, Damage damage, boolean died, EnergyGrant grant) {
        if (!died) {
            grantHitEnergy(target, damage, grant);
            return;
        }
        grantKillEnergy(target, damage, grant);
    }

    private void grantHitEnergy(CanHit target, Damage damage, EnergyGrant grant) {
        if (grant != EnergyGrant.ALL || !damage.isCountsAsAttack()) {
            return;
        }
        var hitGain = target.getEnergyProvider().onTakingHit(target, damage);
        if (hitGain != null) {
            energy.apply(target, hitGain);
        }
    }

    private void grantKillEnergy(CanHit target, Damage damage, EnergyGrant grant) {
        if (grant == EnergyGrant.NONE) {
            return;
        }
        CanHit attacker = damage.getAttacker();
        if (attacker == null) {
            return;
        }
        var killGain = attacker.getEnergyProvider().onKill(attacker, target);
        if (killGain != null) {
            energy.apply(attacker, killGain);
        }
    }

    private static SkillCategory castOf(Damage damage) {
        if (damage == null) {
            return SkillCategory.UNSPECIFIED;
        }
        SkillCategory own = damage.getCastCategory();
        if (own != null && own != SkillCategory.UNSPECIFIED) {
            return own;
        }
        SkillCategory cause = damage.getCausedByCast();
        return cause == null ? SkillCategory.UNSPECIFIED : cause;
    }
}
