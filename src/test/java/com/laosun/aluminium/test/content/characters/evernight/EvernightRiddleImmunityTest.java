package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.DebuffClass;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1413 ultimate: while in Darkest Riddle she is immune to control-class debuffs. */
public class EvernightRiddleImmunityTest {
    @Test
    public void darkestRiddleGrantsControlImmunity() {
        Character her = CharacterFactory.create(1413, 80);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertEquals(0.0, her.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9,
                "before the ultimate there is no control immunity");
        Assertions.assertTrue(battle.castImmediate(her.getSkills().get(SkillType.ULTRA), her,
                List.of(battle.enemies().getFirst())), "precondition: the ultimate casts");
        battle.processRequests();
        Assertions.assertEquals(1.0, her.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9,
                "during Darkest Riddle control-class debuffs are fully resisted");
    }
}
