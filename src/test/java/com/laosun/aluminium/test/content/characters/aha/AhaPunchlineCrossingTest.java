package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 天赋 与祂共演，奇迹新篇: 「我方笑点首次达到 40 点后，星神★阿哈将立即获得 1 点【愿力】，随后使我方全体暴击伤害提高 40%，
 * 持续 3 回合，阿哈回合结束后可再次触发。」
 *
 * <p><b>Why the trigger is a crossing and not a threshold.</b> 「首次达到」 means "was below 40, is not any more". A bare
 * {@code party_resource:笑点 >= 40} fires again on <b>every</b> later gain, which is a wrong number with no symptom - the
 * same reason {@code self_resource_before:} exists (1513's 10/20/30 tiers). This is its party-side twin, added with the rule.
 *
 * <p><b>What it means for 「可再次触发」.</b> Each new crossing pays once: 40 → 80 → 120. The clause does not say the SAME 40
 * point may pay twice, so that is not modelled - recorded in the rule's {@code _note}.
 */
public class AhaPunchlineCrossingTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final String PUNCHLINE = "elation:punchline";
    private static final String WILL = "char:1511/will";

    /** Crossing 40 pays 1 will and raises the party's CRIT DMG by 40% for 3 turns. */
    @Test
    public void crossingFortyPaysOnce() {
        Run run = new Run();
        double critBefore = run.critDamage();
        run.gainPunchline(39);
        Assertions.assertEquals(0.0, run.will(), 1e-9, "precondition: 39 is still below the sentence's 40");

        run.gainPunchline(1);

        Assertions.assertEquals(1.0, run.will(), 1e-9, "「立即获得 1 点愿力」");
        Assertions.assertEquals(critBefore + 0.4, run.critDamage(), 1e-9, "「我方全体暴击伤害提高 40%」");
    }

    /** A second gain INSIDE the same crossing range pays nothing: the crossing already happened. */
    @Test
    public void stayingAboveFortyPaysNothingMore() {
        Run run = new Run();
        run.gainPunchline(40);
        Assertions.assertEquals(1.0, run.will(), 1e-9, "precondition: the first crossing paid");

        run.gainPunchline(10);

        Assertions.assertEquals(1.0, run.will(), 1e-9, "50 is not a new crossing of 40");
    }

    /** 「阿哈回合结束后可再次触发」: after Aha's own turn ends - and while the counter is still high - it pays again. */
    @Test
    public void ahaOwnTurnEndPaysAgain() {
        Run run = new Run();
        run.gainPunchline(40);
        Assertions.assertEquals(1.0, run.will(), 1e-9, "precondition: the crossing paid once");

        run.endAhaTurn();

        Assertions.assertEquals(2.0, run.will(), 1e-9, "「阿哈回合结束后可再次触发」");
    }

    /** The re-arm is Aha's own turn: somebody else's turn end pays nothing. */
    @Test
    public void anotherUnitsTurnEndPaysNothing() {
        Run run = new Run();
        run.gainPunchline(40);
        Assertions.assertEquals(1.0, run.will(), 1e-9, "precondition: the crossing paid once");

        run.endTurnOf(run.ally);

        Assertions.assertEquals(1.0, run.will(), 1e-9, "the clause names 阿哈's turn, not every turn");
    }

    // ==================================================================

    private static final class Run {
        private final Character aha;
        private final Character ally;
        private final Battle battle;

        private Run() {
            aha = CharacterFactory.create(AHA, LEVEL);
            ally = CharacterFactory.create(1001, LEVEL);
            battle = new Battle(new ArrayList<>(List.of(aha, ally)),
                    new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
        }

        /** The party counter moves and the change is announced - the only event the crossing can be read on. */
        private void gainPunchline(int amount) {
            battle.partyResource(PUNCHLINE).gain(amount);
            battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, aha, PUNCHLINE, amount));
            battle.processRequests();
        }

        private void endAhaTurn() {
            endTurnOf(aha);
        }

        private void endTurnOf(Character unit) {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, unit, unit, 0, 0));
            battle.processRequests();
        }

        private double will() {
            return aha.getResources().value(WILL);
        }

        private double critDamage() {
            return ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        }
    }
}
