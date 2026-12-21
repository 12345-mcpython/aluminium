package com.laosun.aluminium.test.content.characters.Sparxie;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 1501 Sparxie (火花), every clause of her page: the basic/skill/enhanced rows, the live-stream trap state machine,
 * the Talent's Elation riders, the Ultimate's mixed base, her three traces and her six Eidolons.
 */
public class SparxieTest {
    private static final int SPARXIE = 1501;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final String LIVESTREAM = "char:1501/livestream";
    private static final String TRAP = "char:1501/trap_count";
    private static final String THRILL = "char:1501/thrill";
    private static final String LAUGH = "elation:punchline";
    private static final String GIFT = "elation:certified_banger";
    private static final String AHA = "elation:aha_instant";

    /**
     * Note: The technique hits and restores exactly two Skill Points, and only when declared.
     */
    @Test
    public void theTechniqueHitsAndRestoresSkillPoints() {
        Character sparxie = CharacterFactory.create(SPARXIE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(sparxie), List.of(enemy), fixed());
        battle.markTechniqueUsed(sparxie);
        double before = enemy.getCurrentHp();

        battle.startBattle();

        Assertions.assertTrue(before - enemy.getCurrentHp() > 0,
                "「对敌方全体造成等同于火花50%攻击力的火属性伤害」 (Fire damage to all enemies equal to 50% of Sparxie (火花)'s ATK)");

        Character plain = CharacterFactory.create(SPARXIE, LEVEL);
        Enemy enemy2 = BattleFixture.monster();
        Battle plainBattle = new Battle(List.of(plain), List.of(enemy2), fixed());
        double untouched = enemy2.getCurrentHp();
        plainBattle.startBattle();
        Assertions.assertEquals(untouched, enemy2.getCurrentHp(), 1e-9,
                "「使用秘技后」 (after using the Technique) -- undeclared, so nothing");
    }

    /**
     * Note: Exactly two Skill Points: spend two first so the pool's cap cannot clamp the grant, then observe it in isolation.
     */
    @Test
    public void theTechniqueGrantsExactlyTwoSkillPoints() {
        Character sparxie = CharacterFactory.create(SPARXIE, LEVEL);
        Character ally = CharacterFactory.create(1002, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(sparxie, ally), List.of(enemy), fixed());
        battle.markTechniqueUsed(sparxie);
        battle.startBattle();

        // Make room: the pool has a cap, so an unspent pool could clamp a +2 into a smaller gain.
        Assertions.assertTrue(battle.spendSkillPoint(), "the fixture must have a point to spend");
        Assertions.assertTrue(battle.spendSkillPoint(), "and a second one");
        int before = battle.getSkillPoints();

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.BATTLE_START, sparxie, sparxie, 0, 0));

        Assertions.assertEquals(before + 2, battle.getSkillPoints(),
                "\"and restores 2 Skill Points to our side\" (「并为我方恢复2个战技点」): " + before + " -> " + battle.getSkillPoints());
    }

    // ------------------------------------------------------------------ the live stream

    /**
     * 战技: opens the livestream, turns Basic ATK into the enhanced row (slot 8) and the Skill button into the repeated
     * trap (slot 9), counts the trap it triggers once, and is cost-neutral (paid then refunded). The gift is the gray
     * one here (index 1) so that no extra Skill Point comes from the red gift.
     */
    @Test
    public void theSkillOpensTheLivestreamReplacesBothRowsAndRefundsThePoint() {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        int spBefore = battle.getSkillPoints();
        int laughsBefore = battle.partyResourceValue(LAUGH);

        Assertions.assertTrue(useSkill(battle, her, SkillType.SKILL, e), "precondition: the skill casts");

        Assertions.assertAll(
                () -> Assertions.assertTrue(her.getBuffManager().hasState(LIVESTREAM), "「开启直播连线」"),
                () -> Assertions.assertEquals(8, her.getSkills().get(SkillType.COMMON).getSkillSlot(),
                        "「使普攻变为【百花齐放，胜者独享！】」 = REPLACE_SKILL COMMON -> data slot 8"),
                () -> Assertions.assertEquals(9, her.getSkills().get(SkillType.SKILL).getSkillSlot(),
                        "the Skill button becomes the repeated 【互动陷阱】 row (slot 9)"),
                () -> Assertions.assertEquals(1, her.getResources().value(TRAP), "「并发动1次【互动陷阱】」"),
                () -> Assertions.assertEquals(spBefore, battle.getSkillPoints(),
                        "「施放本技能不视为使用战技」: paid 1 and refunded 1 - net zero"),
                () -> Assertions.assertEquals(laughsBefore + 1, battle.partyResourceValue(LAUGH),
                        "the gray gift (index 1) pays 「1个笑点」"));
    }

    /**
     * 「施放本技能不视为使用战技」: a SKILL_CAST listener does not fire for either the live-stream skill or the trap.
     * Control: the same witness DOES fire for a normal Skill cast by the ally.
     */
    @Test
    public void theLivestreamSkillAndTheTrapAreNotAnnouncedAsSkillCasts() {
        Battle battle = battle(0, List.of(CharacterFactory.create(ALLY, LEVEL)), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Character ally = battle.characters().get(1);
        Enemy e = battle.enemyUnits().getFirst();
        witnessSkillCasts(ally);
        String witness = "witness:skill_cast";

        Assertions.assertTrue(useSkill(battle, her, SkillType.SKILL, e));
        Assertions.assertFalse(ally.getBuffManager().hasState(witness),
                "1501/2 not_a_skill: the live-stream Skill raises no SKILL_CAST");
        Assertions.assertTrue(useSkill(battle, her, SkillType.SKILL, e), "the trap row is now the Skill button");
        Assertions.assertFalse(ally.getBuffManager().hasState(witness),
                "1501/9 not_a_skill: the repeated trap raises no SKILL_CAST either");
        Assertions.assertTrue(useSkill(battle, ally, SkillType.SKILL, e),
                "control: the ally's own, ordinary Skill still casts");
        Assertions.assertTrue(ally.getBuffManager().hasState(witness),
                "control: the same SKILL_CAST witness fires for a normal Skill");
    }

    /**
     * 强化普攻「结算直播连线结果」: the state ends, both slots come back, and the trap counter is spent to zero.
     */
    @Test
    public void theEnhancedBasicFinalizesTheLivestream() {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        useSkill(battle, her, SkillType.SKILL, e);
        useSkill(battle, her, SkillType.SKILL, e);
        Assertions.assertEquals(2, her.getResources().value(TRAP), "precondition: two traps used");

        Assertions.assertTrue(useSkill(battle, her, SkillType.COMMON, e), "the enhanced Basic ATK casts");

        Assertions.assertAll(
                () -> Assertions.assertFalse(her.getBuffManager().hasState(LIVESTREAM), "the livestream state is removed"),
                () -> Assertions.assertEquals(1, her.getSkills().get(SkillType.COMMON).getSkillSlot(),
                        "Basic ATK is restored to 泽芝"),
                () -> Assertions.assertEquals(2, her.getSkills().get(SkillType.SKILL).getSkillSlot(),
                        "the Skill slot is restored to 龙力自在 / 尖叫！"),
                () -> Assertions.assertEquals(0, her.getResources().value(TRAP), "the trap count is cleared"));
    }

    /**
     * 「最多发动20次」: the initial trap is #1, nineteen more are accepted, and the twentieth row refuses another.
     */
    @Test
    public void theTrapCanBeUsedTwentyTimesInAllAndThenRefuses() {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        useSkill(battle, her, SkillType.SKILL, e);
        for (int use = 2; use <= 20; use++) {
            Assertions.assertTrue(useSkill(battle, her, SkillType.SKILL, e),
                    "trap use #" + use + " is inside the stated cap of 20");
            Assertions.assertEquals(use, her.getResources().value(TRAP), "trap count after #" + use);
        }
        Assertions.assertFalse(useSkill(battle, her, SkillType.SKILL, e),
                "the 21st 【互动陷阱】 is refused by castable_when (trap_count < 20)");
        Assertions.assertEquals(20, her.getResources().value(TRAP), "and the refused cast leaves the counter at 20");
    }

    /**
     * 「随机获得一种礼物」: red (index 0) pays 2 笑点 and 2 战技点; gray (index 1) pays 1 笑点 and no point.
     */
    @Test
    public void theTwoGiftBranchesPayTheirStatedRewards() {
        Battle red = battle(0, List.of(), roll(1.0, 0));
        Character herRed = red.characters().getFirst();
        int laughsRed = red.partyResourceValue(LAUGH);
        int spRed = red.getSkillPoints();
        Assertions.assertTrue(useSkill(red, herRed, SkillType.SKILL, red.enemyUnits().getFirst()));

        Battle gray = battle(0, List.of(), roll(1.0, 1));
        Character herGray = gray.characters().getFirst();
        int laughsGray = gray.partyResourceValue(LAUGH);
        int spGray = gray.getSkillPoints();
        Assertions.assertTrue(useSkill(gray, herGray, SkillType.SKILL, gray.enemyUnits().getFirst()));

        Assertions.assertAll(
                () -> Assertions.assertEquals(laughsRed + 2, red.partyResourceValue(LAUGH),
                        "【红红火火】: 「2个笑点」"),
                () -> Assertions.assertEquals(spRed + 2, red.getSkillPoints(),
                        "【红红火火】: 「2个战技点」 (paid 1, refunded 1, gift +2 = +2 net)"),
                () -> Assertions.assertEquals(laughsGray + 1, gray.partyResourceValue(LAUGH),
                        "【恍恍惚惚】: 「1个笑点」"),
                () -> Assertions.assertEquals(spGray, gray.getSkillPoints(),
                        "【恍恍惚惚】: no Skill Point"));
    }

    // ------------------------------------------------------------------ enhanced Basic ATK

    /**
     * 「每发动1次【互动陷阱】…主目标伤害倍率提高20%，相邻目标提高10%」: with one trap the main hit is x1.2 of the plain
     * Basic ATK, with two traps x1.4. (No 【好活当赏】 here, so only the ATK portion moves.)
     */
    @Test
    public void theEnhancedBasicMultiplierRisesByTwentyPercentPerTrap() {
        double plain = damageOfPlainBasic();
        double oneTrap = damageOfEnhancedBasicWithTraps(1);
        double twoTraps = damageOfEnhancedBasicWithTraps(2);
        System.out.println("[1501] plain basic=" + plain + " one trap=" + oneTrap + " (" + oneTrap / plain
                + ") two traps=" + twoTraps + " (" + twoTraps / plain + ")");
        Assertions.assertAll(
                () -> Assertions.assertEquals(1.2, oneTrap / plain, 1e-9,
                        "1 trap: main multiplier 100% -> 120%"),
                () -> Assertions.assertEquals(1.4, twoTraps / plain, 1e-9,
                        "2 traps: 100% -> 140%"));
    }

    /**
     * Talent while holding 【好活当赏】: the enhanced Basic ATK adds 40% to the designated target and 20% to each
     * adjacent target - both as Fire Elation DMG (elation_base x the row's share). Measured as the per-target HP delta
     * added by the gift; its ratio main : adjacent is 2 : 1.
     */
    @Test
    public void holdingCertifiedBangerAddsMainAndAdjacentElationDamage() {
        double[] plain = enhancedBasicPerEnemy(false);
        double[] held = enhancedBasicPerEnemy(true);
        int center = plain[0] > plain[1] ? (plain[0] > plain[2] ? 0 : 2) : (plain[1] > plain[2] ? 1 : 2);
        double mainDelta = held[center] - plain[center];
        double adj1Delta = held[(center + 1) % 3] - plain[(center + 1) % 3];
        double adj2Delta = held[(center + 2) % 3] - plain[(center + 2) % 3];
        double baseElation = 7535.107;
        double boost = 1 + 0.28;
        double trapMultiplier = 1.2;
        // The rider is added to the base, so the one-trap multiplier (x1.2) applies to it too.
        double expectedAdjacent = baseElation * 0.2 * boost * trapMultiplier;
        // The center also receives the one extra 20% Elation hit per trap used (ATTACK_FINISHED rider), which is a
        // separate instance and is NOT multiplied by the enhanced basic's multiplier.
        double extraPerTrapHit = baseElation * 0.2 * boost;
        double expectedMain = baseElation * 0.4 * boost * trapMultiplier + extraPerTrapHit;
        System.out.println("[1501] plain=" + java.util.Arrays.toString(plain) + " held=" + java.util.Arrays.toString(held)
                + " center=" + center + " mainDelta=" + mainDelta + " adjDelta=" + adj1Delta + "," + adj2Delta);
        Assertions.assertAll(
                () -> Assertions.assertEquals(expectedMain, mainDelta, 0.01,
                        "main target: 40% Fire Elation DMG (elation_base x 0.4 x (1 + 欢愉度 0.28))"),
                () -> Assertions.assertEquals(expectedAdjacent, adj1Delta, 0.01,
                        "adjacent target: 20% Fire Elation DMG"),
                () -> Assertions.assertEquals(expectedAdjacent, adj2Delta, 0.01,
                        "each adjacent target gets its own 20% rider"),
                () -> Assertions.assertEquals(2.0, (mainDelta - extraPerTrapHit) / adj1Delta, 1e-6,
                        "the two shares keep their 40% : 20% ratio"));
    }

    /**
     * 「每发动1次【互动陷阱】会使强化普攻攻击时…额外造成1次20%的火属性欢愉伤害」: one trap -> one extra Elation
     * instance, two traps -> two; without 【好活当赏】 the clause is silent (0).
     */
    @Test
    public void eachTrapUsedAddsOneExtraElationInstanceToTheEnhancedBasic() {
        Assertions.assertEquals(0, extraElationInstances(1, false),
                "the whole talent block is gated on holding 【好活当赏】");
        Assertions.assertEquals(1, extraElationInstances(1, true),
                "one 【互动陷阱】 -> one extra 20% Fire Elation instance");
        Assertions.assertEquals(2, extraElationInstances(2, true),
                "two traps -> two extra instances");
    }

    // ------------------------------------------------------------------ Ultimate and Elation skill

    /**
     * 终结技「获得2个笑点」 plus its 行迹 tier for a lone Elation character (+2): +4 in all for a solo Sparxie.
     * The mixed base 「（0.60*欢愉度+50.00%）攻击力」 is pinned against damage.getSkillBaseValue().
     */
    @Test
    public void theUltimateGainsLaughsAndPricesItsMixedElationBase() {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        double[] base = {-1};
        battle.addDamageObserver((damage, applied, loss, shield, died) -> {
            if (base[0] < 0 && damage.getAttacker() == her && damage.getCastCategory() == com.laosun.aluminium.enums.SkillCategory.ULTRA) {
                base[0] = damage.getSkillBaseValue();
            }
        });
        int laughsBefore = battle.partyResourceValue(LAUGH);
        her.setCurrentEnergy(her.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(her, List.of(e)));
        battle.processRequests();

        double atk = her.getAttribute(AttributeType.ATTACK).get();
        double degree = her.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
        System.out.println("[1501] ult base=" + base[0] + " expected=" + atk * (0.5 + 0.6 * degree)
                + " atk=" + atk + " degree=" + degree + " laughs " + laughsBefore + " -> " + battle.partyResourceValue(LAUGH));
        Assertions.assertAll(
                () -> Assertions.assertEquals(laughsBefore + 4, battle.partyResourceValue(LAUGH),
                        "2 from the Ultimate itself + 2 from 行迹 炫目 tier 1 (one Elation character)"),
                () -> Assertions.assertEquals(atk * (0.5 + 0.6 * degree), base[0], 1e-6,
                        "「等同于火花（0.60*欢愉度+50.00%）攻击力的火属性伤害」: 0.5*ATK + 0.6*欢愉度*ATK"));
    }

    /**
     * 天赋: while holding 【好活当赏】, the Ultimate also deals 48% Fire Elation DMG to all enemies (row #2 = TALENT:1).
     */
    @Test
    public void holdingCertifiedBangerAddsTheUltimatesElationDamage() {
        double plain = ultimateDamage(false);
        double held = ultimateDamage(true);
        double expected = 7535.107 * 0.48 * (1 + 0.28);
        System.out.println("[1501] ult damage plain=" + plain + " held=" + held + " delta=" + (held - plain));
        Assertions.assertAll(
                () -> Assertions.assertEquals(expected, held - plain, 2.0,
                        "「施放终结技可对敌方全体造成48%的火属性欢愉伤害」: elation_base x 0.48 x (1+欢愉度)"),
                () -> Assertions.assertTrue(plain > 0, "the Ultimate itself still deals its ATK damage"));
    }

    /**
     * 欢愉技: gains 2 【爆点】 (ELATION_SKILL:3) and deals its curated damage.
     */
    @Test
    public void theElationSkillGrantsTwoThrill() {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        int before = her.getResources().value(THRILL);
        double hp = e.getCurrentHp();
        battle.setCurrentMove(new Signal(her));
        Assertions.assertTrue(battle.useSkill(her.getSkills().get(SkillType.ELATION_SKILL), List.of(e)),
                "precondition: the Elation skill casts");
        battle.processRequests();
        System.out.println("[1501] elation skill dealt " + (hp - e.getCurrentHp()) + " and thrill "
                + before + " -> " + her.getResources().value(THRILL));
        Assertions.assertAll(
                () -> Assertions.assertEquals(before + 2, her.getResources().value(THRILL),
                        "「使火花获得2个【爆点】」"),
                () -> Assertions.assertTrue(hp - e.getCurrentHp() > 0, "the curated row deals its AoE + bounce damage"));
    }

    // ------------------------------------------------------------------ traces

    /**
     * 行迹 甜蜜！笑点签售会: every point of ATK above 2000 adds 0.05% (0.0005) of 欢愉度, capped at 80%.
     */
    @Test
    public void theSweetSigningTraceRaisesElationByAttackOverTwoThousand() {
        double below = elationDegreeWithBonusAttack(0.0);
        double mid = elationDegreeWithBonusAttack(1600.0);
        double capped = elationDegreeWithBonusAttack(5000.0);
        double statTraces = 0.28;
        System.out.println("[1501] elation below=" + below + " mid=" + mid + " capped=" + capped);
        Assertions.assertAll(
                () -> Assertions.assertEquals(statTraces, below, 1e-9, "ATK <= 2000: the trace adds nothing"),
                () -> Assertions.assertEquals(statTraces + (640.332 + 1600.0 - 2000.0) * 0.0005, mid, 1e-6,
                        "每超过100点攻击力 +5%（0.0005 per point）"),
                () -> Assertions.assertEquals(statTraces + 0.80, capped, 1e-6, "最多提高80.00%"));
    }

    /**
     * 行迹 炫目！人设万花筒: Elation-path party size 1 / 2 / 3+ pays 2/4/8 笑点 and 1/1/4 【爆点】 on her Ultimate.
     */
    @Test
    public void theGorgeousTracePaysByTheNumberOfElationCharacters() {
        Battle one = battle(0, List.of(), roll(1.0, 1));
        Character herOne = one.characters().getFirst();
        one.partyResource(LAUGH).gain(0);
        herOne.setCurrentEnergy(herOne.getMaxEnergy());
        Assertions.assertTrue(one.castUltra(herOne, List.of(one.enemyUnits().getFirst())));
        one.processRequests();

        Battle two = battle(0, List.of(CharacterFactory.create(1502, LEVEL)), roll(1.0, 1));
        Character herTwo = two.characters().getFirst();
        herTwo.setCurrentEnergy(herTwo.getMaxEnergy());
        Assertions.assertTrue(two.castUltra(herTwo, List.of(two.enemyUnits().getFirst())));
        two.processRequests();

        Battle three = battle(0, List.of(CharacterFactory.create(1502, LEVEL), CharacterFactory.create(1503, LEVEL)),
                roll(1.0, 1));
        Character herThree = three.characters().getFirst();
        herThree.setCurrentEnergy(herThree.getMaxEnergy());
        Assertions.assertTrue(three.castUltra(herThree, List.of(three.enemyUnits().getFirst())));
        three.processRequests();

        Assertions.assertAll(
                () -> Assertions.assertEquals(2 + 2, one.partyResourceValue(LAUGH), "1 Elation character: +2 笑点"),
                () -> Assertions.assertEquals(1, herOne.getResources().value(THRILL), "... and +1 爆点"),
                () -> Assertions.assertEquals(2 + 4, two.partyResourceValue(LAUGH), "2 Elation characters: +4 笑点"),
                () -> Assertions.assertEquals(1, herTwo.getResources().value(THRILL), "... and +1 爆点"),
                () -> Assertions.assertEquals(2 + 8, three.partyResourceValue(LAUGH), "3 Elation characters: +8 笑点"),
                () -> Assertions.assertEquals(4, herThree.getResources().value(THRILL), "... and +4 爆点"));
    }

    /**
     * 行迹 沸腾！真伪调色盘: each 笑点 gives the WHOLE party +8% CRIT DMG, capped at 80%.
     */
    @Test
    public void theBoilingPaletteTraceRaisesPartyCritDamagePerLaugh() {
        Battle battle = battle(0, List.of(CharacterFactory.create(ALLY, LEVEL)), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Character ally = battle.characters().get(1);
        double herBase = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        double allyBase = ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        battle.partyResource(LAUGH).gain(3);
        double herThree = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        double allyThree = ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        battle.partyResource(LAUGH).gain(20);
        double herMany = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        System.out.println("[1501] crit baseline her=" + herBase + " ally=" + allyBase + " at 3=" + herThree + "/"
                + allyThree + " at 23=" + herMany);
        Assertions.assertAll(
                () -> Assertions.assertEquals(herBase + 0.24, herThree, 1e-6, "3 笑点 -> +24% for 火花 herself"),
                () -> Assertions.assertEquals(allyBase + 0.24, allyThree, 1e-6, "and for the whole party (ally)"),
                () -> Assertions.assertEquals(herBase + 0.80, herMany, 1e-6, "capped at 80%"));
    }

    // ------------------------------------------------------------------ Eidolons

    /**
     * 星魂 1: when Aha Instant ends, +5 笑点; each 笑点 gives all allies +1.5% All-Type RES PEN, capped at 15%.
     */
    @Test
    public void eidolonOnePaysFiveLaughsAndTurnsThemIntoAllTypeResPenetration() {
        Battle battle = battle(1, List.of(CharacterFactory.create(ALLY, LEVEL)), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Character ally = battle.characters().get(1);
        endTheAhaMoment(her, battle);
        int laughsAfter = battle.partyResourceValue(LAUGH);
        double herPen = her.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        double allyPen = ally.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        battle.partyResource(LAUGH).gain(20);
        double capped = ally.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        System.out.println("[1501] E1 laughs=" + laughsAfter + " pen her=" + herPen + " ally="
                + allyPen + " capped=" + capped);
        Assertions.assertAll(
                () -> Assertions.assertEquals(5, laughsAfter, "阿哈时刻结束: 「获得5个笑点」"),
                () -> Assertions.assertEquals(5 * 0.015, herPen, 1e-6, "5 笑点 -> 7.5% RES PEN (self)"),
                () -> Assertions.assertEquals(5 * 0.015, allyPen, 1e-6, "…for all allies"),
                () -> Assertions.assertEquals(0.15, capped, 1e-6, "capped at 15%"));

        double e0Pen = penetrationAtEidolon0AfterGainingLaughs();
        Assertions.assertEquals(0, e0Pen, 1e-9, "control: E0 has no such penetration");
    }

    /**
     * 星魂 2 (the spend half): each 【爆点】 consumed raises her CRIT DMG by 10% for 2 turns, stacking up to 4.
     * With 笑点 saturated the palette trace is constant, so the only movement is the E2 stacks.
     */
    @Test
    public void eidolonTwoRaisesCritDamagePerThrillConsumedUpToFourStacks() {
        Battle battle = battle(2, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        battle.partyResource(LAUGH).gain(30);
        her.getResources().gain(THRILL, 4);
        double crit0 = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        useSkill(battle, her, SkillType.SKILL, e);      // pays with Thrill 4 -> 3
        double crit1 = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        useSkill(battle, her, SkillType.SKILL, e);      // pays with Thrill 3 -> 2
        useSkill(battle, her, SkillType.SKILL, e);      // pays with Thrill 2 -> 1
        useSkill(battle, her, SkillType.SKILL, e);      // pays with Thrill 1 -> 0
        double crit4 = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        useSkill(battle, her, SkillType.SKILL, e);      // now pays Skill Points: no more stacks
        double crit5 = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        int stacks = her.getBuffManager().stacksOf("char:1501/thrill_crit_damage");
        System.out.println("[1501] E2 crit " + crit0 + " -> " + crit1 + " -> " + crit4 + " -> " + crit5
                + " stacks=" + stacks + " thrill=" + her.getResources().value(THRILL));
        Assertions.assertAll(
                () -> Assertions.assertEquals(4, stacks, "at most 4 stacks"),
                () -> Assertions.assertEquals(crit0 + 0.4, crit4, 1e-6, "4 consumed 【爆点】 -> +40% CRIT DMG"),
                () -> Assertions.assertEquals(crit4, crit5, 1e-6, "the fifth cast paid Skill Points, not Thrill: no stack"),
                () -> Assertions.assertEquals(0, her.getResources().value(THRILL),
                        "the payment resource is consumed before the party's Skill Points"));
    }

    /**
     * 星魂 4: her Ultimate additionally gains 5 笑点 and raises her own Elation degree by 36% for 3 turns.
     */
    @Test
    public void eidolonFourAddsFiveLaughsAndRaisesElationForThreeTurns() {
        Battle battle = battle(4, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        double degreeBefore = her.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
        her.setCurrentEnergy(her.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(her, List.of(e)));
        battle.processRequests();
        double degreeAfter = her.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
        System.out.println("[1501] E4 laughs=" + battle.partyResourceValue(LAUGH) + " degree " + degreeBefore + " -> "
                + degreeAfter);
        Assertions.assertAll(
                () -> Assertions.assertEquals(2 + 2 + 5, battle.partyResourceValue(LAUGH),
                        "2 ultimate + 2 trace tier 1 + 5 Eidolon 4 = 9"),
                () -> Assertions.assertEquals(degreeBefore + 0.36, degreeAfter, 1e-6,
                        "「使自身欢愉度提高36%，持续3回合」"));
    }

    /**
     * 星魂 6: +20% All-Type RES PEN at battle start; and the Elation skill's extra hits grow by 1 per counted laugh,
     * capped at 40 extra hits in all (the row's own 20 + at most 20 more).
     */
    @Test
    public void eidolonSixAddsResPenetrationAndMoreExtraElationHitsPerCountedLaugh() {
        double e5Pen = penetrationAtEidolon(5);
        double e6Pen = penetrationAtEidolon(6);
        Assertions.assertAll(
                () -> Assertions.assertEquals(0, e5Pen, 1e-9, "control: this is Eidolon 6's sentence"),
                () -> Assertions.assertEquals(0.2, e6Pen, 1e-9, "「全属性抗性穿透提高20%」"));

        Assertions.assertEquals(21, elationSkillInstances(5, 30), "control: E5 pays only the row's 1 AoE + 20 bounces");
        Assertions.assertEquals(21 + 5, elationSkillInstances(6, 5),
                "E6 with 5 counted laughs: 20 + 5 extra instances");
        Assertions.assertEquals(21 + 20, elationSkillInstances(6, 30),
                "capped: at most 40 extra hits in all (20 more than the row's 20)");
    }

    /**
     * 星魂 3 / 5 level raises (including the character DATA slots 8 and 9 the data's skill_add_level names).
     */
    @Test
    public void eidolonThreeAndFiveRaiseTheStatedLevels() {
        Character e3 = CharacterFactory.create(SPARXIE, LEVEL, false, null, null, 3);
        Battle b3 = BattleFixture.started(List.of(e3), List.of(BattleFixture.dummy()), roll(1.0, 1));
        b3.processRequests();
        Character e5 = CharacterFactory.create(SPARXIE, LEVEL, false, null, null, 5);
        Battle b5 = BattleFixture.started(List.of(e5), List.of(BattleFixture.dummy()), roll(1.0, 1));
        b5.processRequests();
        System.out.println("[1501] E3 bonus COMMON=" + e3.skillLevelBonus(SkillType.COMMON) + " SKILL="
                + e3.skillLevelBonus(SkillType.SKILL) + " ELATION=" + e3.skillLevelBonus(SkillType.ELATION_SKILL)
                + " ; E5 ULTRA=" + e5.skillLevelBonus(SkillType.ULTRA) + " TALENT="
                + e5.skillLevelBonus(SkillType.TALENT) + " ELATION=" + e5.skillLevelBonus(SkillType.ELATION_SKILL));
        Assertions.assertAll(
                () -> Assertions.assertEquals(1, e3.skillLevelBonus(SkillType.COMMON), "E3 普攻+1"),
                () -> Assertions.assertEquals(2, e3.skillLevelBonus(SkillType.SKILL), "E3 战技+2"),
                () -> Assertions.assertEquals(1, e3.skillLevelBonus(SkillType.ELATION_SKILL), "E3 欢愉技+1"),
                () -> Assertions.assertEquals(2, e5.skillLevelBonus(SkillType.ULTRA), "E5 终结技+2"),
                () -> Assertions.assertEquals(2, e5.skillLevelBonus(SkillType.TALENT), "E5 天赋+2"),
                () -> Assertions.assertEquals(2, e5.skillLevelBonus(SkillType.ELATION_SKILL),
                        "E3 (+1) and E5 (+1) both apply at E5: 欢愉技+2 in all"));
        Assertions.assertEquals(6 + 1,
                e3.skillLevel(new com.laosun.aluminium.skill.DefaultSkill(SPARXIE, 8, 6)),
                "E3 raises enhanced Basic slot 8 by 1 (data-slot raise read by skillLevel)");
        Assertions.assertEquals(10 + 2,
                e3.skillLevel(new com.laosun.aluminium.skill.DefaultSkill(SPARXIE, 9, 10)),
                "E3 raises enhanced Skill slot 9 by 2");
    }

    // ================================================================== helpers

    private static Battle battle(int eidolon, List<Character> extra, Random rng) {
        List<Character> party = new ArrayList<>();
        party.add(CharacterFactory.create(SPARXIE, LEVEL, false, null, null, eidolon));
        party.addAll(extra);
        Battle battle = BattleFixture.started(party, List.of(BattleFixture.dummy()), rng);
        battle.processRequests();
        return battle;
    }

    private static boolean useSkill(Battle battle, Character unit, SkillType slot, Enemy target) {
        battle.setCurrentMove(new Signal(unit));
        boolean ok = battle.useSkill(unit.getSkills().get(slot), List.of(target));
        battle.processRequests();
        return ok;
    }

    /** Fixes one uniform draw (for crit: 1.0 = no crit) and one pool index for {@code one_of}. */
    private static Random roll(double d, int index) {
        return new Random(1234L) {
            @Override
            public double nextDouble() {
                return d;
            }

            @Override
            public int nextInt(int bound) {
                return Math.min(Math.max(index, 0), bound - 1);
            }
        };
    }

    private static double damageOfPlainBasic() {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        double before = e.getCurrentHp();
        useSkill(battle, her, SkillType.COMMON, e);
        return before - e.getCurrentHp();
    }

    private static double damageOfEnhancedBasicWithTraps(int traps) {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        for (int i = 0; i < traps; i++) {
            useSkill(battle, her, SkillType.SKILL, e);
        }
        double before = e.getCurrentHp();
        useSkill(battle, her, SkillType.COMMON, e);
        return before - e.getCurrentHp();
    }

    /** Per-enemy HP loss of one enhanced basic (with 1 trap), without/with the 【好活当赏】 resource. Three enemies: */
    private static double[] enhancedBasicPerEnemy(boolean holding) {
        List<Enemy> enemies = List.of(BattleFixture.dummy(), BattleFixture.dummy(), BattleFixture.dummy());
        Character her = CharacterFactory.create(SPARXIE, LEVEL);
        Battle battle = BattleFixture.started(List.of(her), enemies, roll(1.0, 0));
        battle.processRequests();
        if (holding) {
            her.getResources().gain(GIFT, 1);
        }
        double[] before = enemies.stream().mapToDouble(Enemy::getCurrentHp).toArray();
        battle.setCurrentMove(new Signal(her));
        Assertions.assertTrue(battle.useSkill(her.getSkills().get(SkillType.SKILL), List.of(enemies.get(1))));
        battle.processRequests();
        battle.setCurrentMove(new Signal(her));
        Assertions.assertTrue(battle.useSkill(her.getSkills().get(SkillType.COMMON), List.of(enemies.get(1))));
        battle.processRequests();
        double[] damage = new double[3];
        for (int i = 0; i < 3; i++) {
            damage[i] = before[i] - enemies.get(i).getCurrentHp();
        }
        return damage;
    }

    private static int extraElationInstances(int traps, boolean holdingGift) {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        for (int i = 0; i < traps; i++) {
            useSkill(battle, her, SkillType.SKILL, e);
        }
        if (holdingGift) {
            her.getResources().gain(GIFT, 1);
        }
        int[] elation = {0};
        battle.addDamageObserver((damage, applied, loss, shield, died) -> {
            if (damage.getAttacker() == her && damage.getType() == DamageType.ELATION) {
                elation[0]++;
            }
        });
        Assertions.assertTrue(useSkill(battle, her, SkillType.COMMON, e));
        return elation[0];
    }

    private static double ultimateDamage(boolean holdingGift) {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        if (holdingGift) {
            her.getResources().gain(GIFT, 1);
        }
        her.setCurrentEnergy(her.getMaxEnergy());
        double before = e.getCurrentHp();
        Assertions.assertTrue(battle.castUltra(her, List.of(e)));
        battle.processRequests();
        return before - e.getCurrentHp();
    }

    private static double elationDegreeWithBonusAttack(double bonusAttack) {
        Character her = CharacterFactory.create(SPARXIE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.battle(List.of(her), List.of(enemy), roll(1.0, 1));
        if (bonusAttack > 0) {
            her.getAttribute(AttributeType.ATTACK).addModifier(
                    DoubleValue.Modifier.pure(bonusAttack, DoubleValue.Modifier.ModifierSource.BUFF));
        }
        battle.startBattle();
        battle.processRequests();
        return her.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
    }

    private static void endTheAhaMoment(Character owner, Battle battle) {
        owner.getBuffManager().addBuff(new StateBuff(AHA, 1));
        battle.processRequests();
        owner.getBuffManager().removeState(AHA);
        battle.processRequests();
    }

    private static double penetrationAtEidolon0AfterGainingLaughs() {
        Battle battle = battle(0, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        endTheAhaMoment(her, battle);
        battle.partyResource(LAUGH).gain(20);
        return her.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
    }

    private static double penetrationAtEidolon(int eidolon) {
        Battle battle = battle(eidolon, List.of(), roll(1.0, 1));
        return battle.characters().getFirst().getAttribute(AttributeType.DAMAGE_PENETRATION).get();
    }

    private static int elationSkillInstances(int eidolon, int countedLaughs) {
        Battle battle = battle(eidolon, List.of(), roll(1.0, 1));
        Character her = battle.characters().getFirst();
        Enemy e = battle.enemyUnits().getFirst();
        battle.partyResource(LAUGH).gain(countedLaughs);
        her.getResources().gain(GIFT, 1);
        battle.noteElationGift(her, 3);
        int[] elation = {0};
        battle.addDamageObserver((damage, applied, loss, shield, died) -> {
            if (damage.getAttacker() == her && damage.getType() == DamageType.ELATION) {
                elation[0]++;
            }
        });
        battle.setCurrentMove(new Signal(her));
        Assertions.assertTrue(battle.useSkill(her.getSkills().get(SkillType.ELATION_SKILL), List.of(e)));
        battle.processRequests();
        return elation[0];
    }

    private static void witnessSkillCasts(Character ally) {
        EffectSpec lay = new EffectSpec();
        TriggerSpecs.set(lay, "op", "APPLY_BUFF");
        TriggerSpecs.set(lay, "buff", "witness:skill_cast");
        TriggerSpecs.set(lay, "permanent", true);
        TriggerSpecs.set(lay, "target", "self");
        ally.setTriggerTable(new TriggerTable(ally.getCid(), List.of(
                TriggerSpecs.rule(TriggerEvent.SKILL_CAST.name(), List.of(), lay))));
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}
