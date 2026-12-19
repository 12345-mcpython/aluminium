package com.laosun.aluminium.test.engine;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * "单次通过此方式计算的[好活当赏]不超过 100 点": a single conversion of 150 energy mirrors only
 * 100, while 60 mirrors all 60.
 *
 * <p>The energy is delivered as the EVENT's own magnitude through `fireTriggers`, which is exactly the quantity the mirror rule reads --
 * the real crediting path was already exercised by EvanesciaEnergySyncTest, and this test is about the ceiling.
 */
public class ElationAmountCapTest {
    private static final int WEARER = 1505;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final String GIFTS = "elation:certified_banger";

    private int mirrored(double energy) {
        Character elation = CharacterFactory.create(WEARER, LEVEL);
        Battle battle = BattleFixture.started(List.of(elation, CharacterFactory.create(ALLY, LEVEL)),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        int before = elation.getResources().value(GIFTS);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ENERGY_GAINED, elation, elation, 1, energy));
        return elation.getResources().value(GIFTS) - before;
    }

    @Test
    public void oneConversionIsCappedAtAHundred() {
        int big = mirrored(150);
        int small = mirrored(60);
        System.out.println("[cap] a 150-energy conversion mirrored " + big + " and a 60-energy one mirrored " + small);
        Assertions.assertEquals(100, big, "at most 100 points in a single gain (单次不超过 100 点)");
        Assertions.assertEquals(60, small, "a conversion below the ceiling is untouched (false case)");
    }

    /**
     * The shipped ceiling, read off the compiled rule (discipline 232).
     */
    @Test
    public void theShippedRuleCarriesTheCeiling() {
        Character elation = CharacterFactory.create(WEARER, LEVEL);
        var rules = elation.getTriggerTable().rulesFor(TriggerEvent.ENERGY_GAINED).stream()
                .filter(rule -> rule.id().endsWith("energy_sync")).toList();
        Assertions.assertEquals(1, rules.size(), "the mirror rule");
        // ⚠ The rule opens with the in-flight marker (the reverse sync needs a source mark), so the mirror is no longer
        // `getFirst()`: pick it by op.
        var effect = rules.getFirst().effects().stream()
                .filter(candidate -> "GAIN_RESOURCE".equals(candidate.getOp())).findFirst().orElseThrow();
        System.out.println("[cap] spec " + rules.getFirst().id() + " amountCap=" + effect.getAmountCap()
                + " amountFromEvent=" + effect.getAmountFromEvent());
        Assertions.assertEquals(100.0, effect.getAmountCap(), 1e-9, "the ceiling her text states");
        Assertions.assertEquals(Boolean.TRUE, effect.getAmountFromEvent(), "on the mirrored magnitude");
    }
}
