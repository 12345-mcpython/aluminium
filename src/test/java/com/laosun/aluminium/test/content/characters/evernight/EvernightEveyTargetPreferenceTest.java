package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.battle.AutoPolicy;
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

/** Evey's automatic Skill 1 prioritizes the enemy Evernight attacked most recently. */
public class EvernightEveyTargetPreferenceTest {
    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;
    private static final String LAST = "char:1413/last_attacked_enemy";

    @Test
    public void eveyAutoTargetsTheEnemyEvernightHitMostRecently() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Enemy left = BattleFixture.monster();
        Enemy middle = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(her), List.of(left, middle, right), BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: Evey is on the field");

        Assertions.assertTrue(battle.castImmediate(her.getSkills().get(SkillType.COMMON), her, List.of(middle)),
                "precondition: Evernight's Basic ATK lands on the middle enemy");
        autoTargetIs(battle, evey, middle,
                "Evey prioritizes the enemy Evernight just attacked, not the default weighted pick");
        Assertions.assertTrue(middle.getBuffManager().hasState(LAST), "the struck enemy carries the marker");
        Assertions.assertFalse(left.getBuffManager().hasState(LAST), "the other enemies are not marked");
        Assertions.assertFalse(right.getBuffManager().hasState(LAST), "the other enemies are not marked");

        Assertions.assertTrue(battle.castImmediate(her.getSkills().get(SkillType.COMMON), her, List.of(right)),
                "precondition: Evernight's next Basic ATK lands on the right enemy");
        Assertions.assertFalse(middle.getBuffManager().hasState(LAST), "the previous target loses the marker");
        Assertions.assertTrue(right.getBuffManager().hasState(LAST), "only the latest target is marked");
        autoTargetIs(battle, evey, right, "Evey follows Evernight's most recent target, not the stale one");
    }

    private static void autoTargetIs(Battle battle, Summon evey, Enemy expected, String message) {
        AutoPolicy.Decision decision = new AutoPolicy().choose(battle, evey);
        Assertions.assertNotNull(decision, "precondition: Evey has an automatic action");
        Assertions.assertSame(expected, decision.targets().getFirst(), message);
        Assertions.assertSame(evey.getSkills().get(SkillType.COMMON), decision.skill(),
                "the preferred target is attacked with Evey's automatic Skill 1");
    }
}
