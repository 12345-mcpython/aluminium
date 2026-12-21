package com.laosun.aluminium.test.content.characters.yunli;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1221 云璃's Eidolon 4: 「发动【勘破•斩】或【勘破•灭】后使自身效果抵抗提高 50%，持续 1 回合」.
 *
 * <p>It answers the launch of Intuit: Slash (the Parry-expiry counter) or Intuit: Cull, not an ordinary
 * Talent counter and not merely having been hit.
 */
public class YunliEidolonFourTest {

    private static final int YUNLI = 1221;
    private static final int LEVEL = 80;

    @Test
    public void herIntuitSlashRaisesHerEffectResistance() {
        Assertions.assertEquals(0.5, gainAfterSlash(4), 1e-9, "「效果抵抗提高 50%」after 【勘破•斩】");
        Assertions.assertEquals(0.0, gainAfterSlash(0), 1e-9, "control: nothing without the Eidolon");
    }

    @Test
    public void anOrdinaryTalentCounterDoesNotTriggerIt() {
        Assertions.assertEquals(0.0, gainAfterTalentCounter(4), 1e-9,
                "Eidolon 4 follows 【勘破•斩】/【勘破•灭】, not the ordinary 120% Talent counter");
    }

    @Test
    public void herIntuitCullRaisesHerEffectResistanceToo() {
        Assertions.assertEquals(0.5, gainAfterParriedCull(4), 1e-9, "「…或【勘破•灭】后…」 - the Parried Cull");
        Assertions.assertEquals(0.0, gainAfterParriedCull(0), 1e-9, "control: E0 gets nothing");
    }

    private static Battle battleWith(Character yunli, Enemy enemy) {
        return BattleFixture.started(new ArrayList<>(List.of(yunli)), new ArrayList<>(List.of(enemy)),
                BattleFixture.alwaysRoll(0.9999));
    }

    private static double gainAfterSlash(int eidolon) {
        Character yunli = CharacterFactory.create(YUNLI, LEVEL, true, null, null, eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = battleWith(yunli, enemy);
        double before = yunli.getAttribute(AttributeType.EFFECT_RESISTANCE).get();
        yunli.setCurrentEnergy(yunli.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(yunli, List.of(enemy)));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, enemy, enemy, 0, 0));
        battle.processRequests();
        return yunli.getAttribute(AttributeType.EFFECT_RESISTANCE).get() - before;
    }

    private static double gainAfterParriedCull(int eidolon) {
        Character yunli = CharacterFactory.create(YUNLI, LEVEL, true, null, null, eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = battleWith(yunli, enemy);
        double before = yunli.getAttribute(AttributeType.EFFECT_RESISTANCE).get();
        yunli.setCurrentEnergy(yunli.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(yunli, List.of(enemy)));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, yunli, 0, 100));
        battle.processRequests();
        return yunli.getAttribute(AttributeType.EFFECT_RESISTANCE).get() - before;
    }

    private static double gainAfterTalentCounter(int eidolon) {
        Character yunli = CharacterFactory.create(YUNLI, LEVEL, true, null, null, eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = battleWith(yunli, enemy);
        double before = yunli.getAttribute(AttributeType.EFFECT_RESISTANCE).get();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, yunli, 0, 100));
        battle.processRequests();
        return yunli.getAttribute(AttributeType.EFFECT_RESISTANCE).get() - before;
    }
}
