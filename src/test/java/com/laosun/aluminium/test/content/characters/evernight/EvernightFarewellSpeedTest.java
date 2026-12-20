package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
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
        Assertions.assertEquals(base * 1.30, her.getAttribute(AttributeType.SPEED).get(), 1e-6,
                "10% base + 20 consumed memory x 1% = +30% speed");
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
}
