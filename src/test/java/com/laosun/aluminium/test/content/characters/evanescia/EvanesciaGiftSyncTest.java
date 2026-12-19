package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1505 绯英 天赋: 「绯英获得【好活当赏】时，将同步获得等值的能量」 — the REVERSE half of the sync, and the two in-flight
 * marks that keep it from ringing with the forward half.
 *
 * <p><b>Why it was registered as blocked.</b> The old `_gaps` said the two halves form a cycle (energy → gifts → energy)
 * and that the engine has no "this gift came from the energy sync" source mark. The mark is a <b>state</b>, not a new
 * engine capability: each half puts an {@code internal:1505/…_in_flight} buff on herself before it pays and takes it off
 * after, and the other half refuses to fire while it is there (1205 刃's `internal:1205/followup_energy` does the same
 * thing for a different reason).
 *
 * <p><b>What is pinned.</b> The shipped rule's own spelling, that a real gain of 【好活当赏】 pays the same amount of
 * energy, that the two halves do not chain (the technique's 20 gifts buy 20 energy, not 40), and that a SPEND is not a
 * gain - `RESOURCE_CHANGED` is raised by both ops, so the direction has to be asked.
 */
public class EvanesciaGiftSyncTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final String GIFT = "elation:certified_banger";
    private static final String RULE = "p1505_gift_syncs_back_into_energy";

    /**
     * The shipped rule, read off the compiled table: the event, the direction gate, the source mark and the amount.
     */
    @Test
    public void theShippedRuleStatesTheDirectionTheMarkAndTheAmount() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        var rules = evanescia.getTriggerTable().rulesFor(TriggerEvent.RESOURCE_CHANGED).stream()
                .filter(rule -> RULE.equals(rule.id())).toList();
        Assertions.assertEquals(1, rules.size(),
                "the reverse sync is ONE rule on RESOURCE_CHANGED");
        List<EffectSpec> effects = rules.getFirst().effects();
        EffectSpec pay = effects.stream()
                .filter(effect -> "GAIN_ENERGY".equals(effect.getOp())).findFirst().orElseThrow();
        System.out.println("[1505-gift-sync] spec " + rules.getFirst().id() + " amountFromEvent="
                + pay.getAmountFromEvent() + " first=" + effects.getFirst().getBuff()
                + " last=" + effects.getLast().getBuff());
        Assertions.assertEquals(Boolean.TRUE, pay.getAmountFromEvent(),
                "「等值的能量」 - the amount is the event's own magnitude, not a literal");
        Assertions.assertEquals("internal:1505/gift_sync_in_flight", effects.getFirst().getBuff(),
                "the reverse sync marks itself in flight before it pays");
        Assertions.assertEquals("internal:1505/gift_sync_in_flight", effects.getLast().getBuff(),
                "and takes the mark off after");
    }

    /**
     * A real gain of 【好活当赏】 - the technique's 20 at battle start, paid by a `GAIN_RESOURCE` op and therefore
     * announced - buys the same amount of energy, and the forward half does NOT answer it (the gifts stay 20).
     *
     * <p>⚠ The technique's clause carries `self has_state sys:technique`, so the release must be declared BEFORE the
     * battle starts.
     */
    @Test
    public void gainingTheGiftBuysTheSameEnergyAndDoesNotChain() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy foe = BattleFixture.monster();
        Battle battle = BattleFixture.battle(List.of(evanescia), List.of(foe));
        battle.markTechniqueUsed(evanescia);
        double energyBefore = evanescia.getCurrentEnergy();

        battle.startBattle();
        battle.processRequests();

        int gifts = evanescia.getResources().value(GIFT);
        double gained = evanescia.getCurrentEnergy() - energyBefore;
        System.out.println("[1505-gift-sync] technique gifts=" + gifts + " energy " + energyBefore + " -> "
                + evanescia.getCurrentEnergy());
        Assertions.assertEquals(20, gifts, "precondition: the technique grants 20 【好活当赏】 at battle start");
        Assertions.assertEquals(20, Math.round(gained), 1e-9,
                "「将同步获得等值的能量」 - 20 gifts buy 20 energy");
        Assertions.assertEquals(20, gifts,
                "and the forward half does not answer it: the gifts are still 20, not 40 (no cycle)");
    }

    /**
     * The direction gate: `RESOURCE_CHANGED` is raised by `SPEND_RESOURCE` as well, and a spend is not a gain - so the
     * same event carrying a NEGATIVE delta must pay nothing.
     */
    @Test
    public void spendingTheGiftBuysNoEnergy() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy foe = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(foe), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        double energyBefore = evanescia.getCurrentEnergy();

        battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, evanescia, GIFT, -10));
        battle.processRequests();

        Assertions.assertEquals(0, Math.round(evanescia.getCurrentEnergy() - energyBefore), 1e-9,
                "「获得【好活当赏】时」 - a spend is not a gain, so nothing is paid");
    }

    /**
     * The positive control on the SAME hand-fired event, so the assertion above cannot pass because the rule never
     * fires at all: the identical payload carrying +10 pays 10.
     */
    @Test
    public void theSameEventCarryingAGainPaysIt() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy foe = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(foe), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        double energyBefore = evanescia.getCurrentEnergy();

        battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, evanescia, GIFT, 10));
        battle.processRequests();

        System.out.println("[1505-gift-sync] a hand-fired +10 gift delta bought "
                + (evanescia.getCurrentEnergy() - energyBefore) + " energy");
        Assertions.assertEquals(10, Math.round(evanescia.getCurrentEnergy() - energyBefore), 1e-9,
                "the same event carrying a gain pays it - so the spend case above really is the direction gate");
    }
}