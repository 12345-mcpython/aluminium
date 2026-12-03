package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's Eidolon 2, third clause: 「千冶•刃充能点的上限降低至 7」.
 *
 * <p>The declaration is written at the E2 value (7) and an {@code max_eidolon: 1} rule lifts it by two for the lower ranks -
 * {@code RAISE_RESOURCE_MAX} only adds, so "the exception" is the rule, not the declaration. Read as the counter's own cap:
 * the same 20-point gain stops at 9 below E2 and at 7 from it.
 */
public class MortenaxEidolonTwoCapTest {
    private static final int MORTENAX = 1507;
    private static final int LEVEL = 80;

    @Test
    public void theChargeCapDropsToSevenAtEidolonTwo() {
        Assertions.assertEquals(9, capAt(1), "E0/E1: the talent's own cap is 9");
        Assertions.assertEquals(7, capAt(2), "「充能点的上限降低至 7」");
        Assertions.assertEquals(7, capAt(6), "and it stays there at the higher ranks");
    }

    /** What the counter holds after an over-large gain, i.e. its effective cap. */
    private static int capAt(int eidolon) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        mortenax.getResources().gain("char:1507/charge", 20);
        return mortenax.getResources().value("char:1507/charge");
    }
}
