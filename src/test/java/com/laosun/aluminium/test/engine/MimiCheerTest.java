package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 800："使指定我方单体行动提前 100% 并附上[迷迷的声援]，持续 3 回合".
 *
 * <p>FILE-DRIVEN. The cheer lands on the ally the skill was aimed at, which is also the unit the advance moves.
 */
public class MimiCheerTest {
    private static final int OWNER = 8007;
    private static final int ALLY = 1002;
    private static final String CHEER = "char:8007/mimi_support";

    /**
     * The skill lays the cheer on its target.
     */
    @Test
    public void theSkillLaysTheCheerOnItsTarget() {
        Character owner = CharacterFactory.create(OWNER, 80);
        Character ally = CharacterFactory.create(ALLY, 80);
        Battle battle = new Battle(List.of(owner, ally),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();

        Assertions.assertFalse(ally.getBuffManager().hasState(CHEER), "precondition: no cheer yet");
        Skill skill = owner.getSkills().get(SkillType.SKILL);
        Assertions.assertNotNull(skill, "precondition: he has a skill");
        SkillExecutor.execute(battle, skill, owner, List.of(ally));
        battle.processRequests();

        Assertions.assertTrue(ally.getBuffManager().hasState(CHEER),
                "\"applies Mem's Support (【char:8007/mimi_support】)\" (「附上【char:8007/mimi_support】」)");
    }
}
