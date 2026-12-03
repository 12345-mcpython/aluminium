package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1505 绯英's Eidolon 6, second clause: 「绯英造成的欢愉伤害增笑 15%，每持有 100 点【好活当赏】额外增笑 2.00%，最高计入
 * 1000 点【好活当赏】」.
 *
 * <p>增笑 is {@code ELATION_DAMAGE_AMP} (the Elation formula reads {@code 1 + amp}); the count is HER banger counter, read
 * through a number provider because the clause is "per 100 points of a resource", not "per stack". The value is re-asserted
 * on every move of that counter - a modifier holds the number it was built with, so a snapshot taken at battle start would
 * freeze the 15% and never see a single point gained afterwards.
 */
public class EvanesciaEidolonSixTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final String GIFT = "elation:certified_banger";

    @Test
    public void theSixthEidolonRaisesAmpByFifteenPlusTwoPerHundred() {
        Assertions.assertEquals(0.0, ampAt(5, 0), 1e-9, "control: the clause is Eidolon 6");
        Assertions.assertEquals(0.15, ampAt(6, 0), 1e-9, "「增笑 15%」 with no 【好活当赏】 held");
        Assertions.assertEquals(0.17, ampAt(6, 100), 1e-9, "「每持有 100 点…额外增笑 2.00%」");
        Assertions.assertEquals(0.25, ampAt(6, 500), 1e-9, "five hundred points is five steps");
        Assertions.assertEquals(0.35, ampAt(6, 1200), 1e-9,
                "「最高计入 1000 点」 - twelve hundred points still pays ten steps");
    }

    /**
     * 星魂 6, third clause: 「进入战斗首次施放终结技后，为绯英固定恢复 120 点能量，该效果每再施放 4 次终结技可触发 1 次」.
     *
     * <p>The promise is about WHICH casts pay: the first, then every fourth after it (the 5th, the 9th...). Energy is
     * emptied before each event so the reading is the refund itself and not the bar's ceiling; the control is one rank
     * lower, where nothing pays.
     */
    @Test
    public void theSixthEidolonRefundsOnTheFirstThenEveryFourthUltimate() {
        Assertions.assertArrayEquals(new int[]{120, 0, 0, 0, 120, 0, 0, 0, 120}, refundsOnNineCasts(6),
                "「首次…每再施放 4 次终结技可触发 1 次」 - the 1st, 5th and 9th casts pay");
        Assertions.assertArrayEquals(new int[]{0, 0, 0, 0, 0, 0, 0, 0, 0}, refundsOnNineCasts(5),
                "control: the clause is Eidolon 6");
    }

    /** How much energy each of nine Ultimate events refunds, read one at a time with the bar emptied first. */
    private static int[] refundsOnNineCasts(int eidolon) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(evanescia), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        battle.processRequests();
        int[] refunded = new int[9];
        for (int cast = 0; cast < refunded.length; cast++) {
            evanescia.setCurrentEnergy(0);
            // The tally is emptied first: two 120-point refunds would otherwise reach the 240 that makes 狐狸老师 strike,
            // and its own 10 energy would land in the reading below (that rule has its own judge).
            evanescia.getResources().spend("char:1505/accumulated_energy", evanescia.getResources().value("char:1505/accumulated_energy"));
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, evanescia, enemy, 0, 0));
            battle.processRequests();
            refunded[cast] = (int) Math.round(evanescia.getCurrentEnergy());
        }
        return refunded;
    }

    /** Her 增笑 panel after the battle has started with {@code banger} points credited and announced. */
    private static double ampAt(int eidolon, int banger) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, eidolon);
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(BattleFixture.monster()));
        battle.processRequests();
        if (banger > 0) {
            // The counter itself, then the announcement the rules listen to (`RESOURCE_CHANGED` is fired by the ops that
            // move a counter, so a fixture that moves one by hand has to say so).
            evanescia.getResources().gain(GIFT, banger);
            battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, evanescia, GIFT, banger));
            battle.processRequests();
        }
        return evanescia.getAttribute(AttributeType.ELATION_DAMAGE_AMP).get();
    }
}
