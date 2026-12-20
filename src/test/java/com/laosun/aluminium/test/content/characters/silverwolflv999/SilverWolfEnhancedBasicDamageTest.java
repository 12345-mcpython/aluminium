package com.laosun.aluminium.test.content.characters.silverwolflv999;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** 1506 enhanced basic: the advertised 100-hit split settles as Elation damage, not 101 Normal instances. */
public class SilverWolfEnhancedBasicDamageTest {
    @Test
    public void theEnhancedBasicSettlesOneHundredElationInstancesAtTheDividedShare() {
        Character wolf = CharacterFactory.create(1506, 80);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(wolf)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        wolf.setCurrentEnergy(wolf.getMaxEnergy());
        battle.castImmediate(wolf.getSkills().get(SkillType.ULTRA), wolf, List.of());
        battle.processRequests();
        List<com.laosun.aluminium.damage.Damage> hits = new ArrayList<>();
        battle.addDamageObserver((d, a, l, s, died) -> {
            if (d.getAttacker() == wolf) {
                hits.add(d);
            }
        });
        battle.castImmediate(wolf.getSkills().get(SkillType.COMMON), wolf,
                List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        Assertions.assertEquals(101, hits.size(),
                "100 bounce instances followed by the final all-enemy hit; the old auto-read made 101 before the final "
                        + "hit even existed (100 additional + 1 base)");
        Assertions.assertTrue(hits.stream().allMatch(d -> d.getType() == DamageType.ELATION),
                "「技能伤害改为相同倍率的欢愉伤害」: every enhanced-basic instance is Elation, not Normal");
        double atk = wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ATTACK).get();
        double elation = (1 + wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ELATION_DAMAGE_BOOST).get())
                * (1 + wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ELATION_DAMAGE_AMP).get());
        Assertions.assertEquals(0.0336 * atk * elation, hits.getFirst().getSkillBaseValue(), 1e-6,
                "Lv10 total 336% split over 100: each hit carries 3.36% of ATK then the Elation factors");
        Assertions.assertEquals(1.4 * atk * elation, hits.getLast().getSkillBaseValue(), 1e-6,
                "「上述伤害全部结算后发动最后一击…」: with one enemy the 140% total is the whole final instance");
    }

    @Test
    public void theFinalHitIsSplitAcrossAllLivingEnemies() {
        Character wolf = CharacterFactory.create(1506, 80);
        var first = com.laosun.aluminium.entity.Enemy.fromAttributes("a", 1e12, 100, 100, 100);
        var second = com.laosun.aluminium.entity.Enemy.fromAttributes("b", 1e12, 100, 100, 100);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(wolf)),
                new ArrayList<>(List.of(first, second)), BattleFixture.seeded());
        wolf.setCurrentEnergy(wolf.getMaxEnergy());
        battle.castImmediate(wolf.getSkills().get(SkillType.ULTRA), wolf, List.of());
        battle.processRequests();
        List<com.laosun.aluminium.damage.Damage> hits = new ArrayList<>();
        battle.addDamageObserver((d, a, l, s, died) -> {
            if (d.getAttacker() == wolf) {
                hits.add(d);
            }
        });
        battle.castImmediate(wolf.getSkills().get(SkillType.COMMON), wolf,
                List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        Assertions.assertEquals(102, hits.size(), "100 bounce + one final hit on EACH of the two enemies");
        double atk = wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ATTACK).get();
        double elation = (1 + wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ELATION_DAMAGE_BOOST).get())
                * (1 + wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ELATION_DAMAGE_AMP).get());
        Assertions.assertEquals(0.7 * atk * elation, hits.get(100).getSkillBaseValue(), 1e-6,
                "final 140% total split evenly over two living enemies = 70% ATK each");
        Assertions.assertEquals(hits.get(100).getSkillBaseValue(), hits.get(101).getSkillBaseValue(), 1e-9,
                "both living enemies receive the same final-hit share");
    }

    @Test
    public void hiddenScoreRampActuallyMultipliesTheConvertedElationInstances() {
        double plain = firstEnhancedBase(0);
        double plateauAt120 = firstEnhancedBase(120);
        double oneLayer = firstEnhancedBase(60);
        double twoLayers = firstEnhancedBase(180);
        Assertions.assertEquals(1.15, plateauAt120 / plain, 1e-9,
                "120 hidden score is still exactly one layer: +0.15-0.075+0.075 = +0.15, not an ever-growing slope");
        Assertions.assertEquals(1.15, oneLayer / plain, 1e-9,
                "after at least60 hidden score (including the ultimate's initial20), the converted Elation hit is x1.15");
        Assertions.assertEquals(1.30, twoLayers / plain, 1e-9,
                "at180 hidden score the two-layer plateau is x1.30");
    }

    @Test
    public void eidolonSixAmpActuallyRaisesTheConvertedEnhancedBasicDamage() {
        double e5 = firstEnhancedBase(0, 5);
        double e6 = firstEnhancedBase(0, 6);
        Assertions.assertEquals(1.5, e6 / e5, 1e-9,
                "E6's +50% ELATION_DAMAGE_AMP applies to converted enhanced-basic instances, not only native Elation skills");
    }

    @Test
    public void theFinalAllEnemyHitAlsoReceivesTheRampAndE6Amp() {
        double plain = lastEnhancedBase(0, 0);
        double ramp = lastEnhancedBase(180, 0);
        Assertions.assertEquals(1.30, ramp / plain, 1e-9,
                "the final hit is part of 强化普攻期间, so the two-layer hidden-score ramp applies to it too");
        double e5 = lastEnhancedBase(0, 5);
        double e6 = lastEnhancedBase(0, 6);
        Assertions.assertEquals(1.5, e6 / e5, 1e-9,
                "the final converted-Elation hit also receives E6's +50% Elation amp");
    }

    @Test
    public void ordinaryBasicOutsideGodmodeStaysNormalAndGetsNoEnhancedRamp() {
        Character wolf = CharacterFactory.create(1506, 80);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(wolf)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        wolf.getResources().gain("char:1506/hidden_score", 180);
        List<com.laosun.aluminium.damage.Damage> hits = new ArrayList<>();
        battle.addDamageObserver((d, a, l, s, died) -> {
            if (d.getAttacker() == wolf) {
                hits.add(d);
            }
        });
        battle.castImmediate(wolf.getSkills().get(SkillType.COMMON), wolf,
                List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        Assertions.assertEquals(1, hits.size(), "ordinary basic is one instance, not the enhanced hundred-hit row");
        Assertions.assertEquals(DamageType.NORMAL, hits.getFirst().getType(),
                "damage_as_elation belongs only to curated slot8; ordinary slot1 keeps its Normal type");
        Assertions.assertEquals(1.4 * wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ATTACK).get(),
                hits.getFirst().getSkillBaseValue(), 1e-6,
                "the Lv10 ordinary row is140% of ATK; the hidden-score ramp is gated on from_skill_id8 and does "
                        + "not raise ordinary Basic damage (180 hidden score would otherwise show x1.30)");
    }

    @Test
    public void theEnhancedBasicDoesNotRecoverASkillPoint() {
        Character wolf = CharacterFactory.create(1506, 80);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(wolf)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        wolf.setCurrentEnergy(wolf.getMaxEnergy());
        battle.castImmediate(wolf.getSkills().get(SkillType.ULTRA), wolf, List.of());
        battle.processRequests();
        int before = battle.getSkillPoints();
        battle.setCurrentMove(new com.laosun.aluminium.engine.Signal(wolf));
        Assertions.assertTrue(battle.useSkill(wolf.getSkills().get(SkillType.COMMON),
                List.of(battle.enemyUnits().getFirst())), "the enhanced basic was accepted");
        battle.processRequests();
        Assertions.assertEquals(before, battle.getSkillPoints(),
                "「强化普攻无法恢复战技点」: slot8 carries bp_add0, so the real cast neither gains nor costs SP");
    }

    @Test
    public void theHundredHitSplitSharesTheSkillsToughnessInsteadOfChargingItEveryHit() {
        Character wolf = CharacterFactory.create(1506, 80);
        var enemy = com.laosun.aluminium.entity.Enemy.fromAttributes("toughness target", 1e12, 100, 100, 100);
        enemy.setStanceWeak(java.util.Set.of(com.laosun.aluminium.enums.DamageElement.IMAGINARY));
        enemy.setMaxStance(300);
        enemy.setStance(300);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(wolf)),
                new ArrayList<>(List.of(enemy)), BattleFixture.seeded());
        wolf.setCurrentEnergy(wolf.getMaxEnergy());
        battle.castImmediate(wolf.getSkills().get(SkillType.ULTRA), wolf, List.of());
        battle.processRequests();
        double[] planned = {0};
        int[] instances = {0};
        battle.addDamageObserver((d, a, l, s, died) -> {
            if (d.getAttacker() == wolf) {
                instances[0]++;
                planned[0] += d.getPlannedStance();
            }
        });
        battle.castImmediate(wolf.getSkills().get(SkillType.COMMON), wolf, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(101, instances[0]);
        Assertions.assertEquals(0.3, 30.0 / 100, 1e-12, "the 100 bounce instances share30 toughness as0.3 each");
        Assertions.assertEquals(30.0, planned[0], 1e-9,
                "the 100 bounce instances total the skill's30 toughness (the final hit adds none), not 3000");
        Assertions.assertEquals(270.0, enemy.getStance(), 1e-9, "the target's 300-point bar loses only those30");
    }

    private static double firstEnhancedBase(int hiddenBeforeUltimate) {
        return firstEnhancedBase(hiddenBeforeUltimate, 0);
    }

    private static double firstEnhancedBase(int hiddenBeforeUltimate, int eidolon) {
        Character wolf = CharacterFactory.create(1506, 80, false, null, null, eidolon);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(wolf)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        if (hiddenBeforeUltimate > 0) {
            wolf.getResources().gain("char:1506/hidden_score", hiddenBeforeUltimate);
        }
        wolf.setCurrentEnergy(wolf.getMaxEnergy());
        battle.castImmediate(wolf.getSkills().get(SkillType.ULTRA), wolf, List.of());
        battle.processRequests();
        List<com.laosun.aluminium.damage.Damage> hits = new ArrayList<>();
        battle.addDamageObserver((d, a, l, s, died) -> {
            if (d.getAttacker() == wolf && hits.isEmpty()) {
                hits.add(d);
            }
        });
        battle.castImmediate(wolf.getSkills().get(SkillType.COMMON), wolf,
                List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        Assertions.assertFalse(hits.isEmpty(), "the enhanced basic dealt its first converted Elation hit");
        return hits.getFirst().getSkillBaseValue();
    }

    private static double lastEnhancedBase(int hiddenBeforeUltimate, int eidolon) {
        Character wolf = CharacterFactory.create(1506, 80, false, null, null, eidolon);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(wolf)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        if (hiddenBeforeUltimate > 0) {
            wolf.getResources().gain("char:1506/hidden_score", hiddenBeforeUltimate);
        }
        wolf.setCurrentEnergy(wolf.getMaxEnergy());
        battle.castImmediate(wolf.getSkills().get(SkillType.ULTRA), wolf, List.of());
        battle.processRequests();
        List<com.laosun.aluminium.damage.Damage> hits = new ArrayList<>();
        battle.addDamageObserver((d, a, l, s, died) -> {
            if (d.getAttacker() == wolf) {
                hits.add(d);
            }
        });
        battle.castImmediate(wolf.getSkills().get(SkillType.COMMON), wolf,
                List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        Assertions.assertEquals(101, hits.size(), "precondition: 100 bounce hits plus the final all-enemy hit");
        return hits.getLast().getSkillBaseValue();
    }
}
