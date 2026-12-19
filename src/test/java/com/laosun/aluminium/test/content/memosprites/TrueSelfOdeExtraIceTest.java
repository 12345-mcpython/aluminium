package com.laosun.aluminium.test.content.memosprites;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The extra Ice hits of slot 26's second clause.
 */
public class TrueSelfOdeExtraIceTest {
    private static final String COUNTER = "char:1415/memosprite_extra_hit";

    @Test
    public void eachCounterPointAddsAHit() {
        double none = damageWith(0);
        double many = damageWith(40);
        System.out.println("[extra_ice] the dance costs the enemy " + none + " at zero points and " + many + " at forty");
        Assertions.assertTrue(many > none,
                "forty extra hits at the cast row's share of its Max HP must outweigh the crit-roll shift");
    }

    private static double damageWith(int points) {
        Character cyrene = CharacterFactory.create(1415, 80);
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(EnemyFactory.create(1002011, 100, 1)), BattleFixture.seeded());
        battle.processRequests();
        // `summonMemosprite` builds through `memospriteWith`, which does NOT install the spec's `skills` (measured: the map is empty);
        // `summonServant` does, and both make the same unit (measured in an earlier round).
        var dragon = battle.summonServant(battle.characters().get(0));
        battle.processRequests();
        if (points > 0) {
            dragon.getResources().gain(COUNTER, points);
        }
        System.out.println("[extra_ice] the memosprite's data slots are " + dragon.skillsByDataSlot().keySet()
                + " ; SkillType.COMMON present = " + dragon.getSkills().containsKey(SkillType.COMMON));
        var dance = dragon.skillAt(1);
        Assertions.assertNotNull(dance, "precondition: the dance is data slot 1");
        double before = battle.enemies().getFirst().getCurrentHp();
        com.laosun.aluminium.skill.SkillExecutor.execute(battle, dance, dragon,
                List.of(battle.enemies().getFirst()));
        battle.processRequests();
        return before - battle.enemies().getFirst().getCurrentHp();
    }
}
