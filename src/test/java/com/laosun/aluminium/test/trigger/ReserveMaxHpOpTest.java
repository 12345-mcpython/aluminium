package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code RESERVE_MAX_HP}: 「欢愉负债会占据生命上限，占据部分若包含当前生命值，则该部分当前生命值立即流失。」
 *
 * <p><b>What this op is for.</b> 4.7's Elation system puts a <em>debt</em> on the enemy that occupies its maximum HP:
 * when the ceiling falls past the current value, the covered part of the current HP is lost at once. A {@code
 * HEALTH} modifier lowers {@code getMaxHp()} (that is how every max-HP debuff is spelled) but nothing brings the
 * current value down with it - so the clamp is the op, and the modifier is only how the ceiling stays down.
 *
 * <p><b>What it is not.</b> Not damage: no shield absorbs it, no death is rolled, and the current value never drops
 * below 1. Each case below pins one of those statements.
 */
public class ReserveMaxHpOpTest {

    private static final int LEVEL = 80;
    private static final int OWNER = 1001;

    /** 「占据生命上限」: the ceiling drops by exactly the stated points. */
    @Test
    public void theCeilingDropsByTheStatedAmount() {
        Run run = new Run(flat(500));
        run.fire();

        Assertions.assertEquals(run.maxHpBefore - 500, run.maxHp(), 1e-6,
                "「占据生命上限」 - the ceiling is 500 lower");
    }

    /** 「占据部分若包含当前生命值，则该部分当前生命值立即流失」: the overhang is lost at once. */
    @Test
    public void theCurrentHpIsClampedToTheNewCeiling() {
        Run run = new Run(flat(500));
        Assertions.assertEquals(run.maxHpBefore, run.currentHp(), 1e-6, "precondition: full HP");

        run.fire();

        Assertions.assertEquals(run.maxHpBefore - 500, run.currentHp(), 1e-6,
                "the covered part of the current HP is gone: " + run.maxHpBefore + " -> " + run.currentHp());
    }

    /** Below the new ceiling nothing is lost: only the overhang is. */
    @Test
    public void aUnitAlreadyBelowTheNewCeilingKeepsItsHp() {
        Run run = new Run(flat(500));
        run.enemy.consumeHp(run.currentHp() - 1000);   // spend HP as a cost: no damage entry, no HP_LOST event
        double before = run.currentHp();

        run.fire();

        Assertions.assertEquals(before, run.currentHp(), 1e-9,
                "1000 HP is still under the new ceiling, so nothing is lost");
        Assertions.assertEquals(run.maxHpBefore - 500, run.maxHp(), 1e-6, "but the ceiling did fall");
    }

    /** It is not damage: the unit does not die, and the current value floors at 1. */
    @Test
    public void theReservationNeverKillsAndFloorsAtOne() {
        Run run = new Run(flat(1_000_000_000));
        run.fire();

        Assertions.assertFalse(run.enemy.isDeath(), "not damage: the reservation cannot commit a death");
        Assertions.assertEquals(1.0, run.currentHp(), 1e-9, "the floor is 1, the same one CONSUME_HP uses");
    }

    /** A bare share occupies that fraction of the target's own ceiling. */
    @Test
    public void aBareShareIsAFractionOfTheTargetsOwnCeiling() {
        Run run = new Run(share(0.1));
        double before = run.maxHpBefore;

        run.fire();

        Assertions.assertEquals(before * 0.9, run.maxHp(), 1e-6,
                "「占据 10% 生命上限」: " + before + " -> " + run.maxHp());
        Assertions.assertEquals(before * 0.9, run.currentHp(), 1e-6, "and the current value follows it down");
    }

    // ==================================================================

    private interface Amount {
        void apply(EffectSpec effect);
    }

    private static Amount flat(double amount) {
        return effect -> TriggerSpecs.set(effect, "amount", amount);
    }

    private static Amount share(double percent) {
        return effect -> TriggerSpecs.set(effect, "percent", percent);
    }


    private static final class Run {
        private final Enemy enemy;
        private final Battle battle;
        private final double maxHpBefore;

        private Run(Amount amount) {
            Character owner = CharacterFactory.create(OWNER, LEVEL);
            enemy = BattleFixture.monster();
            EffectSpec effect = new EffectSpec();
            TriggerSpecs.set(effect, "op", "RESERVE_MAX_HP");
            TriggerSpecs.set(effect, "target", "target");
            amount.apply(effect);
            TriggerSpec rule = TriggerSpecs.rule("ATTACK_FINISHED", null, effect);
            owner.setTriggerTable(new TriggerTable(OWNER, List.of(rule)));
            battle = new Battle(new ArrayList<>(List.of(owner)),
                    new ArrayList<>(List.of(enemy)), BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
            maxHpBefore = enemy.getMaxHp();
        }

        private void fire() {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ATTACK_FINISHED, battle.characters().getFirst(), enemy, 1, 0));
            battle.processRequests();
        }

        private double maxHp() {
            return enemy.getMaxHp();
        }

        private double currentHp() {
            return enemy.getCurrentHp();
        }
    }
}
