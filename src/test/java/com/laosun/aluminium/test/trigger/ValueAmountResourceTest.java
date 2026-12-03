package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.TriggerEvent;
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
 * {@code GAIN_RESOURCE} takes a {@code value} EXPRESSION as its amount, the same reader {@code ADD_STACK} already used.
 *
 * <p>Why it was needed: 「下一次终结技使我方目标获得的【好活当赏】提高 2 点，最多 3 层」 (8009's Eidolon 1) and 「每损失
 * 1% 生命值积攒 1 点充能」 (1404's talent) are amounts no literal, no event share and no single attribute can state - the
 * amount is "2 x a counter" and "the loss as a percentage of Max HP". Both were registered as un-writable until the gain
 * path read {@code value}.
 *
 * <p>The registered pool is the owner's own {@code elation:certified_banger} (8009's file declares it), so the test isolates
 * the amount reader: three marks on a counter, two points each, six points credited.
 */
public class ValueAmountResourceTest {
    private static final int OWNER = 8009;
    private static final int LEVEL = 80;
    private static final String COUNTER = "probe_counter";
    private static final String POOL = "elation:certified_banger";

    @Test
    public void theGainAmountMayBeAnExpression() {
        Character owner = CharacterFactory.create(OWNER, LEVEL);
        Battle battle = new Battle(List.of(owner), List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        owner.setTriggerTable(new TriggerTable(OWNER, List.of(
                rule(TriggerEvent.BATTLE_START, stack(3)),
                rule(TriggerEvent.SKILL_CAST, gain(multiply(stacks(), constant(2)))))));
        // The table is installed after the battle started, so seed the counter by hand - the reader is what is under test,
        // not the trigger that fills it.
        for (int i = 0; i < 3; i++) {
            owner.getBuffManager().addBuff(new StackBuff(COUNTER, 1, true, 5));
        }
        int before = owner.getResources().value(POOL);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.SKILL_CAST, owner, battle.enemies().getFirst(), 0, 0));
        battle.processRequests();
        // Note: `GAIN_RESOURCE` rounds, and the pool's cap is enormous, so the exact delta is the expression's value.
        Assertions.assertEquals(6, owner.getResources().value(POOL) - before,
                "three marks x 2 = six points, credited from a `value` expression");
    }

    // ------------------------------------------------------------------
    // Beans, built reflectively (the project's convention for test-only rules).
    // ------------------------------------------------------------------

    private static com.laosun.aluminium.model.TriggerSpec rule(TriggerEvent event, EffectSpec effect) {
        return TriggerSpecs.rule(event.name(), List.of(), effect);
    }

    private static EffectSpec stack(int layers) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "ADD_STACK");
        TriggerSpecs.set(effect, "buff", COUNTER);
        TriggerSpecs.set(effect, "amount", (double) layers);
        TriggerSpecs.set(effect, "maxStacks", 5);
        TriggerSpecs.set(effect, "permanent", Boolean.TRUE);
        TriggerSpecs.set(effect, "target", "self");
        return effect;
    }

    private static EffectSpec gain(NumberProvider value) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "GAIN_RESOURCE");
        TriggerSpecs.set(effect, "resource", POOL);
        TriggerSpecs.set(effect, "value", value);
        TriggerSpecs.set(effect, "target", "self");
        return effect;
    }

    private static NumberProvider stacks() {
        NumberProvider provider = new NumberProvider();
        TriggerSpecs.set(provider, "type", "stacks");
        TriggerSpecs.set(provider, "buff", COUNTER);
        return provider;
    }

    private static NumberProvider constant(double value) {
        NumberProvider provider = new NumberProvider();
        TriggerSpecs.set(provider, "type", "const");
        TriggerSpecs.set(provider, "value", value);
        return provider;
    }

    private static NumberProvider multiply(NumberProvider left, NumberProvider right) {
        NumberProvider provider = new NumberProvider();
        TriggerSpecs.set(provider, "type", "mul");
        TriggerSpecs.set(provider, "inputs", List.of(left, right));
        return provider;
    }
}
