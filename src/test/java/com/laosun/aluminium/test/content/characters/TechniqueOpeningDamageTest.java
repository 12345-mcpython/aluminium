package com.laosun.aluminium.test.content.characters;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The technique attacks read the technique row (slot 7), not the map basic attack row (slot 6),
 * and they only happen when the technique was declared.
 */
public class TechniqueOpeningDamageTest {

    @Test
    public void silverWolfsTechniqueDamagesAndBreaksToughnessRegardlessOfWeakness() {
        assertTechniqueAttack(1006, 60, 0);
    }

    @Test
    public void danHengImbibitorsTechniqueDamagesAndGrantsOneReverseScale() {
        assertTechniqueAttack(1213, 0, 1);
    }

    @Test
    public void acheronsTechniqueDamagesAndBreaksToughnessRegardlessOfWeakness() {
        assertTechniqueAttack(1308, 60, 0);
    }

    private static void assertTechniqueAttack(int cid, double stanceLoss, int scaleGain) {
        Character caster = CharacterFactory.create(cid, 80);
        Enemy enemy = BattleFixture.monster();
        double hpBefore = enemy.getCurrentHp();
        double stanceBefore = enemy.getStance();
        Battle battle = new Battle(new ArrayList<>(List.of(caster)),
                new ArrayList<>(List.of(enemy)), BattleFixture.alwaysRoll(0.99));
        battle.markTechniqueUsed(caster);
        battle.startBattle();
        battle.processRequests();

        Assertions.assertTrue(enemy.getCurrentHp() < hpBefore,
                "the declared technique must land its authored damage without throwing");
        Assertions.assertEquals(stanceLoss, stanceBefore - enemy.getStance(), 1e-6,
                "the technique's authored toughness reduction lands");
        Assertions.assertEquals(scaleGain, caster.getResources().value("char:1213/reverse_scale"),
                "the technique's resource clause lands as stated");

        Character controlCaster = CharacterFactory.create(cid, 80);
        Enemy controlEnemy = BattleFixture.monster();
        double controlHp = controlEnemy.getCurrentHp();
        double controlStance = controlEnemy.getStance();
        Battle control = new Battle(new ArrayList<>(List.of(controlCaster)),
                new ArrayList<>(List.of(controlEnemy)), BattleFixture.alwaysRoll(0.99));
        control.startBattle();
        control.processRequests();
        Assertions.assertEquals(controlHp, controlEnemy.getCurrentHp(), 1e-9,
                "without the technique declaration the opening attack must not land");
        Assertions.assertEquals(controlStance, controlEnemy.getStance(), 1e-9,
                "and it must not reduce toughness either");
        Assertions.assertEquals(0, controlCaster.getResources().value("char:1213/reverse_scale"),
                "nor grant a resource");
    }
}
