package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code ELATION_GIFT_GAINED}: 「…获得【好活当赏】时」 as an event a TEAMMATE's table can hear.
 *
 * <p><b>The gap this closes.</b> 1505 绯英's 行迹 瞰众乐 says 「当欢愉技的参演编号小于绯英的队友**获得**【好活当赏】时…」,
 * and the engine had no moment for it: {@code RESOURCE_CHANGED} is raised by the two resource ops, but the gift
 * handed out when an 「阿哈时刻」 closes is laid down as a STATE by {@code Battle.closeAhaMoment} and touches no
 * counter at all. A new event is the pure-increment answer - nothing shipped listened to it before, so no existing
 * rule's behaviour moves.
 *
 * <p><b>What this file pins.</b> All three entry points that hand the gift to a unit announce it - the moment's
 * close, a rule's {@code GAIN_RESOURCE}, and {@code CREDIT_LAUGH_POINTS} - and in each case:
 * <ul>
 *   <li>⭐ the announcement reaches a <b>teammate's</b> table (the sentence is about a teammate, so a gift that only
 *       the receiver's own rules could see would leave the clause unwritable);</li>
 *   <li>the {@code actor} is the unit that RECEIVED it, not the rule owner;</li>
 *   <li>the points ride in the event's {@code amount}, which is what 「将其中的 50%」 reads;</li>
 *   <li>a gain of no points, and a missing holder, announce nothing at all.</li>
 * </ul>
 */
public class ElationGiftGainedEventTest {
    private static final int HOLDER = 1101;
    private static final int OBSERVER = 1102;
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final String LAUGHS = "elation:punchline";
    private static final String GIFT = "elation:certified_banger";
    private static final String MOMENT = "elation:aha_instant";

    /** Entry point 1: the moment closes and hands the counted 笑点 to its participants. */
    @Test
    public void theMomentsCloseAnnouncesTheGiftForItsParticipants() {
        Character holder = CharacterFactory.create(HOLDER, LEVEL);
        Character observer = CharacterFactory.create(OBSERVER, LEVEL);
        Battle battle = BattleFixture.started(List.of(holder, observer), List.of(BattleFixture.dummy()),
                BattleFixture.seeded());
        battle.processRequests();
        observer.setTriggerTable(observerTable(20));
        Assertions.assertEquals(0, battle.partyResourceValue(LAUGHS), "precondition: nothing counted yet");
        battle.partyResource(LAUGHS).gain(20);
        holder.getBuffManager().addBuff(new StateBuff(MOMENT, 1));

        double before = observer.getCurrentEnergy();
        Assertions.assertTrue(battle.closeAhaMoment(holder), "precondition: a moment really closed");
        battle.processRequests();
        int seen = (int) Math.round(observer.getCurrentEnergy() - before);

        System.out.println("[gift-gained] close: observer saw " + seen + " probe(s); holder stacks="
                + holder.getBuffManager().stacksOf(GIFT));
        Assertions.assertEquals(20, holder.getBuffManager().stacksOf(GIFT),
                "precondition: the close really handed the holder 20 points");
        Assertions.assertEquals(2, seen,
                "a TEAMMATE's table saw it (actor != self), and the points were in the amount - and it did not also "
                        + "fire the \"my own gift\" probe");
    }

    /**
     * Entry point 2: a rule's {@code GAIN_RESOURCE} credits 【好活当赏】.
     *
     * <p>⚠ Why the payer here is 1505 with her OWN table swapped out. Her shipped 天赋 「绯英获得能量时，将同步获得等值的
     * 【好活当赏】」 has no {@code actor == self} gate, so it answers a TEAMMATE's energy gain too - and a probe that pays
     * energy would then buy her gifts, which announce the event, which pays energy again. Replacing her table with the
     * one payer rule keeps this judge about the entry point instead of about that rule.
     */
    @Test
    public void aRuleThatCreditsTheGiftAnnouncesIt() {
        Character holder = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, 0);
        Character observer = CharacterFactory.create(OBSERVER, LEVEL);
        Enemy foe = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(holder, observer), List.of(foe), BattleFixture.seeded());
        battle.processRequests();

        EffectSpec credit = TriggerSpecs.gainResource(GIFT, 20);
        TriggerSpecs.set(credit, "target", "self");
        TriggerSpec payer = TriggerSpecs.rule("ULT_CAST", List.of("actor == self"), credit);
        TriggerSpecs.set(payer, "id", "payer");
        holder.setTriggerTable(new TriggerTable(EVANESCIA, List.of(payer)));
        observer.setTriggerTable(observerTable(20));

        double before = observer.getCurrentEnergy();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, holder, foe, 0, 0));
        battle.processRequests();
        int seen = (int) Math.round(observer.getCurrentEnergy() - before);

        System.out.println("[gift-gained] GAIN_RESOURCE: observer saw " + seen + " probe(s); gifts="
                + holder.getResources().value(GIFT));
        Assertions.assertEquals(20, holder.getResources().value(GIFT),
                "precondition: the rule credited 20 【好活当赏】 to its own holder");
        Assertions.assertEquals(2, seen,
                "the CREDITED amount - not the pool the snapshot froze - is what the announcement carries");
    }

    /** Entry point 3: {@code CREDIT_LAUGH_POINTS} freezes a STATED count onto a unit. */
    @Test
    public void aStatedLaughCountIsAnnouncedToo() {
        Character holder = CharacterFactory.create(HOLDER, LEVEL);
        Character observer = CharacterFactory.create(OBSERVER, LEVEL);
        Enemy foe = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(holder, observer), List.of(foe), BattleFixture.seeded());
        battle.processRequests();

        EffectSpec credit = new EffectSpec();
        TriggerSpecs.set(credit, "op", "CREDIT_LAUGH_POINTS");
        TriggerSpecs.set(credit, "amount", 20.0);
        TriggerSpecs.set(credit, "turns", 1);
        TriggerSpecs.set(credit, "target", "self");
        TriggerSpec payer = TriggerSpecs.rule("ULT_CAST", List.of("actor == self"), credit);
        TriggerSpecs.set(payer, "id", "payer");
        holder.setTriggerTable(new TriggerTable(HOLDER, List.of(payer)));
        observer.setTriggerTable(observerTable(20));

        double before = observer.getCurrentEnergy();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, holder, foe, 0, 0));
        battle.processRequests();
        int seen = (int) Math.round(observer.getCurrentEnergy() - before);

        System.out.println("[gift-gained] CREDIT_LAUGH_POINTS: observer saw " + seen + " probe(s); frozen="
                + battle.laughSnapshotOf(holder));
        Assertions.assertEquals(20, battle.laughSnapshotOf(holder), "precondition: the stated count was frozen");
        Assertions.assertEquals(2, seen, "a stated count is still \"this unit received 【好活当赏】\"");
    }

    /** A gift of no points is not a gift, and a missing holder is not a unit. */
    @Test
    public void nothingIsAnnouncedForNoPointsOrNoHolder() {
        Character holder = CharacterFactory.create(HOLDER, LEVEL);
        Character observer = CharacterFactory.create(OBSERVER, LEVEL);
        Battle battle = BattleFixture.started(List.of(holder, observer), List.of(BattleFixture.dummy()),
                BattleFixture.seeded());
        battle.processRequests();
        observer.setTriggerTable(observerTable(7));

        double before = observer.getCurrentEnergy();
        battle.fireElationGiftGained(holder, 0);
        battle.fireElationGiftGained(null, 5);
        battle.processRequests();
        Assertions.assertEquals(0, (int) Math.round(observer.getCurrentEnergy() - before),
                "0 points and a null holder announce nothing - a rule must not hear a gift nobody received");

        battle.fireElationGiftGained(holder, 7);
        battle.processRequests();
        int seen = (int) Math.round(observer.getCurrentEnergy() - before);
        System.out.println("[gift-gained] control: " + seen + " probe(s) for 7 points");
        Assertions.assertEquals(2, seen,
                "control: the same call with real points does announce, so the silence above is the guard");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /**
     * The observer's three probes, each paying one FIXED energy point when it fires:
     * a teammate's gain, its own gain, and \"the points are what I expected\".
     */
    private static TriggerTable observerTable(int points) {
        return new TriggerTable(OBSERVER, List.of(
                probe("sees_a_teammates_gain", List.of("actor is_ally", "actor != self")),
                probe("sees_its_own_gain", List.of("actor == self")),
                probe("reads_the_points", List.of("event_amount == " + points))));
    }

    private static TriggerSpec probe(String id, List<String> when) {
        EffectSpec pay = TriggerSpecs.gainEnergy(1.0);
        TriggerSpecs.set(pay, "fixed", true);
        TriggerSpecs.set(pay, "target", "self");
        TriggerSpec spec = TriggerSpecs.rule("ELATION_GIFT_GAINED", when, pay);
        TriggerSpecs.set(spec, "id", id);
        return spec;
    }
}
