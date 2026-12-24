package com.laosun.aluminium.test.content.enemies;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillEffectType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.entity.EnemySkill;
import com.laosun.aluminium.test.support.BattleFixture;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Two enemy-only formations that the character skill shape enum cannot name.
 */
public class EnemyActionShapeTest {

    private static final double HP = 100_000;

    /**
     * A bounce really draws a new living opponent for each shot.
     */
    @Test
    public void bounceStepsThroughRandomLivingOpponents() {
        Battle battle = battle();
        List<Character> team = battle.characters();
        Enemy attacker = battle.enemyUnits().getFirst();

        new EnemySkill(DamageElement.FIRE, 1.0, 12, DamageType.NORMAL, SkillEffectType.BOUNCE)
                .execute(battle, attacker, List.of(team.getFirst()));

        Assertions.assertTrue(team.stream().filter(member -> member.getCurrentHp() < HP).count() >= 2,
                "at least two of the three characters should have received a random shot");
    }

    /**
     * A sweep from the left reaches the first three characters, even when the selected target is
     * elsewhere; "three targets" is not "blast around the clicked target".
     */
    @Test
    public void aLeftSweepReachesTheFirstThreeCharactersOnly() {
        Battle battle = battle();
        List<Character> team = battle.characters();
        Enemy attacker = battle.enemyUnits().getFirst();

        new EnemySkill(DamageElement.IMAGINARY, 2.8, 1, DamageType.NORMAL, SkillEffectType.BLAST,
                com.laosun.aluminium.enums.AttributeType.ATTACK, 0, null, null, "left")
                .execute(battle, attacker, List.of(team.getLast()));

        for (int i = 0; i < 3; i++) {
            Assertions.assertTrue(team.get(i).getCurrentHp() < HP, "target " + i + " is in the sweep");
        }
        Assertions.assertEquals(HP, team.get(3).getCurrentHp(), "the fourth target is outside a left sweep");
    }

    /**
     * The mirrored sweep starts at the right end.
     */
    @Test
    public void aRightSweepReachesTheLastThreeCharactersOnly() {
        Battle battle = battle();
        List<Character> team = battle.characters();
        Enemy attacker = battle.enemyUnits().getFirst();

        new EnemySkill(DamageElement.IMAGINARY, 2.8, 1, DamageType.NORMAL, SkillEffectType.BLAST,
                com.laosun.aluminium.enums.AttributeType.ATTACK, 0, null, null, "right")
                .execute(battle, attacker, List.of(team.getFirst()));

        Assertions.assertEquals(HP, team.getFirst().getCurrentHp(), "the first target is outside a right sweep");
        for (int i = 1; i < 4; i++) {
            Assertions.assertTrue(team.get(i).getCurrentHp() < HP, "target " + i + " is in the sweep");
        }
    }

    private static Battle battle() {
        List<Character> team = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            team.add(Character.fromAttributes("member" + i, HP, 100, 100, 100));
        }
        Enemy enemy = EnemyFactory.create(4013010, 90, 1);
        return BattleFixture.started(team, List.of(enemy));
    }
}
