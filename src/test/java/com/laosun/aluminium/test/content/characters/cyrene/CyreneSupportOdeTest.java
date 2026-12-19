package com.laosun.aluminium.test.content.characters.cyrene;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 1415 昔涟's memosprite skill 2, 「此诗，献予一切生命」: the non-Chrysos-Heir branch.
 *
 * <p>When the designated ally is not a Chrysos Heir, the target and its memosprite get +40% damage for two turns.
 * The share is read from the skill row; the Golden Heir branch is still an open gap (see the character file's
 * {@code _gaps}), so this judge also pins that a Chrysos Heir does not receive the non-Heir boost.
 */
public class CyreneSupportOdeTest {
    private static final int CYRENE = 1415;
    private static final int NON_CHRYSOS_HEIR = 1512;
    private static final int CHRYSOS_HEIR = 1403;
    private static final int LEVEL = 80;
    private static final String ODE_COUNTER = "test:ode_slot_hit";

    @Test
    public void theNonChrysosHeirGetsTheDamageBoostAndSoDoesItsMemosprite() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character target = CharacterFactory.create(NON_CHRYSOS_HEIR, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, target), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Summon foundMemosprite = battle.memospriteOf(target);
        if (foundMemosprite == null) {
            foundMemosprite = battle.summonServant(target);
            battle.processRequests();
        }
        final Summon targetMemosprite = foundMemosprite;
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");
        Assertions.assertNotNull(targetMemosprite, "precondition: the target has a memosprite on the field");

        double targetBefore = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double memospriteBefore = targetMemosprite.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        castSupport(battle, demiurge, target);
        double targetAfterOne = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double memospriteAfterOne = targetMemosprite.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        castSupport(battle, demiurge, target);
        double targetAfterTwo = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double memospriteAfterTwo = targetMemosprite.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        Assertions.assertAll("「当该角色不是黄金裔时，使其造成的伤害提高40%，持续2回合，该效果对其忆灵也生效」",
                () -> Assertions.assertEquals(0.4, targetAfterOne - targetBefore, 1e-9,
                        "the non-Chrysos Heir target gains the cast row's 40% on top of the 20% talent"),
                () -> Assertions.assertEquals(0.4, targetAfterTwo - targetBefore, 1e-9,
                        "recasting refreshes the same 40% instead of stacking a second one"),
                () -> Assertions.assertEquals(0.4, memospriteAfterOne - memospriteBefore, 1e-9,
                        "the same +40% reaches its memosprite"),
                () -> Assertions.assertEquals(0.4, memospriteAfterTwo - memospriteBefore, 1e-9,
                        "and the memosprite's copy refreshes too"));
    }

    @Test
    public void aChrysosHeirIsNotGivenTheNonChrysosHeirBoost() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character target = CharacterFactory.create(CHRYSOS_HEIR, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, target), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");

        double targetBefore = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        castSupport(battle, demiurge, target);

        Assertions.assertEquals(targetBefore, target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "a Chrysos Heir gets their own Ode effect, not the non-Heir 40%");
    }

    @Test
    public void theShareFollowsTheRaisedSkillRow() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL, false, null, null, 3);
        Character target = CharacterFactory.create(1001, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, target), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");

        double targetBefore = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        castSupport(battle, demiurge, target);

        Assertions.assertEquals(0.44,
                target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get() - targetBefore, 1e-9,
                "Eidolon 3 raises the memosprite skill 2 from Lv6 to Lv7, so the cast row's #2 is 0.44");
    }

    @Test
    public void aGoldenHeirIsRoutedToTheirOwnOde() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character target = CharacterFactory.create(1402, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, target), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");
        Assertions.assertFalse(target.getBuffManager().hasState("char:1402/romance"),
                "precondition: Aglaea does not yet hold the Ode of Romance");

        castSupport(battle, demiurge, target);

        Assertions.assertTrue(target.getBuffManager().hasState("char:1402/romance"),
                "skill 2 on a Chrysos Heir routes to her own Ode: Aglaea receives 【浪漫】");
    }

    @Test
    public void everyGoldenHeirGetsTheirOwnOdeSlot() {
        for (Map.Entry<Integer, Integer> entry : goldenHeirOdeSlots().entrySet()) {
            int targetCid = entry.getKey();
            int slot = entry.getValue();
            Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
            Character target = targetCid == CYRENE ? cyrene : CharacterFactory.create(targetCid, LEVEL);
            List<Character> party = target == cyrene ? List.of(cyrene) : List.of(cyrene, target);
            Battle battle = BattleFixture.started(party, List.of(BattleFixture.monster()),
                    BattleFixture.seeded());
            battle.processRequests();
            Summon demiurge = battle.summonServant(cyrene);
            battle.processRequests();
            Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");
            observeOdeCast(target, targetCid, slot);

            castSupport(battle, demiurge, target);

            Assertions.assertEquals(1, target.getBuffManager().stacksOf(ODE_COUNTER),
                    "target cid " + targetCid + " should be routed to its Ode data slot " + slot);
        }
    }

    private static Map<Integer, Integer> goldenHeirOdeSlots() {
        Map<Integer, Integer> slots = new LinkedHashMap<>();
        slots.put(1402, 14);
        slots.put(1403, 15);
        slots.put(1404, 16);
        slots.put(1405, 18);
        slots.put(1406, 20);
        slots.put(1407, 17);
        slots.put(1408, 21);
        slots.put(1409, 19);
        slots.put(1410, 22);
        slots.put(1412, 23);
        slots.put(1413, 24);
        slots.put(1414, 25);
        slots.put(1415, 26);
        slots.put(8007, 13);
        slots.put(8008, 13);
        return slots;
    }

    private static void observeOdeCast(Character target, int targetCid, int slot) {
        EffectSpec count = new EffectSpec();
        TriggerSpecs.set(count, "op", "ADD_STACK");
        TriggerSpecs.set(count, "buff", ODE_COUNTER);
        TriggerSpecs.set(count, "amount", 1.0);
        TriggerSpecs.set(count, "maxStacks", 1000);
        TriggerSpecs.set(count, "permanent", true);
        TriggerSpecs.set(count, "target", "self");
        TriggerTable extra = new TriggerTable(targetCid, List.of(TriggerSpecs.rule("CAST_SETUP",
                List.of("actor is_summon", "target == self", "from_skill_id == " + slot), count)));
        target.setTriggerTable(target.getTriggerTable().plus(extra));
    }

    private static void castSupport(Battle battle, Summon demiurge, Character target) {
        Skill support = demiurge.skillAt(2);
        Assertions.assertNotNull(support, "precondition: skill 2 is the memosprite's data slot 2");
        SkillExecutor.execute(battle, support, demiurge, List.of(target));
        battle.processRequests();
    }
}
