package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 星魂 3 and 星魂 5: 「终结技等级+2 … 普攻等级+1 … 欢愉技等级+1 …」 / 「战技等级+2 … 天赋等级+2 … 欢愉技等级+1 …」.
 *
 * <p><b>Why the ceiling is not in the rule.</b> 「最多不超过 15 级」 is the slot's own maximum, not a number this character
 * states - {@code skills.json} already says {@code max_level: 15} for slots 2/3/4/20 and 10 for slot 1. So the rule only
 * says the increment.
 *
 * <p><b>What the judge reads.</b> {@code CanHit.skillLevel(skill)} - the EFFECTIVE level, which adds the raises to the base.
 * Reading {@code Skill.getLevel()} would see a flat 1 and call every one of these rules dead (1503's file records exactly
 * that mistake).
 */
public class AhaSkillLevelsTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;

    /** 星魂 3: the Ultimate +2, and the basic attack and the Elation skill +1 each. */
    @Test
    public void theThirdEidolonRaisesUltimateCommonAndElation() {
        Levels without = new Levels(0);
        Levels eidolon3 = new Levels(3);

        Assertions.assertEquals(2, eidolon3.of(SkillType.ULTRA) - without.of(SkillType.ULTRA),
                "「终结技等级+2」");
        Assertions.assertEquals(1, eidolon3.of(SkillType.COMMON) - without.of(SkillType.COMMON),
                "「普攻等级+1」");
        Assertions.assertEquals(1, eidolon3.of(SkillType.ELATION_SKILL) - without.of(SkillType.ELATION_SKILL),
                "「欢愉技等级+1」");
        Assertions.assertEquals(0, eidolon3.of(SkillType.SKILL) - without.of(SkillType.SKILL),
                "a Skill level is 星魂 5's clause, not this one");
    }

    /** 星魂 5: the Skill and the Talent +2, and the Elation skill +1 more. */
    @Test
    public void theFifthEidolonRaisesSkillTalentAndOneMoreElation() {
        Levels eidolon3 = new Levels(3);
        Levels eidolon5 = new Levels(5);

        Assertions.assertEquals(2, eidolon5.of(SkillType.SKILL) - new Levels(0).of(SkillType.SKILL),
                "「战技等级+2」");
        Assertions.assertEquals(2, eidolon5.of(SkillType.TALENT) - new Levels(0).of(SkillType.TALENT),
                "「天赋等级+2」");
        Assertions.assertEquals(2, eidolon5.of(SkillType.ELATION_SKILL) - new Levels(0).of(SkillType.ELATION_SKILL),
                "「欢愉技等级+1」 on top of 星魂 3's +1: the bonus accumulates");
        Assertions.assertEquals(1, eidolon5.of(SkillType.ELATION_SKILL) - eidolon3.of(SkillType.ELATION_SKILL),
                "and the two Eidolons are additive, not replacing");
    }

    // ==================================================================

    private static final class Levels {
        private final Character aha;

        private Levels(int eidolonRank) {
            aha = CharacterFactory.create(AHA, LEVEL);
            aha.setEidolonRank(eidolonRank);
            Battle battle = new Battle(new ArrayList<>(List.of(aha)),
                    new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
        }

        private int of(SkillType slot) {
            return aha.skillLevel(aha.getSkills().get(slot));
        }
    }
}
