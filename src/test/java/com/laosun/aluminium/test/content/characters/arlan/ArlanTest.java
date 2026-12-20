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
        Battle battle = BattleFixture.started(List.of(arlan), List.of(left, centre, right), fixed());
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
        Battle battle = BattleFixture.started(List.of(arlan), List.of(enemy), fixed());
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
        Battle battle = BattleFixture.started(List.of(arlan), List.of(enemy), fixed());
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
        Battle battle = BattleFixture.started(List.of(arlan), List.of(enemy), fixed());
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
        Battle battle = BattleFixture.started(List.of(arlan), List.of(enemy), fixed());

        Assertions.assertTrue(arlan.getBuffManager().debuffResistOf(DebuffClass.DOT) > 0,
                "「抵抗持续伤害类负面状态的概率提高50%」 (raises RES to DoT Debuffs by 50%)");
        Assertions.assertEquals(0.0, arlan.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9,
                "it must not become a general resistance to every debuff class");
    }

    /**
     * 行迹 抗御: entering battle at ≤50% HP resists every damage type except DOT; an enemy attack ends the effect.
     */
    @Test
    public void hisDefianceTraceResistsEverythingButDotWhenEnteringBelowHalf() {
        Enemy enemy = BattleFixture.monster();
        Character arlan = CharacterFactory.create(ARLAN, LEVEL);
        Battle battle = BattleFixture.battle(List.of(arlan), List.of(enemy), fixed());
        arlan.takeDamage(arlan.getMaxHp() * 0.6);
        battle.startBattle();
        battle.processRequests();
        Assertions.assertFalse(arlan.isDeath(), "precondition: he is alive");
        Assertions.assertTrue(arlan.getCurrentHp() <= arlan.getMaxHp() * 0.5,
                "precondition: enters battle at or below 50% HP");
        Assertions.assertTrue(arlan.getBuffManager().hasState(Battle.IMMUNE_TO_ALL_DAMAGE_EXCEPT_DOT_STATE),
                "the trace's immunity is active at battle start");

        double before = arlan.getCurrentHp();
        double resisted = battle.applyDamage(arlan, new com.laosun.aluminium.damage.Damage(enemy, arlan,
                DamageElement.PHYSICAL, com.laosun.aluminium.enums.DamageType.NORMAL, 100));
        Assertions.assertEquals(0.0, resisted, 1e-9, "a non-DOT hit is fully resisted");
        Assertions.assertEquals(before, arlan.getCurrentHp(), 1e-9, "and its HP did not move");

        double dot = battle.applyDamage(arlan, new com.laosun.aluminium.damage.Damage(enemy, arlan,
                DamageElement.FIRE, com.laosun.aluminium.enums.DamageType.DOT, 100));
        Assertions.assertTrue(dot > 0, "DOT is the exception: it still lands");
        Assertions.assertTrue(arlan.getCurrentHp() < before, "and it really costs HP");
        Assertions.assertTrue(arlan.getBuffManager().hasState(Battle.IMMUNE_TO_ALL_DAMAGE_EXCEPT_DOT_STATE),
                "a DOT tick is not an attack: the effect stays");

        // An enemy attack lands (its damage is resisted), then ENEMY_ATTACK ends the effect.
        double beforeAttack = arlan.getCurrentHp();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ENEMY_ATTACK, enemy, arlan, 1, 0));
        battle.processRequests();
        Assertions.assertFalse(arlan.getBuffManager().hasState(Battle.IMMUNE_TO_ALL_DAMAGE_EXCEPT_DOT_STATE),
                "「当阿兰受到攻击后，该效果解除」");
        double after = battle.applyDamage(arlan, new com.laosun.aluminium.damage.Damage(enemy, arlan,
                DamageElement.PHYSICAL, com.laosun.aluminium.enums.DamageType.NORMAL, 100));
        Assertions.assertTrue(after > 0, "after the attack the effect is gone and damage lands again");
        Assertions.assertTrue(arlan.getCurrentHp() < beforeAttack, "HP falls on the later hit");

        // Control: entering at full HP never applies the trace.
        Character full = CharacterFactory.create(ARLAN, LEVEL);
        Battle fullBattle = BattleFixture.started(List.of(full), List.of(BattleFixture.monster()), fixed());
        fullBattle.processRequests();
        Assertions.assertFalse(full.getBuffManager().hasState(Battle.IMMUNE_TO_ALL_DAMAGE_EXCEPT_DOT_STATE),
                "at full HP at battle start the trace does not apply");
    }

    /** 秘技: 「进入战斗后对敌方全体造成等同于阿兰 80% 攻击力的雷属性伤害」. */
    @Test
    public void hisTechniqueHitsEveryEnemyOnEntry() {
        Character arlan = CharacterFactory.create(ARLAN, LEVEL);
        Enemy first = BattleFixture.monster();
        Enemy second = BattleFixture.monster();
        Battle battle = BattleFixture.battle(List.of(arlan), List.of(first, second), fixed());
        battle.markTechniqueUsed(arlan);
        double a0 = first.getCurrentHp();
        double b0 = second.getCurrentHp();
        battle.startBattle();
        battle.processRequests();
        double aLost = a0 - first.getCurrentHp();
        double bLost = b0 - second.getCurrentHp();
        Assertions.assertTrue(aLost > 0 && bLost > 0, "the opening hit reaches every enemy: " + aLost + " / " + bLost);
        Assertions.assertEquals(aLost, bLost, aLost * 1e-6, "both enemies take the same 80% ATK instance");

        Enemy control = BattleFixture.monster();
        double c0 = control.getCurrentHp();
        Battle withoutTechnique = BattleFixture.started(List.of(CharacterFactory.create(ARLAN, LEVEL)), List.of(control), fixed());
        withoutTechnique.processRequests();
        Assertions.assertEquals(c0, control.getCurrentHp(), 1e-9, "without the technique state nothing is hit");
    }

    /**
     * 天赋「根据阿兰当前损失的生命值百分比获得伤害加成，最多使阿兰造成的伤害提高 72%」:
     * Lv10 cap 0.72 times the missing-HP fraction, read live as the bar moves.
     */
    @Test
    public void theTalentRaisesDamageBySeventyTwoPercentTimesTheMissingHpShare() {
        Character arlan = CharacterFactory.create(ARLAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(arlan), List.of(enemy), fixed());
        battle.processRequests();
        double full = arlan.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double max = arlan.getMaxHp();

        arlan.takeDamage(max * 0.5);
        double missingHalf = 1 - arlan.getCurrentHp() / max;
        double atHalf = arlan.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        Assertions.assertTrue(missingHalf > 0.4, "precondition: the fixture lost HP, missing " + missingHalf);
        Assertions.assertEquals(full + 0.72 * missingHalf, atHalf, 1e-9,
                "Lv10 talent cap 0.72 x the missing-HP share, on the live attribute read");

        arlan.takeDamage(max * 0.25);
        double missingMore = 1 - arlan.getCurrentHp() / max;
        double atQuarter = arlan.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        Assertions.assertTrue(missingMore > missingHalf, "precondition: the fixture lost more HP");
        Assertions.assertEquals(full + 0.72 * missingMore, atQuarter, 1e-9,
                "the bonus follows the CURRENT missing HP share, not the first one");
        Assertions.assertTrue(atQuarter < full + 0.72 + 1e-9, "and never exceeds the 72% cap");
    }

    /**
     * 星魂 6 second half: 「且对相邻目标的伤害倍率提高到与主目标相同的伤害倍率」 - only below half HP at E6.
     */
    @Test
    public void theSixthEidolonMatchesTheAdjacentMultiplierToTheCentre() {
        double[] belowAtSix = centreAndNeighbour(6, 0.45);
        Assertions.assertEquals(belowAtSix[0], belowAtSix[1], belowAtSix[0] * 1e-6,
                "E6 below half HP: the neighbours take the SAME multiplier as the centre");

        double[] fullAtSix = centreAndNeighbour(6, 1.0);
        Assertions.assertEquals(0.5, fullAtSix[1] / fullAtSix[0], 0.02,
                "E6 at full HP: the 160%/320% data ratio still holds (adjacent is half)");

        double[] belowAtFive = centreAndNeighbour(5, 0.45);
        Assertions.assertEquals(0.5, belowAtFive[1] / belowAtFive[0], 0.02,
                "E5 below half: no Eidolon-6 clause, adjacent is still half");
    }

    /** Returns {centre damage, average neighbour damage} for one ultimate against a centre with two neighbours. */
    private static double[] centreAndNeighbour(int eidolon, double hpFraction) {
        Character arlan = CharacterFactory.create(ARLAN, LEVEL);
        arlan.setEidolonRank(eidolon);
        Enemy left = Enemy.fromAttributes("Left Dummy", 40000, 500, 100, 90);
        Enemy centre = Enemy.fromAttributes("Centre Dummy", 40000, 500, 100, 90);
        Enemy right = Enemy.fromAttributes("Right Dummy", 40000, 500, 100, 90);
        Battle battle = BattleFixture.started(List.of(arlan), List.of(left, centre, right), fixed());
        battle.processRequests();
        arlan.takeDamage(arlan.getMaxHp() * (1 - hpFraction));
        double leftBefore = left.getCurrentHp();
        double centreBefore = centre.getCurrentHp();
        double rightBefore = right.getCurrentHp();
        battle.castImmediate(arlan.getSkills().get(SkillType.ULTRA), arlan, List.of(centre));
        battle.processRequests();
        double centreLoss = centreBefore - centre.getCurrentHp();
        double neighbourLoss = ((leftBefore - left.getCurrentHp()) + (rightBefore - right.getCurrentHp())) / 2;
        return new double[]{centreLoss, neighbourLoss};
    }


    private static Random fixed() {
        return BattleFixture.alwaysRoll(1.0);
    }
}
