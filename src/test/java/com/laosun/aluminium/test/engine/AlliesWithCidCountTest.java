package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The parameterised variable {@code allies_with_cid:<cid>(,<cid>)*}: how many characters on our side carry one of
 * those ids, plus its use in an arithmetic comparison whose other side is a numeric literal.
 *
 * <p>Reader: 1415 Cyrene's trace 岁月的旅人, which counts the Remembrance Path plus the Golden Heirs who are not on
 * that Path and compares the sum with the 1/2/3 tiers. The Path half is the existing
 * {@code allies_with_path:} variable; the Golden Heir roster is the one thing the engine could not count.
 */
public class AlliesWithCidCountTest {
    private static final int OWNER = 1001;      // Preservation
    private static final int HUNT = 1002;       // Hunt
    private static final int ERUDITION = 1003;  // Erudition

    @Test
    public void theCountAndItsArithmeticWithAPathUseTheParty() {
        Assertions.assertEquals(List.of("matched"),
                matched(List.of(ERUDITION), "allies_with_cid:1001,1003 >= 2"),
                "owner 1001 and Himeko 1003 fill the roster");
        Assertions.assertEquals(List.of(),
                matched(List.of(HUNT), "allies_with_cid:1001,1003 >= 2"),
                "Hunt Dan Heng is not in the roster");

        Assertions.assertEquals(List.of("matched"),
                matched(List.of(ERUDITION),
                        "allies_with_path:erudition + allies_with_cid:1001 >= 2"),
                "one Erudition teammate plus the owner's cid makes the sum 2");
        Assertions.assertEquals(List.of(),
                matched(List.of(HUNT),
                        "allies_with_path:erudition + allies_with_cid:1001 >= 2"),
                "with no Erudition teammate the sum stays at 1");
        Assertions.assertEquals(List.of("matched"),
                matched(List.of(ERUDITION),
                        "2 <= allies_with_path:erudition + allies_with_cid:1001"),
                "the same arithmetic reads correctly with the literal written first");
    }

    @Test
    public void theCidRosterIsValidatedAtLoad() {
        IllegalArgumentException empty = Assertions.assertThrows(IllegalArgumentException.class,
                () -> table("allies_with_cid: >= 1"));
        System.out.println("[allies_with_cid] empty roster: " + empty.getMessage());
        Assertions.assertTrue(empty.getMessage().contains("no character ids"),
                "a roster with no cid is refused while the table is built");

        IllegalArgumentException notANumber = Assertions.assertThrows(IllegalArgumentException.class,
                () -> table("allies_with_cid:1001,nope >= 1"));
        System.out.println("[allies_with_cid] non-numeric roster: " + notANumber.getMessage());
        Assertions.assertTrue(notANumber.getMessage().contains("not a character id"),
                "a non-numeric roster piece is refused while the table is built");
    }

    // ==================================================================

    private static List<String> matched(List<Integer> extraCids, String condition) {
        Character owner = CharacterFactory.create(OWNER, 80);
        List<Character> team = new ArrayList<>();
        team.add(owner);
        for (int cid : extraCids) {
            team.add(CharacterFactory.create(cid, 80));
        }
        Battle battle = BattleFixture.started(team, List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        TriggerTable table = new TriggerTable(OWNER, List.of(
                TriggerSpecs.rule("TURN_START", List.of(condition), "matched",
                        TriggerSpecs.modifyAttr("ATTACK", 0.5, 1))));
        return table.matching(TriggerEvent.TURN_START,
                        new TriggerTable.TriggerContext(owner, owner, battle.enemies().getFirst(), 0, 0, null, battle,
                                null))
                .stream().map(rule -> rule.source()).toList();
    }

    private static TriggerTable table(String condition) {
        return new TriggerTable(OWNER, List.of(TriggerSpecs.rule("TURN_START", List.of(condition),
                TriggerSpecs.modifyAttr("ATTACK", 0.5, 1))));
    }
}
