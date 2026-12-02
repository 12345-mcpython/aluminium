package com.laosun.aluminium.test.content.characters.danhengpt;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Slot 25 "献予'大地'之诗" ("Ode to 'Earth'"): the audit found this whole skill missing, and these are the two clauses it can carry exactly.
 * <p>
 * Two-sided: with the ode cast at Dan Heng - Permansor Terrae (丹恒-腾荒) he gains the state; with it cast at Cyrene (昔涟) he does not.
 */
public class EarthOdeMarksDanHengTest {
    private static final int LEVEL = 80;
    private static final int CYRENE = 1415;
    private static final int DAN_HENG = 1414;
    private static final int MONSTER = 1002011;
    private static final int ODE_SLOT = 25;
    private static final String STATE = "char:1414/ode_to_earth";

    @Test
    public void theEarthOdeMarksTheOneItIsCastAt() {
        Assertions.assertEquals(1.0, state(true), 1e-9, "cast at him, he gains the poem offered to Earth (char:1414/ode_to_earth)");
        Assertions.assertEquals(0.0, state(false), 1e-9, "cast at someone else, he does not");
    }

    private static double state(boolean aimedAtHim) {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character him = CharacterFactory.create(DAN_HENG, LEVEL);
        Battle battle = new Battle(List.of(cyrene, him),
                List.of(EnemyFactory.create(MONSTER, 100, 1)), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        var sprite = battle.summonServant(battle.characters().get(0));
        battle.processRequests();
        var ode = sprite.skillAt(ODE_SLOT);
        Assertions.assertNotNull(ode, "precondition: slot 25");
        Character aimed = battle.characters().get(aimedAtHim ? 1 : 0);
        com.laosun.aluminium.skill.SkillExecutor.execute(battle, ode, sprite, List.of(aimed));
        battle.processRequests();
        return battle.characters().get(1).getBuffManager().hasState(STATE) ? 1 : 0;
    }
}
