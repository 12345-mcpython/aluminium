package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Multi-HP-bar enemies ({@code CharacterPhaseConfig.PhaseMaxHPRatio}): a bar that empties opens the next one
 * instead of killing the unit, the next bar starts full, and a single hit cannot spend its overflow on it.
 *
 * <p>The bar shape is installed directly so the numbers stay readable; {@code EnemyStageScalingTest} pins the
 * factory's real phase ratios.
 */
public class EnemyHpBarTest {

    private static final double EPS = 1e-9;
    private static final String PHASE_EVENTS = "phase_events";
    private static final String SECOND_BAR = "second_bar";
    private static final String THIRD_BAR = "third_bar";

    @Test
    public void drainingABarOpensTheNextOneFullAndDoesNotCarryOverflow() {
        Enemy boss = boss(List.of(100.0, 250.0, 400.0));
        installPhaseCounters(boss);
        Character hero = Character.fromAttributes("hero", 100_000, 100, 100, 100);
        Battle battle = BattleFixture.started(List.of(hero), List.of(boss));
        battle.processRequests();
        List<double[]> observed = new ArrayList<>();
        List<Boolean> diedFlags = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            observed.add(new double[]{applied, hpLoss, shieldAbsorbed});
            diedFlags.add(died);
        });

        Assertions.assertEquals(3, boss.getHpBarCount());
        Assertions.assertEquals(0, boss.getHpBarIndex());
        Assertions.assertEquals(100.0, boss.getMaxHp(), EPS);
        Assertions.assertEquals(100.0, boss.getCurrentHp(), EPS);

        double applied = battle.applyTrueDamage(hero, boss, DamageElement.ICE, 10_000);
        Assertions.assertEquals(100.0, applied, EPS, "only the drained bar's remainder is applied");
        Assertions.assertEquals(1, boss.getHpBarIndex(), "one hit opens at most one bar");
        Assertions.assertFalse(boss.isDeath(), "an emptied bar is not a death while another bar waits");
        Assertions.assertEquals(250.0, boss.getMaxHp(), EPS, "the current bar's own ceiling is the max HP");
        Assertions.assertEquals(250.0, boss.getCurrentHp(), EPS, "the next bar starts full: the excess did not carry");
        Assertions.assertArrayEquals(new double[]{100.0, 100.0, 0.0}, observed.get(0), EPS,
                "the observed loss is the drained bar's remainder, not the overkill");
        Assertions.assertFalse(diedFlags.get(0));
        Assertions.assertEquals(1, boss.getResources().value(PHASE_EVENTS), EPS);
        Assertions.assertEquals(1, boss.getResources().value(SECOND_BAR), EPS,
                "ENEMY_PHASE_CHANGED names the new bar (1-based) in event_amount and both actor and target");
        Assertions.assertEquals(0, boss.getResources().value(THIRD_BAR), EPS);

        // A non-lethal hit stays on the same bar.
        Assertions.assertEquals(249.0, battle.applyTrueDamage(hero, boss, DamageElement.ICE, 249), EPS);
        Assertions.assertEquals(1.0, boss.getCurrentHp(), EPS);
        Assertions.assertEquals(1, boss.getHpBarIndex());
        Assertions.assertEquals(1, boss.getResources().value(PHASE_EVENTS), EPS);

        // Exactly emptying the second bar opens the third one.
        Assertions.assertEquals(1.0, battle.applyTrueDamage(hero, boss, DamageElement.ICE, 1), EPS);
        Assertions.assertEquals(2, boss.getHpBarIndex());
        Assertions.assertEquals(400.0, boss.getMaxHp(), EPS);
        Assertions.assertEquals(400.0, boss.getCurrentHp(), EPS);
        Assertions.assertFalse(boss.isDeath());
        Assertions.assertEquals(2, boss.getResources().value(PHASE_EVENTS), EPS);
        Assertions.assertEquals(1, boss.getResources().value(SECOND_BAR), EPS);
        Assertions.assertEquals(1, boss.getResources().value(THIRD_BAR), EPS);

        // The final bar is an ordinary death: no phase event is raised for it.
        Assertions.assertEquals(400.0, battle.applyTrueDamage(hero, boss, DamageElement.ICE, 400), EPS);
        Assertions.assertTrue(boss.isDeath());
        Assertions.assertEquals(0.0, boss.getCurrentHp(), EPS);
        Assertions.assertEquals(2, boss.getHpBarIndex(), "the dead unit stays on its final bar");
        Assertions.assertEquals(2, boss.getResources().value(PHASE_EVENTS), EPS);
        Assertions.assertTrue(diedFlags.get(diedFlags.size() - 1), "the final bar's emptying reports died");
        Assertions.assertFalse(diedFlags.get(diedFlags.size() - 2), "the prior bar changes reported didn't die");

        Assertions.assertEquals(4, observed.size());
        Assertions.assertEquals(249.0, observed.get(1)[1], EPS);
        Assertions.assertEquals(1.0, observed.get(2)[1], EPS);
        Assertions.assertEquals(400.0, observed.get(3)[1], EPS);
        for (int i = 0; i < observed.size(); i++) {
            Assertions.assertEquals(observed.get(i)[1], observed.get(i)[0], EPS,
                    "applied damage is the HP loss actually charged to the bar (hit " + i + ")");
            Assertions.assertEquals(0.0, observed.get(i)[2], EPS, "no shield was involved");
        }

        battle.processRequests();
        Assertions.assertTrue(battle.isOver(), "the final bar's death ends the battle");
        Assertions.assertEquals(0.0, battle.applyTrueDamage(hero, boss, DamageElement.ICE, 100), EPS,
                "a dead multi-bar enemy is not hit again");
    }

    /**
     * The existing HP lock still comes first: a floor that keeps the bar from being emptied also keeps the next
     * bar closed, and lifting the floor lets the same kind of hit open it.
     */
    @Test
    public void anHpFloorKeepsTheBarClosedUntilItIsLifted() {
        Enemy boss = boss(List.of(100.0, 250.0));
        Character hero = Character.fromAttributes("hero", 100_000, 100, 100, 100);
        Battle battle = BattleFixture.started(List.of(hero), List.of(boss));
        battle.processRequests();

        boss.setHpFloor(1);
        battle.applyTrueDamage(hero, boss, DamageElement.ICE, 10_000);
        Assertions.assertEquals(1.0, boss.getCurrentHp(), EPS);
        Assertions.assertEquals(0, boss.getHpBarIndex(), "the locked bar was not emptied, so it did not change");
        Assertions.assertEquals(100.0, boss.getMaxHp(), EPS);
        Assertions.assertFalse(boss.isDeath());

        boss.setHpFloor(0);
        battle.applyTrueDamage(hero, boss, DamageElement.ICE, 1);
        Assertions.assertEquals(1, boss.getHpBarIndex());
        Assertions.assertEquals(250.0, boss.getMaxHp(), EPS);
        Assertions.assertEquals(250.0, boss.getCurrentHp(), EPS);
        Assertions.assertFalse(boss.isDeath());
    }

    private static Enemy boss(List<Double> bars) {
        Enemy enemy = Enemy.fromAttributes("bar-boss", 100, 0, 100, 100);
        enemy.installHpBars(bars);
        return enemy;
    }

    /**
     * Counts ENEMY_PHASE_CHANGED on the enemy itself and pins the event's actor/target and amount by gating two
     * extra counters on them.
     */
    private static void installPhaseCounters(Enemy enemy) {
        enemy.setTriggerTable(new TriggerTable(0, List.of(
                TriggerSpecs.rule(TriggerEvent.ENEMY_PHASE_CHANGED.name(), List.of(), gain(PHASE_EVENTS)),
                TriggerSpecs.rule(TriggerEvent.ENEMY_PHASE_CHANGED.name(),
                        List.of("actor == self", "target == self", "event_amount == 2"), gain(SECOND_BAR)),
                TriggerSpecs.rule(TriggerEvent.ENEMY_PHASE_CHANGED.name(),
                        List.of("event_amount == 3"), gain(THIRD_BAR)))));
        enemy.getResources().register(PHASE_EVENTS, 50, 0);
        enemy.getResources().register(SECOND_BAR, 50, 0);
        enemy.getResources().register(THIRD_BAR, 50, 0);
    }

    private static EffectSpec gain(String resource) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "GAIN_RESOURCE");
        TriggerSpecs.set(effect, "resource", resource);
        TriggerSpecs.set(effect, "amount", 1.0);
        TriggerSpecs.set(effect, "target", "self");
        return effect;
    }
}
