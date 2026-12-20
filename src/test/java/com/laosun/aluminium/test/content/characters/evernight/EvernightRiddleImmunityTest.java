package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.DebuffClass;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1413 ultimate: while in Darkest Riddle she is immune to control-class debuffs. */
public class EvernightRiddleImmunityTest {
    @Test
    public void darkestRiddleGrantsControlImmunity() {
        Character her = CharacterFactory.create(1413, 80);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertEquals(0.0, her.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9,
                "before the ultimate there is no control immunity");
        Assertions.assertTrue(battle.castImmediate(her.getSkills().get(SkillType.ULTRA), her,
                List.of(battle.enemies().getFirst())), "precondition: the ultimate casts");
        battle.processRequests();
        Assertions.assertEquals(1.0, her.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9,
                "during Darkest Riddle control-class debuffs are fully resisted");
    }

    @Test
    public void skillCritDamageDurationTicksOnHerTurns() {
        Character her = CharacterFactory.create(1413, 80);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(her);
        double base = evey.getAttribute(AttributeType.CRIT_ATTACK).get();
        Assertions.assertTrue(battle.castImmediate(her.getSkills().get(SkillType.SKILL), her, List.of(her)),
                "precondition: the Skill casts");
        battle.processRequests();
        double boosted = evey.getAttribute(AttributeType.CRIT_ATTACK).get();
        Assertions.assertTrue(boosted > base, "precondition: the Skill raised the memosprite's CRIT DMG");
        evey.getBuffManager().tickForeign(her, true);
        evey.getBuffManager().tickForeign(her, false);
        evey.getBuffManager().tickForeign(her, true);
        evey.getBuffManager().tickForeign(her, false);
        Assertions.assertEquals(base + 0.60 + 0.15, evey.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "two of Evernight's turn boundaries end the 2-turn Skill buff; Evey's own 2-turn talent +60% "
                        + "and dark-sky trace +15% remain (both are clocked on Evey, not on Evernight)");
    }

    @Test
    public void memoryAtSixteenCleansesAndGuardsControl() {
        Character her = CharacterFactory.create(1413, 80);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        String memory = "char:1413/myriad_essence";
        double before = her.getBuffManager().debuffResistOf(DebuffClass.CONTROL);
        her.getResources().get(memory).setValue(16);
        battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, her, memory, 16));
        battle.processRequests();
        Assertions.assertTrue(her.getBuffManager().debuffResistOf(DebuffClass.CONTROL) > before,
                "at 16 Memoria she gains control immunity");
        Assertions.assertEquals(1.0, her.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9);
        her.getResources().get(memory).setValue(0);
        battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, her, memory, -16));
        battle.processRequests();
        Assertions.assertEquals(before, her.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9,
                "falling below 16 removes the memory-threshold guard");
    }

    @Test
    public void sixteenMemoryMakesEveyActAgainOnlyAfterDream() {
        Character her = CharacterFactory.create(1413, 80);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: 长夜 is out");
        String memory = "char:1413/myriad_essence";
        String spent = "internal:1413/memory_action_spent";
        her.getResources().get(memory).setValue(16);
        battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, her, memory, 16));
        battle.processRequests();
        Assertions.assertTrue(her.getBuffManager().hasState(spent),
                "the first time memory reaches 16 it spends the immediate-action chance");
        her.getResources().get(memory).setValue(20);
        battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, her, memory, 4));
        battle.processRequests();
        Assertions.assertTrue(her.getBuffManager().hasState(spent),
                "further gains above 16 do not retrigger before the Dream skill");
        Assertions.assertTrue(battle.castImmediate(evey.skillAt(7), evey, List.of(battle.enemies().getFirst())),
                "precondition: the Dream skill casts at 20 memory");
        battle.processRequests();
        Assertions.assertFalse(her.getBuffManager().hasState(spent),
                "using the Dream skill clears the spent marker, allowing the next trigger");
    }
}
