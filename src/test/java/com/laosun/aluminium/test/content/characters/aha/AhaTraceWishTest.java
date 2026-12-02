package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 行迹 戏中人的异想国 (1511102): 「受到队友提供的治疗效果或护盾时，获得 1 点【愿力】，最多触发 3 次，施放终结技后
 * 重置可触发次数。」
 *
 * <p><b>Two sources, one budget.</b> The sentence names BOTH healing and shields, so it takes two rules - {@code HEALED} and
 * {@code SHIELD_GRANTED} - but they share ONE counter, so the cap is three in total rather than three each. The cap lives in a
 * declared counter ({@code char:1511/trace_wish_triggers}, {@code max: 3}) and the rule reads it BEFORE paying, which is what
 * makes the fourth trigger pay nothing.
 */
public class AhaTraceWishTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final int ALLY = 1001;
    private static final String WILL = "char:1511/will";
    private static final String TRIGGERS = "char:1511/trace_wish_triggers";

    /** A teammate's heal pays one will. */
    @Test
    public void aTeammatesHealPaysOneWill() {
        Run run = new Run();
        Assertions.assertEquals(0.0, run.will(), 1e-9, "precondition");

        run.healedByAlly();

        Assertions.assertEquals(1.0, run.will(), 1e-9, "「受到队友提供的治疗效果…获得 1 点愿力」");
    }

    /** A teammate's shield pays one will too - the sentence's other half. */
    @Test
    public void aTeammatesShieldPaysOneWill() {
        Run run = new Run();

        run.shieldedByAlly();

        Assertions.assertEquals(1.0, run.will(), 1e-9, "「…或护盾时…」");
    }

    /** 「最多触发 3 次」: the fourth and later triggers inside the same window pay nothing, across both sources. */
    @Test
    public void theBudgetIsThreeAcrossBothSources() {
        Run run = new Run();

        run.healedByAlly();
        run.shieldedByAlly();
        run.healedByAlly();
        Assertions.assertEquals(3.0, run.will(), 1e-9, "precondition: the budget is spent");

        run.shieldedByAlly();
        run.healedByAlly();

        Assertions.assertEquals(3.0, run.will(), 1e-9, "「最多触发 3 次」 - and it is ONE budget, not three per source");
    }

    /** 「施放终结技后重置可触发次数」: the counter is cleared, so the next heal pays again. */
    @Test
    public void theUltimateResetsTheBudget() {
        Run run = new Run();
        run.healedByAlly();
        run.shieldedByAlly();
        run.healedByAlly();
        Assertions.assertEquals(3.0, run.will(), 1e-9, "precondition: the budget is spent");

        run.castUltimate();
        Assertions.assertEquals(0.0, run.triggers(), 1e-9, "「施放终结技后重置可触发次数」: the counter is cleared");
        double afterTheUltimate = run.will();

        run.healedByAlly();

        Assertions.assertEquals(afterTheUltimate + 1.0, run.will(), 1e-9,
                "the reset makes the next heal pay again");
    }

    // ==================================================================

    private static final class Run {
        private final Character aha;
        private final Character ally;
        private final Enemy enemy;
        private final Battle battle;

        private Run() {
            aha = CharacterFactory.create(AHA, LEVEL);
            ally = CharacterFactory.create(ALLY, LEVEL);
            enemy = BattleFixture.monster();
            battle = new Battle(new ArrayList<>(List.of(aha, ally)),
                    new ArrayList<>(List.of(enemy)), BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
        }

        private void healedByAlly() {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.HEALED, ally, aha, 100, 0));
            battle.processRequests();
        }

        private void shieldedByAlly() {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.SHIELD_GRANTED, ally, aha, 100, 0));
            battle.processRequests();
        }

        private void castUltimate() {
            aha.getResources().gain(WILL, 8);
            battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, aha, WILL, 8));
            battle.processRequests();
            Assertions.assertTrue(battle.isUltraReady(aha), "precondition: the will gate is open");
            battle.castUltra(aha, new ArrayList<>(battle.enemies()));
            battle.processRequests();
        }

        private double will() {
            return aha.getResources().value(WILL);
        }

        private double triggers() {
            return aha.getResources().value(TRIGGERS);
        }
    }
}
