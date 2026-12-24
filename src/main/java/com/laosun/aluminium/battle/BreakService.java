package com.laosun.aluminium.battle;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.damage.BattleDamage;
import com.laosun.aluminium.damage.BreakDamageCalculator;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.trigger.TriggerPayload;

/**
 * Toughness reduction and weakness break.
 *
 * <p><b>Why this is separate.</b> The rule has two halves that must not be reordered: only a weakness
 * reduces toughness, but an already-broken enemy turns the whole nominal reduction into super-break
 * input regardless of element. The break chain - fact, damage, delay, DOT, control, energy - is one
 * settlement, so it lives in one place.
 */
public final class BreakService {

    /**
     * Announces a weakness break to the event listeners.
     */
    @FunctionalInterface
    public interface BreakSink {
        /**
         * @param attacker who broke it
         * @param target   the broken enemy
         * @param element  the breaking element
         */
        void accept(CanHit attacker, CanHit target, DamageElement element);
    }

    private final Battle battle;
    private final DamageService damage;
    private final TriggerBus bus;
    private final BreakSink breakSink;

    /**
     * @param battle    the battle whose support services are used
     * @param damage    the settlement path
     * @param bus       the trigger bus
     * @param breakSink announces the break to listeners
     */
    public BreakService(Battle battle, DamageService damage, TriggerBus bus, BreakSink breakSink) {
        this.battle = battle;
        this.damage = damage;
        this.bus = bus;
        this.breakSink = breakSink;
    }

    /**
     * Reduces toughness and settles a break when the bar empties.
     *
     * @param attacker     the attacker
     * @param enemy        the target
     * @param element      the instance's element
     * @param stanceDamage the nominal toughness reduction
     * @param fromCast     the cast category, or {@code null}
     * @return the result
     */
    public Battle.StanceResult reduce(CanHit attacker, Enemy enemy, DamageElement element, double stanceDamage,
                                      SkillCategory fromCast) {
        return reduce(attacker, enemy, element, stanceDamage, fromCast, false);
    }

    /**
     * The same, with the weakness gate optionally lifted.
     *
     * @param ignoreWeakness whether a non-weakness element still takes toughness off
     */
    public Battle.StanceResult reduce(CanHit attacker, Enemy enemy, DamageElement element, double stanceDamage,
                                      SkillCategory fromCast, boolean ignoreWeakness) {
        if (attacker == null || enemy == null || stanceDamage <= 0) {
            return Battle.StanceResult.NONE;
        }
        if (enemy.isDeath()) {
            return Battle.StanceResult.NONE;
        }
        if (enemy.isBroken() || !enemy.hasToughnessBar()) {
            return new Battle.StanceResult(0, stanceDamage, 0, false);
        }
        if (!ignoreWeakness && !enemy.isWeakTo(element)) {
            return Battle.StanceResult.NONE;
        }
        // 「弱点击破效率提高 20%」 (1301 Gallagher Eidolon 6): the hit takes 20% MORE off the bar. Applied to the points
        // before the bar is touched, so what the rules hear about (and the overkill) is the real reduction.
        // Default 0 gives a multiplier of exactly 1, which is why every existing reading is unchanged.
        double points = stanceDamage
                * (1 + attacker.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get());
        double consumed = enemy.reduceStance(points);
        double overkill = points - consumed;
        // "雪衣施放攻击削减敌方韧性时，会叠加【恶报】层数，削减的韧性越多叠加层数越多" (1214's Talent): the amount is the
        // number every toughness-scaled clause needs, and it used to exist only in this method's return value.
        // Fired BEFORE the break branch so a hit that empties the bar reports both.
        if (consumed > 0) {
            bus.fire(TriggerPayload.Subject.of(TriggerEvent.TOUGHNESS_REDUCED, attacker, enemy, consumed, fromCast));
        }
        if (enemy.getStance() > 0) {
            return new Battle.StanceResult(consumed, 0, 0, false);
        }
        enemy.breakEnemy(element);
        enemy.setBrokenRemainTurns(Constant.BROKEN_REMAIN_TURNS);
        breakSink.accept(attacker, enemy, element);
        battle.announceBroken(attacker, enemy, element);
        bus.fire(TriggerPayload.Subject.of(TriggerEvent.BREAK, attacker, enemy, 0, fromCast));
        Damage breakHit = BreakDamageCalculator.build(attacker, enemy, element, consumed);
        breakHit.setCausedByCast(fromCast);
        double breakDamage = damage.applyDamage(enemy, breakHit, DamageService.EnergyGrant.KILL_ONLY);
        delayMovePercent(enemy, Constant.BREAK_DELAY_RATIO);
        // Capture 20261224_121633_776: the bleed's per-tick base equals this break hit's own base (which already carries
        // (1 + break effect) and the target's toughness-scaled share), and it lasts two turns.
        BattleDamage.attachBreakDot(battle, attacker, enemy, element, breakHit.getSkillBaseValue());
        BattleDamage.attachBreakControl(battle, enemy, element);
        battle.gainBreakEnergy(attacker, enemy);
        return new Battle.StanceResult(consumed, overkill, breakDamage, true);
    }

    /**
     * Delays an action by a percentage of its period ({@code 10000 / speed}).
     *
     * @param target  the unit
     * @param percent the delay ratio
     * @return whether it was in the action bar and was delayed
     */
    public boolean delayMovePercent(CanHit target, double percent) {
        if (target == null || percent <= 0) {
            return false;
        }
        double speed = target.getAttribute(AttributeType.SPEED).get();
        if (speed <= 0) {
            return false;
        }
        return battle.queue().delayAction(target, 10000.0 / speed * percent);
    }

    /**
     * Counts down a broken enemy's remaining turns and recovers at zero.
     *
     * @param enemy the enemy whose turn it is
     * @return whether this turn is skipped
     */
    public boolean handleBrokenTurn(Enemy enemy) {
        if (enemy == null || !enemy.isBroken()) {
            return false;
        }
        if (enemy.getBrokenRemainTurns() <= 1) {
            // 「在敌方目标尝试从弱点击破状态恢复时触发」 (1303 Ruan Mei's 【残梅绽】): the attempt is announced
            // before the countdown spends the last turn, so a listener can EXTEND_BREAK and keep it broken.
            bus.fire(TriggerPayload.Subject.of(TriggerEvent.BREAK_RECOVERING, enemy, enemy, 0, null));
        }
        enemy.setBrokenRemainTurns(enemy.getBrokenRemainTurns() - 1);
        if (enemy.getBrokenRemainTurns() <= 0) {
            enemy.recoverFromBroken();
            return false;
        }
        return true;
    }
}
