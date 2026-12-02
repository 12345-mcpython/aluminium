package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.DoubleValue;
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
 * 星神★阿哈 (1511): the clauses that are expressible today, one case each - the trace 盒中蕴藏的世界, the Ultimate's own
 * advance, and 星魂 1 / 6.
 *
 * <p><b>Why each rule gets its own reading.</b> The file is a partial one (ten rules, five registered gaps), so a single
 * "the whole kit works" assertion would say nothing about which sentence a future edit broke. Each case below names the
 * sentence it pins, and measures the number from the parameter row rather than from arithmetic that happens to agree.
 */
public class AhaKitTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final String WILL = "char:1511/will";
    private static final String PUNCHLINE = "elation:punchline";

    /** 行迹 盒中蕴藏的世界: 速度 ≥ 125 ⇒ 欢愉度 +120%; ≥ 150 ⇒ +150%; below 125 ⇒ nothing. */
    @Test
    public void theSpeedWindowsRaiseTheElationStat() {
        Assertions.assertEquals(0.0, elationBoostAtSpeed(120), 1e-9, "below 125: no 欢愉度 at all");
        Assertions.assertEquals(1.2, elationBoostAtSpeed(130), 1e-9, "「速度大于等于 125 ⇒ 欢愉度提高 120%」");
        Assertions.assertEquals(1.5, elationBoostAtSpeed(160), 1e-9, "「速度大于等于 150 ⇒ 欢愉度提高 150%」");
    }

    /** 行迹 盒中蕴藏的世界: 「战斗开始时，使自身行动提前 30%」 - the wait becomes 70%. */
    @Test
    public void theBoxAdvancesAhaAtBattleStart() {
        double withKit = remainingAtStart(true);
        double withoutKit = remainingAtStart(false);

        Assertions.assertTrue(withoutKit > 0, "precondition: there is a wait to shorten");
        Assertions.assertEquals(0.7 * withoutKit, withKit, 1e-6,
                "ADVANCE skips 30% of the remaining wait: " + withoutKit + " -> " + withKit);
    }

    /** 星魂 1: 「进入战斗时，立即获得 5 点【愿力】」 and 「我方全体…增笑 15%」. */
    @Test
    public void theFirstEidolonPaysWillOnEntryAndAmpesTheParty() {
        Run run = new Run(1, 0);
        Assertions.assertEquals(5.0, run.will(), 1e-9, "「立即获得 5 点愿力」 (#1 = 5)");
        Assertions.assertFalse(run.battle.isUltraReady(run.aha), "5 < 8: activation needs more than the Eidolon gives");
        Assertions.assertEquals(0.15, run.elationAmp(), 1e-9, "「我方全体…增笑 15%」 (#2 = 0.15)");
    }

    /** 星魂 6: 「首次施放终结技后，使阿哈行动提前 100% 并获得 100 笑点」 - and only the first time. */
    @Test
    public void theSixthEidolonPaysOnceOnTheFirstUltimate() {
        Run run = new Run(6, 0);
        Assertions.assertEquals(0.0, run.punchline(), 1e-9, "precondition: no 笑点 yet");
        run.gainWill(8);
        run.castUltimate();

        Assertions.assertEquals(100.0, run.punchline(), 1e-9, "「获得 100 笑点」 (#2 = 100)");
        Assertions.assertEquals(0.0, run.remainingOf(run.aha), 1e-6,
                "「行动提前 100%」 (#3 = 1.0) - the wait is gone, she acts next");

        run.gainWill(8);
        run.castUltimate();
        Assertions.assertEquals(100.0, run.punchline(), 1e-9,
                "「首次」 - the second Ultimate pays nothing more");
    }

    /** 终结技: 「使阿哈行动提前 20%」 (#5 = 0.2), independent of any Eidolon. */
    @Test
    public void theUltimateItselfPullsAhaForwardByAFifth() {
        Run run = new Run(0, 0);
        run.gainWill(8);
        double before = run.remainingOf(run.aha);
        run.castUltimate();
        double after = run.remainingOf(run.aha);

        Assertions.assertTrue(before > 0, "precondition: there is a wait to shorten");
        Assertions.assertEquals(0.8 * before, after, 1e-6,
                "「行动提前 20%」: " + before + " -> " + after);
    }

    // ==================================================================

    /** The 欢愉度 the kit grants at a given speed, on a fresh board whose wearer sits at exactly that speed. */
    private static double elationBoostAtSpeed(double speed) {
        Character aha = CharacterFactory.create(AHA, LEVEL);
        Battle battle = new Battle(new ArrayList<>(List.of(aha)),
                new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.seeded());
        double delta = speed - aha.getAttribute(AttributeType.SPEED).get();
        aha.getAttribute(AttributeType.SPEED).addModifier(DoubleValue.Modifier.pure(delta));
        battle.startBattle();
        battle.processRequests();
        return aha.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
    }

    /** The wearer's remaining wait at the opening, with her real table and with an emptied one. */
    private static double remainingAtStart(boolean keepKit) {
        Character aha = CharacterFactory.create(AHA, LEVEL);
        if (!keepKit) {
            aha.setTriggerTable(new com.laosun.aluminium.trigger.TriggerTable(AHA, List.of()));
        }
        Battle battle = new Battle(new ArrayList<>(List.of(aha)),
                new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        return battle.queue().snapshot().stream()
                .filter(signal -> signal.getCanHit() == aha)
                .findFirst()
                .map(battle.queue()::getTimeRemaining)
                .orElseThrow(() -> new AssertionError("Aha is not on the action bar"));
    }

    // ==================================================================

    private static final class Run {
        private final Character aha;
        private final Character ally;
        private final Battle battle;

        private Run(int eidolonRank, double unused) {
            aha = CharacterFactory.create(AHA, LEVEL);
            aha.setEidolonRank(eidolonRank);
            ally = CharacterFactory.create(1001, LEVEL);
            battle = new Battle(new ArrayList<>(List.of(aha, ally)),
                    new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
        }

        private void gainWill(int amount) {
            aha.getResources().gain(WILL, amount);
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.RESOURCE_CHANGED, aha, aha, amount, 0));
            battle.processRequests();
        }

        private void castUltimate() {
            Assertions.assertTrue(battle.isUltraReady(aha), "precondition: the gate is open");
            Assertions.assertTrue(battle.castUltra(aha, new ArrayList<>(battle.enemies())), "the Ultimate is cast");
            battle.processRequests();
        }

        private double will() {
            return aha.getResources().value(WILL);
        }

        private double punchline() {
            return battle.partyResource(PUNCHLINE).value();
        }

        private double elationAmp() {
            return ally.getAttribute(AttributeType.ELATION_DAMAGE_AMP).get();
        }

        private double remainingOf(Character who) {
            return battle.queue().snapshot().stream()
                    .filter(signal -> signal.getCanHit() == who)
                    .findFirst()
                    .map(battle.queue()::getTimeRemaining)
                    .orElseThrow(() -> new AssertionError("not on the action bar"));
        }
    }
}
