package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.port.BattlePort;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1511 星魂 4: 「星神★阿哈造成的欢愉伤害，会额外计入队友持有的【好活当赏】总和的100%」.
 *
 * <p>The ordinary merged snapshot counts every holder once. A dealer carrying the E4 marker adds only the OTHER
 * holders' frozen gift counts once more; an unmarked dealer on the same board gets the ordinary factor, and a NORMAL
 * instance never reads the laugh factor at all.
 */
public class ElationAllyGiftBonusTest {

    private static final int DEALER = 1503;
    private static final int ALLY = 1505;

    @Test
    public void aMarkedDealerFoldsTeammatesGiftsASecondTime() {
        double plain = dealt(false, true);
        double marked = dealt(true, true);
        double expected = BattlePort.laughCurve(30 + 20 + 20) / BattlePort.laughCurve(30 + 20);

        Assertions.assertTrue(expected > 1, "precondition: the extra teammate gift moves the curve");
        Assertions.assertEquals(expected, marked / plain, 1e-9,
                "ordinary merged count is own 30 + teammate 20; the marker adds the teammate 20 once more");
    }

    @Test
    public void theMarkerDoesNotTouchNormalDamage() {
        double plain = dealt(false, false);
        double marked = dealt(true, false);

        Assertions.assertEquals(plain, marked, 1e-9, "a NORMAL instance does not fold the laugh count at all");
    }

    /**
     * One rule-driven instance with both holders' gifts frozen, with or without the E4 marker on the dealer.
     */
    private static double dealt(boolean marked, boolean elation) {
        Character dealer = CharacterFactory.create(DEALER, 80);
        Character ally = CharacterFactory.create(ALLY, 80);
        var enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(dealer, ally), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();

        EffectSpec instance = TriggerSpecs.damage(null, 0, null, "target");
        TriggerSpecs.set(instance, "scale", "elation_base");
        TriggerSpecs.set(instance, "percent", 0.001);
        TriggerSpecs.set(instance, "element", "Ice");
        if (elation) {
            TriggerSpecs.set(instance, "damageType", "ELATION");
        }
        dealer.setTriggerTable(new TriggerTable(DEALER, List.of(
                TriggerSpecs.rule("ULT_CAST", List.of("actor == self"), instance))));

        battle.noteElationGift(dealer, 30, 2);
        battle.noteElationGift(ally, 20, 2);
        if (marked) {
            dealer.getBuffManager().addBuff(new StateBuff(Battle.ELATION_ADDS_ALLY_GIFTS_STATE, 3));
        }

        double before = enemy.getCurrentHp();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, dealer, enemy, 0, 0));
        battle.processRequests();
        return before - enemy.getCurrentHp();
    }
}
