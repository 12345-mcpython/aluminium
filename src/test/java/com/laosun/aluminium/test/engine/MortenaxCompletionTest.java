package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.SkillCastability;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1507 Mortenax Blade's remaining combat clauses: the 10% Max-HP Skill cost and its flat HP floor, the enhanced
 * Skill row (raw Skill21 has the same damage/cost hashes as Skill02), the Skill-Point waiver, the nine-Charge extra
 * follow-up Skill, and the enhanced-row skill-level raises that the first pass collapsed onto TALENT twice.
 */
public class MortenaxCompletionTest {
    private static final int MORTENAX = 1507;
    private static final int LEVEL = 80;
    private static final String FURY = "char:1507/infinite_fury";
    private static final String CHARGE = "char:1507/charge";
    private static final double EPS = 1e-6;

    /**
     * The enhanced Skill (slot 9) pays 10% of Max HP, deals 72% Max HP to every enemy, and then four random single
     * hits of 24% Max HP each. Two enemies: 2 area instances + 4 bounce instances = 6.
     */
    @Test
    public void theEnhancedSkillPaysTenPercentMaxHpAndDealsTheDocumentedSpread() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy first = BattleFixture.dummy();
        Enemy second = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(mortenax), List.of(first, second), BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(first));
        battle.processRequests();
        mortenax.setCurrentHpForEffect(mortenax.getMaxHp());
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == mortenax) {
                hits.add(damage);
            }
        });
        double hpBefore = mortenax.getCurrentHp();
        Assertions.assertTrue(battle.castImmediate(mortenax.getSkills().get(SkillType.SKILL), mortenax, List.of(first)),
                "the enhanced Skill is castable in the form");
        battle.processRequests();
        double hpPaid = hpBefore - mortenax.getCurrentHp();
        double maxHp = mortenax.getMaxHp();
        long area = hits.stream().filter(h -> Math.abs(h.getSkillBaseValue() - maxHp * 0.72) < EPS).count();
        long bounce = hits.stream().filter(h -> Math.abs(h.getSkillBaseValue() - maxHp * 0.24) < EPS).count();
        System.out.println("[1507-completion] enhanced Skill paid " + hpPaid + " HP; hits=" + hits.size()
                + " area72=" + area + " bounce24=" + bounce + " totalBase="
                + hits.stream().mapToDouble(Damage::getSkillBaseValue).sum());
        Assertions.assertAll("强化战技：10%生命上限代价 + 全体72% + 4次随机24%（每发按生命上限）",
                () -> Assertions.assertEquals(maxHp * 0.10, hpPaid, EPS, "「消耗等同于生命上限10%的生命值」"),
                () -> Assertions.assertEquals(6, hits.size(), "2 area instances + exactly 4 extra random hits"),
                () -> Assertions.assertEquals(2, area, "72% Max HP to both enemies"),
                () -> Assertions.assertEquals(4, bounce, "four 24% Max-HP random instances"),
                () -> Assertions.assertTrue(hits.stream().allMatch(h -> h.getType() == DamageType.NORMAL),
                        "the ordinary Skill is not reclassified as follow-up"));
    }

    /**
     * 「当前生命值不足…降低至1点」 and 「当前生命值小于等于1时…无法施放战技」 read through the real cost and gate.
     */
    @Test
    public void theSkillStopsAtOneHpWhenShortAndIsLockedAtOneHp() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        mortenax.setCurrentHpForEffect(10);
        Assertions.assertTrue(SkillCastability.allows(mortenax.getSkills().get(SkillType.SKILL), mortenax, battle),
                "10 HP is more than 1, so the form allows the Skill");

        battle.castImmediate(mortenax.getSkills().get(SkillType.SKILL), mortenax, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(1.0, mortenax.getCurrentHp(), EPS, "「若当前生命值不足…降低至1点」");
        Assertions.assertFalse(SkillCastability.allows(mortenax.getSkills().get(SkillType.SKILL), mortenax, battle),
                "「当前生命值小于等于1时，千冶•刃无法施放战技」");
    }

    /**
     * 「施放战技时不消耗战技点」 through the real policy path with an empty pool.
     */
    @Test
    public void theSkillIsCastableWithZeroSkillPoints() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        while (battle.spendSkillPoint()) {
            // empty the pool
        }
        Assertions.assertEquals(0, battle.getSkillPoints(), "precondition: no Skill Points");
        battle.setCurrentMove(new Signal(mortenax));
        boolean cast = battle.useSkill(mortenax.getSkills().get(SkillType.SKILL), List.of(enemy));
        battle.processRequests();
        Assertions.assertTrue(cast, "the enhanced Skill does not require or consume a Skill Point");
        Assertions.assertEquals(0, battle.getSkillPoints(), "still zero after the free cast");
    }

    /**
     * Charge 9 and HP > 1: spend all nine Charge, restore the Talent #2 energy (25 at Lv10), and command the
     * enhanced Skill once more. That commanded cast is a follow-up: its damage is ADDITIONAL and announces FOLLOW_UP.
     */
    @Test
    public void nineChargesPayTwentyFiveEnergyAndCastTheEnhancedSkillAsAFollowUp() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        mortenax.setCurrentHpForEffect(mortenax.getMaxHp());
        mortenax.setCurrentEnergy(0);
        mortenax.getResources().get(CHARGE).setExactValue(8);
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == mortenax) {
                hits.add(damage);
            }
        });
        double energyBefore = mortenax.getCurrentEnergy();
        double hpBefore = mortenax.getCurrentHp();

        gainCharge(battle, mortenax, 1);

        double energyGain = mortenax.getCurrentEnergy() - energyBefore;
        double hpPaid = hpBefore - mortenax.getCurrentHp();
        System.out.println("[1507-completion] extra Skill: energyGain=" + energyGain + " hpPaid=" + hpPaid
                + " charge=" + mortenax.getResources().value(CHARGE) + " hits=" + hits.size()
                + " types=" + hits.stream().map(Damage::getType).distinct().toList());
        Assertions.assertAll("9点充能兑现：回复25能量 + 额外施放一次强化战技（追加攻击）",
                () -> Assertions.assertEquals(55.0, energyGain, EPS,
                        "the Talent's own +25 energy lands, plus the commanded Skill cast's ordinary 30 (got +" + energyGain + ")"),
                () -> Assertions.assertEquals(mortenax.getMaxHp() * 0.10, hpPaid, EPS,
                        "the extra Skill is a real Skill cast, so it pays its 10% Max-HP cost too"),
                () -> Assertions.assertEquals(1, mortenax.getResources().value(CHARGE),
                        "the nine are spent, then the extra attack's own ATTACK_FINISHED pays one charge back"),
                () -> Assertions.assertEquals(5, hits.size(), "one enemy: 1 area + 4 bounce hits"),
                () -> Assertions.assertTrue(hits.stream().allMatch(h -> h.getType() == DamageType.ADDITIONAL),
                        "本次战技视为追加攻击: every commanded-hit instance is ADDITIONAL"));
    }

    /**
     * At exactly 1 HP the Charge may still fill to the cap, but the payout gate refuses: no energy, no extra cast.
     */
    @Test
    public void chargeNineDoesNotPayAtOneHp() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        mortenax.setCurrentHpForEffect(1);
        mortenax.setCurrentEnergy(0);
        mortenax.getResources().get(CHARGE).setExactValue(8);
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == mortenax) {
                hits.add(damage);
            }
        });

        gainCharge(battle, mortenax, 1);

        Assertions.assertAll("当前生命值不大于1：不兑现",
                () -> Assertions.assertEquals(0.0, mortenax.getCurrentEnergy(), EPS, "no 25 energy"),
                () -> Assertions.assertEquals(9, mortenax.getResources().value(CHARGE), "the charge is not spent"),
                () -> Assertions.assertTrue(hits.isEmpty(), "no extra Skill is cast"));
    }

    /**
     * E3 raises 150703, 150704 and the enhanced Ultimate 150714 (not TALENT twice); E5 raises 150701, 150702 and
     * the enhanced Basic 150708. The installed replacement rows inherit the same effective levels.
     */
    @Test
    public void theLevelEidolonsRaiseEachDataRowIncludingTheEnhancedRows() {
        Character none = startedAt(0);
        Character e3 = startedAt(3);
        Character e5 = startedAt(5);
        Assertions.assertEquals(12, e3.skillLevel(e3.getSkills().get(SkillType.ULTRA)), "E3: base Ultimate Lv10+2");
        Assertions.assertEquals(12, e3.skillLevel(e3.getSkills().get(SkillType.TALENT)), "E3: Talent Lv10+2 only");
        Assertions.assertEquals(10, none.skillLevel(none.getSkills().get(SkillType.TALENT)), "E0 Talent stays Lv10");
        Assertions.assertEquals(7, e5.skillLevel(e5.getSkills().get(SkillType.COMMON)), "E5: basic Lv6+1");
        Assertions.assertEquals(12, e5.skillLevel(e5.getSkills().get(SkillType.SKILL)), "E5: Skill Lv10+2");

        Assertions.assertEquals(12, installedLevel(e3, SkillType.ULTRA, 14), "E3: enhanced Ultimate row14 at Lv12");
        Assertions.assertEquals(10, installedLevel(none, SkillType.ULTRA, 14), "E0: enhanced Ultimate row14 at Lv10");
        Assertions.assertEquals(7, installedLevel(e5, SkillType.COMMON, 8), "E5: enhanced Basic row8 at Lv7");
        Assertions.assertEquals(6, installedLevel(none, SkillType.COMMON, 8), "E0: enhanced Basic row8 at Lv6");
        Assertions.assertEquals(12, installedLevel(e5, SkillType.SKILL, 9), "E5: enhanced Skill row9 at Lv12");
    }

    /**
     * The extra Skill (slot 9) is what E1's delayed countdown listens for. The old condition compared the slot
     * number with the full skill id 150705, so it never fired.
     */
    @Test
    public void eidolonOneDelaysTheCountdownAfterTheExtraSkill() {
        double without = countdownAfterExtraSkill(0);
        double with = countdownAfterExtraSkill(1);
        System.out.println("[1507-completion] countdown delay by E1 = " + (with - without));
        Assertions.assertTrue(with > without + EPS, "E1 delays the Infinite Fury countdown by 15% after the extra Skill");
    }

    // ==================================================================

    /** A character whose BATTLE_START level rules have actually run. */
    private static Character startedAt(int eidolon) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL, false, null, null, eidolon);
        Battle battle = BattleFixture.started(List.of(mortenax), List.of(BattleFixture.dummy()), BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        return mortenax;
    }

    private static void gainCharge(Battle battle, Character mortenax, int amount) {
        mortenax.getResources().gain(CHARGE, amount);
        battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, mortenax, CHARGE, amount));
        battle.processRequests();
    }

    private static int installedLevel(Character mortenax, SkillType slot, int expectedSkillId) {
        Character atBattleStart = CharacterFactory.create(MORTENAX, LEVEL, false, null, null,
                mortenax.getEidolonRank());
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(atBattleStart), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        battle.castImmediate(atBattleStart.getSkills().get(SkillType.ULTRA), atBattleStart, List.of(enemy));
        battle.processRequests();
        var installed = atBattleStart.getSkills().get(slot);
        Assertions.assertEquals(expectedSkillId, installed.getSkillSlot(), "precondition: replacement installed");
        return atBattleStart.skillLevel(installed);
    }

    private static double countdownAfterExtraSkill(int eidolon) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        mortenax.setCurrentHpForEffect(mortenax.getMaxHp());
        mortenax.getResources().get(CHARGE).setExactValue(8);
        double before = countdownTime(battle);
        gainCharge(battle, mortenax, 1);
        double after = countdownTime(battle);
        return after - before;
    }

    private static double countdownTime(Battle battle) {
        return battle.queue().snapshot().stream()
                .filter(signal -> signal.getCanHit() instanceof com.laosun.aluminium.entity.Countdown)
                .mapToDouble(Signal::getNextActionTime).findFirst().orElseThrow();
    }
}
