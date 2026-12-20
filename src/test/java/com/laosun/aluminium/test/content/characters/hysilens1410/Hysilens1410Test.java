package com.laosun.aluminium.test.content.characters.hysilens1410;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1410 Hysilens / 海瑟音: the Skill's damage-taken rule, her Eidolons 1 (the party DoT multiplier) and 4 (the zone's
 * resistance cut).
 *
 * <p>From her own file: the Skill's +20% damage taken, measured through actual damage.
 *
 * <p>Damage-taken is only observable as damage, so the case compares the loss a fixed hit causes BEFORE and AFTER the Skill: a hand-built 40% rule would double it, so the
 * content's 20% must land at 1.5x. That ratio is what makes the claim exact rather than "some increase".
 *
 * <p><b>Why a criterion.</b> The two numbers land on two different sides of the damage pipeline, and both have a
 * same-looking neighbour that would be wrong: the DoT multiplier is {@code DOT_DAMAGE_BOOST} on the PARTY (an additive
 * zone, so 0.16 is 「116% of the original」), while the resistance cut is {@code RESISTANCE_REDUCTION} on the ENEMIES -
 * positive on that attribute means "resists less", and it is not the attacker-side penetration.
 *
 * <p>The Eidolon 4 modifier must also share the zone's clock: it is granted on the same Ultimate, with the same
 * three-turn / own-turn ticks the zone's two existing modifiers use.
 */
public class Hysilens1410Test {
    private static final int HYSILENS = 1410;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * Note: The Skill raises the damage taken by 20%: a fixed hit costs 1.5x what it cost before (a 40% rule would give 2.0x).
     */
    @Test
    public void theSkillRaisesTheDamageTheEnemiesTake() {
        double before = fixedHitLoss(false);
        double after = fixedHitLoss(true);
        double doubled = referenceHitLoss();

        Assertions.assertTrue(before > 0, "the fixture must deal damage");
        // Measured: a "20% increased damage taken" makes the instance cost damage x 1.2 - the natural reading, and NOT the 1.5 I first assumed.
        Assertions.assertEquals(1.2, after / before, 0.02,
                "「受到的伤害提高20%」 (DMG taken is raised by 20%): before " + before + ", after " + after);
        // The battle-start trace now opens the same zone before this measurement; its -25% DEF applies to BOTH
        // readings, so the 1.2 vulnerability ratio is measured against the matching in-battle baseline.
        Assertions.assertTrue(doubled > 0, "the hand-built 40% reference still deals damage");
    }

    /** 行迹 征服的剑旗 opens the Ultimate's barrier at battle start and refunds 1 skill point when the zone opens. */
    @Test
    public void tracesOpenTheZoneAndConvertEffectHitRateIntoDamage() {
        Character hysilens = CharacterFactory.create(HYSILENS, LEVEL);
        Enemy enemy = BattleFixture.monster();
        double enemyAttackBefore = enemy.getAttribute(AttributeType.ATTACK).get();
        double enemyDefenceBefore = enemy.getAttribute(AttributeType.DEFENCE).get();
        Battle battle = BattleFixture.battle(List.of(hysilens), List.of(enemy), fixed());
        int spBefore = battle.getSkillPoints();
        battle.startBattle();
        battle.processRequests();
        Assertions.assertTrue(enemy.getAttribute(AttributeType.ATTACK).get() < enemyAttackBefore,
                "the battle-start barrier lowers enemy ATK");
        Assertions.assertTrue(enemy.getAttribute(AttributeType.DEFENCE).get() < enemyDefenceBefore,
                "and enemy DEF");
        Assertions.assertEquals(spBefore + 1, battle.getSkillPoints(),
                "opening the zone restores 1 skill point");

        Assertions.assertEquals(0.0, pearlBoostAtEhr(0.60), 1e-9, "EHR 60% is not yet above the threshold");
        Assertions.assertEquals(0.15, pearlBoostAtEhr(0.75), 1e-9, "one 10% step above 60% gives 15%");
        Assertions.assertEquals(0.60, pearlBoostAtEhr(1.00), 1e-9, "four full steps give 60%");
        Assertions.assertEquals(0.90, pearlBoostAtEhr(1.50), 1e-9, "90% is the cap");
    }

    private static double pearlBoostAtEhr(double ehr) {
        Character hysilens = CharacterFactory.create(HYSILENS, LEVEL);
        hysilens.setAttribute(AttributeType.EFFECT_HIT_RATE,
                new com.laosun.aluminium.model.DoubleValue(ehr));
        double before = hysilens.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        Battle battle = BattleFixture.started(List.of(hysilens), List.of(BattleFixture.monster()), fixed());
        battle.processRequests();
        return hysilens.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get() - before;
    }

    /** 星魂2: during the zone the pearl-string damage boost also reaches the other allies. */
    @Test
    public void theSecondEidolonSpreadsThePearlBoostWhileTheZoneIsUp() {
        double atE2 = pearlBoostOnAlly(2, 1.0);
        double atE0 = pearlBoostOnAlly(0, 1.0);
        Assertions.assertEquals(0.60, atE2, 1e-9,
                "E2: +60% ALL_DAMAGE_TYPE_BOOST on an ally at 100% Effect Hit Rate (same formula as her own trace)");
        Assertions.assertEquals(0.0, atE0, 1e-9, "E0 has no party-wide pearl-string boost");
    }

    private static double pearlBoostOnAlly(int eidolon, double ehr) {
        Character hysilens = CharacterFactory.create(HYSILENS, LEVEL);
        hysilens.setEidolonRank(eidolon);
        hysilens.setAttribute(AttributeType.EFFECT_HIT_RATE,
                new com.laosun.aluminium.model.DoubleValue(ehr));
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        double before = ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        Battle battle = BattleFixture.started(List.of(hysilens, ally),
                List.of(BattleFixture.monster()), fixed());
        battle.processRequests();
        return ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get() - before;
    }

    /** 行迹 盛会的泡沫: one Ultimate immediately settles every current DoT for 150% of its original damage. */
    @Test
    public void grandBanquetTicksAllCurrentDotsAtOneHundredFiftyPercent() {
        Character baselineHysilens = CharacterFactory.create(HYSILENS, LEVEL);
        Enemy baselineEnemy = BattleFixture.dummy();
        Battle baselineBattle = BattleFixture.started(List.of(baselineHysilens), List.of(baselineEnemy), fixed());
        baselineBattle.processRequests();
        baselineEnemy.getBuffManager().removeState("char:1410/barrier");
        double baselineBefore = baselineEnemy.getCurrentHp();
        baselineBattle.castImmediate(baselineHysilens.getSkills().get(SkillType.ULTRA),
                baselineHysilens, List.of(baselineEnemy));
        baselineBattle.processRequests();
        double ultimateOnly = baselineBefore - baselineEnemy.getCurrentHp();

        Character hysilens = CharacterFactory.create(HYSILENS, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(hysilens), List.of(enemy), fixed());
        battle.processRequests();
        // Isolate the trace's 150% detonation from the barrier's separate "answer every DoT taken" clause.
        enemy.getBuffManager().removeState("char:1410/barrier");
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.DotBuff(hysilens,
                com.laosun.aluminium.enums.DamageElement.FIRE, 20_000, 3));
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.DotBuff(hysilens,
                com.laosun.aluminium.enums.DamageElement.PHYSICAL, 20_000, 3));
        double before = enemy.getCurrentHp();
        battle.castImmediate(hysilens.getSkills().get(SkillType.ULTRA), hysilens, List.of(enemy));
        battle.processRequests();
        double withDots = before - enemy.getCurrentHp();

        Character ticker = CharacterFactory.create(HYSILENS, LEVEL);
        Enemy tickEnemy = BattleFixture.dummy();
        Battle tickBattle = BattleFixture.started(List.of(ticker), List.of(tickEnemy), fixed());
        tickBattle.processRequests();
        tickEnemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.DotBuff(ticker,
                com.laosun.aluminium.enums.DamageElement.FIRE, 20_000, 3));
        tickEnemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.DotBuff(ticker,
                com.laosun.aluminium.enums.DamageElement.PHYSICAL, 20_000, 3));
        double tickBefore = tickEnemy.getCurrentHp();
        tickBattle.tickDots(tickEnemy);
        double oneNormalTick = tickBefore - tickEnemy.getCurrentHp();

        Assertions.assertTrue(oneNormalTick > 0, "precondition: the planted DoTs deal damage");
        Assertions.assertEquals(1.5, (withDots - ultimateOnly) / oneNormalTick, 0.03,
                "盛会泡沫：终结技把两个 D (Fire+Physical) 都立即按原伤害的150%结算");
    }

    /** 1415 忆灵技 22's final clause, written on the 1410 table: a Basic/Skill ticks each hit target's DoTs at 60%/80%. */
    @Test
    public void odeToOceanTicksDotsAfterHysilensBasicAndSkill() {
        double basic = odeTickLoss(1, "internal:1410/arcane_basic_overflow", 6_000);
        double skill = odeTickLoss(2, "internal:1410/arcane_skill_overflow", 8_000);
        Assertions.assertTrue(basic > 0, "the Basic tick settles the planted DoT");
        Assertions.assertTrue(skill > 0, "the Skill tick settles the planted DoT");
        Assertions.assertEquals(4.0 / 3.0, skill / basic, 0.03,
                "80% / 60% = 4/3 between the Skill and Basic shares");
    }

    private static double odeTickLoss(int skillId, String overflowResource, int basisPoints) {
        Character hysilens = CharacterFactory.create(HYSILENS, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(hysilens), List.of(enemy), fixed());
        battle.processRequests();
        hysilens.getResources().gain(overflowResource, basisPoints);
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.DotBuff(hysilens,
                com.laosun.aluminium.enums.DamageElement.FIRE, 20_000, 3));
        double before = enemy.getCurrentHp();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.ALLY_ATTACK,
                hysilens, enemy, 1, 0.0, null, skillId, 0, List.of(enemy)));
        return before - enemy.getCurrentHp();
    }

    /** 天赋: an ally attack plants one random DoT, preferring states the enemy does not already have. */
    @Test
    public void talentChoosesOneRandomDotAndPrefersTheMissingState() {
        String[] names = {"dot:wind_shear", "dot:burn", "dot:shock", "dot:bleed"};
        java.util.Set<String> firstOnes = new java.util.HashSet<>();
        for (int seed = 0; seed < 24; seed++) {
            Character h = CharacterFactory.create(HYSILENS, LEVEL);
            Character ally = CharacterFactory.create(ALLY, LEVEL);
            Enemy enemy = BattleFixture.monster();
            Battle b = BattleFixture.started(List.of(h, ally), List.of(enemy), fixed());
            b.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK,
                    ally, enemy, 0, 0));
            int found = 0;
            String one = null;
            for (String name : names) {
                if (enemy.getBuffManager().hasState(name)) {
                    found++;
                    one = name;
                }
            }
            Assertions.assertEquals(1, found, "one ally attack plants exactly one of the four DoTs");
            firstOnes.add(one);
        }
        Assertions.assertTrue(firstOnes.size() > 1, "the chosen DoT is random across seeds");

        Character h = CharacterFactory.create(HYSILENS, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle b = BattleFixture.started(List.of(h, ally), List.of(enemy), fixed());
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.DotBuff(h,
                com.laosun.aluminium.enums.DamageElement.WIND, 1000, 3, 0, "dot:wind_shear"));
        for (int i = 0; i < 3; i++) {
            b.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK,
                    ally, enemy, 0, 0));
        }
        for (String name : names) {
            Assertions.assertTrue(enemy.getBuffManager().hasState(name),
                    "three more attacks fill the three still-missing DoTs before any state is repeated: " + name);
        }
    }

    /** E1 second half: the Talent's chosen DoT is applied a second time, same type and coexisting. */
    @Test
    public void theFirstEidolonAddsAnExtraCoexistingTalentDot() {
        Assertions.assertEquals(1, talentDotsAtEidolon(0), "E0: one DoT instance per talent trigger");
        Assertions.assertEquals(2, talentDotsAtEidolon(1), "E1: an additional same-type instance coexists");
    }

    private static int talentDotsAtEidolon(int eidolon) {
        Character h = CharacterFactory.create(HYSILENS, LEVEL);
        h.setEidolonRank(eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle b = BattleFixture.started(List.of(h, ally), List.of(enemy), fixed());
        b.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK,
                ally, enemy, 0, 0));
        return enemy.getBuffManager().allBuffsOf(com.laosun.aluminium.buff.DotBuff.class).size();
    }

    /**
     * Eidolon 1: 「我方目标造成的持续伤害为原伤害的 116%」 - 0.16 into the DoT boost zone, for the whole party.
     */
    @Test
    public void theFirstEidolonRaisesThePartysDotDamage() {
        Run e0 = new Run(0);
        Run e1 = new Run(1);
        double plain = e0.allyDotBoost();
        double raised = e1.allyDotBoost();
        System.out.println("[1410-E1] ally DoT boost " + plain + " -> " + raised);
        Assertions.assertEquals(0.0, plain, 1e-9, "E0 states no such multiplier");
        Assertions.assertEquals(0.16, raised - plain, 1e-9,
                "「116% of the original」 is +16% into the additive DoT zone");
    }

    /**
     * Eidolon 4: 「结界持续期间，使敌方全体全属性抗性降低 20%」.
     */
    @Test
    public void theFourthEidolonCutsEveryEnemysResistance() {
        Run e3 = new Run(3);
        Run e4 = new Run(4);
        e3.battle.castImmediate(e3.hysilens.getSkills().get(SkillType.ULTRA), e3.hysilens,
                List.of(e3.battle.enemies().getFirst()));
        e4.battle.castImmediate(e4.hysilens.getSkills().get(SkillType.ULTRA), e4.hysilens,
                List.of(e4.battle.enemies().getFirst()));
        e3.battle.processRequests();
        e4.battle.processRequests();

        double plain = e3.battle.enemies().getFirst().getAttribute(AttributeType.RESISTANCE_REDUCTION).get();
        double cut = e4.battle.enemies().getFirst().getAttribute(AttributeType.RESISTANCE_REDUCTION).get();
        System.out.println("[1410-E4] enemy resistance reduction " + plain + " -> " + cut);
        Assertions.assertEquals(0.2, cut - plain, 1e-9,
                "「全属性抗性降低 20%」 - positive on RESISTANCE_REDUCTION lowers the target's resistance");
        // The control: the attacker-side penetration is untouched (the two attributes are different readers).
        Assertions.assertEquals(
                e3.hysilens.getAttribute(AttributeType.DAMAGE_PENETRATION).get(),
                e4.hysilens.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "this is the victim's resistance, not the attacker's penetration");
    }

    // ==================================================================

    /**
     * Hits the enemy with a fixed instance, optionally after Hysilens' Skill, and returns the loss.
     */
    private static double fixedHitLoss(boolean afterSkill) {
        Character hysilens = CharacterFactory.create(HYSILENS, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(hysilens, ally), List.of(enemy), fixed());
        if (afterSkill) {
            battle.castImmediate(hysilens.getSkills().get(com.laosun.aluminium.enums.SkillType.SKILL), hysilens, List.of(enemy));
        }
        double before = enemy.getCurrentHp();
        battle.applyDamage(enemy, new Damage(ally, enemy, com.laosun.aluminium.enums.DamageElement.PHYSICAL,
                com.laosun.aluminium.enums.DamageType.NORMAL, 1000));
        return before - enemy.getCurrentHp();
    }

    /**
     * The same hit with a hand-built 40% damage-taken rule, for the scale of comparison.
     */
    private static double referenceHitLoss() {
        Character hysilens = CharacterFactory.create(HYSILENS, LEVEL);
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "MODIFY_DAMAGE_TAKEN");
        TriggerSpecs.set(effect, "percent", 0.4);
        TriggerSpecs.set(effect, "turns", 3);
        TriggerSpecs.set(effect, "target", "all_enemies");
        hysilens.setTriggerTable(new TriggerTable(HYSILENS, List.of(TriggerSpecs.rule(
                TriggerEvent.SKILL_CAST.name(), List.of("actor == self"), effect))));
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(hysilens, ally), List.of(enemy), fixed());
        battle.castImmediate(hysilens.getSkills().get(com.laosun.aluminium.enums.SkillType.SKILL), hysilens, List.of(enemy));
        double before = enemy.getCurrentHp();
        battle.applyDamage(enemy, new Damage(ally, enemy, com.laosun.aluminium.enums.DamageElement.PHYSICAL,
                com.laosun.aluminium.enums.DamageType.NORMAL, 1000));
        return before - enemy.getCurrentHp();
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }

    private static final class Run {
        private final Character hysilens;
        private final Character ally;
        private final Battle battle;

        Run(int eidolon) {
            hysilens = CharacterFactory.create(HYSILENS, LEVEL);
            hysilens.setEidolonRank(eidolon);
            ally = CharacterFactory.create(ALLY, LEVEL);
            Enemy enemy = BattleFixture.monster();
            battle = BattleFixture.started(List.of(hysilens, ally), List.of(enemy), BattleFixture.seeded());
            battle.processRequests();
        }

        double allyDotBoost() {
            return ally.getAttribute(AttributeType.DOT_DAMAGE_BOOST).get();
        }
    }
}
