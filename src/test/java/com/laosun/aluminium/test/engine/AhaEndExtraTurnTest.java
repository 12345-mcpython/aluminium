package com.laosun.aluminium.test.engine;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1501："阿哈时刻结束时使火花获得 1 个[额外回合]和 2 个[爆点]" - Eidolon 2.
 *
 * <p>FILE-DRIVEN, with the applier on the ALLY: 1501 has no Aha-moment creator of her own, and rebuilding HER table would
 * destroy the very reader under test. The ally lays the state on the whole camp instead, and the judge then ends it by hand.
 *
 * <p>CORRECTED: the old case ran at E0 because the rule it read carried no {@code min_eidolon}. The sentence is
 * Eidolon 2's, not her base kit's, so the reader is now the E2 rule and the E0/E1 counterpart is the negative half.
 */
public class AhaEndExtraTurnTest {
    private static final int OWNER = 1501;
    private static final int ALLY = 1002;
    private static final String MOMENT = "elation:aha_instant";
    private static final String THRILL = "char:1501/thrill";

    /**
     * Ending the moment owes her an extra turn and two Thrill - at Eidolon 2 only.
     */
    @Test
    public void endingTheMomentGrantsAnExtraTurnAtEidolonTwo() {
        Case two = ownerWithMoment(2);
        Character owner = two.owner;
        Battle battle = two.battle;
        int before = owner.getResources().value(THRILL);

        endMoment(owner, battle);

        Assertions.assertSame(owner, battle.getExtraTurnActor(),
                "the reader must owe HER the extra turn");
        Assertions.assertEquals(before + 2, owner.getResources().value(THRILL),
                "「和 2 个【爆点】」");
    }

    /**
     * The control half: at E1 the same event grants neither the extra turn nor the Thrill.
     */
    @Test
    public void belowEidolonTwoTheMomentEndsWithNothing() {
        Case one = ownerWithMoment(1);
        int before = one.owner.getResources().value(THRILL);
        endMoment(one.owner, one.battle);
        Assertions.assertNull(one.battle.getExtraTurnActor(),
                "E0/E1 must not get the extra turn: the sentence is Eidolon 2's");
        Assertions.assertEquals(before, one.owner.getResources().value(THRILL),
                "and no Thrill either");
    }

    private record Case(Character owner, Battle battle) {
    }

    private static Case ownerWithMoment(int eidolon) {
        Character owner = CharacterFactory.create(OWNER, 80, false, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, 80);
        Battle battle = BattleFixture.started(List.of(owner, ally),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();

        EffectSpec lay = new EffectSpec();
        TriggerSpecs.set(lay, "op", "APPLY_BUFF");
        TriggerSpecs.set(lay, "buff", MOMENT);
        TriggerSpecs.set(lay, "permanent", true);
        TriggerSpecs.set(lay, "target", "all_allies");
        ally.setTriggerTable(new TriggerTable(ALLY, List.of(
                TriggerSpecs.rule(TriggerEvent.SKILL_CAST.name(), List.of(), lay))));
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, ally, owner, 0, 0));
        battle.processRequests();
        Assertions.assertTrue(owner.getBuffManager().hasState(MOMENT), "precondition: the moment is on her");
        return new Case(owner, battle);
    }

    private static void endMoment(Character owner, Battle battle) {
        owner.getBuffManager().removeState(MOMENT);
        battle.processRequests();
    }
}
