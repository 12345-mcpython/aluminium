package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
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
 * {@code lowest_shield_ally}: the living targetable ally with the lowest current shield, not the lowest HP.
 */
public class LowestShieldAllySelectorTest {
    private static final String CHOSEN = "selector-chosen-shield";
    private static final int LEVEL = 80;

    @Test
    public void picksTheAllyWithTheLowestShieldAndKeepsRosterOrderOnATie() {
        Character owner = CharacterFactory.create(1001, LEVEL);
        EffectSpec mark = new EffectSpec();
        TriggerSpecs.set(mark, "op", "APPLY_BUFF");
        TriggerSpecs.set(mark, "buff", CHOSEN);
        TriggerSpecs.set(mark, "permanent", true);
        TriggerSpecs.set(mark, "target", "lowest_shield_ally");
        owner.setTriggerTable(new TriggerTable(9951, List.of(
                TriggerSpecs.rule(TriggerEvent.ULT_CAST.name(), null, mark))));

        Character first = CharacterFactory.create(1002, LEVEL);
        Character second = CharacterFactory.create(1001, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(owner, first, second), List.of(enemy), BattleFixture.seeded());
        owner.setShield(300);
        first.setShield(80);
        second.setShield(20);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, owner, enemy, 0, 0));

        Assertions.assertTrue(second.getBuffManager().hasState(CHOSEN),
                "the 20-point shield is weaker than the 80 and 300-point shields");
        Assertions.assertFalse(first.getBuffManager().hasState(CHOSEN), "the second-lowest shield is not chosen");
        Assertions.assertFalse(owner.getBuffManager().hasState(CHOSEN), "the highest shield is not chosen");

        owner.setShield(10);
        first.setShield(10);
        second.setShield(10);
        owner.setTriggerTable(new TriggerTable(9951, List.of(
                TriggerSpecs.rule(TriggerEvent.ULT_CAST.name(), null, mark))));
        owner.getBuffManager().removeState(CHOSEN);
        first.getBuffManager().removeState(CHOSEN);
        second.getBuffManager().removeState(CHOSEN);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, owner, enemy, 0, 0));
        Assertions.assertTrue(owner.getBuffManager().hasState(CHOSEN), "an equal tie keeps the earlier unit in roster order");
        Assertions.assertFalse(first.getBuffManager().hasState(CHOSEN), "the later tied ally is not chosen");
        Assertions.assertFalse(second.getBuffManager().hasState(CHOSEN), "the later tied ally is not chosen either");
    }

    @Test
    public void ignoresTheOwnersPanelLessSummon() {
        Character owner = CharacterFactory.create(1001, LEVEL);
        EffectSpec mark = new EffectSpec();
        TriggerSpecs.set(mark, "op", "APPLY_BUFF");
        TriggerSpecs.set(mark, "buff", CHOSEN);
        TriggerSpecs.set(mark, "permanent", true);
        TriggerSpecs.set(mark, "target", "lowest_shield_ally");
        owner.setTriggerTable(new TriggerTable(9951, List.of(
                TriggerSpecs.rule(TriggerEvent.ULT_CAST.name(), null, mark))));

        Character ally = CharacterFactory.create(1002, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(owner, ally), List.of(enemy), BattleFixture.seeded());
        battle.placePanelLessSummon(owner, "Shieldless panel-less summon", 100.0);
        owner.setShield(50);
        ally.setShield(60);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, owner, enemy, 0, 0));

        Assertions.assertTrue(owner.getBuffManager().hasState(CHOSEN),
                "the panel-less summon's empty shield bar is not a candidate; the 50 shield is the lowest ally");
        Assertions.assertFalse(ally.getBuffManager().hasState(CHOSEN), "the 60 shield is higher than the owner's 50");
    }
}
