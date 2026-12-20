package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1505 绯英 天赋: 「**绯英**获得能量时，将同步获得等值的【好活当赏】」 and 「累计获得 240 点能量时…」 - the SUBJECT.
 *
 * <p><b>The bug this pins.</b> {@code ENERGY_GAINED} is delivered to every ally's table with {@code actor} = the unit
 * whose bar actually moved ({@code Battle.onEnergyCredited} → {@code fireForAlly}). Both rules stated no subject at all,
 * so a TEAMMATE's energy bought her 【好活当赏】 and filled her 240 tally - measured while writing the 参演编号 judge,
 * where a probe paying one point of energy to an ally rang the two rules against each other until the recursion guard
 * tripped.
 *
 * <p><b>What is pinned.</b> The shipped spelling; that her OWN gain still pays; and ⭐ the negative half - the same
 * event raised for a teammate pays nothing, which is the whole of the fix.
 */
public class EvanesciaEnergySubjectTest {
    private static final int EVANESCIA = 1505;
    private static final int ALLY = 1101;
    private static final int LEVEL = 80;
    private static final String GIFT = "elation:certified_banger";
    private static final String TALLY = "char:1505/accumulated_energy";
    private static final String SYNC = "p1505_energy_sync";
    private static final String ACCUMULATOR = "p1505_energy_accumulator";

    @Test
    public void bothRulesNameHerselfAsTheOneWhoGained() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        List<String> sync = conditionsOf(evanescia, SYNC);
        List<String> accumulator = conditionsOf(evanescia, ACCUMULATOR);
        System.out.println("[1505-energy-subject] sync=" + sync + " accumulator=" + accumulator);
        Assertions.assertTrue(sync.contains("actor == self"), "「绯英获得能量时」 names its subject");
        Assertions.assertTrue(accumulator.contains("actor == self"), "「累计获得 240 点能量」 names its subject");
    }

    @Test
    public void herOwnEnergyStillBuysGiftsAndFillsTheTally() {
        Battle battle = startedBattle();
        Character evanescia = battle.characters().getFirst();
        int giftsBefore = evanescia.getResources().value(GIFT);
        int tallyBefore = evanescia.getResources().value(TALLY);

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ENERGY_GAINED, evanescia, battle.enemies().getFirst(),
                1, 30));
        battle.processRequests();

        int gifts = evanescia.getResources().value(GIFT) - giftsBefore;
        int tally = evanescia.getResources().value(TALLY) - tallyBefore;
        System.out.println("[1505-energy-subject] her own +30: gifts +" + gifts + ", tally +" + tally);
        Assertions.assertEquals(30, gifts, "「将同步获得等值的【好活当赏】」 - 30 energy buys 30 gifts");
        Assertions.assertEquals(30, tally, "and the tally counts the same 30 (measured; the cap is 240)");
    }

    /**
     * ⭐ The half that is the fix: the SAME event raised for a teammate pays her nothing at all.
     */
    @Test
    public void aTeammatesEnergyBuysNothing() {
        Battle battle = startedBattle();
        Character evanescia = battle.characters().getFirst();
        Character ally = battle.characters().get(1);
        int giftsBefore = evanescia.getResources().value(GIFT);
        int tallyBefore = evanescia.getResources().value(TALLY);

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ENERGY_GAINED, ally, battle.enemies().getFirst(), 1, 30));
        battle.processRequests();

        int gifts = evanescia.getResources().value(GIFT) - giftsBefore;
        int tally = evanescia.getResources().value(TALLY) - tallyBefore;
        System.out.println("[1505-energy-subject] teammate +30: gifts +" + gifts + ", tally +" + tally);
        Assertions.assertEquals(0, gifts, "a teammate's energy is not HER energy");
        Assertions.assertEquals(0, tally, "and it does not fill her 240 tally either");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private static Battle startedBattle() {
        Battle battle = BattleFixture.started(
                List.of(CharacterFactory.create(EVANESCIA, LEVEL), CharacterFactory.create(ALLY, LEVEL)),
                List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        return battle;
    }

    private static List<String> conditionsOf(Character evanescia, String ruleId) {
        return evanescia.getTriggerTable().rulesFor(TriggerEvent.ENERGY_GAINED).stream()
                .filter(rule -> ruleId.equals(rule.id())).findFirst().orElseThrow()
                .conditions().stream().map(TriggerTable.Condition::source).toList();
    }
}
