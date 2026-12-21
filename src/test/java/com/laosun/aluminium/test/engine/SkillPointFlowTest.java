package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.state.SkillBonuses;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** Engine criteria for the resource-backed Skill Point refill, one-use waiver, and turn-limited stack lifetime. */
public class SkillPointFlowTest {

    @Test
    public void resourceBackedRefillConsumesOnlyTheSecondsActuallyCreditedAndStopsAtTheCap() {
        Character unit = Character.fromAttributes("unit", 1000, 100, 100, 100);
        unit.getResources().register("test:bank", 10, 4);
        EffectSpec refill = new EffectSpec();
        TriggerSpecs.set(refill, "op", "RESTORE_SKILL_POINTS_FROM_RESOURCE");
        TriggerSpecs.set(refill, "resource", "test:bank");
        TriggerSpecs.set(refill, "target", "self");
        unit.setTriggerTable(new TriggerTable(1, List.of(
                TriggerSpecs.rule("TURN_END", List.of(), refill))));
        Battle battle = BattleFixture.started(List.of(unit), List.of(BattleFixture.monster()), BattleFixture.seeded());
        Assertions.assertEquals(3, battle.getSkillPoints());
        Assertions.assertEquals(5, battle.getSkillPointMax());

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, unit, unit, 0, 0));
        Assertions.assertEquals(5, battle.getSkillPoints(), "the pool is filled to its cap");
        Assertions.assertEquals(2, unit.getResources().value("test:bank"),
                "only the two points actually credited are consumed");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, unit, unit, 0, 0));
        Assertions.assertEquals(5, battle.getSkillPoints());
        Assertions.assertEquals(2, unit.getResources().value("test:bank"),
                "a full pool consumes nothing");

        battle.spendSkillPoint();
        battle.spendSkillPoint();
        Assertions.assertEquals(3, battle.getSkillPoints());
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, unit, unit, 0, 0));
        Assertions.assertEquals(5, battle.getSkillPoints());
        Assertions.assertEquals(0, unit.getResources().value("test:bank"));
    }

    @Test
    public void aOneUseWaiverIsConsumedOnceWhileAPermanentWaiverRemains() {
        SkillBonuses bonuses = new SkillBonuses();
        bonuses.waiveNextCost(8);
        Assertions.assertTrue(bonuses.waivesCost(8));
        Assertions.assertTrue(bonuses.consumeWaivedCost(8), "the first settlement is free");
        Assertions.assertFalse(bonuses.waivesCost(8), "the next cast has no waiver left");
        Assertions.assertFalse(bonuses.consumeWaivedCost(8));

        bonuses.waiveCost(2);
        bonuses.waiveNextCost(2);
        Assertions.assertTrue(bonuses.consumeWaivedCost(2));
        Assertions.assertTrue(bonuses.waivesCost(2), "the permanent waiver survives a settlement");
        Assertions.assertTrue(bonuses.consumeWaivedCost(2));
    }

    @Test
    public void eachNonPermanentStackSpendsItsOwnTurnCountdown() {
        Character unit = Character.fromAttributes("unit", 1000, 100, 100, 100);
        unit.getBuffManager().addBuff(new StackBuff("test:marks", 2, 3));
        unit.getBuffManager().addBuff(new StackBuff("test:marks", 2, 3));
        unit.getBuffManager().addBuff(new StackBuff("test:marks", 2, 3));
        Assertions.assertEquals(3, unit.getBuffManager().stacksOf("test:marks"));

        unit.getBuffManager().afterMove();
        Assertions.assertEquals(3, unit.getBuffManager().stacksOf("test:marks"),
                "after one owner turn the two-turn stacks remain");
        unit.getBuffManager().afterMove();
        Assertions.assertEquals(0, unit.getBuffManager().stacksOf("test:marks"),
                "after their second owner turn they really expire");
    }
}
