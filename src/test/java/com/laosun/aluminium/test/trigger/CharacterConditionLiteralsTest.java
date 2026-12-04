package com.laosun.aluminium.test.trigger;

import com.laosun.compare.ConditionLiteralsGenerator;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * Every pinned character rule's conditions, written out LITERALLY.
 *
 * <p>Note: Why literal: a judge that compares the file against the compiled table stays green when a mutation changes
 * both sides together (measured). To catch "the content itself was changed" the expectation must live outside the
 * engine, so it lives in {@code src/test/resources/golden/character-condition-literals.txt}. The literals are the
 * parser's spelling: attribute names lowered, integral thresholds given a decimal point.
 *
 * <p><b>Why a golden file and not hundreds of Java literals.</b> These conditions used to be one
 * {@code assertRule(...)} call each, so changing one rule's {@code when} meant rewriting the file by hand. The
 * conditions are now regenerated from the compiled tables by {@link ConditionLiteralsGenerator}, and this guard
 * asserts that the file still matches what the engine produces. WHICH rules are pinned stays a human decision: the
 * keys are the set a mutation sweep was caught on, accumulated over time.
 */
public class CharacterConditionLiteralsTest {

    @Test
    public void everyRuleWaitsForExactlyWhatItSays() throws Exception {
        List<String> lines = Files.readAllLines(ConditionLiteralsGenerator.CHARACTER_FILE, StandardCharsets.UTF_8);
        int checked = 0;
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] key = ConditionLiteralsGenerator.keyOf(line);
            Assertions.assertEquals(3, key.length,
                    "a golden line must read `<cid> <event> <rule id> | <conditions>`: " + line);
            String recomputed = ConditionLiteralsGenerator.characterLine(Integer.parseInt(key[0]), key[1], key[2]);
            Assertions.assertEquals(recomputed, line,
                    key[0] + " " + key[2] + ": the pinned conditions no longer match the compiled table - run the "
                            + "regenerateConditions task and read the diff");
            checked++;
        }
        Assertions.assertTrue(checked >= 380,
                "the golden file pins only " + checked + " rules; the sweep that built it pinned 382, so a file this "
                        + "small means keys were lost");
        System.out.println("[condition-literals] checked " + checked + " character rules");
    }
}
