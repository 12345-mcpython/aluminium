package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1413 Evey's field passive: while she is out, both she and Evernight deal 50% more damage. */
public class EvernightFieldAuraTest {
    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;

    @Test
    public void eveyOnFieldRaisesBothDamagesAndLeavingRemovesItUntilSheReturns() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        Summon first = battle.memospriteOf(her);
        Assertions.assertNotNull(first, "precondition: Evey is on the field");
        double herWithAura = her.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double eveyWithAura = first.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        Assertions.assertTrue(herWithAura >= 0.5 && eveyWithAura >= 0.5,
                "precondition: both carry the on-field aura: " + herWithAura + " / " + eveyWithAura);

        first.perish();
        battle.processRequests();
        Assertions.assertNull(battle.memospriteOf(her), "precondition: Evey has left the field");
        Assertions.assertEquals(herWithAura - 0.50,
                her.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "Evernight loses the 50% damage boost when Evey is no longer on the field");
        Assertions.assertEquals(eveyWithAura - 0.50,
                first.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "the departed Evey's own copy is removed too");

        Summon second = battle.summonMemosprite(her);
        battle.processRequests();
        Assertions.assertNotNull(second, "precondition: Evey is summoned again");
        Assertions.assertEquals(herWithAura, her.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "her field aura returns when the new Evey arrives");
        Assertions.assertEquals(eveyWithAura, second.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "and the newly summoned Evey receives her own 50% boost");
    }
}
