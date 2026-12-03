package com.laosun.aluminium.test.content.characters.trailblazer;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 8007 / 8008 (Remembrance Trailblazer), Eidolon 1: 「持有【迷迷的声援】的我方目标暴击率提高 10%」.
 *
 * <p>The modifier carries {@code while_state: char:<cid>/mimi_support}, so it only exists while the ally really holds the
 * support: the control is the same cast one rank lower, where the clause is absent.
 */
public class MemoryTrailblazerSupportTest {
    private static final int LEVEL = 80;
    private static final int ALLY = 1002;

    @Test
    public void theSupportedAllyCritsMoreAtTheFirstEidolon() {
        for (int cid : new int[]{8007, 8008}) {
            Assertions.assertEquals(0.0, critGain(cid, 0), 1e-9,
                    "cid " + cid + ": control, the clause is Eidolon 1");
            Assertions.assertEquals(0.1, critGain(cid, 1), 1e-9,
                    "cid " + cid + ": 「持有迷迷的声援的我方目标暴击率提高10%」");
        }
    }

    private static double critGain(int cid, int eidolon) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = new Battle(List.of(trailblazer, ally),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        double before = ally.getAttribute(AttributeType.CRIT_CHANCE).get();
        // The Event was fired through the request path in the first version, but a Summon-category row carries no
        // ally target, so the cast delivered the support to nobody. Fire the same event with the ally as its target.
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.SKILL_CAST, trailblazer, ally, 0, 0));
        battle.processRequests();
        Assertions.assertTrue(ally.getBuffManager().hasState("char:" + cid + "/mimi_support"),
                "precondition: the ally holds 【迷迷的声援】");
        return ally.getAttribute(AttributeType.CRIT_CHANCE).get() - before;
    }
}
