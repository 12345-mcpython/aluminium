package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1413 Evey's farewell speed boost (memosprite skill 4). */
public class EvernightFarewellSpeedTest {
    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;

    @Test
    public void dreamMemoryRaisesSpeedAndHerNextTurnStartRemovesIt() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: 长夜 is out");
        double base = her.getAttribute(AttributeType.SPEED).get();
        her.getResources().get("char:1413/myriad_essence").setValue(20);
        boolean cast = battle.castImmediate(evey.skillAt(7), evey, List.of(battle.enemies().getFirst()));
        Assertions.assertTrue(cast, "precondition: the Dream skill casts");
        battle.processRequests();
        Assertions.assertEquals(base * 1.32, her.getAttribute(AttributeType.SPEED).get(), 1e-6,
                "20 before the cast, then Evey's pre-skill 5% HP payment adds 2 memory: "
                        + "10% base + 22 consumed memory x 1% = +32% speed");
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, her, her, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(base, her.getAttribute(AttributeType.SPEED).get(), 1e-6,
                "the boost is removed at the start of her next turn");
    }

    @Test
    public void anyFarewellGivesTenPercentAndDoesNotStack() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: 长夜 is out");
        double base = her.getAttribute(AttributeType.SPEED).get();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.SUMMON_LEFT, evey, evey, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(base * 1.10, her.getAttribute(AttributeType.SPEED).get(), 1e-6,
                "a farewell that is not the Dream skill still raises her speed by 10%");
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.SUMMON_LEFT, evey, evey, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(base * 1.10, her.getAttribute(AttributeType.SPEED).get(), 1e-6,
                "a second boost replaces the named buff instead of stacking to 20%");
    }

    @Test
    public void dreamSnapshotIsNotReusedByALaterNonDreamFarewell() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon first = battle.memospriteOf(her);
        Assertions.assertNotNull(first, "precondition: 长夜 is out");
        double base = her.getAttribute(AttributeType.SPEED).get();
        her.getResources().get("char:1413/myriad_essence").setValue(20);
        Assertions.assertTrue(battle.castImmediate(first.skillAt(7), first, List.of(battle.enemies().getFirst())),
                "precondition: the Dream skill casts with 20 memory");
        battle.processRequests();
        Assertions.assertEquals(base * 1.32, her.getAttribute(AttributeType.SPEED).get(), 1e-6,
                "the Dream farewell applies +10% plus 22 x 1%: 20 seeded plus the trace's 2-memory talent gain");

        Summon second = battle.summonMemosprite(her);
        battle.processRequests();
        Assertions.assertNotNull(second, "precondition: a new Evey is out while the speed boost remains");
        Assertions.assertNotSame(first, second, "precondition: this is the newly summoned Evey");
        second.perish();
        battle.processRequests();
        Assertions.assertEquals(base * 1.10, her.getAttribute(AttributeType.SPEED).get(), 1e-6,
                "a later non-Dream farewell gets only the base 10%; the consumed Dream snapshot was cleared "
                        + "when the previous Evey left and must not be reused");
    }

    @Test
    public void herSkillSummonsAndHealsEveyWhenSheIsAlreadyOut() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: battle start summoned 长夜");
        battle.applyTrueDamage(battle.enemies().getFirst(), evey, DamageElement.ICE, evey.getMaxHp() * 0.8);
        battle.processRequests();
        double before = evey.getCurrentHp();
        Assertions.assertTrue(battle.castImmediate(her.getSkills().get(SkillType.SKILL), her, List.of(her)),
                "precondition: the Skill casts");
        battle.processRequests();
        Assertions.assertEquals(before + evey.getMaxHp() * 0.5, evey.getCurrentHp(), evey.getMaxHp() * 0.01,
                "an Evey already on the field is healed for 50% of her Max HP");
        Assertions.assertSame(evey, battle.memospriteOf(her), "no second memosprite was created");
    }
}
