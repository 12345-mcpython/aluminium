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
 * 1505 Evanescia (绯英)'s energy accumulator: "累计获得 240 点能量时…单次获得能量时最多获得 240 点累计值" (when 240 energy has been accumulated in total... a single energy gain adds at most 240 to the accumulated value).
 *
 * <p>Two-sided on the same resource: a 300-energy gain adds only 240 (the per-conversion ceiling), a 100-energy gain adds all 100,
 * and two gains in a row accumulate -- which is what "累计" (accumulate) means.
 */
public class ElationAccumulatorTest {
    private static final int WEARER = 1505;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final String ACC = "char:1505/accumulated_energy";

    private Character elation;
    private Battle battle;

    private void build() {
        elation = CharacterFactory.create(WEARER, LEVEL);
        battle = new Battle(List.of(elation, CharacterFactory.create(ALLY, LEVEL)),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
    }

    private int gain(double energy) {
        int before = elation.getResources().value(ACC);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ENERGY_GAINED, elation, elation, 1, energy));
        return elation.getResources().value(ACC) - before;
    }

    /**
     * ⚠ Since the 240 threshold has a READER (the tally makes 狐狸老师 strike and is spent), the counter can no longer be
     * observed at 340: a 300-energy gain adds the capped 240, the strike spends those 240, and the 10 energy it refunds
     * lands back in the tally. The per-gain CEILING is pinned by the shipped-rule case below; this one pins the net.
     */
    @Test
    public void oneConversionIsCappedAtTwoFortyAndGainsAccumulate() {
        build();
        int big = gain(300);
        int small = gain(100);
        int first = elation.getResources().value(ACC);
        System.out.println("[acc] a 300-energy gain added " + big + " (240 added, 240 spent by the strike, 10 refunded)"
                + " ; a 100 one added " + small + " ; the counter now reads " + first);
        Assertions.assertEquals(10, big,
                "\"a single energy gain adds at most 240\" - and reaching 240 immediately pays it out, so the net is the 10 refunded");
        Assertions.assertEquals(100, small, "below the threshold a gain is taken whole");
        Assertions.assertEquals(110, first, "and the gains accumulate");
    }

    /**
     * The shipped rule, read off the compiled table (discipline 232).
     */
    @Test
    public void theShippedRuleCarriesTheCeiling() {
        build();
        var rules = elation.getTriggerTable().rulesFor(TriggerEvent.ENERGY_GAINED).stream()
                .filter(rule -> rule.id().endsWith("accumulator")).toList();
        Assertions.assertEquals(1, rules.size(), "the accumulator rule");
        var effect = rules.getFirst().effects().getFirst();
        System.out.println("[acc] spec " + rules.getFirst().id() + " resource=" + effect.getResource()
                + " amountCap=" + effect.getAmountCap() + " amountFromEvent=" + effect.getAmountFromEvent());
        Assertions.assertEquals(240.0, effect.getAmountCap(), 1e-9, "the per-conversion ceiling her text states");
        Assertions.assertEquals(ACC, effect.getResource(), "into the accumulator");
    }
}
