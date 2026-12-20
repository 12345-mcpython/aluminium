package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1413 skill: gains 2 Memoria, and 12 more while in Darkest Riddle. */
public class EvernightSkillMemoryTest {
    private static final int EVERNIGHT = 1413;
    private static final String MEMORY = "char:1413/myriad_essence";

    private static int memoryAfterSkill(int eidolon, boolean darkest) {
        Character her = CharacterFactory.create(EVERNIGHT, 80);
        her.setEidolonRank(eidolon);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(her), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        her.getResources().get(MEMORY).setValue(0);
        if (darkest) {
            her.getResources().get(MEMORY).setValue(0);
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                    com.laosun.aluminium.enums.TriggerEvent.ULT_CAST, her, enemy, 1, 0));
            battle.processRequests();
            her.getResources().get(MEMORY).setValue(0);
            Assertions.assertTrue(her.getBuffManager().hasState("char:1413/darkest_riddle"),
                    "precondition: she is in Darkest Riddle before the skill");
        }
        Assertions.assertTrue(battle.castImmediate(her.getSkills().get(SkillType.SKILL), her, List.of(her)),
                "precondition: the Skill casts");
        battle.processRequests();
        return her.getResources().value(MEMORY);
    }

    @Test
    public void skillGrantsTwoMemoryAndTwelveMoreOnlyInDarkestRiddle() {
        // 7 = the skill's own +2 plus the kit's other gains on this cast (talent/trace: +1, +2, +2).
        Assertions.assertEquals(5, memoryAfterSkill(0, false), "outside the state: skill +2, trace +1, talent once +2 (total 5)");
        Assertions.assertEquals(17, memoryAfterSkill(0, true), "inside the state: the extra +12 lands (5 + 12)");
        Assertions.assertEquals(11, memoryAfterSkill(2, false),
                "Eidolon 2 adds 2 to each of the four positive gains (7 + 8)");
        Assertions.assertEquals(25, memoryAfterSkill(2, true),
                "Eidolon 2 adds 2 to the extra +12 gain too, then that gain itself gets +2 (17 + 8)");
    }
}
