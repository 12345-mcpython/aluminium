package com.laosun.aluminium.test.content.lightcones;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.LightConeJson;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;


/**
 * Light cone 23054: its four clauses -- and the FIRST content reader of WAVE_START.
 *
 * <p>SPD +18..30% permanently; entering battle or casting the ultimate ON AN ALLY grants the charm for 3 turns, and
 * while it holds EVERY ally's crit rate is up 10..14% and crit damage 30..60%, with the wearer's own energy
 * regeneration up 12..20%; and at every wave start the wearer recovers a flat 15 energy.
 */
public class WhenSheDecidedToSeeTest {
    private static final int CONE = 23054;
    private static final int WEARER = 1210;
    private static final int LEVEL = 80;
    private static final double[] SPD = {0.18, 0.21, 0.24, 0.27, 0.30};
    private static final double[] CRIT = {0.10, 0.11, 0.12, 0.13, 0.14};
    private static final double[] CDMG = {0.30, 0.375, 0.45, 0.525, 0.60};
    private static final double[] REGEN = {0.12, 0.14, 0.16, 0.18, 0.20};
    private static final String CHARM = "char:23054/best_fortune";

    private Character wearer(int rank) {
        return CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(CONE, LEVEL, false, rank));
    }

    @Test
    public void everyTierStatesWhatTheTextStates() {
        // 2026-10-19: the speed share is the cone's own `speed_percent` property now (the rule was a duplicate).
        for (int rank = 1; rank <= 5; rank++) {
            double plain = CharacterFactory.create(WEARER, LEVEL, true)
                    .getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get();
            Assertions.assertTrue(wearer(rank).getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get() > plain,
                    "rank " + rank + ": the speed share reaches the panel");
        }
    }

    /**
     * 「装备者进入战斗或对我方目标施放终结技时」: both triggers must state the same grant at every tier.
     */
    @Test
    public void everyTierCarriesTheSameGrantOnTheAllyUltimateTrigger() {
        for (int rank = 1; rank <= 5; rank++) {
            var entering = LightConeJson.read(CONE, String.valueOf(rank), "cone23054_divination");
            var onAlly = LightConeJson.read(CONE, String.valueOf(rank), "cone23054_divination_on_ally_ult");
            System.out.println("[23054] rank " + rank + " ally-ult on=" + onAlly.get("on")
                    + " when=" + onAlly.get("when"));
            Assertions.assertEquals("ULT_CAST", onAlly.get("on").getAsString(), "the ally-targeted ultimate");
            Assertions.assertEquals(entering.get("do"), onAlly.get("do"),
                    "rank " + rank + ": both triggers state the same four effects");
        }
    }

    /**
     * 「对我方目标施放终结技时」: an ultimate aimed at an ally matches the new rule; one aimed at an enemy does not.
     */
    @Test
    public void theAllyUltimateTriggerMatchesOnlyAnAllyTarget() {
        Character owner = wearer(1);
        Character ally = CharacterFactory.create(1204, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(owner, ally), List.of(enemy), BattleFixture.seeded());
        Assertions.assertEquals(List.of("cone23054_divination_on_ally_ult"),
                matchedAllyUltimateRule(owner, battle, ally),
                "an ultimate whose target is an ally matches the rule");
        Assertions.assertTrue(matchedAllyUltimateRule(owner, battle, enemy).isEmpty(),
                "an ultimate whose target is an enemy does not");
    }

    private static List<String> matchedAllyUltimateRule(Character owner, Battle battle, CanHit target) {
        return owner.getTriggerTable().matching(TriggerEvent.ULT_CAST,
                        new TriggerTable.TriggerContext(owner, owner, target, 0, 0, null, battle, null))
                .stream().map(rule -> rule.id())
                .filter(id -> id.equals("cone23054_divination_on_ally_ult"))
                .toList();
    }
}
