package com.laosun.aluminium.test.content.characters.yaoguang;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1502 Yaoguang's ultimate calls Aha's extra turn and freezes the stated laugh count on Aha (20, raised to 40 at E1). */
public class YaoGuangAhaExtraTurnTest {
    private static final int WEARER = 1502;
    private static final int LEVEL = 80;
    private static final String PUNCHLINE = "elation:punchline";

    @Test
    public void theUltimateGivesAhaAnExtraTurnCountingTwentyWithoutTouchingThePool() {
        Scene s = scene(0);
        Assertions.assertSame(s.aha, s.battle.getExtraTurnActor(), "Aha owes the extra turn immediately");
        Assertions.assertEquals(20, s.battle.countedLaughPoints(),
                "「固定计入20笑点」 is frozen on Aha: with no party gift it reads exactly 20");
        Assertions.assertEquals(5.0, s.battle.partyResourceValue(PUNCHLINE), 1e-9,
                "the ultimate's own five laughs are still the pool; the fixed 20 must not turn 5 into 25");
    }

    @Test
    public void eidolonOneRaisesTheStatedCountToFortyInsteadOfAddingAnotherTwenty() {
        Scene s = scene(1);
        Assertions.assertSame(s.aha, s.battle.getExtraTurnActor(), "still exactly one extra turn, owned by Aha");
        Assertions.assertEquals(40, s.battle.countedLaughPoints(),
                "E1 「提高至40个」 replaces the base 20; the base CREDIT is eidolon-gated out, so the count is 40");
        Assertions.assertEquals(5.0, s.battle.partyResourceValue(PUNCHLINE), 1e-9,
                "raising the frozen count to 40 also leaves the shared punchline pool at five");
    }

    private static Scene scene(int eidolon) {
        Character her = CharacterFactory.create(WEARER, LEVEL, false, null, null, eidolon);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        List<Summon> summons = battle.summonsOf(her);
        Assertions.assertEquals(1, summons.size(), "precondition: BATTLE_START fielded Aha");
        Assertions.assertEquals("阿哈", summons.getFirst().getName());
        Assertions.assertNull(battle.getExtraTurnActor(), "precondition: no extra turn before the ultimate");
        battle.castImmediate(her.getSkills().get(SkillType.ULTRA), her, List.of());
        battle.processRequests();
        return new Scene(battle, summons.getFirst());
    }

    private record Scene(Battle battle, Summon aha) {
    }
}
