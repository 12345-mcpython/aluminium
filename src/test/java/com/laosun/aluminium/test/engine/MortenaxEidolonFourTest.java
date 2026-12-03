package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's Eidolons 2 and 4 on the damage-boost side: 「我方目标造成的追加攻击伤害提高 75%」 (E2, whole battle) and
 * 「【万淬心】使我方目标造成的伤害额外提高 50%」 (E4, on top of the trace's own 50% while the zone is up).
 */
public class MortenaxEidolonFourTest {
    private static final int MORTENAX = 1507;
    private static final int ALLY = 1210;
    private static final int LEVEL = 80;

    @Test
    public void theSecondEidolonLiftsTheSidesFollowUpDamage() {
        Assertions.assertEquals(0.75, followUpAt(2), 1e-6, "「我方目标造成的追加攻击伤害提高 75%」");
        Assertions.assertEquals(0, followUpAt(1), 1e-6, "control: not before the second Eidolon");
    }

    @Test
    public void theFourthEidolonAddsAnotherFiftyOnTopOfTheTrace() {
        Battle zone = scene(4, true);
        Battle plain = scene(4, false);
        Character mortenaxWithZone = zone.characters().getFirst();
        Character allyWithZone = zone.characters().get(1);
        Character allyWithoutZone = plain.characters().get(1);
        double base = allyWithoutZone.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        Assertions.assertEquals(base + 1.0, mortenaxWithZone.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "「【万淬心】…额外提高 50%」 - the trace's own 0.5 plus 0.5 on him");
        Assertions.assertEquals(base + 1.0, allyWithZone.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "and on every ally");
    }

    /** The side's follow-up boost with the character built at that rank. */
    private static double followUpAt(int eidolon) {
        Battle battle = scene(eidolon, false);
        return battle.characters().get(1).getAttribute(AttributeType.FOLLOW_UP_DAMAGE_BOOST).get();
    }

    /** Her and one ally, with the zone optionally already open, at the asked rank. */
    private static Battle scene(int eidolon, boolean withZone) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax, ally), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        if (withZone) {
            battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
            battle.processRequests();
        }
        return battle;
    }
}
