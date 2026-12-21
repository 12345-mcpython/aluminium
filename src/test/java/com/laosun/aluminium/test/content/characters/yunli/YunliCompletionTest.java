package com.laosun.aluminium.test.content.characters.yunli;

import com.laosun.aluminium.ai.TargetSelector;
import com.laosun.aluminium.buff.ControlBuff;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.buff.TauntBuff;
import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemySkill;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.DebuffClass;
import com.laosun.aluminium.enums.SkillCategory;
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
 * 1221 Yunli's remaining clauses: the Ultimate's Parry window (taunt, damage reduction, control immunity,
 * next-counter crit damage), the Intuit: Slash / Cull counters and their lifetimes, the three traces, the
 * technique's opening Cull, and every Eidolon.
 */
public class YunliCompletionTest {
    private static final int YUNLI = 1221;
    private static final int LEVEL = 80;
    private static final double EPS = 1e-6;

    private static final String PARRY = "char:1221/parry";
    private static final String TAUNT = "char:1221/taunt";
    private static final String SLASH_ECHO = "char:1221/slash_echo";
    private static final String TECH_BOOST = "internal:1221/technique_boost";

    // ------------------------------------------------------------------ Ultimate

    /**
     * 「消耗120点能量，云璃获得【格挡】并使敌方全体陷入嘲讽状态，持续至下一个我方或敌方回合结束时」.
     * The taunt marker sits on the taunter (the engine's TauntBuff is read from the candidates an attack can
     * choose), so single-target and blast attacks must choose Yunli; an ally's or an enemy's turn end removes
     * the Parry. A companion Cull/Slash is checked in the following tests.
     */
    @Test
    public void theUltimateParriesAndTauntsUntilTheNextTurnEnd() {
        for (String whoseTurnEnds : List.of("ally", "enemy")) {
            Character yunli = yunli(0);
            Character ally = CharacterFactory.create(1001, LEVEL);
            Enemy first = BattleFixture.dummy();
            Enemy second = BattleFixture.dummy();
            Battle battle = BattleFixture.started(List.of(yunli, ally), List.of(first, second), BattleFixture.alwaysRoll(0.9999));
            double allies = first.getCurrentHp() + second.getCurrentHp();

            yunli.setCurrentEnergy(yunli.getMaxEnergy());
            Assertions.assertTrue(battle.castUltra(yunli, List.of(first)), "the Ultimate is cast at full energy");
            Assertions.assertTrue(yunli.getBuffManager().hasState(PARRY), "「获得【格挡】」");
            List<TauntBuff> taunts = yunli.getBuffManager().allBuffsOf(TauntBuff.class);
            Assertions.assertEquals(1, taunts.size(), "the taunt marker is on Yunli (the taunter), or enemies would not aim at her");
            Assertions.assertEquals(TAUNT, taunts.getFirst().getBuffName(), "the marker is named so its own end can take it off");
            Assertions.assertSame(yunli,
                    TargetSelector.select(battle, List.of(ally, yunli), TargetSelector.Intent.SINGLE, new Random(7)),
                    "a single-target attack must choose the taunter");
            Assertions.assertSame(yunli,
                    TargetSelector.select(battle, List.of(ally, yunli), TargetSelector.Intent.BLAST, new Random(7)),
                    "the centre of a blast attack must choose the taunter too");
            Assertions.assertEquals(allies, first.getCurrentHp() + second.getCurrentHp(), EPS,
                    "the Ultimate itself only grants Parry/taunt - no damage before the Parry window closes");

            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END,
                    "enemy".equals(whoseTurnEnds) ? first : ally,
                    "enemy".equals(whoseTurnEnds) ? first : ally, 0, 0));
            battle.processRequests();

            Assertions.assertFalse(yunli.getBuffManager().hasState(PARRY),
                    "the Parry ends at the end of the next " + whoseTurnEnds + " turn");
            Assertions.assertTrue(yunli.getBuffManager().allBuffsOf(TauntBuff.class).isEmpty(),
                    "the taunt comes off with the Parry");
            Assertions.assertEquals(0.0, yunli.getBuffManager().debuffResistOf(DebuffClass.CONTROL), EPS,
                    "却邪's control immunity comes off with the Parry");
            Assertions.assertTrue(allies - (first.getCurrentHp() + second.getCurrentHp()) > 0,
                    "if no counter triggered, the expiry launches Intuit: Slash (there is only one enemy target to hit)");
        }
    }

    /**
     * 行迹 却邪: 「【格挡】状态下抵抗受到的控制类负面效果，并使受到的伤害降低20%」 - both clauses while the
     * Parry is up, and both gone once it ends (the control case is a real tryApplyDebuff with an RNG that would
     * otherwise always land).
     */
    @Test
    public void theParryGuardsAgainstControlAndReducesIncomingDamageByTwentyPercent() {
        // Incoming damage: same hit, with Parry and without.
        Character guarded = yunli(0);
        Enemy source = BattleFixture.dummy();
        Battle parriedBattle = BattleFixture.started(List.of(guarded), List.of(source), BattleFixture.alwaysRoll(0.9999));
        guarded.setCurrentEnergy(guarded.getMaxEnergy());
        Assertions.assertTrue(parriedBattle.castUltra(guarded, List.of(source)));

        Character plain = yunli(0);
        Enemy other = BattleFixture.dummy();
        Battle plainBattle = BattleFixture.started(List.of(plain), List.of(other), BattleFixture.alwaysRoll(0.9999));

        double hitAmount = 500;
        double guardedBefore = guarded.getCurrentHp();
        parriedBattle.applyDamage(guarded, new Damage(source, guarded, DamageElement.PHYSICAL, DamageType.NORMAL, hitAmount));
        parriedBattle.processRequests();
        double guardedLoss = guardedBefore - guarded.getCurrentHp();
        double plainBefore = plain.getCurrentHp();
        plainBattle.applyDamage(plain, new Damage(other, plain, DamageElement.PHYSICAL, DamageType.NORMAL, hitAmount));
        plainBattle.processRequests();
        double plainLoss = plainBefore - plain.getCurrentHp();
        System.out.println("[1221-completion] parried hit loss=" + guardedLoss + " plain loss=" + plainLoss);
        Assertions.assertTrue(plainLoss > 0, "precondition: the control hit actually removes HP");
        Assertions.assertEquals(0.8, guardedLoss / plainLoss, 1e-6, "「受到的伤害降低20%」");
        // That hit also triggered the Parried Cull, which removed Parry and its guards: the next hit is normal.
        Assertions.assertFalse(guarded.getBuffManager().hasState(PARRY), "precondition: the Parried Cull consumed it");
        double afterBefore = guarded.getCurrentHp();
        parriedBattle.applyDamage(guarded, new Damage(source, guarded, DamageElement.PHYSICAL, DamageType.NORMAL, hitAmount));
        parriedBattle.processRequests();
        double afterLoss = afterBefore - guarded.getCurrentHp();
        Assertions.assertEquals(plainLoss, afterLoss, 1e-6, "after the Parry is gone the damage reduction is gone too");

        // Control: a real FROZEN application with an RNG that would otherwise always land.
        ControlBuff frozen = new ControlBuff(Constant.CONTROL_EFFECTS.get("FROZEN"), 2);
        Character noParry = yunli(0);
        Enemy e0 = BattleFixture.dummy();
        Battle controlOff = BattleFixture.started(List.of(noParry), List.of(e0), BattleFixture.alwaysRoll(0.0));
        Assertions.assertTrue(controlOff.tryApplyDebuff(e0, noParry, frozen, 1.0, null),
                "control: without Parry the Frozen lands");

        Character withParry = yunli(0);
        Enemy e1 = BattleFixture.dummy();
        Battle controlOn = BattleFixture.started(List.of(withParry), List.of(e1), BattleFixture.alwaysRoll(0.0));
        withParry.setCurrentEnergy(withParry.getMaxEnergy());
        Assertions.assertTrue(controlOn.castUltra(withParry, List.of(e1)));
        ControlBuff whileParried = new ControlBuff(Constant.CONTROL_EFFECTS.get("FROZEN"), 2);
        Assertions.assertFalse(controlOn.tryApplyDebuff(e1, withParry, whileParried, 1.0, null),
                "「【格挡】状态下抵抗受到的控制类负面效果」: 100% control resistance while Parried");
        controlOn.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, e1, e1, 0, 0));
        controlOn.processRequests();
        Assertions.assertTrue(controlOn.tryApplyDebuff(e1, withParry,
                        new ControlBuff(Constant.CONTROL_EFFECTS.get("FROZEN"), 2), 1.0, null),
                "after the Parry expires the control immunity is gone");
    }
    /**
     * 「触发天赋的反击效果时，将替换为发动反击【勘破•灭】同时移除【格挡】效果」: the talent counter becomes Cull,
     * whose six extra 72% hits land in addition to the 220% main / 110% adjacent blast; all count as Ultimate DMG.
     * Counterexample: without Parry the same TAKING_HIT is the ordinary 120% / 60% counter and launches no extras.
     */
    @Test
    public void theParriedTalentCounterBecomesCullWithSixExtraHits() {
        Character parried = yunli(0);
        Enemy target = BattleFixture.dummy();
        Battle withParry = BattleFixture.started(List.of(parried), List.of(target), BattleFixture.alwaysRoll(0.9999));
        List<Damage> parriedHits = hitsBy(withParry, parried);
        parried.setCurrentEnergy(parried.getMaxEnergy());
        Assertions.assertTrue(withParry.castUltra(parried, List.of(target)));
        double energyBefore = parried.getCurrentEnergy();
        double hpBefore = target.getCurrentHp();
        withParry.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, target, parried, 0, 100));
        withParry.processRequests();

        List<Damage> culls = parriedHits.stream()
                .filter(d -> d.getCastCategory() == SkillCategory.ULTRA).toList();
        System.out.println("[1221-completion] parried counter hits=" + culls.size()
                + " categories=" + culls.stream().map(Damage::getCastCategory).distinct().toList()
                + " types=" + culls.stream().map(Damage::getType).distinct().toList()
                + " damage=" + culls.stream().map(Damage::toValue).toList());
        Assertions.assertEquals(7, culls.size(), "one 220% main instance + six random 72% extras against a single enemy");
        Assertions.assertEquals(1, culls.stream().filter(d -> Math.abs(d.getSkillBaseValue() - mainBase(culls)) < EPS).count(),
                "exactly one main instance");
        double main = mainOf(culls);
        double eachExtra = culls.stream().filter(d -> d.getSkillBaseValue() < main / 2).findFirst().orElseThrow().toValue();
        Assertions.assertEquals(0.72 / 2.2, eachExtra / main, 0.02, "each extra hit is 72% against the 220% main hit");
        Assertions.assertTrue(culls.stream().allMatch(d -> d.getType() == DamageType.ADDITIONAL),
                "a counter is a follow-up attack (ADDITIONAL)");
        Assertions.assertEquals(15.0, parried.getCurrentEnergy() - energyBefore, EPS,
                "触发天赋的反击效果 also restores the Talent's 15 energy");
        Assertions.assertFalse(parried.getBuffManager().hasState(PARRY), "the Parry is removed together with the counter");
        Assertions.assertFalse(parried.getBuffManager().hasState(SLASH_ECHO), "Cull is not a Slash, so 灼毂 does not arm");
        Assertions.assertTrue(hpBefore > target.getCurrentHp(), "the counter dealt damage");

        // Counterexample: no Parry -> the ordinary Talent counter, 120% / 60%, no extra hits, not Ultimate DMG.
        Character plain = yunli(0);
        Enemy other = BattleFixture.dummy();
        Battle withoutParry = BattleFixture.started(List.of(plain), List.of(other), BattleFixture.alwaysRoll(0.9999));
        List<Damage> plainHits = hitsBy(withoutParry, plain);
        withoutParry.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, other, plain, 0, 100));
        withoutParry.processRequests();
        Assertions.assertEquals(1, plainHits.size(), "the unparried counter has one main instance and no extras");
        Assertions.assertEquals(DamageType.TALENT, plainHits.getFirst().getType());
        Assertions.assertNotEquals(SkillCategory.ULTRA, plainHits.getFirst().getCastCategory(),
                "the ordinary counter is not stamped as an Ultimate instance");
        Assertions.assertEquals(1.2 / 2.2, plainHits.getFirst().toValue() / main, 0.02,
                "120% against Cull's 220% main hit (same attacker, target and ATK buff)");
    }

    /**
     * 「并使云璃下一次反击造成的暴击伤害提高100%」: with a guaranteed crit the parried Cull multiplies by
     * 1 + CRIT_ATTACK + 1.0, while the ordinary counter (no Parry) only uses 1 + CRIT_ATTACK.
     */
    @Test
    public void theParriedCounterGetsOneHundredPercentCriticalDamage() {
        double critDamage = yunli(0).getAttribute(AttributeType.CRIT_ATTACK).get();
        double parriedCrit = firstMain(yunli(0), true, true);
        double parriedPlain = firstMain(yunli(0), true, false);
        double plainCrit = firstMain(yunli(0), false, true);
        double plainPlain = firstMain(yunli(0), false, false);
        System.out.println("[1221-completion] crit damage stat=" + critDamage + " parried crit/plain="
                + (parriedCrit / parriedPlain) + " plain crit/plain=" + (plainCrit / plainPlain));
        Assertions.assertEquals(2.0 + critDamage, parriedCrit / parriedPlain, 1e-6,
                "the next counter's CRIT_ATTACK is raised by 100% for this instance only");
        Assertions.assertEquals(1.0 + critDamage, plainCrit / plainPlain, 1e-6,
                "the ordinary counter (no Parry) gets no such bonus");
    }

    // ------------------------------------------------------------------ expiry and 灼毂

    /**
     * 「若【格挡】状态期间没有触发反击，状态结束时…发动反击【勘破•斩】」 and 行迹 灼毂:
     * 「每发动1次【勘破•斩】后，下一次【勘破•斩】将替换为【勘破•灭】」.
     * Slash -> Cull -> Slash across three Parry windows; each is a random-enemy Ultimate-class attack.
     */
    @Test
    public void theParryExpirySlashesAndTheTraceTurnsEverySecondSlashIntoCull() {
        Character yunli = yunli(0);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(yunli), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        List<Damage> hits = hitsBy(battle, yunli);

        List<Integer> counts = new ArrayList<>();
        for (int round = 0; round < 3; round++) {
            hits.clear();
            yunli.setCurrentEnergy(yunli.getMaxEnergy());
            Assertions.assertTrue(battle.castUltra(yunli, List.of(enemy)), "Ultimate round " + round);
            Assertions.assertTrue(yunli.getBuffManager().hasState(PARRY));
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, enemy, enemy, 0, 0));
            battle.processRequests();
            List<Damage> intuitions = hits.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA).toList();
            counts.add(intuitions.size());
            System.out.println("[1221-completion] parry window " + round + " hits=" + intuitions.size()
                    + " echo=" + yunli.getBuffManager().hasState(SLASH_ECHO));
            if (round == 0) {
                Assertions.assertTrue(yunli.getBuffManager().hasState(SLASH_ECHO),
                        "after a Slash, 灼毂 arms the replacement");
            } else if (round == 1) {
                Assertions.assertFalse(yunli.getBuffManager().hasState(SLASH_ECHO),
                        "the one-shot replacement is consumed by the Cull");
            } else {
                Assertions.assertTrue(yunli.getBuffManager().hasState(SLASH_ECHO),
                        "a fresh Slash arms it again");
            }
        }
        Assertions.assertEquals(List.of(1, 7, 1), counts,
                "Slash (one main), Cull (main + six extras), Slash again");
    }

    // ------------------------------------------------------------------ traces and Eidolons

    /**
     * 星魂 1: 「【勘破•斩】与【勘破•灭】造成的伤害提高20%，【勘破•灭】的额外伤害次数增加3次」.
     * E0 builds 6 extras at the row's share; E1 builds 9 extras at 1.2x the row's share for both Slash and Cull.
     */
    @Test
    public void eidolonOneRaisesIntuitDamageAndAddsThreeExtraHits() {
        List<Damage> e0Cull = parryCull(yunli(0));
        List<Damage> e1Cull = parryCull(yunli(1));
        Assertions.assertEquals(7, e0Cull.size());
        Assertions.assertEquals(10, e1Cull.size(), "E1: one main + six + three extra instances");
        Integer extraE0 = countExtras(e0Cull);
        Integer extraE1 = countExtras(e1Cull);
        Assertions.assertEquals(6, extraE0);
        Assertions.assertEquals(9, extraE1);
        double main0 = mainOf(e0Cull);
        double main1 = mainOf(e1Cull);
        System.out.println("[1221-completion] E1 cull main0=" + main0 + " main1=" + main1 + " ratio=" + main1 / main0);
        Assertions.assertEquals(1.2, main1 / main0, 1e-6, "all Intuit damage +20%");

        double slash0 = mainOf(slashViaExpiry(yunli(0)));
        double slash1 = mainOf(slashViaExpiry(yunli(1)));
        Assertions.assertEquals(1.2, slash1 / slash0, 1e-6, "Slash shares the same +20%");

        double extra0 = e0Cull.stream().filter(d -> d.getSkillBaseValue() < main0 / 2).findFirst().orElseThrow().toValue();
        double extra1 = e1Cull.stream().filter(d -> d.getSkillBaseValue() < main1 / 2).findFirst().orElseThrow().toValue();
        Assertions.assertEquals(1.2, extra1 / extra0, 0.03, "the extra hits scale up by the same 20%");
    }

    /**
     * 星魂 2: 「发动反击造成伤害时无视敌方目标20%的防御力」 - every instance of the Talent counter and of
     * Slash/Cull carries the 0.2 DEF-ignore, and without E2 it is zero.
     */
    @Test
    public void eidolonTwoCountersIgnoreTwentyPercentDefence() {
        Enemy tank = Enemy.fromAttributes("Defence Dummy", 1_000_000, 800, 100, 100);
        for (Damage damage : parryCull(yunli(2), tank)) {
            Assertions.assertEquals(0.2, damage.getDefenceIgnore(), EPS, "E2 Cull: every instance ignores 20% DEF");
        }
        for (Damage damage : parryCull(yunli(1), Enemy.fromAttributes("Defence Dummy", 1_000_000, 800, 100, 100))) {
            Assertions.assertEquals(0.0, damage.getDefenceIgnore(), EPS, "E1 carries no DEF ignore");
        }
        Character yunli = yunli(2);
        Enemy enemy = Enemy.fromAttributes("Defence Dummy", 1_000_000, 800, 100, 100);
        Battle battle = BattleFixture.started(List.of(yunli), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        List<Damage> hits = hitsBy(battle, yunli);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, yunli, 0, 100));
        battle.processRequests();
        Assertions.assertEquals(1, hits.size());
        Assertions.assertEquals(0.2, hits.getFirst().getDefenceIgnore(), EPS, "the ordinary Talent counter ignores 20% DEF as well");

        double e1 = mainOf(parryCull(yunli(1), Enemy.fromAttributes("Defence Dummy", 1_000_000, 800, 100, 100)));
        double e2 = mainOf(parryCull(yunli(2), Enemy.fromAttributes("Defence Dummy", 1_000_000, 800, 100, 100)));
        Enemy reference = Enemy.fromAttributes("Defence Dummy", 1_000_000, 800, 100, 100);
        double defence = reference.getAttribute(AttributeType.DEFENCE).get();
        Assertions.assertTrue(defence > 0, "precondition: the target has DEF to ignore");
        double constant = Constant.DEFENCE_CONST + Constant.DEFENCE_PER_LEVEL * LEVEL;
        double expectedRatio = (defence + constant) / (defence * 0.8 + constant);
        System.out.println("[1221-completion] E2/E1 damage ratio=" + (e2 / e1) + " expected=" + expectedRatio + " def=" + defence);
        Assertions.assertEquals(expectedRatio, e2 / e1, 1e-6, "the actual damage follows the DEF formula with 20% ignored");
    }

    /**
     * 星魂 4: 「发动【勘破•斩】或【勘破•灭】后使自身效果抵抗提高50%，持续1回合」 - after a Slash/Cull, not after
     * an ordinary Talents counter.
     */
    @Test
    public void eidolonFourRaisesEffectResistanceOnlyAfterSlashOrCull() {
        Assertions.assertEquals(0.5, effectResAfter(yunli(4), true), EPS, "E4 after the Parry-expiry Slash");
        Assertions.assertEquals(0.0, effectResAfter(yunli(0), true), EPS, "control: no E4, no raise");
        Assertions.assertEquals(0.0, effectResAfter(yunli(4), false), EPS,
                "an ordinary Talent counter is neither Slash nor Cull, so it does not trigger E4");
    }

    /**
     * 星魂 6: 「【格挡】状态期间，敌方主动施放技能时无论是否攻击云璃，都会触发【勘破•灭】同时移除【格挡】效果」,
     * plus +15% crit chance and +20% Physical RES PEN on Slash/Cull damage.
     */
    @Test
    public void eidolonSixAnswersAnyEnemySkillAndSharpensIntuitHits() {
        Character yunli = yunli(6);
        Character ally = CharacterFactory.create(1001, LEVEL);
        Enemy caster = BattleFixture.dummy();
        Enemy neighbour = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(yunli, ally), List.of(caster, neighbour), BattleFixture.alwaysRoll(0.9999));
        List<Damage> hits = hitsBy(battle, yunli);
        yunli.setCurrentEnergy(yunli.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(yunli, List.of(caster)));

        // The enemy skill is aimed at the ALLY, not at Yunli: E6 still answers it, before the skill's own hit.
        new EnemySkill(DamageElement.PHYSICAL, 1.0, 1, DamageType.NORMAL).execute(battle, caster, List.of(ally));
        battle.processRequests();
        List<Damage> culls = hits.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA).toList();
        System.out.println("[1221-completion] E6 enemy-skill cull hits=" + culls.size());
        Assertions.assertEquals(11, culls.size(),
                "2-target blast main instances (caster + neighbour) + 9 extra hits = 11");
        Assertions.assertFalse(yunli.getBuffManager().hasState(PARRY), "E6's Cull removes the Parry");
        Assertions.assertTrue(culls.stream().allMatch(d -> d.getAttacker() == yunli));

        // Control: E5 has no ENEMY_SKILL_CAST answer.
        Character e5 = yunli(5);
        Enemy c5 = BattleFixture.dummy();
        Enemy n5 = BattleFixture.dummy();
        Battle b5 = BattleFixture.started(List.of(e5, CharacterFactory.create(1001, LEVEL)), List.of(c5, n5), BattleFixture.alwaysRoll(0.9999));
        List<Damage> hits5 = hitsBy(b5, e5);
        e5.setCurrentEnergy(e5.getMaxEnergy());
        Assertions.assertTrue(b5.castUltra(e5, List.of(c5)));
        new EnemySkill(DamageElement.PHYSICAL, 1.0, 1, DamageType.NORMAL).execute(b5, c5, List.of(ally));
        b5.processRequests();
        Assertions.assertEquals(0, hits5.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA).count(),
                "without E6 an enemy skill aimed elsewhere does not trigger Cull");
        Assertions.assertTrue(e5.getBuffManager().hasState(PARRY), "and the Parry stays up");

        // +15% CRIT_CHANCE: a roll between the base rate and base+0.15 crits only at E6.
        Character e2 = yunli(2);
        double baseCrit = e2.getAttribute(AttributeType.CRIT_CHANCE).get();
        double roll = baseCrit + 0.01;
        Damage e2Hit = firstMainUnderRng(yunli(2), roll);
        Damage e6Hit = firstMainUnderRng(yunli(6), roll);
        System.out.println("[1221-completion] roll=" + roll + " e2crit=" + e2Hit.isCrit() + " e6crit=" + e6Hit.isCrit());
        Assertions.assertFalse(e2Hit.isCrit(), "below E6 that roll does not crit");
        Assertions.assertTrue(e6Hit.isCrit(), "E6 raises the crit rate by 15%, so it does");

        // +20% Physical RES PEN: E6 also has E3's ULTRA+2 levels, so compare with E3 (same ULTRA level, no
        // E6 crit/pen): the non-crit hit is 1.2x.
        Damage plainE2 = firstMainUnderRng(yunli(3), 0.9999);
        Damage penE6 = firstMainUnderRng(yunli(6), 0.9999);
        Enemy probe = BattleFixture.dummy();
        System.out.println("[1221-completion] E6/E3 non-crit ratio=" + (penE6.toValue() / plainE2.toValue())
                + " extraPen=" + penE6.getExtraPenetration() + " baseRes="
                + probe.baseResistanceAgainst(DamageElement.PHYSICAL) + " allRes="
                + probe.getAttribute(AttributeType.ALL_TYPE_RESISTANCE).get()
                + " crit=" + penE6.isCrit() + " plainCrit=" + plainE2.isCrit()
                + " baseE2=" + plainE2.getSkillBaseValue() + " baseE6=" + penE6.getSkillBaseValue()
                + " valueE2=" + plainE2.toValue() + " valueE6=" + penE6.toValue());
        Assertions.assertEquals(1.2, penE6.toValue() / plainE2.toValue(), 1e-6, "20% Physical RES PEN raises this hit by a fifth");
    }

    /**
     * 行迹 真刚: 「施放反击时，云璃的攻击力提高30%，持续1回合」 - after launching a counter the ATK attribute is up
     * by 30% of her base (the 28% from static traces already sits in the before value).
     */
    @Test
    public void theCounterTraceRaisesAttackByThirtyPercentForOneTurn() {
        Character yunli = yunli(0);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(yunli), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        double before = yunli.getAttribute(AttributeType.ATTACK).get();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, yunli, 0, 100));
        battle.processRequests();
        double after = yunli.getAttribute(AttributeType.ATTACK).get();
        System.out.println("[1221-completion] ATK " + before + " -> " + after);
        Assertions.assertTrue(after > before, "ATK is raised when a counter is launched");
        Assertions.assertEquals(before * (1 + 0.30 / 1.28), after, before * 0.005,
                "the raise is 30% of her base ATK on top of the 28% static trace bonus already in `before`");
        TestTurns.take(battle, yunli);
        Assertions.assertEquals(before, yunli.getAttribute(AttributeType.ATTACK).get(), before * 0.001,
                "the ATK buff expires after one turn of its holder");
    }

    /**
     * 秘技: 「…进入战斗后，立即对随机敌方单体施放【勘破•灭】，并使本次攻击造成的伤害提高80%」.
     * With sys:technique the battle opens with Cull (main + 6 extras, Ultimate-class); without it nothing happens.
     */
    @Test
    public void theTechniqueOpensWithCullBoostedByEightyPercent() {
        Character yunli = yunli(0);
        Enemy enemy = BattleFixture.dummy();
        yunli.getBuffManager().addBuff(new StateBuff("sys:technique", 1));
        Battle battle = BattleFixture.battle(List.of(yunli), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        List<Damage> hits = hitsBy(battle, yunli);
        battle.startBattle();
        battle.processRequests();
        List<Damage> culls = hits.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA).toList();
        System.out.println("[1221-completion] technique opening hits=" + culls.size()
                + " damage=" + culls.stream().map(Damage::toValue).toList());
        Assertions.assertEquals(7, culls.size(), "random main target (one enemy: one blast centre) + six extra hits");
        Assertions.assertFalse(yunli.getBuffManager().hasState(TECH_BOOST), "the temporary boost marker is removed afterwards");
        Assertions.assertFalse(yunli.getBuffManager().hasState(PARRY), "the technique does not grant Parry");

        double techniqueMain = mainOf(culls);
        double parriedMain = mainOf(parryCull(yunli(0)));
        Assertions.assertEquals(1.8, techniqueMain / parriedMain, 1e-6,
                "本次攻击造成的伤害提高80%: the technique's Cull main is 1.8x an unboosted parried Cull main");

        Character without = yunli(0);
        Enemy untouched = BattleFixture.dummy();
        Battle quiet = BattleFixture.started(List.of(without), List.of(untouched), BattleFixture.alwaysRoll(0.9999));
        List<Damage> quietHits = hitsBy(quiet, without);
        quiet.processRequests();
        Assertions.assertEquals(0, quietHits.size(), "control: no technique state, no opening Cull");
        Assertions.assertEquals(untouched.getMaxHp(), untouched.getCurrentHp(), EPS);
    }

    // ================================================================== helpers

    private static Character yunli(int eidolon) {
        return CharacterFactory.create(YUNLI, LEVEL, true, null, null, eidolon);
    }

    private static List<Damage> hitsBy(Battle battle, Character who) {
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == who) {
                hits.add(damage);
            }
        });
        return hits;
    }

    private static double mainBase(List<Damage> hits) {
        return hits.stream().mapToDouble(Damage::getSkillBaseValue).max().orElseThrow();
    }

    private static double mainOf(List<Damage> hits) {
        return hits.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA)
                .max(java.util.Comparator.comparingDouble(Damage::getSkillBaseValue))
                .orElseThrow().toValue();
    }

    private static int countExtras(List<Damage> hits) {
        double main = mainBase(hits);
        return (int) hits.stream().filter(d -> d.getSkillBaseValue() < main / 2).count();
    }

    /** Cast the Ultimate and fire TAKING_HIT from one enemy: the Parried counter (Cull), its hits. */
    private static List<Damage> parryCull(Character yunli) {
        return parryCull(yunli, BattleFixture.dummy());
    }

    private static List<Damage> parryCull(Character yunli, Enemy enemy) {
        Battle battle = BattleFixture.started(List.of(yunli), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        List<Damage> hits = hitsBy(battle, yunli);
        yunli.setCurrentEnergy(yunli.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(yunli, List.of(enemy)));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, yunli, 0, 100));
        battle.processRequests();
        return hits.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA).toList();
    }

    /** Cast the Ultimate and end an enemy turn: the Parry-expiry Slash. */
    private static List<Damage> slashViaExpiry(Character yunli) {
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(yunli), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        List<Damage> hits = hitsBy(battle, yunli);
        yunli.setCurrentEnergy(yunli.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(yunli, List.of(enemy)));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, enemy, enemy, 0, 0));
        battle.processRequests();
        return hits.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA).toList();
    }

    private static double firstMain(Character yunli, boolean parried, boolean crit) {
        Enemy enemy = BattleFixture.dummy();
        Random rng = crit ? BattleFixture.alwaysRoll(0.0) : BattleFixture.alwaysRoll(0.9999);
        Battle battle = BattleFixture.started(List.of(yunli), List.of(enemy), rng);
        List<Damage> hits = hitsBy(battle, yunli);
        if (parried) {
            yunli.setCurrentEnergy(yunli.getMaxEnergy());
            Assertions.assertTrue(battle.castUltra(yunli, List.of(enemy)));
        }
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, yunli, 0, 100));
        battle.processRequests();
        return hits.stream().filter(d -> !parried || d.getCastCategory() == SkillCategory.ULTRA)
                .max(java.util.Comparator.comparingDouble(Damage::getSkillBaseValue)).orElseThrow().toValue();
    }

    private static Damage firstMainUnderRng(Character yunli, double roll) {
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(yunli), List.of(enemy), BattleFixture.alwaysRoll(roll));
        List<Damage> hits = hitsBy(battle, yunli);
        yunli.setCurrentEnergy(yunli.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(yunli, List.of(enemy)));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, yunli, 0, 100));
        battle.processRequests();
        return hits.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA)
                .max(java.util.Comparator.comparingDouble(Damage::getSkillBaseValue)).orElseThrow();
    }

    private static double effectResAfter(Character yunli, boolean viaSlash) {
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(yunli), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        double before = yunli.getAttribute(AttributeType.EFFECT_RESISTANCE).get();
        if (viaSlash) {
            yunli.setCurrentEnergy(yunli.getMaxEnergy());
            Assertions.assertTrue(battle.castUltra(yunli, List.of(enemy)));
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, enemy, enemy, 0, 0));
        } else {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, yunli, 0, 100));
        }
        battle.processRequests();
        return yunli.getAttribute(AttributeType.EFFECT_RESISTANCE).get() - before;
    }
}
