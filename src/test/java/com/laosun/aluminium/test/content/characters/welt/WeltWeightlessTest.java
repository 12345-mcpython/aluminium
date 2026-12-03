package com.laosun.aluminium.test.content.characters.welt;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1004 瓦尔特's Ultimate, from the CURRENT version of the sentence (the doc keeps a 强化前/强化后 pair; the 强化后 one
 * replaced the old text outright): 「施放终结技后使敌方全体陷入【失重】状态，【失重】状态持续 2 回合」.
 *
 * <p>This file judges the STATE only - its readers (E4's resistance cut, E6's crit, the delay when a weightless enemy is
 * hit) are still registered.
 */
public class WeltWeightlessTest {
    private static final int WELT = 1004;
    private static final int LEVEL = 80;
    private static final String WEIGHTLESS = "char:1004/weightless";

    /**
     * 星魂 4: a weightless enemy's whole resistance set drops 30%, and it is the STATE that carries that (E3 control, 0).
     */
    @Test
    public void theFourthEidolonCutsTheWeightlessResistance() {
        Assertions.assertEquals(0.3, resistanceOf(4), 1e-6, "「【失重】状态下的敌方目标全属性抗性降低 30%」");
        Assertions.assertEquals(0, resistanceOf(3), 1e-6, "control: not before the fourth Eidolon");
    }

    private static double resistanceOf(int eidolon) {
        Character welt = CharacterFactory.create(WELT, LEVEL, false, null, null, eidolon);
        Enemy foe = BattleFixture.monster();
        Battle battle = new Battle(List.of(welt), List.of(foe), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(welt.getSkills().get(SkillType.ULTRA), welt, List.of(foe));
        battle.processRequests();
        return foe.getAttribute(com.laosun.aluminium.enums.AttributeType.RESISTANCE_REDUCTION).get();
    }
    @Test
    public void theUltimateMakesTheFieldWeightless() {
        Character welt = CharacterFactory.create(WELT, LEVEL);
        Enemy first = BattleFixture.monster();
        Enemy second = BattleFixture.monster();
        Battle battle = new Battle(List.of(welt), List.of(first, second), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        Assertions.assertFalse(first.getBuffManager().hasState(WEIGHTLESS), "precondition: not before the Ultimate");

        battle.castImmediate(welt.getSkills().get(SkillType.ULTRA), welt, List.of(first, second));
        battle.processRequests();

        for (Enemy foe : List.of(first, second)) {
            Assertions.assertTrue(foe.getBuffManager().hasState(WEIGHTLESS), "「使敌方全体陷入【失重】状态」");
        }
    }
}
