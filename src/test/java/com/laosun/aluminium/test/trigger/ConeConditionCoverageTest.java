package com.laosun.aluminium.test.trigger;

import com.laosun.compare.ConditionLiteralsGenerator;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * The conditions of every pinned cone rule, asserted against the text.
 *
 * <p>A fourth mutation layer (rewriting a rule's "when") stayed green for seventeen of these, because the cone
 * judges asserted effects but never conditions. Conditions decide WHEN a rule is in force, so a wrong one makes a rule
 * fire at the wrong time while every numeric assertion still passes.
 *
 * <p>Note: Measured: the parser LOWERS the attribute name, so the condition text the engine produces is
 * {@code self_attr:breaking_effect >= 1.5} even though the content writes it in upper case.
 *
 * <p>The pinned conditions live in {@code src/test/resources/golden/cone-condition-literals.txt} and are regenerated
 * by {@link ConditionLiteralsGenerator}; each line is read on wearer 1210 at level 80, exactly as this guard did when
 * it held the literals itself.
 */
public class ConeConditionCoverageTest {

    @Test
    public void everyShippedConeRuleStatesWhatItWaitsFor() throws Exception {
        List<String> lines = Files.readAllLines(ConditionLiteralsGenerator.CONE_FILE, StandardCharsets.UTF_8);
        int checked = 0;
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] key = ConditionLiteralsGenerator.keyOf(line);
            Assertions.assertEquals(3, key.length,
                    "a golden line must read `<cone id> <event> <rule id prefix> | <conditions>`: " + line);
            String recomputed = ConditionLiteralsGenerator.coneLine(Integer.parseInt(key[0]), key[1], key[2]);
            Assertions.assertEquals(recomputed, line,
                    key[0] + " " + key[2] + ": the pinned conditions no longer match the compiled table - run the "
                            + "regenerateConditions task and read the diff");
            checked++;
        }
        Assertions.assertTrue(checked >= 8,
                "the golden file pins only " + checked + " cone rules; a file this small means keys were lost");
        System.out.println("[condition-literals] checked " + checked + " cone rules");
    }
}
