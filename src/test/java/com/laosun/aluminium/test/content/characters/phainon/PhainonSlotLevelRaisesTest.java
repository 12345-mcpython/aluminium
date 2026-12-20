package com.laosun.aluminium.test.content.characters.phainon;

import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.utils.CharacterFactory;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.test.support.BattleFixture;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** E3/E5 raise unnamed data slots (5/8/9/11) through RAISE_SKILL_LEVEL.skill_id, not a new SkillType enum value. */
public class PhainonSlotLevelRaisesTest {
    @Test
    public void eidolonThreeRaisesEnhancedBasicDataSlotEight() {
        Character e0 = started(0);
        Character e3 = started(3);
        Assertions.assertEquals(1, e0.skillLevel(e0.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON).atSlot(8, 1)),
                "E0 leaves data slot8 at its base row");
        Assertions.assertEquals(2, e3.skillLevel(e3.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON).atSlot(8, 1)),
                "E3 raises 140808 (slot8 enhanced basic) by1");
    }

    @Test
    public void eidolonFiveRaisesTransformationAndBothEnhancedSkillDataSlots() {
        Character e5 = started(5);
        var probe = e5.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON);
        Assertions.assertEquals(3, e5.skillLevel(probe.atSlot(5, 1)), "140805 (slot5 transformed talent) +2");
        Assertions.assertEquals(3, e5.skillLevel(probe.atSlot(9, 1)), "140809 (slot9 enhanced skill) +2");
        Assertions.assertEquals(3, e5.skillLevel(probe.atSlot(11, 1)), "140811 (slot11 enhanced skill) +2");
    }

    private static Character started(int eidolon) {
        Character phainon = CharacterFactory.create(1408, 80, false, null, null, eidolon);
        BattleFixture.started(new ArrayList<>(List.of(phainon)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        return phainon;
    }
}
