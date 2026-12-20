package com.laosun.aluminium.test.content.memosprites;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1413 长夜月's technique:「下一次战斗开始时，获得与战技相同的提高我方全体忆灵暴击伤害的效果，并获得 1 点【忆质】」.
 *
 * <p>「与战技相同」 is the load-bearing half: the CRIT share must be read from the SKILL row, not from the technique's own
 * {@code [1, 1]} row (which carries only the MEMORIA count).
 */
public class EvernightTechniqueTest {

    @Test
    public void theTechniqueGrantsTheSkillEffectAndOneMemoria() {
        double memoriaWith = run(true);
        double memoriaWithout = run(false);
        System.out.println("[1413] memoria: with technique " + memoriaWith + " ; without " + memoriaWithout);
        Assertions.assertEquals(1.0, memoriaWith - memoriaWithout, 1e-9, "「获得 1 点【忆质】」");
    }

    @Test
    public void techniqueCritBuffDurationTicksOnEvernightsTurns() {
        Character plain = CharacterFactory.create(1413, 80);
        Battle plainBattle = BattleFixture.started(new ArrayList<>(List.of(plain)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        plainBattle.processRequests();
        double base = plainBattle.memospriteOf(plain).getAttribute(AttributeType.CRIT_ATTACK).get();

        Character her = CharacterFactory.create(1413, 80);
        her.getBuffManager().addBuff(new StateBuff("sys:technique", 1));
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: Evey is on the field");
        Assertions.assertTrue(evey.getAttribute(AttributeType.CRIT_ATTACK).get() > base,
                "the technique grants the Skill's CRIT DMG buff to our memsprite");

        evey.getBuffManager().tickForeign(her, true);
        evey.getBuffManager().tickForeign(her, false);
        evey.getBuffManager().tickForeign(her, true);
        evey.getBuffManager().tickForeign(her, false);
        Assertions.assertEquals(base, evey.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "the technique's buff, like the Skill's, counts down only at Evernight's turn boundaries");
    }

    private static double run(boolean technique) {
        Character her = CharacterFactory.create(1413, 80);
        if (technique) {
            her.getBuffManager().addBuff(new StateBuff("sys:technique", 1));
        }
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.alwaysRoll(0.0));
        return her.getResources().value("char:1413/myriad_essence");
    }
}
