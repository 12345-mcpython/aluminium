package com.laosun.aluminium.test.data;

import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.data.TriggerTables;
import com.laosun.aluminium.model.Skill;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The current (强化后) skill rows are a data fact; using them is a content decision (the
 * {@code enhanced_skills} flag). 1102 Seele is the first migrated reader.
 */
public class EnhancedSkillRowsTest {

    @Test
    public void theFlagIsOptInAndTheCurrentRowsAreReadable() {
        Assertions.assertTrue(TriggerTables.of(1102).isEnhancedSkills(),
                "1102's content declares enhanced_skills");
        Assertions.assertFalse(TriggerTables.of(1001).isEnhancedSkills(),
                "a character whose clauses are still written against the old version keeps the base rows");

        GameData data = GameData.load();
        Skill base = data.skillsFor(1102, false).get(1102).get(2);
        Skill current = data.skillsFor(1102, true).get(1102).get(2);
        Assertions.assertEquals(2.2, base.paramList().get(9).getFirst(), 1e-9,
                "the base Skill row at Lv10 is 220%");
        Assertions.assertEquals(3.6, current.paramList().get(9).getFirst(), 1e-9,
                "the current enhanced row at Lv10 is 360%");
    }

    @Test
    public void askingForCurrentRowsForANonEnhancedCharacterFailsLoudly() {
        GameData data = GameData.load();
        Assertions.assertThrows(IllegalArgumentException.class, () -> data.skillsFor(1001, true),
                "1001 has no rows in enhanced_skills.json; a content flag must not quietly fall back to the old row");
    }
}
