package com.laosun.aluminium.test.content.characters.arlan;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.buff.DotBuff;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DebuffClass;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1008 Arlan, from his own file: his traces, and the blast shape his ultimate exposed.
 *
 * <p>The blast case asserts the DOCUMENT'S 2:1 RATIO between the centre and its neighbours. It is what found the engine bug: the branch
 * applied the centre's multiplier to the neighbours, and the skill data's second parameter (`[3.2, 1.6]`) was never read.
 */
public class ArlanTest {
    private static final int ARLAN = 1008;
    private static final int LEVEL = 80;

    /**
     * Note: "320%…and 160% to enemies adjacent to it": the neighbour takes HALF of what the centre takes.
     */
    @Test
    public void hisUltimateHitsNeighboursForHalf() {
        Character arlan = CharacterFactory.create(ARLAN, LEVEL);
        Enemy left = Enemy.fromAttributes("Left Dummy", 40000, 500, 100, 90);
        Enemy centre = Enemy.fromAttributes("Centre Dummy", 40000, 500, 100, 90);
        Enemy right = Enemy.fromAttributes("Right Dummy", 40000, 500, 100, 90);
        Battle battle = new Battle(List.of(arlan), List.of(left, centre, right), fixed());
        battle.startBattle();
        double centreBefore = centre.getCurrentHp();
        double leftBefore = left.getCurrentHp();
        double rightBefore = right.getCurrentHp();

        battle.castImmediate(arlan.getSkills().get(SkillType.ULTRA), arlan, List.of(centre));

        double centreLoss = centreBefore - centre.getCurrentHp();
        double neighbourLoss = ((leftBefore - left.getCurrentHp()) + (rightBefore - right.getCurrentHp())) / 2;
        Assertions.assertTrue(centreLoss > 0, "「对指定敌方单体造成…雷属性伤害」 (deals ... Lightning damage to a designated single enemy)");
        Assertions.assertEquals(0.5, neighbourLoss / centreLoss, 0.02,
                "「同时对其相邻目标造成等同于阿兰 160% 攻击力的雷属性伤害」 (at the same time deals Lightning damage to its adjacent targets equal to 160% of Arlan's ATK) — the data says 320%/160%: centre "
                        + centreLoss + " vs neighbours " + neighbourLoss);
    }

    /**
     * 星魂 1 / 星魂 6: 「当前生命值百分比 ≤ 50% 时，战技/终结技造成的伤害提高 10% / 20%」.
     *
     * <p>Same cast at full HP and at 45%: every other boost is zeroed (his talent's missing-HP scaling is not written, so
     * it cannot leak in), and the readings differ by exactly 1.1 / 1.2.
     */
    @Test
    public void theEidolonsRaiseSkillAndUltimateDamageBelowHalf() {
        Assertions.assertAll("星魂 1: 战技 +10% / 星魂 6: 终结技 +20% below half HP",
                () -> Assertions.assertEquals(1.1, belowHalfRatio(1, SkillType.SKILL), 1e-6, "E1: the Skill's boost"),
                () -> Assertions.assertEquals(1.2, belowHalfRatio(6, SkillType.ULTRA), 1e-6, "E6: the Ultimate's boost"));
    }

    /**
     * 星魂 2: 「施放战技、终结技时，解除自身的 1 个负面效果」 - one per cast, both slots, and nothing below rank 2.
     */
    @Test
    public void aCastShakesOffOneDebuff() {
        Assertions.assertAll("E2 dispels exactly one per cast",
                () -> Assertions.assertEquals(2, debuffsAfter(1, false), "control: E1 dispels nothing"),
                () -> Assertions.assertEquals(1, debuffsAfter(2, false), "E2: the Skill takes one of the two"),
                () -> Assertions.assertEquals(0, debuffsAfter(2, true), "E2: the Ultimate takes the other one"));
    }

    /** 【debuffs】 left after the cast(s) at the asked rank, from two Dot debuffs. */
    private static int debuffsAfter(int eidolon, boolean alsoUlt) {
        Character arlan = CharacterFactory.create(ARLAN, LEVEL);
        arlan.setEidolonRank(eidolon);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(arlan), List.of(enemy), fixed());
        battle.startBattle();
        arlan.getBuffManager().addBuff(new DotBuff(arlan, DamageElement.FIRE, 100, 3));
        arlan.getBuffManager().addBuff(new DotBuff(arlan, DamageElement.FIRE, 100, 3));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, arlan, enemy, 0, 0));
        if (alsoUlt) {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, arlan, enemy, 0, 0));
        }
        return arlan.getBuffManager().debuffCount();
    }

    /** The cast's damage at 45% HP over the same cast at full HP, at the asked rank and slot. */
    private static double belowHalfRatio(int eidolon, SkillType slot) {
        return damageAt(eidolon, slot, 0.45) / damageAt(eidolon, slot, 1.0);
    }

    private static double damageAt(int eidolon, SkillType slot, double hpFraction) {
        Character arlan = CharacterFactory.create(ARLAN, LEVEL);
        arlan.setEidolonRank(eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(arlan), List.of(enemy), fixed());
        battle.startBattle();
        battle.processRequests();
        arlan.setAttribute(AttributeType.CRIT_CHANCE, new DoubleValue(0));
        arlan.setAttribute(AttributeType.THUNDER_DAMAGE_BOOST, new DoubleValue(0));
        arlan.setAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST, new DoubleValue(0));
        arlan.setAttribute(AttributeType.SKILL_DAMAGE_BOOST, new DoubleValue(0));
        arlan.setAttribute(AttributeType.ULTIMATE_DAMAGE_BOOST, new DoubleValue(0));
        arlan.setAttribute(AttributeType.FINAL_DAMAGE_BOOST, new DoubleValue(0));
        arlan.takeDamage(arlan.getMaxHp() * (1 - hpFraction));
        double before = enemy.getCurrentHp();
        Assertions.assertTrue(battle.castImmediate(arlan.getSkills().get(slot), arlan, List.of(enemy)),
                "precondition: the cast is allowed");
        battle.processRequests();
        return before - enemy.getCurrentHp();
    }

    /**
     * Note: "消灭敌方目标时，若当前生命值百分比小于等于30%，则立即回复等同于自身生命上限20%的生命值".
     */
    @Test
    public void hisSurvivalTraceHealsOnAKillBelowThirtyPercent() {
        Character arlan = CharacterFactory.create(ARLAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(arlan), List.of(enemy), fixed());
        battle.startBattle();
        // The zones eat part of each instance, so damage him until the fraction is where the document says (bounded loop).
        for (int i = 0; i < 20 && arlan.getCurrentHp() / arlan.getMaxHp() > 0.3 && !arlan.isDeath(); i++) {
            battle.applyDamage(arlan, new com.laosun.aluminium.damage.Damage(enemy, arlan,
                    com.laosun.aluminium.enums.DamageElement.PHYSICAL,
                    com.laosun.aluminium.enums.DamageType.NORMAL, arlan.getMaxHp() * 0.25));
        }
        double before = arlan.getCurrentHp();
        Assertions.assertFalse(arlan.isDeath(), "the fixture must be alive to be healed");
        Assertions.assertTrue(arlan.getCurrentHp() / arlan.getMaxHp() <= 0.3,
                "the fixture must be below the threshold, was " + (arlan.getCurrentHp() / arlan.getMaxHp()));

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.KILL, arlan, enemy, 0, 0));

        Assertions.assertTrue(arlan.getCurrentHp() > before,
                "「立即回复等同于自身生命上限20%的生命值」 (immediately restores HP equal to 20% of his own Max HP): " + before + " -> " + arlan.getCurrentHp());
    }

    /**
     * Note: "抵抗持续伤害类负面状态的概率提高50%": the per-class resistance, and only that class.
     */
    @Test
    public void hisEnduranceTraceResistsDotOnly() {
        Character arlan = CharacterFactory.create(ARLAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(arlan), List.of(enemy), fixed());
        battle.startBattle();

        Assertions.assertTrue(arlan.getBuffManager().debuffResistOf(DebuffClass.DOT) > 0,
                "「抵抗持续伤害类负面状态的概率提高50%」 (raises RES to DoT Debuffs by 50%)");
        Assertions.assertEquals(0.0, arlan.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9,
                "it must not become a general resistance to every debuff class");
    }


    private static Random fixed() {
        return BattleFixture.alwaysRoll(1.0);
    }
}
