package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.test.support.BattleFixture;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The fatigue zone (「虚弱」): the hit is multiplied by {@code 1 - FatigueRatio}, floored by the defender's
 * {@code MinimumFatigueRatio} - the game's {@code FatigueRatio} 0x540 / {@code MinimumFatigueRatio} 0x508.
 *
 * <p><b>Why it exists.</b> The capture driver reproduced 534 of 547 recorded hits and the thirteen that differed were all
 * short by exactly {@code 1 - 0.3}: every one of them carried {@code attacker_fatigue_ratio = 0.3} and the engine had no such
 * zone at all. The factor is one multiplication, but it belongs to the game's chain as its own zone - folding it into a
 * reduction would make it indistinguishable from 减伤 in the breakdown, which is what a comparison reads.
 *
 * <p>Every defender here has DEFENCE = 0 and the attacker no boosts, so the fatigue is the only thing that moves the number.
 */
public class FatigueZoneTest {

    private static final double EPS = 1e-6;
    private static final double BASE = 1000.0;

    private static Character attacker(double fatigue) {
        Character attacker = Character.fromAttributes("attacker", 1000, 100, 100, 100);
        attacker.setAttribute(AttributeType.FATIGUE_RATIO, new DoubleValue(fatigue));
        return attacker;
    }

    private static Enemy enemy(double minimumFatigue) {
        Enemy enemy = Enemy.fromAttributes("enemy", 100000, 0, 100, 100);
        enemy.setAttribute(AttributeType.MINIMUM_FATIGUE_RATIO, new DoubleValue(minimumFatigue));
        return enemy;
    }

    private static double settle(Character attacker, Enemy defender) {
        Damage damage = new Damage(attacker, defender, DamageElement.ICE, DamageType.NORMAL, BASE);
        return new Battle(List.of(attacker), List.of(defender), BattleFixture.seeded())
                .applyDamage(defender, damage);
    }

    @Test
    public void aFatiguedAttackLosesItsShare() {
        Assertions.assertEquals(700, settle(attacker(0.3), enemy(0.0)), EPS,
                "「虚弱」 30%: the hit is multiplied by 0.7");
    }

    @Test
    public void theDefendersFloorStopsTheLoss() {
        // 1 - 0.3 = 0.7; a floor of 0.5 sits below it, so the multiplier is what applies.
        Assertions.assertEquals(700, settle(attacker(0.3), enemy(0.5)), EPS,
                "a floor below the multiplier changes nothing");
        // ...and a floor of 0.9 sits above it, so the defender's number wins.
        Assertions.assertEquals(900, settle(attacker(0.3), enemy(0.9)), EPS,
                "the defender's MinimumFatigueRatio is the floor of the multiplier");
    }

    @Test
    public void noFatigueLeavesTheChainUntouched() {
        Damage damage = new Damage(attacker(0.0), enemy(0.5), DamageElement.ICE, DamageType.NORMAL, BASE);
        Battle battle = new Battle(List.of(attacker(0.0)), List.of(enemy(0.5)), BattleFixture.seeded());
        battle.applyDamage(battle.enemies().getFirst(), damage);
        Assertions.assertFalse(damage.breakdown().containsKey("FatigueArea"),
                "a unit that is never weakened carries no fatigue row: the breakdown must not grow a row that is always 1");
        Assertions.assertEquals(BASE, damage.breakdown().get("final"), EPS);
    }
}
