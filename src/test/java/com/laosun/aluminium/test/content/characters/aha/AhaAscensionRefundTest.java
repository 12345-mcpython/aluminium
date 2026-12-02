package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 被动 欢愉万相★无中生有: 「…笑点与【好活当赏】状态强化为爽点和【绝活共赏】状态。爽点会在阿哈时刻结束时，重新获得消耗
 * 爽点的 10%。」
 *
 * <p><b>What the ascension is, and is not.</b> The upgrade does NOT rename anything: the counter and the gift state keep their
 * identities, because the corpus reads them by name (1513's trace is 「持有【好活当赏】时…」, which would go silent under a
 * rename). What the ascension adds is a REFUND at the moment's close, and that needs the amount the close consumed - the pool is
 * already empty when the clause runs, so no counter can answer it.
 *
 * <p><b>The loop under test.</b> 1513 casts her Elation skill, the engine opens 「阿哈时刻」, and closing it pays every participant
 * 【好活当赏】 carrying the pool's count, then consumes the whole pool. Aha's file then refunds 10% of that consumption while
 * 【欢愉万相】 is up.
 */
public class AhaAscensionRefundTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final int SPARKLE = 1513;
    private static final String LAUGHS = "elation:punchline";
    private static final String MOMENT = "elation:aha_instant";
    private static final String ASCENDED = "char:1511/elation_all";

    /** The refund pays a tenth of what the moment consumed, back into the shared counter. */
    @Test
    public void theAscendedPartyGetsATenthOfTheMomentSpendBack() {
        Run run = new Run();
        run.ascend();
        run.giveLaughs(40);

        run.closeTheMoment();

        // The gift took the count BEFORE the pool was emptied - that ordering is what makes the gift worth 40, and it is
        // the same ordering that lets the refund pay a share of what was consumed.
        Assertions.assertEquals(40, run.sparkle.getBuffManager().stacksOf("elation:certified_banger"),
                "the gift carries the pool's count as it stood when the moment ended");
        Assertions.assertEquals(4, run.laughs(), "10% of the 40 the moment consumed comes back");
    }

    /** The control: without 【欢愉万相】 the same moment end refunds nothing. */
    @Test
    public void withoutTheAscensionThereIsNoRefund() {
        Run run = new Run();
        run.giveLaughs(40);

        run.closeTheMoment();
        run.processOnly();

        Assertions.assertEquals(0, run.laughs(), "no ascension, no refund");
    }

    /** The ascension is NOT a rename: the gift keeps its own identity and the counter is still 笑点. */
    @Test
    public void theAscensionDoesNotRenameTheCounterOrTheGift() {
        Run run = new Run();
        run.ascend();
        run.giveLaughs(10);

        run.closeTheMoment();

        // The pool holds exactly the refund (10% of 10) and nothing else: the counter that was spent IS the one that came
        // back, so no second identity appeared anywhere.
        Assertions.assertEquals(1, run.laughs(), "the same `elation:punchline` counter was spent and partly returned");
        Assertions.assertTrue(run.sparkle.getBuffManager().hasState("elation:certified_banger"),
                "and the participant was paid the same 【好活当赏】 state");
        Assertions.assertEquals(10, run.sparkle.getBuffManager().stacksOf("elation:certified_banger"),
                "carrying the ten laughs the moment had");
    }

    // ==================================================================

    private static final class Run {
        private final Character aha;
        private final Character sparkle;
        private final Battle battle;

        private Run() {
            aha = CharacterFactory.create(AHA, LEVEL);
            sparkle = CharacterFactory.create(SPARKLE, LEVEL);
            List<Enemy> foes = new ArrayList<>();
            foes.add(BattleFixture.monster());
            battle = new Battle(new ArrayList<>(List.of(aha, sparkle)), foes, BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
        }

        private void ascend() {
            aha.getBuffManager().addBuff(new StateBuff(ASCENDED, 3));
        }

        private void giveLaughs(int amount) {
            battle.partyResource(LAUGHS).gain(amount);
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.ResourceChanged.of(
                    com.laosun.aluminium.enums.TriggerEvent.RESOURCE_CHANGED, aha, LAUGHS, amount));
            battle.processRequests();
        }

        private void closeTheMoment() {
            battle.castImmediate(sparkle.getSkills().get(SkillType.ELATION_SKILL), sparkle,
                    new ArrayList<>(battle.enemies()));
            battle.processRequests();
            Assertions.assertTrue(sparkle.getBuffManager().hasState(MOMENT), "precondition: the moment opened");
            // An explicit removal is an end, and the engine closes the one moment for every participant.
            sparkle.getBuffManager().removeState(MOMENT);
            battle.processRequests();
        }

        private void processOnly() {
            battle.processRequests();
        }

        private int laughs() {
            return battle.partyResourceValue(LAUGHS);
        }
    }
}
