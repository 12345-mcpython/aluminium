package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.NumberProvider;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * A {@code value_live} stat modifier re-reads its value expression on every attribute computation.
 */
public class LiveValueModifierTest {

    private static final int OWNER = 1001;
    private static final int LEVEL = 80;

    /**
     * A live ATK bonus equal to the owner's current SPD changes as SPD changes; a frozen one would not.
     */
    @Test
    public void aLiveValueFollowsTheAttributeItReads() {
        NumberProvider speed = new NumberProvider();
        speed.setType("attr");
        speed.setAttribute("SPEED");

        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "MODIFY_ATTR");
        TriggerSpecs.set(effect, "attribute", "ATTACK");
        TriggerSpecs.set(effect, "value", speed);
        TriggerSpecs.set(effect, "valueLive", true);
        TriggerSpecs.set(effect, "permanent", true);
        TriggerSpecs.set(effect, "target", "self");

        Character owner = CharacterFactory.create(OWNER, LEVEL);
        Battle battle = BattleFixture.battle(List.of(owner), List.of(BattleFixture.dummy()),
                BattleFixture.seeded());
        owner.setTriggerTable(new TriggerTable(OWNER, List.of(
                TriggerSpecs.rule("BATTLE_START", null, effect))));
        battle.startBattle();

        double before = owner.getAttribute(AttributeType.ATTACK).get();
        owner.getAttribute(AttributeType.SPEED).addModifier(
                com.laosun.aluminium.model.DoubleValue.Modifier.pure(50));
        double after = owner.getAttribute(AttributeType.ATTACK).get();

        Assertions.assertEquals(50, after - before, 1e-6,
                "the live ATK bonus follows the 50-point SPD change");
    }
}
