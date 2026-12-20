package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1414 Dan Heng - Permansor Terrae, from his own file: ATK-scaled shields and the Bondmate designation.
 *
 * <p>The shield case asserts the DOCUMENT'S arithmetic - 20.00% of his ATK plus 400 - which needs the new `owner_attack` scale; the mutation that drops the
 * flat addend makes it red.
 */
public class PermansorTerraeTest {
    private static final int DHPT = 1414;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * Note: "抵消等同于丹恒-腾荒20.00%攻击力+400伤害的护盾，持续3回合" (a shield absorbing damage equal to 20.00% of Dan Heng - Permansor Terrae's ATK + 400, for 3 turns).
     */
    @Test
    public void hisSkillShieldsThePartyForAShareOfHisAttackPlusAFlatNumber() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), fixed());
        double expected = dhpt.getAttribute(AttributeType.ATTACK).get() * 0.2 + 400;

        battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(ally));

        Assertions.assertTrue(ally.getShield() > 0, "「为我方全体提供…char:1001/shield」 (a shield for all of our side) -- the designated ally");
        Assertions.assertEquals(expected, ally.getShield(), expected * 0.02,
                "「抵消等同于丹恒•腾荒20.00%攻击力+400伤害的护盾」 (a shield that absorbs damage equal to 20.00% of Dan Heng - Permansor Terrae's ATK + 400): expected " + expected + ", shield " + ally.getShield());
        Assertions.assertTrue(ally.getBuffManager().hasState("char:1414/comrade"), "\"makes a designated single ally the Bondmate (【char:1414/comrade】)\" (「使指定我方单体角色成为【char:1414/comrade】」)");
    }

    /**
     * Note: The ultimate states the same shield, so the party is covered even without the Skill.
     */
    @Test
    public void hisUltimateAlsoShieldsTheParty() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), fixed());

        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(enemy));

        Assertions.assertTrue(ally.getShield() > 0, "「为我方全体提供…char:1001/shield」 (a shield for all of our side)");
    }

    /** Eidolon 1: the Ultimate restores one skill point and gives the Bondmate +18% all-type RES PEN for 3 turns. */
    @Test
    public void hisFirstEidolonRestoresASkillPointAndPiercesForTheBondmate() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(1);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), fixed());
        battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(ally));
        Assertions.assertTrue(ally.getBuffManager().hasState("char:1414/comrade"), "precondition: ally is the Bondmate");
        double before = ally.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        int spBefore = battle.getSkillPoints();
        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(enemy));
        Assertions.assertEquals(spBefore + 1, battle.getSkillPoints(), "the Ultimate restores 1 skill point at E1");
        Assertions.assertEquals(before + 0.18, ally.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "the Bondmate gains 18% all-type RES PEN");

        Character noEidolon = CharacterFactory.create(DHPT, LEVEL);
        Character other = CharacterFactory.create(ALLY, LEVEL);
        Battle e0 = BattleFixture.started(List.of(noEidolon, other), List.of(BattleFixture.monster()), fixed());
        e0.castImmediate(noEidolon.getSkills().get(SkillType.SKILL), noEidolon, List.of(other));
        int e0Sp = e0.getSkillPoints();
        double e0Before = other.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        e0.castImmediate(noEidolon.getSkills().get(SkillType.ULTRA), noEidolon,
                List.of(e0.enemyUnits().getFirst()));
        Assertions.assertEquals(e0Sp, e0.getSkillPoints(), "E0 gets no skill point from the Ultimate");
        Assertions.assertEquals(e0Before, other.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "E0 gives the Bondmate no penetration");
    }


    private static Random fixed() {
        return BattleFixture.alwaysRoll(1.0);
    }
}
