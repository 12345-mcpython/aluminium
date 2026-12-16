package com.laosun.aluminium.test.content.relics;

import com.laosun.aluminium.data.RelicTriggerTables;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import com.laosun.aluminium.utils.RelicFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Relic 113's four-piece: "当装备者受到攻击或被我方目标消耗生命值后，暴击率提高 8%，持续 2 回合，最多 2 层".
 *
 * <p>Read through the real assembly path. Four things had to agree before this could pass: the rule file, the registry (113 had to leave _unmodelled.json), the pinned
 * census, and the test fixture -- which sat on set 113 and SHADOWED the shipped file, exactly as its own note records happening to set 103.
 */
public class LongevousDiscipleFourPieceTest {
    private static final int SET = 113;
    private static final int WEARER = 1205;
    private static final int LEVEL = 80;

    private TriggerTable.TriggerContext ctx() {
        var wearer = CharacterFactory.create(WEARER, LEVEL);
        Enemy enemy = BattleFixture.monster();
        return new TriggerTable.TriggerContext(wearer, wearer, wearer, 0, 0);
    }

    @Test
    public void theFourPieceCarriesTheAuthoredNumbers() {
        double percent = -1;
        int turns = -1;
        int maxStacks = -1;
        for (var rule : RelicTriggerTables.of(SET).at(4).matching(TriggerEvent.TAKING_HIT, ctx())) {
            for (var effect : rule.effects()) {
                if ("MODIFY_ATTR".equals(effect.getOp()) && "CRIT_CHANCE".equals(effect.getAttribute())) {
                    percent = effect.getPercent();
                    turns = effect.getTurns();
                    maxStacks = effect.getMaxStacks();
                    System.out.println("[113/4] id=" + rule.id() + " percent=" + percent + " turns=" + turns
                            + " maxStacks=" + maxStacks);
                }
            }
        }
        Assertions.assertEquals(0.08, percent, 1e-9, "the data row states 8%");
        Assertions.assertEquals(2, turns, 1e-9, "for two turns");
        Assertions.assertEquals(2, maxStacks, 1e-9, "up to two layers");
    }

    @Test
    public void thePriceTriggerReachesTheSameRule() {
        var byHit = RelicTriggerTables.of(SET).at(4).matching(TriggerEvent.TAKING_HIT, ctx());
        var byPrice = RelicTriggerTables.of(SET).at(4).matching(TriggerEvent.HP_CONSUMED, ctx());
        System.out.println("[113/4] rules by hit=" + byHit.size() + " by price=" + byPrice.size());
        Assertions.assertFalse(byHit.isEmpty(), "the hit half exists");
        Assertions.assertFalse(byPrice.isEmpty(), "the price half reaches the same rule");
    }

    @Test
    public void threePiecesYieldNothingAndFourYieldTheRule() {
        Assertions.assertTrue(RelicTriggerTables.of(SET).at(3).matching(TriggerEvent.TAKING_HIT, ctx()).isEmpty(),
                "three pieces is one short of the four-piece bonus");
        Assertions.assertFalse(RelicTriggerTables.of(SET).at(4).matching(TriggerEvent.TAKING_HIT, ctx()).isEmpty(),
                "four pieces satisfies it");
    }

    /**
     * 113's two triggers belong to the wearer: a hit on a teammate or a teammate paying HP must not grant the wearer's
     * crit share. The event bus broadcasts TAKING_HIT / HP_CONSUMED to every table, so the rule needs its own gate.
     */
    @Test
    public void theCritShareFollowsTheWearersOwnHitOrHpPayment() {
        Character wearer = CharacterFactory.create(WEARER, LEVEL, true, null,
                RelicFactory.suit(SET, 4, 15));
        Character ally = CharacterFactory.create(1002, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(wearer, ally), List.of(enemy), BattleFixture.seeded());
        double before = wearer.getAttribute(AttributeType.CRIT_CHANCE).get();

        battle.applyDamage(ally, new Damage(enemy, ally, DamageElement.PHYSICAL, DamageType.NORMAL, 10));
        battle.processRequests();
        double afterAllyHit = wearer.getAttribute(AttributeType.CRIT_CHANCE).get();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.HP_CONSUMED, ally, ally, 0, 10));
        battle.processRequests();
        double afterAllyPaid = wearer.getAttribute(AttributeType.CRIT_CHANCE).get();
        System.out.println("[113/4] wearer crit before / after teammate hit / teammate paid HP = " + before + " / "
                + afterAllyHit + " / " + afterAllyPaid);
        Assertions.assertAll("set 113: only the wearer's own hit or HP payment counts",
                () -> Assertions.assertEquals(before, afterAllyHit, 1e-9, "a hit on a teammate"),
                () -> Assertions.assertEquals(before, afterAllyPaid, 1e-9, "a teammate paying HP"));

        battle.applyDamage(wearer, new Damage(enemy, wearer, DamageElement.PHYSICAL, DamageType.NORMAL, 10));
        battle.processRequests();
        Assertions.assertEquals(0.08, wearer.getAttribute(AttributeType.CRIT_CHANCE).get() - before, 1e-9,
                "the wearer's own hit grants 8% crit");
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.HP_CONSUMED, wearer, wearer, 0, 10));
        battle.processRequests();
        Assertions.assertEquals(0.16, wearer.getAttribute(AttributeType.CRIT_CHANCE).get() - before, 1e-9,
                "the wearer's own HP payment adds the second layer");
    }
}
