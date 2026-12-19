package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.buff.StateBuff;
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
 * The {@code other_ally_state_count:<STATE>} variable: how many living characters on our side other than the rule owner
 * hold a state. First reader: 1224 March 7th's technique, which counts teammates who released a technique.
 *
 * <p>The owner and the dead are excluded for the same reason: the state count is about the other, still-active team.
 * The spelling's empty-state refusal is asserted through the public table loader, because the parser itself is
 * package-private.
 */
public class OtherAllyStateCountTest {
    private static final int OWNER = 1001;
    private static final int ALLY_A = 1002;
    private static final int ALLY_B = 1003;
    private static final String TECHNIQUE = "sys:technique";
    private static final String CONDITION = "other_ally_state_count:" + TECHNIQUE;

    @Test
    public void theCountSeesOtherAlliesAndNotTheOwner() {
        Character owner = CharacterFactory.create(OWNER, 80);
        Character allyA = CharacterFactory.create(ALLY_A, 80);
        Character allyB = CharacterFactory.create(ALLY_B, 80);
        Battle battle = BattleFixture.started(List.of(owner, allyA, allyB),
                List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();

        Assertions.assertEquals(List.of(), matched(owner, battle, CONDITION + " >= 1"),
                "no teammate with the state yet");

        allyA.getBuffManager().addBuff(new StateBuff(TECHNIQUE, 1));
        Assertions.assertEquals(List.of("matched"), matched(owner, battle, CONDITION + " >= 1"),
                "one teammate in the state satisfies >= 1");

        owner.getBuffManager().addBuff(new StateBuff(TECHNIQUE, 1));
        Assertions.assertEquals(List.of(), matched(owner, battle, CONDITION + " >= 2"),
                "the owner's own state is not a teammate's");

        allyB.getBuffManager().addBuff(new StateBuff(TECHNIQUE, 1));
        Assertions.assertEquals(List.of("matched"), matched(owner, battle, CONDITION + " >= 2"),
                "two teammates in the state satisfy >= 2, with the owner still excluded");
    }

    @Test
    public void aDeadAllyWithTheStateDoesNotCount() {
        Character owner = CharacterFactory.create(OWNER, 80);
        Character allyA = CharacterFactory.create(ALLY_A, 80);
        Character allyB = CharacterFactory.create(ALLY_B, 80);
        Battle battle = BattleFixture.started(List.of(owner, allyA, allyB),
                List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        allyA.getBuffManager().addBuff(new StateBuff(TECHNIQUE, 1));
        allyB.getBuffManager().addBuff(new StateBuff(TECHNIQUE, 1));
        allyB.perish();

        Assertions.assertEquals(List.of(), matched(owner, battle, CONDITION + " >= 2"),
                "「队友」 means a living teammate; a corpse in the state is not counted");
        Assertions.assertEquals(List.of("matched"), matched(owner, battle, CONDITION + " >= 1"),
                "the living teammate still counts");
    }

    @Test
    public void theCountParticipatesInArithmetic() {
        Character owner = CharacterFactory.create(OWNER, 80);
        Character allyA = CharacterFactory.create(ALLY_A, 80);
        Battle battle = BattleFixture.started(List.of(owner, allyA),
                List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        allyA.getBuffManager().addBuff(new StateBuff(TECHNIQUE, 1));

        Assertions.assertEquals(List.of("matched"),
                matched(owner, battle, CONDITION + " + allies_with_path:erudition >= 1"),
                "the count can be one term of an arithmetic comparison");
    }

    @Test
    public void theSpellingRefusesAnEmptyStateName() {
        IllegalArgumentException thrown = Assertions.assertThrows(IllegalArgumentException.class,
                () -> table("other_ally_state_count: >= 1"),
                "a count with no state after it can never match and is refused while the table is built");
        Assertions.assertTrue(thrown.getMessage().contains("other_ally_state_count"),
                "the message must name the spelling: " + thrown.getMessage());
    }

    private static List<String> matched(Character owner, Battle battle, String condition) {
        TriggerTable table = new TriggerTable(OWNER, List.of(TriggerSpecs.rule("TURN_START", List.of(condition),
                "matched", TriggerSpecs.modifyAttr("ATTACK", 0.5, 1))));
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
