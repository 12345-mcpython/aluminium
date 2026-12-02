package com.laosun.aluminium.test.content.memosprites;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.beans.EffectSpec;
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
 * 1415's memosprite skill 05 "你好，世界♪": "德谬歌被召唤时，解除我方全体控制类负面状态。".
 *
 * <p>The reading is the CLASS, not "something was removed": a control on an ally is gone after the summon, and a DOT on him is still there. A sweep that took
 * everything off would pass the first half while being wrong about the second.
 */
public class SummonedClearsControlTest {
    private static final int LEVEL = 80;
    private static final int CYRENE = 1415;
    private static final int ALLY = 1002;
    private static final String CONTROL = "ctrl:frozen";
    private static final String DOT = "dot:bleed";

    @Test
    public void onlyTheControlClassGoes() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = new Battle(List.of(cyrene, ally),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        cyrene = battle.characters().get(0);
        Character finalAlly = battle.characters().get(1);

        EffectSpec control = new EffectSpec();
        TriggerSpecs.set(control, "op", "APPLY_CONTROL");
        TriggerSpecs.set(control, "control", CONTROL);
        TriggerSpecs.set(control, "turns", 3);
        TriggerSpecs.set(control, "target", "self");
        EffectSpec dot = new EffectSpec();
        TriggerSpecs.set(dot, "op", "APPLY_DOT");
        TriggerSpecs.set(dot, "buff", DOT);
        TriggerSpecs.set(dot, "turns", 3);
        TriggerSpecs.set(dot, "scale", "self_attr:ATTACK");
        TriggerSpecs.set(dot, "percent", 0.1);
        TriggerSpecs.set(dot, "element", "Ice");
        TriggerSpecs.set(dot, "kind", "dot");
        TriggerSpecs.set(dot, "target", "self");
        finalAlly.setTriggerTable(new TriggerTable(ALLY, List.of(
                TriggerSpecs.rule("BATTLE_START", List.of(), control),
                TriggerSpecs.rule("BATTLE_START", List.of(), dot))));
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.BATTLE_START, null, null, 0, 0));

        Assertions.assertTrue(finalAlly.getBuffManager().hasState(CONTROL), "precondition: the control landed");
        Assertions.assertTrue(finalAlly.getBuffManager().hasState(DOT), "precondition: the DOT landed");

        battle.summonServant(cyrene);          // Note: `processRequests` is what reaches `fireSummoned`
        battle.processRequests();

        boolean controlAfter = finalAlly.getBuffManager().hasState(CONTROL);
        boolean dotAfter = finalAlly.getBuffManager().hasState(DOT);
        System.out.println("[summoned_clears] control -> " + controlAfter + " ; dot -> " + dotAfter);

        Assertions.assertFalse(controlAfter,
                "「德谬歌被召唤时，解除我方全体**控制类**负面状态」 (when Demiurge is summoned, dispels **Crowd Control** debuffs from all allies)-- the control is gone");
        Assertions.assertTrue(dotAfter,
                "and the DOT is NOT -- 「控制类」 (Crowd Control) names one class, not every debuff");
    }
}
