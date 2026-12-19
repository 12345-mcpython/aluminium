package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.skill.SkillTrace;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Map;

/**
 * The trace table is a data input now: the static default and an explicit empty table must differ.
 */
public class SkillTraceDataTest {

    /**
     * The default trace table for a real character is non-empty; an explicit empty table is empty.
     */
    @Test
    public void theTraceTableCanBeReplaced() {
        Assertions.assertFalse(SkillTrace.init(1003).isEmpty(), "the default data has traces for 1003");
        Assertions.assertTrue(SkillTrace.init(Map.of(), 1003).isEmpty(),
                "the explicit empty table is honoured");
    }

    /**
     * Building from an empty trace table drops the trace contribution from the stat sheet.
     */
    @Test
    public void anEmptyTraceTableRemovesTheTraceBonus() {
        Character withTraces = CharacterFactory.create(1003, 80, true);
        Character withoutTraces = CharacterFactory.create(GameData.withSkillTraces(Map.of()),
                1003, 80, true, null, null, 0);

        Assertions.assertTrue(withoutTraces.getAttribute(AttributeType.ATTACK).get()
                        < withTraces.getAttribute(AttributeType.ATTACK).get(),
                "the trace attack bonus must be absent when the table is empty");
    }

    /**
     * An enhanced character has both the base and the enhanced trace rows in the exported table; only the current
     * (enhanced) set is active, so stat nodes are not counted twice.
     */
    @Test
    public void enhancedTraceVariantsAreNotSummedTwice() {
        Map<AttributeType, Double> firefly = SkillTrace.sumAttributes(SkillTrace.init(1310));
        Assertions.assertEquals(0.373, firefly.get(AttributeType.BREAKING_EFFECT), 1e-9,
                "5.3 + 5.3 + 8.0 + 8.0 + 10.7 percent once, not twice");
        Assertions.assertEquals(0.18, firefly.get(AttributeType.EFFECT_RESISTANCE), 1e-9,
                "4 + 6 + 8 percent once");
        Assertions.assertEquals(5.0, firefly.get(AttributeType.SPEED), 1e-9, "2 + 3 speed once");

        Map<AttributeType, Double> welt = SkillTrace.sumAttributes(SkillTrace.init(1004));
        Assertions.assertEquals(0.28, welt.get(AttributeType.EFFECT_HIT_RATE), 1e-9,
                "Welt's enhanced stat rows are the active Effect Hit Rate rows");
        Assertions.assertEquals(0.0, welt.getOrDefault(AttributeType.ATTACK_PERCENT, 0.0), 1e-9,
                "the original Attack rows must not also be summed");
    }
}
