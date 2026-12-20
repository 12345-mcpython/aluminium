package com.laosun.aluminium.test.trigger.damage;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.op.DamageOp;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** {@code times_from: "target_stacks:<counter>"} gives EACH victim its own count of repetitions. */
public class TargetStacksDamageTest {
    private static final String TALLY = "echo-tally";

    @Test
    public void eachVictimRepeatsByItsOwnStacks() {
        Character carrier = CharacterFactory.create(1204, 80);
        EffectSpec damage = new EffectSpec();
        TriggerSpecs.set(damage, "op", "DAMAGE");
        TriggerSpecs.set(damage, "scale", "self_attr:ATTACK");
        TriggerSpecs.set(damage, "percent", 0.01);
        TriggerSpecs.set(damage, "element", "Physical");
        TriggerSpecs.set(damage, "target", "all_enemies");
        TriggerSpecs.set(damage, "timesFrom", "target_stacks:" + TALLY);
        carrier.setTriggerTable(new TriggerTable(9960, List.of(
                TriggerSpecs.rule(TriggerEvent.ULT_CAST.name(), null, damage))));

        Enemy none = Enemy.fromAttributes("None", 1_000_000, 0, 100, 100);
        Enemy two = Enemy.fromAttributes("Two", 1_000_000, 0, 100, 100);
        Enemy one = Enemy.fromAttributes("One", 1_000_000, 0, 100, 100);
        Battle battle = BattleFixture.started(List.of(carrier), List.of(none, two, one), BattleFixture.alwaysRoll(0.999));
        for (int i = 0; i < 2; i++) {
            two.getBuffManager().addBuff(new StackBuff(TALLY, 99, true, 99));
        }
        one.getBuffManager().addBuff(new StackBuff(TALLY, 99, true, 99));
        Map<Enemy, Integer> hits = new LinkedHashMap<>();
        battle.addDamageObserver((damageInstance, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damageInstance.getAttacker() == carrier && damageInstance.getType() == DamageType.ADDITIONAL) {
                hits.merge((Enemy) damageInstance.getDefender(), 1, Integer::sum);
            }
        });
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, carrier, none, 1, 0));
        Assertions.assertEquals(2, hits.getOrDefault(two, 0), "the victim holding 2 stacks is hit twice");
        Assertions.assertEquals(1, hits.getOrDefault(one, 0), "the victim holding 1 stack is hit once");
        Assertions.assertEquals(0, hits.getOrDefault(none, 0), "a victim holding zero stacks gets no instance");
        Assertions.assertEquals(3, hits.values().stream().mapToInt(Integer::intValue).sum(), "total instances");
    }

    @Test
    public void perTargetStacksCannotBeCombinedWithSplitOrAStackCost() {
        DamageOp op = new DamageOp();
        EffectSpec split = one();
        TriggerSpecs.set(split, "split", true);
        com.laosun.aluminium.model.TriggerSpec rule =
                TriggerSpecs.rule(TriggerEvent.ULT_CAST.name(), null, split);
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> op.validate(op.parse(split), split, rule),
                "splitting one magnitude across victims has nothing to do with repeating each victim by its own stacks");
    }

    private static EffectSpec one() {
        EffectSpec damage = new EffectSpec();
        TriggerSpecs.set(damage, "op", "DAMAGE");
        TriggerSpecs.set(damage, "scale", "self_attr:ATTACK");
        TriggerSpecs.set(damage, "percent", 0.01);
        TriggerSpecs.set(damage, "element", "Physical");
        TriggerSpecs.set(damage, "target", "all_enemies");
        TriggerSpecs.set(damage, "timesFrom", "target_stacks:" + TALLY);
        return damage;
    }
}
