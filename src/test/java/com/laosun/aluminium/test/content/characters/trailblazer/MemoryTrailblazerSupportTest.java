package com.laosun.aluminium.test.content.characters.trailblazer;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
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

    /**
     * 星魂 1, second half: 「该效果对该目标的忆灵/忆师也生效」 - the support the Skill hands to an ally also lands on that
     * ally's memosprite, so the memosprite's own damage pays the 28% rider.
     */
    @Test
    public void theSupportAlsoReachesTheAllysMemosprite() {
        for (int cid : new int[]{8007, 8008}) {
            Assertions.assertEquals(0.0, memRider(cid, 0), 1e-9, "cid " + cid + ": control, the clause is Eidolon 1");
            Assertions.assertEquals(0.28, memRider(cid, 1), 1e-9, "cid " + cid + ": the memosprite pays the 28% rider");
        }
    }

    /** Damage the ally's memosprite pays on a 100-point hit, minus the hit itself. */
    private static double memRider(int cid, int eidolon) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Character aglaea = CharacterFactory.create(1402, LEVEL);
        com.laosun.aluminium.entity.Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(trailblazer, aglaea), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(aglaea.getSkills().get(SkillType.SKILL), aglaea,
                List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Summon mem = battle.memospriteOf(aglaea);
        Assertions.assertNotNull(mem, "precondition: the ally's memosprite is on the field");
        Assertions.assertTrue(battle.castImmediate(trailblazer.getSkills().get(SkillType.SKILL),
                trailblazer, List.of(aglaea)), "precondition: the Skill lands on the ally");
        battle.processRequests();
        double before = enemy.getCurrentHp();
        double settled = battle.applyDamage(enemy, new com.laosun.aluminium.damage.Damage(mem, enemy,
                com.laosun.aluminium.enums.DamageElement.ICE, com.laosun.aluminium.enums.DamageType.NORMAL, 100));
        battle.processRequests();
        return (before - enemy.getCurrentHp() - settled) / settled;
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
