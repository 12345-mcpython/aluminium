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

/** Evernight's permanent passives must reattach to each newly summoned Evey. */
public class EvernightResummonedPassivesTest {
    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;

    @Test
    public void darkSkyCritChanceSurvivesEveryResummon() {
        Fixture f = new Fixture(0);
        double firstCritRate = f.first.getAttribute(AttributeType.CRIT_CHANCE).get();
        double secondCritRate = f.resummon().getAttribute(AttributeType.CRIT_CHANCE).get();
        Assertions.assertEquals(firstCritRate, secondCritRate, 1e-9,
                "the +35% CRIT Rate from 天黑黑，月寂寂 follows the newly summoned Evey");
    }

    @Test
    public void eidolonTwoCritDamageSurvivesEveryResummon() {
        Fixture f = new Fixture(2);
        double firstCritDamage = f.first.getAttribute(AttributeType.CRIT_ATTACK).get();
        double secondCritDamage = f.resummon().getAttribute(AttributeType.CRIT_ATTACK).get();
        Assertions.assertEquals(firstCritDamage, secondCritDamage, 1e-9,
                "Eidolon 2's +40% CRIT DMG follows the newly summoned Evey");
        Assertions.assertTrue(secondCritDamage >= 0.40 - 1e-9,
                "precondition: the refreshed value really includes the E2 share: " + secondCritDamage);
    }

    @Test
    public void eidolonSixResistancePenetrationSurvivesEveryResummon() {
        Fixture f = new Fixture(6);
        double firstPenetration = f.first.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        double secondPenetration = f.resummon().getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        Assertions.assertEquals(firstPenetration, secondPenetration, 1e-9,
                "Eidolon 6's +20% all-type RES penetration follows the newly summoned Evey");
        Assertions.assertTrue(secondPenetration >= 0.20 - 1e-9,
                "precondition: the refreshed value really includes the E6 share: " + secondPenetration);
    }

    @Test
    public void eidolonSixPenetrationReachesAnotherAlliedMemospriteOnNextTurnStart() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        her.setEidolonRank(6);
        Character aglaea = CharacterFactory.create(1402, LEVEL);
        Battle battle = BattleFixture.started(List.of(her, aglaea), List.of(BattleFixture.dummy()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();
        Assertions.assertNotNull(garmentmaker, "precondition: another ally's memosprite arrived after battle start");
        double before = garmentmaker.getAttribute(AttributeType.DAMAGE_PENETRATION).get();

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, her, her, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(before + 0.20,
                garmentmaker.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "Evernight's E6 aura reaches a later allied memosprite at the next turn start");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, her, her, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(before + 0.20,
                garmentmaker.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "the named marker prevents a second +20% from stacking on later turn starts");
    }

    private static final class Fixture {
        final Character her;
        final Battle battle;
        final Summon first;

        Fixture(int eidolon) {
            her = CharacterFactory.create(EVERNIGHT, LEVEL);
            her.setEidolonRank(eidolon);
            battle = BattleFixture.started(List.of(her), List.of(BattleFixture.dummy()), BattleFixture.seeded());
            battle.processRequests();
            first = battle.memospriteOf(her);
            Assertions.assertNotNull(first, "precondition: the initial Evey is on the field");
        }

        Summon resummon() {
            first.perish();
            battle.processRequests();
            Assertions.assertNull(battle.memospriteOf(her), "precondition: the old Evey left the field");
            battle.summonMemosprite(her);
            battle.processRequests();
            Summon second = battle.memospriteOf(her);
            Assertions.assertNotNull(second, "precondition: the new Evey is on the field");
            return second;
        }
    }
}
