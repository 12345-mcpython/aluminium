package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.enums.DamageType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * acceptance: the damage types, the two game rules they carry, and lookup.
 */
public class DamageTypeTest {
    @Test
    public void valueCount() {
        // ⚠ BREAK_DOT since capture 20261224: a weakness break's DOT takes neither the boost bucket nor fatigue, unlike a
        // skill-applied DOT. Raising this number is the point of the guard.
        Assertions.assertEquals(14, DamageType.values().length);
    }

    @Test
    public void critRules() {
        Assertions.assertTrue(DamageType.NORMAL.isCrittable());
        Assertions.assertTrue(DamageType.SKILL.isCrittable());
        Assertions.assertTrue(DamageType.ULTRA.isCrittable());
        Assertions.assertTrue(DamageType.ADDITIONAL.isCrittable());
        Assertions.assertTrue(DamageType.EXTRA.isCrittable());
        Assertions.assertTrue(DamageType.TECHNIQUE.isCrittable());
        Assertions.assertTrue(DamageType.MEMORY.isCrittable());
        Assertions.assertTrue(DamageType.ELATION.isCrittable(), "elation damage does get crit stats (HSR.md §6.4)");

        Assertions.assertFalse(DamageType.BREAK.isCrittable(), "break damage never crits");
        Assertions.assertFalse(DamageType.SUPER_BREAK.isCrittable(), "super break damage never crits");
        Assertions.assertFalse(DamageType.DOT.isCrittable(), "DOT never crits");
        Assertions.assertFalse(DamageType.BREAK_DOT.isCrittable(), "break's DOT never crits");
        Assertions.assertFalse(DamageType.TRUE.isCrittable(), "true damage never crits");
    }

    @Test
    public void boostRules() {
        Assertions.assertTrue(DamageType.NORMAL.isBoostable());
        Assertions.assertTrue(DamageType.SKILL.isBoostable());
        Assertions.assertTrue(DamageType.DOT.isBoostable(), "DOT is boosted by the damage-bonus zone");

        Assertions.assertFalse(DamageType.BREAK.isBoostable(), "break damage is not boosted");
        Assertions.assertFalse(DamageType.SUPER_BREAK.isBoostable(), "super break damage is not boosted");
        Assertions.assertFalse(DamageType.TRUE.isBoostable(), "true damage is not boosted");
        Assertions.assertFalse(DamageType.ELATION.isBoostable(), "elation damage is unaffected by damage-increasing effects (HSR.md §6.5)");
        Assertions.assertFalse(DamageType.BREAK_DOT.isBoostable(), "break's DOT takes no DMG-boost bucket");
    }

    @Test
    public void fromStringIsCaseInsensitive() {
        Assertions.assertEquals(DamageType.BREAK, DamageType.fromString("break"));
        Assertions.assertEquals(DamageType.BREAK, DamageType.fromString("BREAK"));
        Assertions.assertEquals(DamageType.SUPER_BREAK, DamageType.fromString("Super_Break"));
        Assertions.assertEquals(DamageType.BREAK_DOT, DamageType.fromString("break_dot"));
    }

    @Test
    public void bothDotKindsAnswerIsDot() {
        Assertions.assertTrue(DamageType.DOT.isDot(), "an ability-applied DOT");
        Assertions.assertTrue(DamageType.BREAK_DOT.isDot(), "a weakness break's DOT");
        Assertions.assertFalse(DamageType.NORMAL.isDot(), "a normal hit is not a DOT");
        Assertions.assertFalse(DamageType.BREAK.isDot(), "the break hit itself is not its DOT tick");
    }

    @Test
    public void fromStringRejectsUnknown() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> DamageType.fromString("nope"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> DamageType.fromString(null));
    }

    /**
     * ⭐ TALENT behaves as ADDITIONAL does, in every mechanical way.
     *
     * <p>It exists to NAME a Talent's follow-up, not to change one: a Talent's damage IS additional damage, so it crits and is
     * boostable exactly as `ADDITIONAL` is, and it collects the follow-up boost. A difference in any of those would silently move
     * damage numbers, which is why it is asserted rather than assumed.
     */
    @Test
    public void talentFollowsAdditionalRules() {
        Assertions.assertEquals(DamageType.ADDITIONAL.isCrittable(), DamageType.TALENT.isCrittable(),
                "a Talent's follow-up crits exactly as additional damage does");
        Assertions.assertEquals(DamageType.ADDITIONAL.isBoostable(), DamageType.TALENT.isBoostable(),
                "and the damage-bonus zone applies to it in exactly the same way");
        Assertions.assertEquals(DamageType.TALENT, DamageType.fromString("talent"),
                "the string table resolves it");
        Assertions.assertEquals(DamageType.TALENT, DamageType.fromString("TALENT"),
                "case-insensitively, like every other entry");
    }
}
