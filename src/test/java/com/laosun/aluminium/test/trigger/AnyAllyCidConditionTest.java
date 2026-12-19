package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code any_ally has_cid <cid>}: some living PARTY member is that character (reader: light cone 22009's
 * 「星神★阿哈在场时」).
 *
 * <p>The engine already had party questions for states ({@code any_ally has_state}) and path counts
 * ({@code allies_with_path:}), but no party question about a character id. A single unit's cid was askable through an
 * entity predicate; "somebody on our side is this character" was not.
 */
public class AnyAllyCidConditionTest {

    private static final int HERO = 1001;
    private static final int AHA = 1511;
    private static final int OTHER = 1002;

    @Test
    public void aPartyWithAhaMatchesTheQuestionAndOneWithoutDoesNot() {
        Assertions.assertEquals(List.of("positive"), matchedWithAlly(AHA), "any_ally has_cid 1511 finds Aha");
        Assertions.assertEquals(List.of("negated"), matchedWithAlly(OTHER),
                "without Aha on the field the positive rule is out and its negation matches");
    }

    @Test
    public void theOwnerCountsAsInTheParty() {
        Character aha = CharacterFactory.create(AHA, 80);
        Character other = CharacterFactory.create(OTHER, 80);
        Assertions.assertEquals(List.of("positive"), matched(aha, List.of(aha, other)),
                "阿哈 wearing the cone is 「在场」 too");
    }

    @Test
    public void theCidMustBeANumberAndTheSubjectMustBeAnyAlly() {
        IllegalArgumentException notANumber = Assertions.assertThrows(IllegalArgumentException.class,
                () -> table("any_ally has_cid nope"));
        System.out.println("[any_ally has_cid] not a number: " + notANumber.getMessage());
        Assertions.assertTrue(notANumber.getMessage().contains("not a character id"),
                "a non-numeric cid is refused while the table is built");

        IllegalArgumentException wrongSubject = Assertions.assertThrows(IllegalArgumentException.class,
                () -> table("self has_cid 1511"));
        System.out.println("[any_ally has_cid] wrong subject: " + wrongSubject.getMessage());
        Assertions.assertTrue(wrongSubject.getMessage().contains("PARTY question"),
                "has_cid is a party question, so another subject is refused");
    }

    // ==================================================================

    private static List<String> matchedWithAlly(int allyCid) {
        Character hero = CharacterFactory.create(HERO, 80);
        Character ally = CharacterFactory.create(allyCid, 80);
        return matched(hero, List.of(hero, ally));
    }

    private static List<String> matched(Character owner, List<Character> team) {
        Battle battle = BattleFixture.started(team, List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        TriggerTable table = new TriggerTable(owner.getCid(), List.of(
                TriggerSpecs.rule("BATTLE_START", List.of("any_ally has_cid 1511"), "positive",
                        TriggerSpecs.modifyAttr("ATTACK", 0.5, 1)),
                TriggerSpecs.rule("BATTLE_START", List.of("!any_ally has_cid 1511"), "negated",
                        TriggerSpecs.modifyAttr("CRIT_ATTACK", 0.5, 1))));
        return table.matching(TriggerEvent.BATTLE_START,
                        new TriggerTable.TriggerContext(owner, owner, battle.enemies().getFirst(), 0, 0, null, battle,
                                null))
                .stream().map(rule -> rule.source()).toList();
    }

    private TriggerTable table(String when) {
        return new TriggerTable(HERO, List.of(TriggerSpecs.rule("BATTLE_START", List.of(when),
                TriggerSpecs.modifyAttr("ATTACK", 0.5, 1))));
    }
}
