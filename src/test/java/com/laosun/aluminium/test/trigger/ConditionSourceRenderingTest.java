package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * What a compiled condition's {@code source()} says - the text a file-versus-table guard, the condition golden files
 * and every error message read.
 *
 * <p><b>Why this file exists.</b> {@code Numeric} does not keep the raw text; it renders one. Two shapes rendered
 * something no file ever wrote, and both were caught the moment a guard compared the two:
 * <ul>
 *   <li>a <b>two-variable</b> comparison printed the right-hand side's literal slot
 *       ({@code actor_performance_order < 0.0} for {@code actor_performance_order < self_performance_order});</li>
 *   <li>an <b>arithmetic</b> comparison printed the single-variable fields, which are null on that shape
 *       ({@code null < 0.0} for {@code self_energy + self_hp * 8 < self_max_energy} - readers: 1014 and 1415).</li>
 * </ul>
 * The literal side is deliberately left as it was ({@code hit_count > 0.0} for a file's {@code hit_count > 0}), because
 * that is the spelling the guards' own normalisation already expects.
 */
public class ConditionSourceRenderingTest {
    private static final int CID = 1102;

    /** The one condition's rendered text, read off a table compiled from it. */
    private static String sourceOf(String condition) {
        TriggerSpec spec = TriggerSpecs.rule("BATTLE_START", List.of(condition), TriggerSpecs.gainEnergy(1.0));
        TriggerSpecs.set(spec, "id", "probe");
        TriggerTable table = new TriggerTable(CID, List.of(spec));
        return table.rulesFor(TriggerEvent.BATTLE_START).getFirst().conditions().getFirst().source();
    }

    @Test
    public void anArithmeticSideRendersItsTermsAndFactors() {
        String rendered = sourceOf("self_energy + self_hp * 8 >= self_max_energy");
        System.out.println("[condition-source] arithmetic -> " + rendered);
        Assertions.assertEquals("self_energy + self_hp * 8 >= self_max_energy", rendered,
                "both sides are sums of terms, and a factor prints the way content writes it");
    }

    @Test
    public void aTermWithoutAFactorPrintsNoFactor() {
        Assertions.assertEquals("self_energy + self_hp >= self_max_energy",
                sourceOf("self_energy + self_hp >= self_max_energy"),
                "a coefficient of 1 is not a factor, so no \"* 1\" appears");
    }

    @Test
    public void anArithmeticSideAgainstALiteralKeepsTheLiteralSpelling() {
        Assertions.assertEquals("self_energy + self_hp * 2 >= 100.0", sourceOf("self_energy + self_hp * 2 >= 100"),
                "the literal side keeps the engine's own spelling - the guards normalise the file's \"100\" to it");
    }

    @Test
    public void aTwoVariableComparisonRendersTheOtherVariable() {
        Assertions.assertEquals("actor_performance_order < self_performance_order",
                sourceOf("actor_performance_order < self_performance_order"),
                "the right-hand side is a variable, not the literal slot");
    }

    @Test
    public void aSingleVariableComparisonIsUnchanged() {
        Assertions.assertEquals("hit_count > 0.0", sourceOf("hit_count > 0"),
                "the shape every shipped condition already used keeps its rendering");
    }
}
