package com.laosun.aluminium.test.content.characters.astra;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TestTurns;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.ArrayList;
import java.util.Random;

/**
 * 1515 Astra Yao (耀嘉音) - the Skill's ATK buff and Cadenza form, the Zone, Syncopation, and the
 * catalogue of traces/Eidolons that ride on them. Every gate is measured with its opposite.
 */
public class AstraTest {
    private static final int ASTRA = 1515;
    private static final int ELLEN = 1514;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final String SYNC = "char:1515/syncopation";
    private static final String ZONE = "char:1515/zone";
    private static final String UCOUNT = "char:1515/ult_count";
    private static final String SYNC_TIMER = "char:1515/syncopation_timer";

    private static Random noCrit() {
        return BattleFixture.alwaysRoll(1.0);
    }

    private static Character astra(int eidolon) {
        return CharacterFactory.create(ASTRA, LEVEL, false, null, null, eidolon);
    }

    @Test
    public void openingTracesRaiseCritRateAndAtLowAttackCritDamageStaysFlat() {
        Character astra = astra(0);
        BattleFixture.started(List.of(astra), List.of(BattleFixture.dummy()), noCrit());
        Assertions.assertEquals(0.55, astra.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-6,
                "幻想音阶: 暴击率提高 50% (base 0.05)");
        Assertions.assertEquals(0.5, astra.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-6,
                "攻击力 ≤2000: 暴击伤害没有额外档位");
    }

    @Test
    public void skillRaisesEveryAllysAttackAndInstallsCadenzaForThreeTurns() {
        Character astra = astra(0);
        Character dan = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(astra, dan), List.of(enemy), noCrit());
        double astraAttackBefore = astra.getAttribute(AttributeType.ATTACK).get();
        double danAttackBefore = dan.getAttribute(AttributeType.ATTACK).get();

        battle.castImmediate(astra.getSkills().get(SkillType.SKILL), astra, List.of(enemy));

        double expectedGain = astraAttackBefore * 0.24 + 300;
        Assertions.assertEquals(danAttackBefore + expectedGain, dan.getAttribute(AttributeType.ATTACK).get(), 1e-4,
                "战技: 我方全体攻击力 + 耀嘉音攻击力24% + 300");
        Assertions.assertEquals(8, astra.getSkills().get(SkillType.COMMON).getSkillSlot(),
                "普攻强化为【高歌，倾落华彩】（数据槽 8）");

        TestTurns.take(battle, astra);
        TestTurns.take(battle, astra);
        TestTurns.take(battle, astra);
        Assertions.assertEquals(1, astra.getSkills().get(SkillType.COMMON).getSkillSlot(),
                "3 回合并减完后普攻恢复【旋足，跃动轻音】");
        Assertions.assertEquals(danAttackBefore, dan.getAttribute(AttributeType.ATTACK).get(), 1e-4,
                "攻击力加成持续 3 回合（按耀嘉音自己的回合数）");
    }

    @Test
    public void eidolonTwoAddsTwelvePercentOfHerAttackToTheSkillBuff() {
        Character astra = astra(2);
        Character dan = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(astra, dan), List.of(enemy), noCrit());
        double astraAttackBefore = astra.getAttribute(AttributeType.ATTACK).get();
        double danBefore = dan.getAttribute(AttributeType.ATTACK).get();
        battle.castImmediate(astra.getSkills().get(SkillType.SKILL), astra, List.of(enemy));
        Assertions.assertEquals(danBefore + astraAttackBefore * 0.36 + 300,
                dan.getAttribute(AttributeType.ATTACK).get(), 1e-4,
                "星魂2: 战技攻击力加成再 + 耀嘉音攻击力12%");
    }

    @Test
    public void ultimateOpensTheZoneAndMakesABasicAttackStrikeHarder() {
        Character astra = astra(0);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle boosted = BattleFixture.started(List.of(astra, ally), List.of(enemy), noCrit());
        astra.setCurrentEnergy(astra.getMaxEnergy());
        Assertions.assertTrue(boosted.castUltra(astra, List.of(enemy)));
        Assertions.assertTrue(astra.getBuffManager().hasState(ZONE), "终结技展开结界");
        double withZone = basicLoss(boosted, ally, enemy);

        Character plainAstra = astra(0);
        Character plainAlly = CharacterFactory.create(ALLY, LEVEL);
        Enemy plainEnemy = BattleFixture.dummy();
        Battle plain = BattleFixture.started(List.of(plainAstra, plainAlly), List.of(plainEnemy), noCrit());
        double withoutZone = basicLoss(plain, plainAlly, plainEnemy);

        System.out.println("[1515] zone basic: with=" + withZone + " without=" + withoutZone
                + " ratio=" + (withZone / withoutZone));
        Assertions.assertTrue(withZone / withoutZone > 1.3,
                "结界使敌方全体易伤 32%、并在队友普攻后追加 40% 攻击力的量子附加伤害");

        // The zone's own 4-turn clock ticks on HER turns.
        TestTurns.take(boosted, astra);
        TestTurns.take(boosted, astra);
        TestTurns.take(boosted, astra);
        TestTurns.take(boosted, astra);
        Assertions.assertFalse(astra.getBuffManager().hasState(ZONE), "结界持续 4 回合后关闭");
    }

    private static double basicLoss(Battle battle, Character attacker, Enemy target) {
        double before = target.getCurrentHp();
        battle.castImmediate(attacker.getSkills().get(SkillType.COMMON), attacker, List.of(target));
        return before - target.getCurrentHp();
    }

    /**
     * 4.8 capture: 151508 is three instances on every enemy (0.48 + 0.48 + 0.64 of a 160% row at Lv6 =
     * 0.3/0.3/0.4), and its 60-point AoE toughness is split 18/18/24. 151510 (slot 10, the zero-link auto cast)
     * has the same three hits although its own parameter row is empty.
     */
    @Test
    public void highSongSettlesThreeSegmentsPerEnemyAndTheZeroLinkVariantIsSlotTen() {
        Character astra = astra(0);
        Enemy left = BattleFixture.dummy();
        Enemy right = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(astra), List.of(left, right), noCrit());
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, loss, shield, died) -> {
            if (damage.getAttacker() == astra && damage.getType() == DamageType.NORMAL) {
                hits.add(damage);
            }
        });
        // Install Cadenza first; the Skill itself is Support and deals no damage.
        battle.castImmediate(astra.getSkills().get(SkillType.SKILL), astra, List.of(left));
        var song = astra.getSkills().get(SkillType.COMMON);
        Assertions.assertEquals(8, song.getSkillSlot(), "precondition: Cadenza installed data slot 8");
        List<Double> row = song.getData().getSkills().get(song.getLevel() - 1);
        double attack = astra.getAttribute(AttributeType.ATTACK).get();
        hits.clear();
        battle.castImmediate(song, astra, List.of(left));
        List<Damage> songHits = hits.stream().filter(d -> d.getSkillKey() == 8).toList();
        Assertions.assertEquals(6, songHits.size(), "two enemies x three segments");
        double[] ratios = {0.3, 0.3, 0.4};
        for (int i = 0; i < 3; i++) {
            Damage hit = songHits.stream().filter(d -> d.getDefender() == left).toList().get(i);
            Assertions.assertEquals(attack * row.getFirst() * ratios[i], hit.getSkillBaseValue(), 1e-6,
                    "151508 segment " + (i + 1));
            Assertions.assertEquals(60 * ratios[i], hit.getStance(), 1e-9,
                    "AoE toughness 60 split by the same shares");
        }

        // The paired Ultimate's zero-link branch casts 151510 (slot 10) for the singer herself.
        Character paired = astra(0);
        Character ellen = CharacterFactory.create(ELLEN, LEVEL);
        Enemy target = BattleFixture.dummy();
        Battle linked = BattleFixture.started(List.of(paired, ellen), List.of(target), noCrit());
        List<Damage> linkedHits = new ArrayList<>();
        linked.addDamageObserver((damage, applied, loss, shield, died) -> {
            if (damage.getAttacker() == paired && damage.getType() == DamageType.NORMAL) {
                linkedHits.add(damage);
            }
        });
        paired.setCurrentEnergy(paired.getMaxEnergy());
        Assertions.assertTrue(linked.castUltra(paired, List.of(target)));
        List<Damage> linkedSong = linkedHits.stream().filter(d -> d.getSkillKey() == 10).toList();
        Assertions.assertEquals(3, linkedSong.size(),
                "the zero-link 高歌 is 151510/data slot 10 (not 151508/slot 8), with three hits");
        double linkedAtk = paired.getAttribute(AttributeType.ATTACK).get();
        List<Double> linkedRow = com.laosun.aluminium.data.SkillData.init(ASTRA, 8)
                .getSkills().get(paired.getSkills().get(SkillType.COMMON).getLevel() - 1);
        for (int i = 0; i < 3; i++) {
            Assertions.assertEquals(linkedAtk * linkedRow.getFirst() * ratios[i],
                    linkedSong.get(i).getSkillBaseValue(), 1e-6,
                    "slot 10 reads 151408's high-song row via param_slot:8");
        }
    }

    @Test
    public void syncopationGrowsOnEveryAllyAttackAndBoostsTheNextBasic() {
        Character astra = astra(0);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(astra, ally), List.of(enemy), noCrit());
        Assertions.assertEquals(0, astra.getBuffManager().stacksOf(SYNC));

        double first = basicLoss(battle, ally, enemy);
        Assertions.assertEquals(2, astra.getBuffManager().stacksOf(SYNC),
                "队友普攻: 天赋 1 个 + 行迹不夜巡演额外 1 个 = 2 个切分音");
        double second = basicLoss(battle, ally, enemy);
        System.out.println("[1515] syncopation basic: first=" + first + " second=" + second
                + " stacks=" + astra.getBuffManager().stacksOf(SYNC));
        Assertions.assertTrue(second > first,
                "切分音使我方全体普攻伤害 +5%/层，并在拥有切分音时使全体伤害 +40%");
        Assertions.assertEquals(4, astra.getBuffManager().stacksOf(SYNC),
                "第二次普攻又给 2 个");
    }

    /**
     * The 4.8 capture shows ONE MusicNote modifier holding a Layer count and a single turns_left (3) that is
     * reset whenever a stack is gained, including while already at layer 10. The implementation therefore keeps
     * the count in permanent layers and puts the shared three-turn clock in a separate state; expiry clears all
     * layers together rather than letting earlier layers age out independently.
     */
    @Test
    public void syncopationUsesOneSharedClockThatEveryGainRefreshesEvenAtTheCap() {
        Character astra = astra(0);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(astra, ally), List.of(enemy), noCrit());

        battle.castImmediate(ally.getSkills().get(SkillType.COMMON), ally, List.of(enemy));
        Assertions.assertEquals(2, astra.getBuffManager().stacksOf(SYNC),
                "talent + trace both gained before this attack's damage");
        Assertions.assertTrue(astra.getBuffManager().hasState(SYNC_TIMER), "the shared three-turn clock is running");

        TestTurns.take(battle, astra);
        TestTurns.take(battle, astra);
        Assertions.assertEquals(2, astra.getBuffManager().stacksOf(SYNC), "two of three shared turns spent");
        TestTurns.take(battle, astra);
        Assertions.assertEquals(0, astra.getBuffManager().stacksOf(SYNC),
                "all layers expire together when the one shared timer ends");
        Assertions.assertFalse(astra.getBuffManager().hasState(SYNC_TIMER));

        // A gain before expiry refreshes the WHOLE timer to three turns again.
        Character refreshing = astra(0);
        Character ally2 = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy2 = BattleFixture.dummy();
        Battle second = BattleFixture.started(List.of(refreshing, ally2), List.of(enemy2), noCrit());
        second.castImmediate(ally2.getSkills().get(SkillType.COMMON), ally2, List.of(enemy2));
        TestTurns.take(second, refreshing);
        TestTurns.take(second, refreshing);
        second.castImmediate(ally2.getSkills().get(SkillType.COMMON), ally2, List.of(enemy2));
        Assertions.assertEquals(4, refreshing.getBuffManager().stacksOf(SYNC), "2 -> 4 stacks before expiry");
        TestTurns.take(second, refreshing);
        TestTurns.take(second, refreshing);
        Assertions.assertEquals(4, refreshing.getBuffManager().stacksOf(SYNC),
                "the refresh restarted three turns: two more turns later the layers are still all there");
        TestTurns.take(second, refreshing);
        Assertions.assertEquals(0, refreshing.getBuffManager().stacksOf(SYNC));

        // At the ten-layer cap an ally attack adds no layer but still refreshes the shared clock (capture:
        // turns_left stayed 3 on the single Layer=10 modifier throughout the trial).
        Character e6 = astra(6);
        Character ally3 = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy3 = BattleFixture.dummy();
        Battle third = BattleFixture.started(List.of(e6, ally3), List.of(enemy3), noCrit());
        Assertions.assertEquals(10, e6.getBuffManager().stacksOf(SYNC));
        Assertions.assertTrue(e6.getBuffManager().hasState(SYNC_TIMER), "E6's opening ten also start the shared timer");
        TestTurns.take(third, e6);
        TestTurns.take(third, e6);
        third.castImmediate(ally3.getSkills().get(SkillType.COMMON), ally3, List.of(enemy3));
        Assertions.assertEquals(10, e6.getBuffManager().stacksOf(SYNC), "still capped at ten");
        TestTurns.take(third, e6);
        TestTurns.take(third, e6);
        Assertions.assertEquals(10, e6.getBuffManager().stacksOf(SYNC),
                "an attack at the cap still refreshed all ten layers to a new three-turn clock");
        TestTurns.take(third, e6);
        Assertions.assertEquals(0, e6.getBuffManager().stacksOf(SYNC));
    }

    @Test
    public void eidolonOneAddsTrueDamageAndDoublesTheTraceEnergy() {
        Character e1 = astra(1);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(e1, ally), List.of(enemy), noCrit());
        e1.setCurrentEnergy(e1.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(e1, List.of(enemy)));
        double withE1 = basicLoss(battle, ally, enemy);

        Character e0 = astra(0);
        Character ally0 = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy0 = BattleFixture.dummy();
        Battle baseline = BattleFixture.started(List.of(e0, ally0), List.of(enemy0), noCrit());
        e0.setCurrentEnergy(e0.getMaxEnergy());
        Assertions.assertTrue(baseline.castUltra(e0, List.of(enemy0)));
        double withoutE1 = basicLoss(baseline, ally0, enemy0);
        System.out.println("[1515] eidolon1 basic: with=" + withE1 + " without=" + withoutE1);
        Assertions.assertTrue(withE1 > withoutE1,
                "星魂1: 结界内我方普攻后，再按本次总伤害的 24% 造成真实伤害");
    }

    @Test
    public void eidolonFourDoublesTheUltimateMultiplier() {
        double plain = ultLoss(astra(0));
        double e4 = ultLoss(astra(4));
        System.out.println("[1515] ult loss: e0=" + plain + " e4=" + e4 + " ratio=" + (e4 / plain));
        Assertions.assertEquals(2.0, e4 / plain, 0.05,
                "星魂4: 终结技伤害倍率提高原倍率的 100%（×2）");
    }

    private static double ultLoss(Character astra) {
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(astra), List.of(enemy), noCrit());
        astra.setCurrentEnergy(astra.getMaxEnergy());
        double before = enemy.getCurrentHp();
        Assertions.assertTrue(battle.castUltra(astra, List.of(enemy)));
        return before - enemy.getCurrentHp();
    }

    @Test
    public void eidolonSixStartsAtTenSyncopationAndRefundsEnergyEveryFourUlts() {
        Character e6 = astra(6);
        Battle battle = BattleFixture.started(List.of(e6), List.of(BattleFixture.dummy()), noCrit());
        Assertions.assertEquals(10, e6.getBuffManager().stacksOf(SYNC), "星魂6: 战斗开始时 10 个切分音");
        Assertions.assertEquals(3, e6.getResources().value(UCOUNT),
                "the ability's DV_UltraCountdown starts below the trigger: the first Ultimate pays the 240");
        e6.setCurrentEnergy(e6.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(e6, List.of(battle.enemyUnits().getFirst())));
        Assertions.assertEquals(240.0, e6.getCurrentEnergy(), 1e-6,
                "星魂6 第一次施放终结技就固定恢复 240 点能量");
        Assertions.assertEquals(0, e6.getResources().value(UCOUNT), "计数清零，等待下一个 4 次周期");

        // "可再次触发": after the immediate first trigger the next one comes after four more Ultimates.
        e6.setCurrentEnergy(0);
        for (int i = 1; i <= 3; i++) {
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                    com.laosun.aluminium.enums.TriggerEvent.ULT_CAST, e6, e6, 0, 0));
            Assertions.assertEquals(40.0 * i, e6.getCurrentEnergy(), 1e-6,
                    "Ultimate " + i + " after the trigger pays only the solo zero-link 40 (not the E6 240)");
        }
        Assertions.assertEquals(3, e6.getResources().value(UCOUNT));
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                com.laosun.aluminium.enums.TriggerEvent.ULT_CAST, e6, e6, 0, 0));
        Assertions.assertEquals(240.0, e6.getCurrentEnergy(), 1e-6,
                "the fifth Ultimate overall (four after the first trigger) pays the E6 240 again (energy reaches the cap)");
        Assertions.assertEquals(0, e6.getResources().value(UCOUNT));
    }

    @Test
    public void astraUltimateTriggersZeroLinkWithEllenAndSoloUltPaysFortyEnergy() {
        Character astra = astra(0);
        Character ellen = CharacterFactory.create(ELLEN, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle paired = BattleFixture.started(List.of(ellen, astra), List.of(enemy), noCrit());
        astra.setCurrentEnergy(astra.getMaxEnergy());
        Assertions.assertTrue(paired.castUltra(astra, List.of(enemy)));
        Assertions.assertEquals(6, ellen.getResources().value("char:1514/bite"),
                "零号连线: 高歌(+1) + 利齿修剪法(自身1+额外1) + 冰海潜游式不耗，3+3=6");
        Assertions.assertTrue(enemy.getBuffManager().hasState("char:1514/bite_mark"),
                "零号连线的冰海潜游式使目标陷入咬痕");

        Character solo = astra(0);
        Battle alone = BattleFixture.started(List.of(solo), List.of(BattleFixture.dummy()), noCrit());
        solo.setCurrentEnergy(solo.getMaxEnergy());
        Assertions.assertTrue(alone.castUltra(solo, List.of(alone.enemyUnits().getFirst())));
        Assertions.assertEquals(45.0, solo.getCurrentEnergy(), 1e-6,
                "队伍中没有艾莲: 终结技后额外恢复 40 点能量 (5 + 40)");
    }
}
