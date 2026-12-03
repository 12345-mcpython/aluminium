package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.TriggerSpecs;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code base_chance} above 100% is a fact the documents state ("120% 的基础概率", 1406's Skill), not a typo - and the
 * value is a real input: the roll still goes through effect hit rate / effect RES, then clamps to 1.
 *
 * <p>Until 2026-12-03 the loader refused anything above 1, which forced content to write 1.0 and silently lose the
 * overage (against a resisted target 1.2 and 1.0 are different). The ceiling is now 3, purely so "12" for "0.12" is still
 * refused.
 */
public class BaseChanceRangeTest {

    private static TriggerTable tableWith(double chance) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "APPLY_BUFF");
        TriggerSpecs.set(effect, "buff", "debuff:weakened");
        TriggerSpecs.set(effect, "turns", 2);
        TriggerSpecs.set(effect, "target", "self");
        TriggerSpecs.set(effect, "baseChance", chance);
        return new TriggerTable(1001, List.of(TriggerSpecs.rule("SKILL_CAST", List.of(), effect)));
    }

    @Test
    public void aHundredAndTwentyPercentLoads() {
        Assertions.assertDoesNotThrow(() -> tableWith(1.2), "「120% 的基础概率」must be writable");
    }

    @Test
    public void zeroAndATypoCannotLoad() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> tableWith(0.0), "a base chance of 0 never fires");
        Assertions.assertThrows(IllegalArgumentException.class, () -> tableWith(12.0), "12 is a typo for 0.12");
    }

    /** The shared validator ({@code MODIFY_DAMAGE_TAKEN}'s route) has the same range: "120% ... taken damage +30%". */
    @Test
    public void aHundredAndTwentyPercentLoadsForAVulnerabilityZoneToo() {
        EffectSpec zone = new EffectSpec();
        TriggerSpecs.set(zone, "op", "MODIFY_DAMAGE_TAKEN");
        TriggerSpecs.set(zone, "percent", 0.3);
        TriggerSpecs.set(zone, "turns", 2);
        TriggerSpecs.set(zone, "target", "target");
        TriggerSpecs.set(zone, "baseChance", 1.2);
        Assertions.assertDoesNotThrow(() -> new TriggerTable(1001,
                List.of(TriggerSpecs.rule("DEALING_DAMAGE", List.of(), zone))));
    }
}
