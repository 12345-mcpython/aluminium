package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1414 丹恒•腾荒's Skill: 「重复获得丹恒•腾荒的护盾时，护盾量<b>可以叠加</b>，最高不超过当前战技提供的护盾量的 <b>300%</b>」.
 *
 * <p><b>Why a party of ONE.</b> The sentence was unreachable for several rounds because the shield had two authors - the engine's
 * {@code Defence} delivery and a content rule - so the aimed ally was written twice while the caster once. That duplicate is gone
 * (the curated entry was dropped, and {@code CAST_SKILL} now accepts a rule-delivered cast), so the party loop cannot be a variable.
 *
 * <p><b>Each cast reaches the same amount.</b> The source removes the old Bondmate mark (and with it Shenxiu's ATK buff) from
 * everyone before the new shield is computed, so the Skill reads the same ATK every time. The criterion therefore asserts what
 * the sentence actually says: <b>each cast ADDS one Skill shield</b> and the third reaches exactly <b>300%</b>; later casts do
 * not grow past it.
 */
public class ShieldStackingTest {
    private static final int DHPT = 1414;
    private static final int LEVEL = 80;

    @Test
    public void repeatedCastsStackAndStopAtTheCeiling() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Enemy enemy = BattleFixture.monster();
        enemy.setMaxStance(100_000);
        enemy.setStance(100_000);
        Battle battle = BattleFixture.started(List.of(dhpt), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        Assertions.assertEquals(0.0, dhpt.getShield(), 1e-9, "precondition: he starts with no shield");

        double attackAtCast = dhpt.getAttribute(AttributeType.ATTACK).get();
        double oneCast = attackAtCast * 0.2 + 400;
        double ceiling = oneCast * 3;
        List<Double> shields = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(dhpt));
            battle.processRequests();
            shields.add(dhpt.getShield());
        }
        System.out.println("[1414-stack] atk=" + attackAtCast + " oneCast=" + oneCast + " ceiling=" + ceiling + " shields=" + shields);

        for (int i = 0; i < 3; i++) {
            Assertions.assertEquals((i + 1) * oneCast, shields.get(i), oneCast * 1e-9,
                    "「护盾量可以叠加」 - cast " + (i + 1) + " adds exactly one Skill shield: " + shields);
        }
        for (int i = 3; i < 6; i++) {
            Assertions.assertEquals(ceiling, shields.get(i), oneCast * 1e-9,
                    "「最高不超过当前战技提供的护盾量的 300%」: cast " + (i + 1) + " stops at the ceiling");
        }
    }
}
