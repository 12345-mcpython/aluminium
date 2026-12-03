package com.laosun.aluminium.test.content.characters.trailblazer;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 8007 / 8008 (Remembrance Trailblazer), the LEVEL Eidolons: a data row whose id starts with {@code 18007xx} is one of
 * MEM's rows, not the Trailblazer's - so it must not raise her own slots.
 *
 * <p>Measured: the old files mapped {@code 1800703} to {@code ULTRA+1} (Eidolon 3) and {@code 1800701} to another
 * {@code COMMON+1} (Eidolon 5), i.e. a free Ultimate level and a basic attack raised twice. {@code 1800703}'s own text is
 * Mem's Elation-skill row (「使我方全体的暴击伤害提高…」), and the pair's Ultimate rows are {@code 800703/800803}, which the
 * {@code skill_add_level} table does not list at all.
 *
 * <p>The memosprite-side raises (+1 to 忆灵天赋 / 忆灵技) are registered in {@code _gaps}: they would have to land on the
 * summoned unit, which has no "raise a level" path.
 */
public class MemoryTrailblazerLevelsTest {
    private static final int LEVEL = 80;

    @Test
    public void theLevelEidolonsRaiseOnlyHerOwnSlots() {
        for (int cid : new int[]{8007, 8008}) {
            Assertions.assertAll("cid " + cid,
                    () -> Assertions.assertEquals(level(cid, 2, SkillType.ULTRA), level(cid, 3, SkillType.ULTRA), 1e-9,
                            "星魂 3 does not raise the Ultimate: 1800703 is MEM's row"),
                    () -> Assertions.assertEquals(1, level(cid, 5, SkillType.COMMON) - level(cid, 4, SkillType.COMMON),
                            1e-9, "星魂 5 raises the basic attack by exactly one, not twice"),
                    () -> Assertions.assertEquals(2, level(cid, 3, SkillType.SKILL) - level(cid, 2, SkillType.SKILL),
                            1e-9, "星魂 3 still raises the Skill by two"),
                    () -> Assertions.assertEquals(2, level(cid, 5, SkillType.ULTRA) - level(cid, 4, SkillType.ULTRA),
                            1e-9, "星魂 5 still raises the Ultimate by two"));
        }
    }

    private static double level(int cid, int eidolon, SkillType slot) {
        Character unit = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Battle battle = new Battle(List.of(unit), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        Assertions.assertNotNull(unit.getSkills().get(slot), "cid " + cid + ": has a " + slot + " row");
        return unit.skillLevel(unit.getSkills().get(slot));
    }
}
