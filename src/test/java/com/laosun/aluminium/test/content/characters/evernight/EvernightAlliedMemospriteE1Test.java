package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/** Eidolon 1's enemy-count scaling says 「我方忆灵」, so it covers an ally's memosprite too. */
public class EvernightAlliedMemospriteE1Test {
    private static final int EVERNIGHT = 1413;
    private static final int AGLAEA = 1402;
    private static final int LEVEL = 80;

    @Test
    public void eidolonOneRaisesAnotherAlliedMemospritesDamageAgainstOneEnemy() {
        double withoutE1 = garmentmakerHit(0);
        double withE1 = garmentmakerHit(1);
        Assertions.assertTrue(withoutE1 > 0 && withE1 > 0, "precondition: the hit landed in both runs");
        Assertions.assertEquals(1.5, withE1 / withoutE1, 1e-6,
                "at one enemy Evernight's E1 adds +50% to another ally's memosprite too: "
                        + withoutE1 + " -> " + withE1);
    }

    private static double garmentmakerHit(int eidolon) {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        her.setEidolonRank(eidolon);
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy victim = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(her, aglaea), List.of(victim), noCrit());
        battle.processRequests();
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();
        SkillType common = SkillType.COMMON;
        Assertions.assertNotNull(garmentmaker.getSkills().get(common),
                "precondition: Aglaea's memosprite has its attack");
        double before = victim.getCurrentHp();
        Assertions.assertTrue(battle.castImmediate(garmentmaker.getSkills().get(common), garmentmaker, List.of(victim)),
                "precondition: the memosprite attack casts");
        double dealt = before - victim.getCurrentHp();
        Assertions.assertFalse(victim.isDeath(), "precondition: the victim survives the measurement");
        return dealt;
    }

    private static Random noCrit() {
        return new Random(0) {
            @Override
            public double nextDouble() {
                return 0.99;
            }
        };
    }
}
