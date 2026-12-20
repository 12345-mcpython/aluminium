package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** Evernight's E4 and E6 field auras arrive with an allied memosprite and leave when she falls. */
public class EvernightEidolonAuraTest {
    private static final int EVERNIGHT = 1413;
    private static final int HYACINE = 1409;
    private static final int LEVEL = 80;

    @Test
    public void eidolonFourCoversEveryAlliedMemospriteOnArrivalAndEndsWhenSheFalls() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        her.setEidolonRank(4);
        Character hyacine = CharacterFactory.create(HYACINE, LEVEL);
        Battle battle = BattleFixture.started(List.of(her, hyacine), List.of(BattleFixture.dummy()),
                BattleFixture.seeded());

        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: Evernight's own Evey arrived during battle start");
        Assertions.assertEquals(0.50, evey.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get(), 1e-9,
                "Evey has the general +25% and her own extra +25% as soon as she arrives");

        Summon ika = battle.summonMemosprite(hyacine);
        battle.processRequests();
        Assertions.assertNotNull(ika, "precondition: another ally's memosprite arrived after battle start");
        Assertions.assertEquals(0.25, ika.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get(), 1e-9,
                "another allied memosprite gets the +25% immediately, before any turn start");

        kill(battle, her);
        Assertions.assertTrue(her.isDeath(), "precondition: Evernight has fallen");
        Assertions.assertEquals(0.0, ika.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get(), 1e-9,
                "the aura ends when Evernight is no longer on the field");
    }

    @Test
    public void eidolonSixCoversAnotherAlliedMemospriteOnArrivalAndEndsWhenSheFalls() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        her.setEidolonRank(6);
        Character hyacine = CharacterFactory.create(HYACINE, LEVEL);
        Battle battle = BattleFixture.started(List.of(her, hyacine), List.of(BattleFixture.dummy()),
                BattleFixture.seeded());

        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: Evernight's own Evey arrived during battle start");
        double eveyBefore = evey.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        Assertions.assertTrue(eveyBefore >= 0.20 - 1e-9,
                "precondition: the newly arrived Evey carries Evernight's +20% penetration: " + eveyBefore);

        Summon ika = battle.summonMemosprite(hyacine);
        battle.processRequests();
        Assertions.assertNotNull(ika, "precondition: another ally's memosprite arrived after battle start");
        double withAura = ika.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        Assertions.assertTrue(withAura >= 0.20 - 1e-9,
                "another allied memosprite gets the +20% immediately, before any turn start: " + withAura);

        kill(battle, her);
        Assertions.assertTrue(her.isDeath(), "precondition: Evernight has fallen");
        Assertions.assertEquals(withAura - 0.20,
                ika.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "the +20% penetration ends for surviving allies when Evernight is no longer on the field");
    }

    private static void kill(Battle battle, Character her) {
        battle.applyDamage(her, new Damage(battle.enemies().getFirst(), her, DamageElement.PHYSICAL,
                DamageType.NORMAL, her.getMaxHp() * 4));
        battle.processRequests();
    }
}
