package com.laosun.aluminium.test.content.memosprites;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * "当丹恒•腾荒持有[献予'大地'之诗]时，[同袍]造成的伤害提高 #1".
 *
 * <p>The ode is cast by slot 25 at its configured level (six), whose skill row is 0.24, not the
 * 0.0012 (0.12%) the old test had read as a percent instead of a fraction.
 */
public class EarthOdeRaisesTheBondmatesDamageTest {
    @Test
    public void theBondmateGainsThePoemsDamageBoost() {
        Character cyrene = CharacterFactory.create(1415, 80);
        Character him = CharacterFactory.create(1414, 80);
        Character ally = CharacterFactory.create(1405, 80);
        Battle battle = BattleFixture.started(List.of(cyrene, him, ally),
                List.of(EnemyFactory.create(1002011, 100, 1)), BattleFixture.seeded());
        battle.processRequests();
        // his own skill hands [同袍] to the one it is aimed at
        him = battle.characters().get(1);
        com.laosun.aluminium.skill.SkillExecutor.execute(battle, him.getSkills().get(SkillType.SKILL), him,
                List.of(battle.characters().get(2)));
        battle.processRequests();
        Assertions.assertTrue(battle.characters().get(2).getBuffManager().hasState("char:1414/comrade"),
                "precondition: the ally holds 【char:1414/comrade】 (Bondmate)");
        double before = battle.characters().get(2).getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        // the ode, cast at him
        var sprite = battle.summonServant(battle.characters().get(0));
        battle.processRequests();
        var ode = sprite.skillAt(25);
        Assertions.assertNotNull(ode, "precondition: slot 25");
        com.laosun.aluminium.skill.SkillExecutor.execute(battle, ode, sprite,
                List.of(battle.characters().get(1)));
        battle.processRequests();
        double after = battle.characters().get(2).getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        System.out.println("[earth_boost] the bondmate's damage boost reads " + before + " -> " + after);
        Assertions.assertEquals(0.24, after - before, 1e-9,
                "cast_param #1 = 0.24 lands on the current 【char:1414/comrade】 (Bondmate) holder");
    }
}
