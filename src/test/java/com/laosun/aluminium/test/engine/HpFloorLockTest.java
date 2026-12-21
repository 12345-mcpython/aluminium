package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The battle mode's HP lock (贪饕's {@code LockTargetHP}): damage still settles and may overkill, but the bar is clamped
 * at the floor and the unit stays alive. The capture keeps hitting 万色返空主 at 1 HP inside one cast - the later
 * instances of that cast land on it.
 */
public class HpFloorLockTest {

    private static final int WELT = 1004;

    @Test
    public void aLockedEnemyCanStillBeHitAndOverkilledButStaysAtTheFloor() {
        Character welt = CharacterFactory.create(WELT, 80, false, null, null, 0);
        Battle battle = BattleFixture.started(List.of(welt), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Enemy enemy = battle.enemyUnits().getFirst();
        List<Double> settledBases = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) ->
                settledBases.add(damage.getSkillBaseValue()));

        enemy.setHpFloor(1);
        double before = enemy.getCurrentHp();
        double applied = battle.applyTrueDamage(welt, enemy, DamageElement.ICE, before + 123456);

        Assertions.assertEquals(before - 1, applied, 1e-6,
                "the instance settles - overkill included - but only the HP above the floor is actually removed");
        Assertions.assertEquals(1, enemy.getCurrentHp(), 1e-9, "the bar is clamped at the floor, not emptied");
        Assertions.assertFalse(enemy.isDeath(), "an HP-locked enemy is still on the field");
        Assertions.assertEquals(1, settledBases.size(), "the damage event still happened");

        battle.processRequests();
        battle.applyTrueDamage(welt, enemy, DamageElement.ICE, 123456);
        Assertions.assertEquals(1, enemy.getCurrentHp(), 1e-9, "a second hit still leaves it at the floor");
        Assertions.assertFalse(enemy.isDeath(), "still alive after overkill");
        Assertions.assertEquals(2, settledBases.size(), "and the later instance of the same cast still lands");
    }

    @Test
    public void liftingTheFloorLetsTheNextLethalHitKill() {
        Character welt = CharacterFactory.create(WELT, 80, false, null, null, 0);
        Battle battle = BattleFixture.started(List.of(welt), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Enemy enemy = battle.enemyUnits().getFirst();

        enemy.setHpFloor(1);
        battle.applyTrueDamage(welt, enemy, DamageElement.ICE, enemy.getCurrentHp() + 1000);
        Assertions.assertFalse(enemy.isDeath(), "precondition: the lock kept it alive");

        enemy.setHpFloor(0);
        battle.applyTrueDamage(welt, enemy, DamageElement.ICE, enemy.getCurrentHp() + 1000);
        Assertions.assertTrue(enemy.isDeath(), "without the floor the same kind of blow kills");
        Assertions.assertEquals(0, enemy.getCurrentHp(), 1e-9);
    }
}
