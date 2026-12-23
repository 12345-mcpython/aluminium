package com.laosun.aluminium.test.content.characters.ellen;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TestTurns;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 1514 Ellen (艾莲) - the Sharkboo summon, Bite / Bite Mark, Ice Sea Diving's extra hits, the
 * trace and Eidolon riders, and both directions of Zoned In on Zero.
 *
 * <p>Each test measures the consequence (HP lost, Bite held, who moves next, the slot installed),
 * not merely a rule's shape. The negative half of each gate is checked beside its positive one.
 */
public class EllenTest {
    private static final int ELLEN = 1514;
    private static final int ASTRA = 1515;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final String BITE = "char:1514/bite";
    private static final String MARK = "char:1514/bite_mark";
    private static final String FEAST = "char:1514/feast";

    private static Random noCrit() {
        return BattleFixture.alwaysRoll(1.0);
    }

    private static Character ellen(int eidolon) {
        return CharacterFactory.create(ELLEN, LEVEL, false, null, null, eidolon);
    }

    private static Battle started(Character ellen, Enemy enemy) {
        return BattleFixture.started(new ArrayList<>(List.of(ellen)), new ArrayList<>(List.of(enemy)), noCrit());
    }

    @Test
    public void battleStartSummonsSharkbooAtSpeed200AndInstallsIceSeaDiving() {
        Character ellen = ellen(0);
        Battle battle = started(ellen, BattleFixture.dummy());

        Assertions.assertEquals(3, ellen.getResources().value(BITE), "行迹 潜水状态: battle starts with 3 Bite");
        var sharkboo = battle.summonOf(ellen);
        Assertions.assertNotNull(sharkboo, "天赋 邦布帮帮: 战斗开始时召唤鲨牙布");
        Assertions.assertEquals("鲨牙布", sharkboo.getName());
        Assertions.assertEquals(200.0, sharkboo.getAttribute(AttributeType.SPEED).get(), 1e-9,
                "鲨牙布初始 200 点速度");
        Assertions.assertEquals(8, ellen.getSkills().get(SkillType.COMMON).getSkillSlot(),
                "咬合力达到 3 时激活冰海潜游式（数据槽 8）");

        // The other half of the gate: below 3 Bite the ordinary Basic comes back.
        ellen.getResources().get(BITE).setValue(2);
        battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, ellen, BITE, -1));
        Assertions.assertEquals(1, ellen.getSkills().get(SkillType.COMMON).getSkillSlot(),
                "不足 3 点咬合力时恢复普攻【利齿修剪法】（槽 1）");
    }

    @Test
    public void iceSeaDivingConsumesAllBiteAndEachExtraPointAddsAHit() {
        double atThree = divingLoss(3);
        double atSix = divingLoss(6);
        System.out.println("[1514] dive loss at 3 Bite=" + atThree + " at 6 Bite=" + atSix
                + " ratio=" + (atSix / atThree));

        Assertions.assertEquals(2.5, atSix / atThree, 0.02,
                "6 Bite: 400% main + 3 extra 200% hits = 1000% versus 400% at 3 Bite");
        Assertions.assertTrue(atThree > 0, "precondition: the 3-Bite dive landed");

        Character ellen = ellen(0);
        Battle battle = started(ellen, BattleFixture.dummy());
        Enemy enemy = battle.enemyUnits().getFirst();
        ellen.getResources().get(BITE).setValue(6);
        battle.castImmediate(ellen.getSkills().get(SkillType.COMMON), ellen, List.of(enemy));
        Assertions.assertEquals(0, ellen.getResources().value(BITE), "消耗所有【咬合力】");
        Assertions.assertTrue(enemy.getBuffManager().hasState(MARK), "冰海潜游式使主目标陷入咬痕");
        Assertions.assertEquals(1, ellen.getSkills().get(SkillType.COMMON).getSkillSlot(),
                "all Bite spent, so the Basic reverts");
    }

    private static double divingLoss(int bite) {
        Character ellen = ellen(0);
        Battle battle = started(ellen, BattleFixture.dummy());
        Enemy enemy = battle.enemyUnits().getFirst();
        ellen.getResources().get(BITE).setValue(bite);
        double before = enemy.getCurrentHp();
        battle.castImmediate(ellen.getSkills().get(SkillType.COMMON), ellen, List.of(enemy));
        return before - enemy.getCurrentHp();
    }

    /**
     * 4.8 capture (2026-12-23, trial Ellen with her signature cone): 151402's five hits on the main target are
     * 0.4 x4 + 2.4 at Lv10 (0.1 x4 + 0.6 of 400%) and the adjacent target's are 0.24 x4 + 1.44; 151408 has two
     * hits, 0.3 / 0.7 of each target's multiplier. Toughness follows the same shares (60 -> 6,6,6,6,36;
     * 30 -> 3,3,3,3,18 for the Skill, and 0.3/0.7 for the dive).
     */
    @Test
    public void skilAndDiveSettleTheCapturedSegmentsAndSplitToughnessInTheSameShares() {
        Character ellen = ellen(0);
        Enemy left = BattleFixture.dummy();
        Enemy middle = BattleFixture.dummy();
        Enemy right = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(ellen), List.of(left, middle, right), noCrit());
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, loss, shield, died) -> {
            if (damage.getAttacker() == ellen && damage.getType() == DamageType.NORMAL) {
                hits.add(damage);
            }
        });

        double attack = ellen.getAttribute(AttributeType.ATTACK).get();
        var skill = ellen.getSkills().get(SkillType.SKILL);
        List<Double> skillRow = skill.getData().getSkills().get(skill.getLevel() - 1);
        battle.castImmediate(skill, ellen, List.of(middle));
        List<Damage> skillHits = hits.stream().filter(d -> d.getSkillKey() == 2).toList();
        Assertions.assertEquals(5, skillHits.stream().filter(d -> d.getDefender() == middle).count(),
                "战技: main gets 0.1 x4 + 0.6 = five instances");
        Assertions.assertEquals(5, skillHits.stream().filter(d -> d.getDefender() == left).count());
        Assertions.assertEquals(5, skillHits.stream().filter(d -> d.getDefender() == right).count());
        List<Double> mainBases = skillHits.stream().filter(d -> d.getDefender() == middle)
                .map(Damage::getSkillBaseValue).toList();
        List<Double> mainStances = skillHits.stream().filter(d -> d.getDefender() == middle)
                .map(Damage::getStance).toList();
        double[] skillRatios = {0.1, 0.1, 0.1, 0.1, 0.6};
        for (int i = 0; i < skillRatios.length; i++) {
            Assertions.assertEquals(attack * skillRow.getFirst() * skillRatios[i], mainBases.get(i), 1e-6,
                    "151402 main segment " + (i + 1));
            Assertions.assertEquals(60 * skillRatios[i], mainStances.get(i), 1e-9,
                    "151402 main toughness follows the split ratio");
        }
        double adjacentTotal = skillHits.stream().filter(d -> d.getDefender() == left)
                .mapToDouble(Damage::getSkillBaseValue).sum();
        Assertions.assertEquals(attack * skillRow.get(1), adjacentTotal, 1e-4,
                "the four 0.24 hits + 1.44 hit still sum to the row's 240%");
        Assertions.assertEquals(30.0, skillHits.stream().filter(d -> d.getDefender() == left)
                .mapToDouble(Damage::getStance).sum(), 1e-9,
                "adjacent toughness 30 is split 3,3,3,3,18");

        // The normal enhanced Basic (slot 8) at 3 Bite: no extra bounce, just the 0.3/0.7 main segments.
        hits.clear();
        ellen.getResources().get(BITE).setValue(3);
        var dive = ellen.getSkills().get(SkillType.COMMON);
        List<Double> diveRow = dive.getData().getSkills().get(dive.getLevel() - 1);
        battle.castImmediate(dive, ellen, List.of(middle));
        List<Damage> diveHits = hits.stream().filter(d -> d.getSkillKey() == 8
                && d.getDefender() == middle).toList();
        Assertions.assertEquals(2, diveHits.size(), "151408: two main-target instances (0.3 + 0.7): "
                + diveHits.stream().map(d -> d.getSkillKey() + ":" + d.getSkillBaseValue() / attack
                + ":" + d.getStance() + ":" + d.getType()).toList());
        Assertions.assertEquals(attack * diveRow.getFirst() * 0.3, diveHits.get(0).getSkillBaseValue(), 1e-6);
        Assertions.assertEquals(attack * diveRow.getFirst() * 0.7, diveHits.get(1).getSkillBaseValue(), 1e-6);
        Assertions.assertEquals(18.0, diveHits.get(0).getStance(), 1e-9, "60 x 0.3");
        Assertions.assertEquals(42.0, diveHits.get(1).getStance(), 1e-9, "60 x 0.7");
    }

    /**
     * 4.8 capture: Ellen's own Ultimate triggers data slot 10 (151410), not 151418. Both zero-link dive slots
     * settle with 151408's values: at the captured Lv6 the main hits are 1.2 + 2.8 (400% x 0.3/0.7), and the
     * three bounces are 2.0 each. The repo's fresh characters sit at a higher skill level, so the expected
     * numbers come from the row the engine installed on her COMMON slot (151408).
     */
    @Test
    public void ellenUltimateZeroLinkUsesDataSlotTenWithTheEnhancedBasicValuesAndSegments() {
        Character ellen = ellen(0);
        Character astra = CharacterFactory.create(ASTRA, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(ellen, astra), List.of(enemy), noCrit());
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, loss, shield, died) -> {
            if (damage.getAttacker() == ellen && damage.getType() == DamageType.NORMAL) {
                hits.add(damage);
            }
        });
        double attack = ellen.getAttribute(AttributeType.ATTACK).get();
        int commonLevel = ellen.getSkills().get(SkillType.COMMON).getLevel();
        List<Double> basicRow = com.laosun.aluminium.data.SkillData.init(ELLEN, 8)
                .getSkills().get(commonLevel - 1);

        ellen.setCurrentEnergy(ellen.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(ellen, List.of(enemy)));

        List<Damage> dive = hits.stream()
                .filter(d -> d.getCastCategory() == SkillCategory.NORMAL).toList();
        Assertions.assertEquals(5, dive.size(),
                "Ellen's own Ultimate auto-cast is 151410 (slot 10): 2 segments + 3 bounces, not slot 18");
        Assertions.assertEquals(attack * basicRow.getFirst() * 0.3, dive.get(0).getSkillBaseValue(), 1e-6,
                "151410 main 0.3 uses 151408's row (not 151410's empty/151418's lower row)");
        Assertions.assertEquals(attack * basicRow.getFirst() * 0.7, dive.get(1).getSkillBaseValue(), 1e-6,
                "151410 main 0.7");
        for (int i = 2; i < 5; i++) {
            Assertions.assertEquals(attack * basicRow.get(2), dive.get(i).getSkillBaseValue(), 1e-6,
                    "bounce " + (i - 1) + " is 200%-equivalent from the enhanced Basic row (151408 #3)");
        }
        Assertions.assertTrue(enemy.getBuffManager().hasState(MARK), "the zero-link dive still applies Bite Mark");
    }

    @Test
    public void biteMarkRaisesBasicAttackDamageByTwentyPercent() {
        Character ellenA = CharacterFactory.create(ELLEN, LEVEL);
        Character dan = CharacterFactory.create(ALLY, LEVEL);
        Enemy markedEnemy = BattleFixture.dummy();
        Battle markedBattle = BattleFixture.started(List.of(ellenA, dan), List.of(markedEnemy), noCrit());
        markedBattle.castImmediate(ellenA.getSkills().get(SkillType.SKILL), ellenA, List.of(markedEnemy));
        Assertions.assertTrue(markedEnemy.getBuffManager().hasState(MARK), "precondition: 战技挂上咬痕");
        double markedLoss = basicLoss(dan, markedEnemy, markedBattle);

        Character danB = CharacterFactory.create(ALLY, LEVEL);
        Enemy plainEnemy = BattleFixture.dummy();
        Battle plainBattle = BattleFixture.started(List.of(danB), List.of(plainEnemy), noCrit());
        double plainLoss = basicLoss(danB, plainEnemy, plainBattle);

        System.out.println("[1514] ally basic: marked=" + markedLoss + " plain=" + plainLoss
                + " ratio=" + (markedLoss / plainLoss));
        Assertions.assertEquals(1.2, markedLoss / plainLoss, 0.01,
                "【咬痕】使受到的普攻伤害提高 20%");
    }

    private static double basicLoss(Character attacker, Enemy target, Battle battle) {
        double before = target.getCurrentHp();
        battle.castImmediate(attacker.getSkills().get(SkillType.COMMON), attacker, List.of(target));
        return before - target.getCurrentHp();
    }

    @Test
    public void allyAttacksFeedBiteButEllensOwnIceSeaDivingDoesNot() {
        Character ellen = ellen(0);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(ellen, ally), List.of(enemy), noCrit());

        battle.castImmediate(ally.getSkills().get(SkillType.COMMON), ally, List.of(enemy));
        Assertions.assertEquals(4, ellen.getResources().value(BITE),
                "我方角色施放普攻进行攻击时，使艾莲获得 1 点咬合力");
        battle.castImmediate(ellen.getSkills().get(SkillType.SKILL), ellen, List.of(enemy));
        Assertions.assertEquals(6, ellen.getResources().value(BITE),
                "战技命中本身也让艾莲 +1（天赋 邦布帮帮）");
        // Dive (slot 8, installed by the 6 Bite) consumes everything and must not pay itself 1 Bite.
        battle.castImmediate(ellen.getSkills().get(SkillType.COMMON), ellen, List.of(enemy));
        Assertions.assertEquals(0, ellen.getResources().value(BITE),
                "【冰海潜游式】不触发邦布帮帮的效果获得咬合力");
    }

    @Test
    public void roamingModeGrowsCritDamageWithDistinctAllyBuffSources() {
        Character ellen = ellen(0);
        Character allyOne = CharacterFactory.create(ALLY, LEVEL);
        Character allyTwo = CharacterFactory.create(1105, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(ellen, allyOne, allyTwo), List.of(enemy),
                BattleFixture.alwaysRoll(0.0));

        double bare = critHit(battle, ellen, enemy);
        StateBuff giftOne = new StateBuff("test:gift_one", 3);
        giftOne.setSource(allyOne);
        ellen.getBuffManager().addBuff(giftOne);
        double one = critHit(battle, ellen, enemy);
        StateBuff giftTwo = new StateBuff("test:gift_two", 3);
        giftTwo.setSource(allyTwo);
        ellen.getBuffManager().addBuff(giftTwo);
        double two = critHit(battle, ellen, enemy);

        System.out.println("[1514] roaming crit: 0=" + bare + " 1=" + one + " 2=" + two
                + " ratios=" + (one / bare) + "," + (two / bare));
        Assertions.assertEquals((1.5 + 0.64) / 1.5, one / bare, 0.01,
                "1 source: +64% CRIT DMG");
        double baseBoost = 1 + ellen.getAttribute(AttributeType.ICE_DAMAGE_BOOST).get();
        Assertions.assertEquals((1.5 + 1.28) * (baseBoost + 0.48) / (1.5 * baseBoost), two / bare, 0.01,
                "2 sources: +128% CRIT DMG and an extra +48% damage");
    }

    private static double critHit(Battle battle, Character attacker, Enemy enemy) {
        double before = enemy.getCurrentHp();
        battle.applyDamage(enemy, new Damage(attacker, enemy, DamageElement.ICE, DamageType.NORMAL, 100));
        return before - enemy.getCurrentHp();
    }

    @Test
    public void eidolonOneTurnStartGivesFourBite() {
        Character withE1 = ellen(1);
        Battle first = started(withE1, BattleFixture.dummy());
        TestTurns.take(first, withE1);
        Assertions.assertEquals(6, withE1.getResources().value(BITE),
                "星魂1 回合开始 +4，3+4 封顶 6");

        Character plain = ellen(0);
        Battle second = started(plain, BattleFixture.dummy());
        TestTurns.take(second, plain);
        Assertions.assertEquals(3, plain.getResources().value(BITE),
                "without 星魂1 her turn start pays no extra Bite");
    }

    /**
     * The overflow rider counts the POINTS refused by the cap, not the number of RESOURCE_CHANGED events.
     * With 4 Bite a +4 turn-start gain credits two points and refuses two, so the 4.8 wording gives two 10%
     * advances (0.9 x 0.9 of the remaining action value); a second gain in the same turn is refused because the
     * per-turn allowance of two is already spent. TURN_END restores the allowance.
     */
    @Test
    public void cappedBiteGainAdvancesPerRefusedPointAndStopsAfterTwoPerTurn() {
        Character ellen = ellen(1);
        Battle battle = BattleFixture.started(List.of(ellen), List.of(BattleFixture.dummy()), noCrit());
        Assertions.assertEquals(3, ellen.getResources().value(BITE));
        ellen.getResources().get(BITE).setValue(4);

        double before = timeRemaining(battle, ellen);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, ellen, ellen, 0, 0));
        double afterFirstGain = timeRemaining(battle, ellen);
        System.out.println("[1514] overflow: 4 Bite +4 -> 6, time " + before + " -> " + afterFirstGain
                + " ratio=" + afterFirstGain / before);
        Assertions.assertEquals(6, ellen.getResources().value(BITE), "4 + 4 caps at 6");
        Assertions.assertEquals(0.9 * 0.9, afterFirstGain / before, 1e-6,
                "the two extra points (4+4 -> 6 credits 2, refuses 2) give two advances, not one");

        // A second full gain in the same turn refuses two more points, but the per-turn allowance is spent.
        double beforeSecondGain = afterFirstGain;
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, ellen, ellen, 0, 0));
        Assertions.assertEquals(beforeSecondGain, timeRemaining(battle, ellen), 1e-9,
                "only two triggers per turn: the second overflowing gain does not advance at all");

        // "艾莲自身回合结束时重置该次数": TURN_END restores the allowance for the next turn.
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, ellen, ellen, 0, 0));
        double beforeNextTurn = timeRemaining(battle, ellen);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, ellen, ellen, 0, 0));
        Assertions.assertEquals(0.9 * 0.9, timeRemaining(battle, ellen) / beforeNextTurn, 1e-6,
                "after TURN_END another completely refused +4 gain again gives two advances");
    }

    private static double timeRemaining(Battle battle, CanHit target) {
        for (Signal signal : battle.queue().snapshot()) {
            if (signal.getCanHit() == target) {
                return battle.queue().getTimeRemaining(signal);
            }
        }
        return Double.NaN;
    }

    @Test
    public void eidolonTwoMakesSharkbooFollowUpAndFeedTheNextDive() {
        Character plain = ellen(0);
        double plainLoss = diveLoss(plain, 6);
        Character e2 = ellen(2);
        double e2Loss = diveLoss(e2, 6);
        System.out.println("[1514] eidolon2 dive: plain=" + plainLoss + " e2=" + e2Loss);
        Assertions.assertTrue(e2Loss > plainLoss, "星魂2: 施放冰海潜游式后鲨牙布立即追加一次攻击");
        Assertions.assertEquals(2, e2.getResources().value(BITE),
                "sharkboo ate -> 用餐礼仪 +1 and 星魂2 +1 Bite (the dive kept 0)");
    }

    private static double diveLoss(Character ellen, int bite) {
        Battle battle = started(ellen, BattleFixture.dummy());
        Enemy enemy = battle.enemyUnits().getFirst();
        ellen.getResources().get(BITE).setValue(bite);
        double before = enemy.getCurrentHp();
        battle.castImmediate(ellen.getSkills().get(SkillType.COMMON), ellen, List.of(enemy));
        return before - enemy.getCurrentHp();
    }

    @Test
    public void ellenUltimateTriggersZeroLinkOnlyWithAstra() {
        Character ellen = ellen(0);
        Character astra = CharacterFactory.create(ASTRA, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle paired = BattleFixture.started(List.of(ellen, astra), List.of(enemy), noCrit());
        ellen.setCurrentEnergy(ellen.getMaxEnergy());
        Assertions.assertTrue(paired.castUltra(ellen, List.of(enemy)));
        Assertions.assertNotNull(paired.getExtraTurnActor(), "零号连线给耀嘉音一个额外回合");
        Assertions.assertSame(astra, paired.getExtraTurnActor(),
                "零号连线给耀嘉音一个额外回合");
        Assertions.assertEquals(5, ellen.getResources().value(BITE),
                "ult's own attack +1 and the commanded 共舞，跃动轻音 +1, after starting at 3");

        Character soloEllen = ellen(0);
        Battle solo = BattleFixture.started(List.of(soloEllen), List.of(BattleFixture.dummy()), noCrit());
        soloEllen.setCurrentEnergy(soloEllen.getMaxEnergy());
        Assertions.assertTrue(solo.castUltra(soloEllen, List.of(solo.enemyUnits().getFirst())));
        Assertions.assertNull(solo.getExtraTurnActor(), "队伍中没有耀嘉音：不触发零号连线");
        Assertions.assertEquals(4, soloEllen.getResources().value(BITE),
                "solo: only her own ult attack feeds Bite (+1)");
    }

    @Test
    public void eidolonSixFeastPaysAnExtraTurnAtTurnEnd() {
        Character e6 = ellen(6);
        Battle battle = started(e6, BattleFixture.dummy());
        e6.setCurrentEnergy(e6.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(e6, List.of(battle.enemyUnits().getFirst())));
        Assertions.assertEquals(1, e6.getBuffManager().stacksOf(FEAST), "终结技后获得 1 层狂宴时刻");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, e6, e6, 0, 0));
        Assertions.assertEquals(0, e6.getBuffManager().stacksOf(FEAST), "回合结束消耗 1 层");
        Assertions.assertNotNull(battle.getExtraTurnActor(), "狂宴时刻给艾莲一个额外回合");
        Assertions.assertSame(e6, battle.getExtraTurnActor(), "并获得一个额外回合");
        Assertions.assertEquals(6, e6.getResources().value(BITE), "同时获得 6 点咬合力");
    }
}
