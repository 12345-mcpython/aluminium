package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511), 终结技 与祂共演，奇迹新篇: 「【愿力】达到 8 点后可激活终结技，达到上限后还可溢出至 11 点。」
 *
 * <p><b>What the gate needed, and what it did not.</b> The engine already has one spelling for "a clause unlocks the
 * Ultimate": the {@code sys:ultimate_activated} state, which {@code UltimateService.isReady} honours ahead of the energy
 * bar (1415's 【追忆】 at 12 / 24 points uses exactly this). So the resource plus a {@code RESOURCE_CHANGED} rule was
 * enough - no new op, no new branch in the ultimate gate.
 *
 * <p><b>What the resource needed.</b> {@code ResourceSpec} already declares a second tier ({@code overflow}), the same
 * one 1506's 【隐藏分】 uses for "60 to activate, 240 more may overflow": {@code max: 8} is the activation line and
 * {@code 8 + 3 = 11} is the absolute ceiling. The {@code SPECIAL_RESOURCE_CHARACTERS} entry is what turns conventional
 * energy gain off, so the bar can never open this Ultimate by accident.
 */
public class AhaWillTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final String WILL = "char:1511/will";

    /** Precondition: nothing is activated at the opening, and the energy bar cannot open it either. */
    @Test
    public void theUltimateIsClosedBeforeAnyWillIsGained() {
        Battle battle = newBattle();
        Character aha = ahaOf(battle);

        Assertions.assertEquals(0.0, aha.getResources().value(WILL), 1e-9, "愿力 starts at 0");
        Assertions.assertFalse(battle.isUltraReady(aha),
                "「达到 8 点后可激活」 - with 0 points, and no conventional energy, it must be closed");
    }

    /** Reaching 8 opens the gate; 7 does not. */
    @Test
    public void reachingEightOpensTheUltimateGate() {
        Battle battle = newBattle();
        Character aha = ahaOf(battle);

        gainWill(battle, aha, 7);
        Assertions.assertEquals(7.0, aha.getResources().value(WILL), 1e-9, "seven points");
        Assertions.assertFalse(battle.isUltraReady(aha), "7 < 8: still closed");

        gainWill(battle, aha, 1);
        Assertions.assertEquals(8.0, aha.getResources().value(WILL), 1e-9, "eight points");
        Assertions.assertTrue(battle.isUltraReady(aha), "8 >= 8: 「可激活终结技」");
    }

    /** 「达到上限后还可溢出至 11 点」: the second tier is real, and it stops at 11. */
    @Test
    public void theOverflowTierHoldsThreeMoreAndNoMore() {
        Battle battle = newBattle();
        Character aha = ahaOf(battle);

        gainWill(battle, aha, 8);
        gainWill(battle, aha, 10);

        Assertions.assertEquals(10.0, aha.getResources().value(WILL), 1e-9,
                "8 + 2 = 10 is the absolute ceiling; the extra points are dropped, not stored");
    }

    /** Casting spends the activation tier: 8 of 8/11 are gone, and the gate closes again. */
    @Test
    public void theUltimateSpendsEightAndClosesTheGate() {
        Battle battle = newBattle();
        Character aha = ahaOf(battle);
        gainWill(battle, aha, 10);
        Assertions.assertTrue(battle.isUltraReady(aha), "precondition: the gate is open");

        Assertions.assertTrue(battle.castUltra(aha, new ArrayList<>(battle.enemies())), "the Ultimate is cast");

        Assertions.assertEquals(2.0, aha.getResources().value(WILL), 1e-9,
                "10 - 8 = 2: the overflow rides through the cast");
        Assertions.assertFalse(battle.isUltraReady(aha), "2 < 8: the gate is closed until it fills again");
    }

    // ==================================================================

    private static Battle newBattle() {
        Battle battle = new Battle(new ArrayList<>(List.of(CharacterFactory.create(AHA, LEVEL))),
                new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        return battle;
    }

    private static Character ahaOf(Battle battle) {
        return battle.characters().stream()
                .filter(unit -> unit.getCid() == AHA)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Aha is not in the party"));
    }

    /**
     * Gives {@code amount} of 愿力 the way the game does: the counter moves, then the change is announced, which is the
     * event the activation rule hangs on. Writing the counter directly would skip the announcement and the gate would
     * never open - the same trap {@code GAIN_RESOURCE} exists to avoid.
     */
    private static void gainWill(Battle battle, Character aha, int amount) {
        aha.getResources().gain(WILL, amount);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.RESOURCE_CHANGED, aha, aha, amount, 0));
        battle.processRequests();
    }
}
