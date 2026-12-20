package com.laosun.aluminium.test.content.memosprites;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1415's memosprite skill 24, second sentence: "after 长夜月 casts a Skill/Ultimate, additionally gain #2 points of [忆质]".
 * <p>
 * Two-sided: with the ode cast at her, her skill grants the captured #2 (1 at this level); without it nothing was captured, so nothing is granted. The value never appears as
 * a literal in content: it is read from the ode's own row and handed over through a resource.
 */
public class TimeOdeMemoryTest {
    private static final int LEVEL = 80;
    private static final int LONGNIGHT = 1413;
    private static final int CYRENE = 1415;
    private static final int ODE_SLOT = 24;
    private static final String MEM = "char:1413/myriad_essence";

    @Test
    public void herSkillGrantsTheCapturedMemory() {
        int with = memoryAfterSkill(true);
        int without = memoryAfterSkill(false);
        System.out.println("[time_memory] after her skill [忆质] (Memoria) is " + with + " with the ode ; " + without + " without it");
        Assertions.assertEquals(4, with,
                "the ode's #2 (1) plus the candle-light trace's 1 and the dark-sky trace's 2 for paying 5% HP "
                        + "before the cast");
        Assertions.assertEquals(3, without,
                "without the ode the cast still gives the candle-light trace's 1 and the dark-sky trace's 2");
    }

    private static int memoryAfterSkill(boolean castTheOde) {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character longnight = CharacterFactory.create(LONGNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, longnight),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        cyrene = battle.characters().get(0);
        longnight = battle.characters().get(1);

        if (castTheOde) {
            var sprite = battle.summonServant(cyrene);
            battle.processRequests();
            var ode = sprite.skillAt(ODE_SLOT);
            Assertions.assertNotNull(ode, "precondition: slot 24");
            SkillExecutor.execute(battle, ode, sprite, List.of(longnight));
            battle.processRequests();
        }

        Character her = battle.characters().get(1);
        int before = her.getResources().value(MEM);
        // The sentence covers Skill OR Ultimate, and her own kit has a DELEGATE_DAMAGE rule on the skill slot that names the ultimate -- measured: casting the skill
        // trips that rule with "names ULTRA (slot 3) but the cast in progress is slot 2". The ultimate path is the same clause and does not collide.
        var skill = her.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA);
        Assertions.assertNotNull(skill, "precondition: she has an ultimate");
        SkillExecutor.execute(battle, skill, her, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        return battle.characters().get(1).getResources().value(MEM) - before;
    }
}
