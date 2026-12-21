package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * {@code ADD_STACK}'s {@code repeat_until_fail}: 1307's Technique 「有150%的基础概率…陷入1层【奥迹】…重复此效果直到未能
 * 成功…每次…基础概率等同于上一次成功时的50%」.
 */
public class RepeatUntilFailStackTest {
    private static final int WEARER = 1214;
    private static final int LEVEL = 80;
    private static final String COUNTER = "char:1214/retribution";

    @Test
    public void eachSuccessHalvesTheChanceAndTheFirstFailureEndsTheChain() {
        Run run = new Run(new double[]{0.0, 0.5, 0.9});
        Assertions.assertEquals(2, run.stacks(),
                "150% (always lands) -> 75% (roll 0.5 lands) -> 37.5% (roll 0.9 fails): two layers");
    }

    @Test
    public void theControlIsOneRollWithoutTheField() {
        Run run = new Run(new double[]{0.0, 0.0, 0.0}, false);
        Assertions.assertEquals(1, run.stacks(), "without repeat_until_fail the 150% roll applies one layer only");
    }

    @Test
    public void oneBaseChanceRollCoversTheWholeStatedBatch() {
        Assertions.assertEquals(5, new Run(new double[]{0.0}, false, 5, 0.65).stacks(),
                "a successful 65% roll applies all five stated layers");
        Assertions.assertEquals(0, new Run(new double[]{0.9}, false, 5, 0.65).stacks(),
                "a failed roll applies none: the five layers are not five independent rolls");
    }

    @Test
    public void aPinnedToOneChanceStopsAtTheEngineAttemptCeiling() {
        Run run = new Run(new double[]{0.0});
        Assertions.assertEquals(99, run.stacks(),
                "the raw ability loops at most 99 times; a roll of zero can never fail while the chance is positive");
    }

    @Test
    public void theFactorMustBeBetweenZeroAndOneAndNeedsABaseChance() {
        EffectSpec bad = stack();
        TriggerSpecs.set(bad, "repeatUntilFail", 1.0);
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> new TriggerTable(WEARER, List.of(TriggerSpecs.rule("TURN_START", List.of(), bad))),
                "factor 1.0 never decays");

        EffectSpec noChance = stack();
        TriggerSpecs.set(noChance, "baseChance", null);
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> new TriggerTable(WEARER, List.of(TriggerSpecs.rule("TURN_START", List.of(), noChance))),
                "there must be a stated base chance to decay");
    }

    private static final class Run {
        private final Character wearer;
        private final Battle battle;

        Run(double[] rolls) {
            this(rolls, true, 1, 1.5);
        }

        Run(double[] rolls, boolean repeat) {
            this(rolls, repeat, 1, 1.5);
        }

        Run(double[] rolls, boolean repeat, int amount, double baseChance) {
            wearer = CharacterFactory.create(WEARER, LEVEL);
            wearer.setAttribute(AttributeType.EFFECT_HIT_RATE, new DoubleValue(0));
            Enemy enemy = BattleFixture.dummy();
            enemy.setAttribute(AttributeType.EFFECT_RESISTANCE, new DoubleValue(0));
            battle = new Battle(List.of(wearer), List.of(enemy), sequence(rolls));
            EffectSpec effect = stack();
            TriggerSpecs.set(effect, "amount", (double) amount);
            TriggerSpecs.set(effect, "baseChance", baseChance);
            if (!repeat) {
                TriggerSpecs.set(effect, "repeatUntilFail", null);
            }
            wearer.setTriggerTable(new TriggerTable(WEARER, List.of(
                    TriggerSpecs.rule("TURN_START", List.of(), effect))));
            battle.startBattle();
            battle.processRequests();
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, wearer, wearer, 0, 0));
            battle.processRequests();
        }

        int stacks() {
            return wearer.getBuffManager().stacksOf(COUNTER);
        }
    }

    private static EffectSpec stack() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "ADD_STACK");
        TriggerSpecs.set(effect, "buff", COUNTER);
        TriggerSpecs.set(effect, "amount", 1.0);
        TriggerSpecs.set(effect, "permanent", true);
        TriggerSpecs.set(effect, "unboundedStacks", true);
        TriggerSpecs.set(effect, "baseChance", 1.5);
        TriggerSpecs.set(effect, "repeatUntilFail", 0.5);
        TriggerSpecs.set(effect, "target", "self");
        return effect;
    }

    private static Random sequence(double[] values) {
        return new Random() {
            private int at;

            @Override
            public double nextDouble() {
                double value = values[Math.min(at, values.length - 1)];
                at++;
                return value;
            }
        };
    }
}
