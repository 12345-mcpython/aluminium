package com.laosun.aluminium.test.content.characters.evanescia;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 1505 绯英 行迹 瞰众乐 第三句: 「当欢愉技的参演编号小于绯英的队友获得【好活当赏】时，绯英会将其中的 50% 变成自身的
 * 【好活当赏】」, and 星魂 2's 50% half that rides on it.
 *
 * <p><b>What was missing, and what closed it.</b> Two engine gaps: there was no number to compare (the 参演编号 is
 * printed beside each Elation skill in the corpus, and is now declared in the character file header), and no event a
 * teammate's table could hear. Both are in place - {@code PerformanceOrderTest} and {@code ElationGiftGainedEventTest}
 * pin the engine halves; this file pins the shipped rule.
 *
 * <p><b>What is pinned.</b> The rule's own spelling; that the numbers really come from the files; the positive case
 * (真珠 104 → she gains half); and ⭐ three NEGATIVES that are each a different way the sentence could be mis-read:
 * a teammate with a BIGGER number pays nothing (银狼LV.999 999), her OWN gift pays nothing (strictly smaller - and
 * without that the rule would ring on itself), and the second Eidolon adds half of what the TRACE paid, not half of
 * the teammate's gift.
 */
public class EvanesciaPerformanceOrderTest {
    private static final int EVANESCIA = 1505;
    private static final int PEARL = 1503;          // 真珠, 参演编号 104
    private static final int SILVER_WOLF = 1506;    // 银狼LV.999, 参演编号 999
    private static final int AHA = 1511;            // 阿哈: 「无视参演编号」, declares none
    private static final int LEVEL = 80;
    private static final int POOL = 20;
    private static final String GIFT = "elation:certified_banger";
    private static final String LAUGHS = "elation:punchline";
    private static final String MOMENT = "elation:aha_instant";
    private static final String RULE = "trace_kanzhongle_a_smaller_number_pays_her_half";
    private static final Path FILE = Path.of("src", "main", "resources", "game", "characters", "1505.json");

    /** The shipped rule, read off the compiled table: the event, the two-unit comparison and both shares. */
    @Test
    public void theShippedRuleStatesTheEventTheComparisonAndBothShares() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        var rules = evanescia.getTriggerTable().rulesFor(TriggerEvent.ELATION_GIFT_GAINED).stream()
                .filter(rule -> RULE.equals(rule.id())).toList();
        Assertions.assertEquals(1, rules.size(), "the clause is ONE rule on ELATION_GIFT_GAINED");

        TriggerTable.CompiledRule rule = rules.getFirst();
        System.out.println("[1505-order] " + rule.id() + " conditions=" + rule.conditions().size()
                + " effects=" + rule.effects().size());
        Assertions.assertEquals(1, rule.conditions().size(),
                "ONE condition - the two-unit comparison. (Its exact spelling is pinned from the file by "
                        + "theShippedFileSpellsTheComparison: the compiled condition renders the right-hand VARIABLE "
                        + "as its literal slot, so its source() text cannot be compared against the prose.)");
        Assertions.assertEquals(0, rule.minEidolon(), "the trace itself is not gated on an Eidolon");

        List<EffectSpec> effects = rule.effects();
        Assertions.assertEquals(2, effects.size(), "the trace's 50% and Eidolon 2's extra 50%");
        EffectSpec trace = effects.getFirst();
        Assertions.assertEquals("GAIN_RESOURCE", trace.getOp());
        Assertions.assertEquals(GIFT, trace.getResource(), "it becomes HER OWN 【好活当赏】");
        Assertions.assertEquals("self", trace.getTarget());
        Assertions.assertEquals(Boolean.TRUE, trace.getAmountFromEvent(),
                "「其中的 50%」 - the share is of the points the teammate received");
        Assertions.assertEquals(0.5, trace.getAmountPercent(), 1e-9);

        EffectSpec eidolon = effects.getLast();
        Assertions.assertEquals("GAIN_RESOURCE", eidolon.getOp());
        Assertions.assertEquals(Boolean.TRUE, eidolon.getAmountFromPrevious(),
                "「额外获得等同于本次获得的 50%」 - of what the trace just credited, not of the teammate's gift");
        Assertions.assertEquals(0.5, eidolon.getAmountPercent(), 1e-9);
        Assertions.assertEquals(2, eidolon.getMinEidolon(),
                "the Eidolon half is gated on the EFFECT, so the trace keeps paying at E0/E1");
    }

    /**
     * The file's own spelling of the comparison - read from the JSON rather than from the compiled condition, because
     * the compiled one prints the right-hand variable as its literal slot.
     */
    @Test
    public void theShippedFileSpellsTheComparison() throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject shipped = null;
        for (JsonElement element : root.getAsJsonArray("rules")) {
            JsonObject candidate = element.getAsJsonObject();
            if (candidate.has("id") && RULE.equals(candidate.get("id").getAsString())) {
                shipped = candidate;
            }
        }
        Assertions.assertNotNull(shipped, "the rule is in the file under its own id");
        List<String> when = new ArrayList<>();
        for (JsonElement element : shipped.getAsJsonArray("when")) {
            when.add(element.getAsString());
        }
        System.out.println("[1505-order] file when=" + when);
        Assertions.assertEquals(List.of("actor_performance_order < self_performance_order"), when,
                "the actor's number against the owner's, strictly smaller - no \"actor != self\" is needed, because a "
                        + "unit's own number is not smaller than itself");

        // And the compiled condition says the same thing: a two-variable comparison used to render its right-hand side
        // as the literal slot (「actor_performance_order < 0.0」), which read as a comparison no file wrote.
        List<String> compiled = CharacterFactory.create(EVANESCIA, LEVEL).getTriggerTable()
                .rulesFor(TriggerEvent.ELATION_GIFT_GAINED).stream()
                .filter(rule -> RULE.equals(rule.id())).findFirst().orElseThrow()
                .conditions().stream().map(TriggerTable.Condition::source).toList();
        Assertions.assertEquals(when, compiled, "the compiled condition renders the file's own text");
    }

    /** The numbers are the corpus's, read off the units the engine actually builds. */
    @Test
    public void theNumbersComeFromTheCharacterFiles() {
        Assertions.assertEquals(146, CharacterFactory.create(EVANESCIA, LEVEL).getPerformanceOrder(), "绯英 146");
        Assertions.assertEquals(104, CharacterFactory.create(PEARL, LEVEL).getPerformanceOrder(), "真珠 104");
        Assertions.assertEquals(999, CharacterFactory.create(SILVER_WOLF, LEVEL).getPerformanceOrder(),
                "银狼LV.999 999");
        Assertions.assertEquals(0, CharacterFactory.create(AHA, LEVEL).getPerformanceOrder(),
                "1511 阿哈 「无视参演编号，始终在阿哈时刻最后施放」 declares none, so it reads as NaN and the clause "
                        + "fails rather than putting him first");
    }

    /** 真珠 (104 < 146) receives 20 points as an 「阿哈时刻」 closes ⇒ 绯英 gains 10. */
    @Test
    public void aTeammateWithASmallerNumberPaysHerHalf() {
        int gained = herGain(0, PEARL, POOL);
        Assertions.assertEquals(POOL / 2, gained, "「将其中的 50% 变成自身的【好活当赏】」 - 20 points pay her 10");
    }

    /** ⭐ 银狼LV.999 (999 > 146): the same gift pays nothing. */
    @Test
    public void aTeammateWithABiggerNumberPaysNothing() {
        int gained = herGain(0, SILVER_WOLF, POOL);
        Assertions.assertEquals(0, gained, "999 is not smaller than 146, so the clause does not hold");
    }

    /** ⭐ Her OWN gift (146 = 146) pays nothing - which is what keeps the rule from ringing on itself. */
    @Test
    public void herOwnGiftPaysNothing() {
        int gained = herGain(0, EVANESCIA, POOL);
        Assertions.assertEquals(0, gained, "strictly smaller: her own number is not before her own number");
    }

    /** ⭐ 星魂 2: another 50% of what the trace credited (10), i.e. 15 in all - not 50% of the teammate's 20. */
    @Test
    public void theSecondEidolonAddsAnotherHalfOfWhatTheTracePaid() {
        Assertions.assertEquals(POOL / 2 + POOL / 4, herGain(2, PEARL, POOL),
                "「额外获得等同于本次获得的 50%」 - 10 + 5");
        Assertions.assertEquals(POOL / 2, herGain(1, PEARL, POOL),
                "and E1 is unchanged: the gate is on the second effect only");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /**
     * How much 【好活当赏】 绯英's own counter gains when {@code receiverCid} is handed {@code pool} points by a real
     * 「阿哈时刻」 close.
     *
     * @param eidolon     绯英's active Eidolon rank
     * @param receiverCid who receives the gift (1505 = she receives it herself)
     * @param pool        the 笑点 the moment counts
     * @return the delta of her own counter
     */
    private static int herGain(int eidolon, int receiverCid, int pool) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, eidolon);
        boolean herself = receiverCid == EVANESCIA;
        Character receiver = herself ? evanescia
                : CharacterFactory.create(receiverCid, LEVEL, false, null, null, 0);
        List<Character> party = herself ? List.of(evanescia) : List.of(evanescia, receiver);
        Battle battle = BattleFixture.started(party, List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();

        int have = battle.partyResourceValue(LAUGHS);
        if (have < pool) {
            battle.partyResource(LAUGHS).gain(pool - have);
        }
        Assertions.assertEquals(pool, battle.partyResourceValue(LAUGHS),
                "precondition: the moment counts exactly " + pool + " 笑点");

        receiver.getBuffManager().addBuff(new StateBuff(MOMENT, 1));
        int before = evanescia.getResources().value(GIFT);
        Assertions.assertTrue(battle.closeAhaMoment(receiver), "precondition: a moment really closed");
        battle.processRequests();
        int after = evanescia.getResources().value(GIFT);

        Assertions.assertEquals(pool, receiver.getBuffManager().stacksOf(GIFT),
                "precondition: the receiver really was handed the gift, so the event did fire");
        System.out.println("[1505-order] receiver=" + receiverCid + " E" + eidolon + " pool=" + pool
                + " hers " + before + " -> " + after);
        return after - before;
    }
}
