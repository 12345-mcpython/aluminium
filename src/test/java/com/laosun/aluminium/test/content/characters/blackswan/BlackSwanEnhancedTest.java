package com.laosun.aluminium.test.content.characters.blackswan;

import com.laosun.aluminium.buff.AbstractBuff;
import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.buff.VulnerabilityBuff;
import com.laosun.aluminium.data.TriggerTables;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 1307 Black Swan as the current enhanced (角色加强) kit.
 *
 * <p>Each method pins one clause and its contrast: the additive per-stack multiplier against the old
 * multiplicative reading, overflow stacks against the trimmed cap, halving against Epiphany's hold, the
 * 50% fixed chance of one extra layer per applied layer against E6's guaranteed one, and so on.
 */
public class BlackSwanEnhancedTest {
    private static final int BLACK_SWAN = 1307;
    private static final int LEVEL = 80;
    private static final String ARCA = "char:1307/arcana";
    private static final String EPI = "char:1307/epiphany";
    private static final List<String> FOUR_DOTS = List.of("dot:wind_shear", "dot:bleed", "dot:burn", "dot:shock");

    private static Character swan(int eidolon) {
        return CharacterFactory.create(BLACK_SWAN, LEVEL, false, null, null, eidolon);
    }

    private static int stacks(Enemy enemy) {
        return enemy.getBuffManager().stacksOf(ARCA);
    }

    private static void clearArcana(Battle battle) {
        for (CanHit enemy : battle.enemies()) {
            enemy.getBuffManager().removeNamedStacks(ARCA, Integer.MAX_VALUE);
        }
    }

    /** Seeds Arcana layers that answer to the four DoT aliases, without any engine roll. */
    private static void seedArcana(Enemy enemy, int layers) {
        for (int i = 0; i < layers; i++) {
            StackBuff stack = new StackBuff(ARCA, 99, true, 500);
            stack.setCountsAs(FOUR_DOTS, null);
            enemy.getBuffManager().addBuff(stack);
        }
    }

    private static void seedEpiphany(Enemy enemy) {
        enemy.getBuffManager().addBuff(new StateBuff(EPI, 2));
    }

    private static void fire(Battle battle, TriggerEvent event, CanHit actor, CanHit target) {
        battle.fire(TriggerPayload.Simple.of(event, actor, target, 0, 0));
        battle.processRequests();
    }

    private static double normalHit(Battle battle, Character attacker, Enemy enemy, double base) {
        return battle.applyDamage(enemy, new Damage(attacker, enemy, DamageElement.WIND, DamageType.NORMAL, base));
    }

    // ==================================================================
    // 强化后战技 / 行迹 脏中躁动 / 杯底端倪
    // ==================================================================

    /**
     * 「敌方目标受到黑天鹅攻击后，有65%的基础概率陷入5层【奥迹】」: every enemy actually hit by one
     * attack pays five layers, and an enemy outside the hit set pays none.
     */
    @Test
    public void theTraceAppliesFiveStacksToEveryHitTarget() {
        Character swan = swan(0);
        Enemy left = BattleFixture.monster();
        Enemy aimed = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Enemy far = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(swan), List.of(left, aimed, right, far), alwaysRoll(0.0));
        clearArcana(battle);

        battle.castImmediate(swan.getSkills().get(SkillType.SKILL), swan, List.of(aimed));
        battle.processRequests();

        Assertions.assertAll("强化后行迹 脏中躁动",
                () -> Assertions.assertEquals(5, stacks(aimed), "the aimed enemy gets 5 layers"),
                () -> Assertions.assertEquals(5, stacks(left), "「与相邻目标」: left neighbour also hit"),
                () -> Assertions.assertEquals(5, stacks(right), "right neighbour also hit"),
                () -> Assertions.assertEquals(0, stacks(far), "an enemy outside the hit set gets none"));
    }

    /**
     * 「使目标与相邻目标防御力降低20.80%，持续3回合」: the skill shreds the aimed enemy and its neighbours by
     * the SKILL:3 share, and the far enemy is untouched.
     */
    @Test
    public void theSkillShredsDefenceAroundTheAimedEnemy() {
        Character swan = swan(0);
        Enemy left = BattleFixture.monster();
        Enemy aimed = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Enemy far = BattleFixture.monster();
        double leftBefore = left.getAttribute(AttributeType.DEFENCE).get();
        double aimedBefore = aimed.getAttribute(AttributeType.DEFENCE).get();
        double rightBefore = right.getAttribute(AttributeType.DEFENCE).get();
        double farBefore = far.getAttribute(AttributeType.DEFENCE).get();
        Battle battle = BattleFixture.battle(List.of(swan), List.of(left, aimed, right, far), alwaysRoll(0.0));

        battle.castImmediate(swan.getSkills().get(SkillType.SKILL), swan, List.of(aimed));
        battle.processRequests();

        Assertions.assertAll("强化后战技 失坠，伪神的黄昏",
                () -> Assertions.assertEquals(0.208,
                        (aimedBefore - aimed.getAttribute(AttributeType.DEFENCE).get()) / aimedBefore, 1e-9,
                        "aimed enemy: 20.80% of its own defence"),
                () -> Assertions.assertEquals(0.208,
                        (leftBefore - left.getAttribute(AttributeType.DEFENCE).get()) / leftBefore, 1e-9,
                        "left neighbour"),
                () -> Assertions.assertEquals(0.208,
                        (rightBefore - right.getAttribute(AttributeType.DEFENCE).get()) / rightBefore, 1e-9,
                        "right neighbour"),
                () -> Assertions.assertEquals(farBefore, far.getAttribute(AttributeType.DEFENCE).get(), 1e-9,
                        "far enemy untouched"),
                () -> Assertions.assertEquals(5, stacks(aimed),
                        "the five Arcana layers come from the attack trace (脏中躁动), not from the skill itself"));
    }

    /** 强化后 杯底端倪: enemies enter with 1 Arcana (65% base) and the skill's defence shred (100% base). */
    @Test
    public void theTraceShredsEveryEnemyOnEntryAndOnItsNewcomers() {
        Character swan = swan(0);
        Enemy first = BattleFixture.monster();
        Enemy second = BattleFixture.monster();
        double firstBase = first.getAttribute(AttributeType.DEFENCE).get();
        double secondBase = second.getAttribute(AttributeType.DEFENCE).get();
        Battle battle = BattleFixture.started(List.of(swan), List.of(first, second), alwaysRoll(0.0));

        Assertions.assertEquals(0.208, (firstBase - first.getAttribute(AttributeType.DEFENCE).get()) / firstBase, 1e-9,
                "every opening enemy gets the skill's defence shred");
        Assertions.assertEquals(1, stacks(first), "65% base chance, roll 0 lands one Arcana");

        Enemy newcomer = BattleFixture.monster();
        double newcomerBase = newcomer.getAttribute(AttributeType.DEFENCE).get();
        battle.addEnemy(newcomer);
        battle.processRequests();

        Assertions.assertAll("强化后 杯底端倪 入场半",
                () -> Assertions.assertEquals(0.208,
                        (secondBase - second.getAttribute(AttributeType.DEFENCE).get()) / secondBase, 1e-9,
                        "the second opening enemy too"),
                () -> Assertions.assertEquals(0.208,
                        (newcomerBase - newcomer.getAttribute(AttributeType.DEFENCE).get()) / newcomerBase, 1e-9,
                        "a newcomer gets the same defence shred"),
                () -> Assertions.assertEquals(1, stacks(newcomer), "and its 65% Arcana chance"));
    }

    /** 「施放普攻、终结技的攻击后…使受到攻击的敌方目标陷入战技的防御力降低效果」. */
    @Test
    public void theBasicAndUltimateAttacksAlsoLowerDefence() {
        // Basic attack: a fresh (not started) battle so the trace's opening shred does not already sit on the enemy.
        Character swan = swan(0);
        Enemy enemy = BattleFixture.monster();
        double base = enemy.getAttribute(AttributeType.DEFENCE).get();
        Battle basicBattle = BattleFixture.battle(List.of(swan), List.of(enemy), alwaysRoll(0.0));
        basicBattle.castImmediate(swan.getSkills().get(SkillType.COMMON), swan, List.of(enemy));
        basicBattle.processRequests();
        Assertions.assertEquals(0.208, (base - enemy.getAttribute(AttributeType.DEFENCE).get()) / base, 1e-9,
                "a basic attack lowers the hit enemy's defence");

        // Ultimate: same, with the CAST_SETUP epiphany and the ULT_CAST trace.
        Enemy ultEnemy = BattleFixture.monster();
        double ultBase = ultEnemy.getAttribute(AttributeType.DEFENCE).get();
        Character swan2 = swan(0);
        Battle ultBattle = BattleFixture.battle(List.of(swan2), List.of(ultEnemy), alwaysRoll(0.0));
        ultBattle.castImmediate(swan2.getSkills().get(SkillType.ULTRA), swan2, List.of(ultEnemy));
        ultBattle.processRequests();
        Assertions.assertEquals(0.208, (ultBase - ultEnemy.getAttribute(AttributeType.DEFENCE).get()) / ultBase, 1e-9,
                "an ultimate lowers the hit enemy's defence");

        // Contrast: an ally's basic attack does not trigger Black Swan's trace.
        Enemy other = BattleFixture.monster();
        double otherBase = other.getAttribute(AttributeType.DEFENCE).get();
        Character ally = CharacterFactory.create(1002, LEVEL);
        Battle allyBattle = BattleFixture.battle(List.of(swan(0), ally), List.of(other), alwaysRoll(0.0));
        allyBattle.castImmediate(ally.getSkills().get(SkillType.COMMON), ally, List.of(other));
        allyBattle.processRequests();
        Assertions.assertEquals(otherBase, other.getAttribute(AttributeType.DEFENCE).get(), 1e-9,
                "an ally's attack is not 「黑天鹅施放普攻、终结技」");
    }

    // ==================================================================
    // 强化后天赋 / 伤害倍率 / 溢出 / 减半 / 防御无视
    // ==================================================================

    /**
     * The raw damage expression is additive: 240% + 12% x layers, not 240% x (1 + 12% x layers). The old
     * multiplicative reading would give 160%/112% here; the game's own formula gives 300%/252%.
     */
    @Test
    public void theArcanaDotIsAdditiveAndUsesEveryStack() {
        double one = dotDamageAt(1, swan(0));
        double five = dotDamageAt(5, swan(0));
        Assertions.assertEquals((2.4 + 0.12 * 5) / (2.4 + 0.12 * 1), five / one, 1e-9,
                "additive multiplier: 240% + 12% x layers -> five layers / one layer = 300/252, not 160/112");
        Assertions.assertNotEquals((1 + 0.12 * 5) / (1 + 0.12), five / one, 1e-6,
                "the old multiplicative reading is ruled out");

        double atFifty = dotDamageAt(50, swan(0));
        double atFiftyFive = dotDamageAt(55, swan(0));
        Assertions.assertEquals((2.4 + 0.12 * 55) / (2.4 + 0.12 * 50), atFiftyFive / atFifty, 1e-9,
                "layers above the soft cap still count in the damage multiplier (「可以结算超出上限的层数」)");
    }

    /** The observed damage actually settled on a single-enemy turn start at the seeded layer count. */
    private static double dotDamageAt(int layers, Character swan) {
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(swan), List.of(enemy), alwaysRoll(0.99));
        clearArcana(battle);
        seedArcana(enemy, layers);
        double[] settled = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getType() == DamageType.DOT && damage.getAttacker() == swan) {
                settled[0] += applied;
            }
        });
        fire(battle, TriggerEvent.TURN_START, enemy, enemy);
        return settled[0];
    }

    /** 「层数达到上限后可继续叠加，产生伤害后移除超出上限的层数」 and E6's +30 ceiling. */
    @Test
    public void theExcessIsTrimmedAndEidolonSixRaisesTheCapToEighty() {
        Assertions.assertEquals(50, afterTurnStartWith(swan(0), 55, true),
                "E0: 55 stacks -> damage with all 55 -> trim to 50, kept there by Epiphany");
        Assertions.assertEquals(25, afterTurnStartWith(swan(0), 55, false),
                "E0 without Epiphany: 55 -> trim to 50 -> halve to 25");
        Assertions.assertEquals(80, afterTurnStartWith(swan(6), 85, true),
                "E6: the cap is 50 + 30 = 80 (85 -> 80 under Epiphany)");
        Assertions.assertEquals(40, afterTurnStartWith(swan(6), 85, false),
                "E6 without Epiphany: 85 -> trim to 80 -> halve to 40");
        Assertions.assertEquals(50, afterTurnStartWith(swan(5), 55, true),
                "E5 still uses the fifty cap");
    }

    private static int afterTurnStartWith(Character swan, int layers, boolean epiphany) {
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(swan), List.of(enemy), alwaysRoll(0.99));
        clearArcana(battle);
        seedArcana(enemy, layers);
        if (epiphany) {
            seedEpiphany(enemy);
        }
        fire(battle, TriggerEvent.TURN_START, enemy, enemy);
        return stacks(enemy);
    }

    /** 「随后层数减半」, and 「【揭露】…回合开始造成伤害后层数不会减半」. */
    @Test
    public void theStacksHalveAfterDamageUnlessEpiphanyIsActive() {
        Assertions.assertEquals(6, afterTurnStartWith(swan(0), 12, false),
                "no Epiphany: twelve layers halve to six after the damage");
        Assertions.assertEquals(3, afterTurnStartWith(swan(0), 5, false),
                "odd five halves upward to three (Math.round(n x 0.5))");
        Assertions.assertEquals(12, afterTurnStartWith(swan(0), 12, true),
                "Epiphany holds twelve layers through the turn-start damage");
    }

    /** 「【奥迹】造成的伤害无视目标20%的防御力」: on the instance, not on her panel. */
    @Test
    public void theArcanaDamageIgnoresTwentyPercentDefence() {
        Character swan = swan(0);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(swan), List.of(enemy), alwaysRoll(0.99));
        clearArcana(battle);
        seedArcana(enemy, 5);
        Damage[] arcana = {null};
        double[] arcanaApplied = {0};
        boolean[] captured = {false};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (!captured[0] && damage.getType() == DamageType.DOT && damage.getAttacker() == swan) {
                arcana[0] = damage;
                arcanaApplied[0] += applied;
                captured[0] = true;
            }
        });
        fire(battle, TriggerEvent.TURN_START, enemy, enemy);

        Assertions.assertNotNull(arcana[0], "precondition: the Arcana DoT settled");
        Assertions.assertEquals(0.2, arcana[0].getDefenceIgnore(), 1e-9,
                "the Arcana instance carries 20% defence ignore");

        // Consequence: with the rule table removed, the same base DOT settles less by exactly the 20% DEF factor.
        double defence = enemy.getAttribute(AttributeType.DEFENCE).get();
        swan.setTriggerTable(TriggerTable.EMPTY);
        double plain = battle.applyDamage(enemy, new Damage(swan, enemy, DamageElement.WIND, DamageType.DOT,
                arcana[0].getSkillBaseValue()));
        double levelTerm = 200 + 10.0 * LEVEL;
        double expectedDefenceRatio = (levelTerm + defence) / (levelTerm + defence * 0.8);
        Assertions.assertEquals(expectedDefenceRatio, arcanaApplied[0] / plain, 1e-9,
                "the 20% ignore is the only difference between the rule's DOT and a plain DOT of the same base");

        // The rule is scoped to Black Swan's own DOT: a plain hit of hers and another unit's DOT stay at zero.
        swan.setTriggerTable(TriggerTables.of(BLACK_SWAN));
        Enemy victim = BattleFixture.dummy();
        Battle other = BattleFixture.battle(List.of(swan(0), CharacterFactory.create(1001, LEVEL)),
                List.of(victim), alwaysRoll(0.99));
        Damage herPlainHit = new Damage(other.allies().get(0), victim, DamageElement.WIND, DamageType.NORMAL, 100);
        other.applyDamage(victim, herPlainHit);
        Assertions.assertEquals(0.0, herPlainHit.getDefenceIgnore(), 1e-9, "normal damage of hers is not boosted");
        Damage allyDot = new Damage(other.allies().get(1), victim, DamageElement.WIND, DamageType.DOT, 100);
        other.applyDamage(victim, allyDot);
        Assertions.assertEquals(0.0, allyDot.getDefenceIgnore(), 1e-9, "another unit's DOT is not boosted");
    }

    /** 「敌方目标每受到1次持续伤害，有65%的基础概率陷入1层【奥迹】」, no 3-per-attack cap and no side gate. */
    @Test
    public void eachDotTickMayAddALayerWithNoThreeStackCap() {
        Character swan = swan(0);
        Enemy enemy = BattleFixture.dummy();
        Enemy caster = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(swan), List.of(enemy, caster), alwaysRoll(0.0));
        clearArcana(battle);
        for (int i = 0; i < 5; i++) {
            battle.applyDamage(enemy, new Damage(swan, enemy, DamageElement.WIND, DamageType.DOT, 1000));
            battle.processRequests();
        }
        Assertions.assertEquals(5, stacks(enemy),
                "five DoT ticks inside one attack context all roll the 65% chance: the old per-attack cap of three is gone");

        clearArcana(battle);
        battle.applyDamage(enemy, new Damage(caster, enemy, DamageElement.WIND, DamageType.DOT, 1000));
        battle.processRequests();
        Assertions.assertEquals(1, stacks(enemy),
                "even a DoT applied by the enemy side is 「敌方目标每受到1次持续伤害」 (the old actor is_ally gate was removed)");
    }

    /** 强化后相邻伤害：always, at one stack too; 180% of ATK over the main 252% at one layer. */
    @Test
    public void theAdjacentDamageAlwaysLandsAndIsNotGatedByThreeStacks() {
        Character swan = swan(0);
        Enemy centre = BattleFixture.dummy();
        Enemy left = BattleFixture.dummy();
        Enemy right = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(swan), List.of(left, centre, right), alwaysRoll(0.99));
        clearArcana(battle);
        seedArcana(centre, 1);
        Map<CanHit, Double> dot = new HashMap<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getType() == DamageType.DOT && damage.getAttacker() == swan) {
                dot.merge(damage.getDefender(), applied, Double::sum);
            }
        });
        fire(battle, TriggerEvent.TURN_START, centre, centre);

        Assertions.assertTrue(dot.getOrDefault(left, 0.0) > 0, "left neighbour takes the 180% extra DoT at ONE layer");
        Assertions.assertTrue(dot.getOrDefault(right, 0.0) > 0, "right neighbour too");
        Assertions.assertEquals(1.8 / (2.4 + 0.12 * 1), dot.get(left) / dot.get(centre), 1e-9,
                "adjacent DoT is 180% of ATK against the main DoT's 240% + 12% x 1 = 252% at one layer");
    }

    // ==================================================================
    // 强化后终结技 / 星魂
    // ==================================================================

    /** The state and its vulnerability are on the enemy when the ultimate's own first instance settles. */
    @Test
    public void theUltimateAppliesEpiphanyBeforeItsOwnDamage() {
        Character swan = swan(0);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(swan), List.of(enemy), alwaysRoll(0.99));
        boolean[] firstHitSawEpiphany = {false};
        boolean[] firstHitSawVulnerability = {false};
        boolean[] seen = {false};
        double[] ultTotal = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == swan && damage.getType() == DamageType.NORMAL) {
                if (!seen[0]) {
                    seen[0] = true;
                    firstHitSawEpiphany[0] = enemy.getBuffManager().hasState(EPI);
                    firstHitSawVulnerability[0] =
                            !enemy.getBuffManager().allBuffsOf(VulnerabilityBuff.class).isEmpty();
                }
                ultTotal[0] += applied;
            }
        });

        battle.castImmediate(swan.getSkills().get(SkillType.ULTRA), swan, List.of(enemy));
        battle.processRequests();

        Assertions.assertTrue(seen[0] && ultTotal[0] > 0, "precondition: the ultimate dealt damage");
        Assertions.assertAll("强化后终结技先挂【揭露】再结算伤害",
                () -> Assertions.assertTrue(enemy.getBuffManager().hasState(EPI), "the enemy carries 【揭露】 after the cast"),
                () -> Assertions.assertTrue(firstHitSawEpiphany[0], "Epiphany was already on the enemy at the first ultimate hit"),
                () -> Assertions.assertTrue(firstHitSawVulnerability[0],
                        "its +25% vulnerability was already attached at the first ultimate hit"));
    }

    /** The +25% rides the victim's state and goes away with it. */
    @Test
    public void theEpiphanyBonusEndsWithTheState() {
        Character swan = swan(0);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(swan), List.of(enemy), alwaysRoll(0.99));
        battle.castImmediate(swan.getSkills().get(SkillType.ULTRA), swan, List.of(enemy));
        battle.processRequests();
        Assertions.assertTrue(enemy.getBuffManager().hasState(EPI), "precondition: the state is on the victim");
        Assertions.assertEquals(1, enemy.getBuffManager().allBuffsOf(VulnerabilityBuff.class).size(),
                "precondition: the +25% sits on the victim");

        enemy.getBuffManager().removeState(EPI);
        enemy.getBuffManager().beforeMove();

        Assertions.assertEquals(0, enemy.getBuffManager().allBuffsOf(VulnerabilityBuff.class).size(),
                "the +25% went with the state");
    }

    /** 强化后星魂 4: +20% more damage taken on top of the ultimate's 25%, and 8 energy per enemy turn/kill with no window cap. */
    @Test
    public void eidolonFourAddsTwentyPercentAndPaysEnergyEveryEpiphanyTurnOrKill() {
        Character swan = swan(4);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.battle(List.of(swan), List.of(enemy), alwaysRoll(0.99));
        double before = normalHit(battle, swan, enemy, 1000);

        battle.fire(TriggerPayload.Cast.of(TriggerEvent.CAST_SETUP, swan, enemy, 0, 0,
                SkillCategory.ULTRA, 3, 0, List.of()));
        battle.processRequests();

        double withEpiphany = normalHit(battle, swan, enemy, 1000);
        Assertions.assertEquals(1.45, withEpiphany / before, 1e-9,
                "E0's +25% and E4's additional +20% both apply: 1 + 0.25 + 0.20 = 1.45");

        double energy0 = swan.getCurrentEnergy();
        fire(battle, TriggerEvent.TURN_START, enemy, enemy);
        double afterTurn1 = swan.getCurrentEnergy();
        Assertions.assertEquals(energy0 + 8, afterTurn1, 1e-9,
                "an Epiphany turn start restores 8 energy");
        fire(battle, TriggerEvent.TURN_START, enemy, enemy);
        Assertions.assertEquals(afterTurn1 + 8, swan.getCurrentEnergy(), 1e-9,
                "the old once-per-Epiphany cap was removed: the next turn start pays again");
        double beforeKill = swan.getCurrentEnergy();
        fire(battle, TriggerEvent.KILL, swan, enemy);
        Assertions.assertEquals(beforeKill + 8, swan.getCurrentEnergy(), 1e-9,
                "an Epiphany target's defeat also restores 8 (no shared allowance to spend)");

        // E3 contrast: no +20% vulnerability and no 8 energy.
        Character e3 = swan(3);
        Enemy e3Enemy = BattleFixture.dummy();
        Battle e3Battle = BattleFixture.battle(List.of(e3), List.of(e3Enemy), alwaysRoll(0.99));
        double e3Before = normalHit(e3Battle, e3, e3Enemy, 1000);
        e3Battle.fire(TriggerPayload.Cast.of(TriggerEvent.CAST_SETUP, e3, e3Enemy, 0, 0,
                SkillCategory.ULTRA, 3, 0, List.of()));
        e3Battle.processRequests();
        Assertions.assertEquals(1.25, normalHit(e3Battle, e3, e3Enemy, 1000) / e3Before, 1e-9,
                "E3 has only the ultimate's +25%");
        double e3EnergyBefore = e3.getCurrentEnergy();
        e3Battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, e3Enemy, e3Enemy, 0, 0));
        e3Battle.processRequests();
        Assertions.assertEquals(e3EnergyBefore, e3.getCurrentEnergy(), 1e-9, "E3 does not receive the E4 energy");
    }

    /** 强化后星魂 2: enemy targets enter at 30 Arcana (100% base chance), newcomers too. */
    @Test
    public void eidolonTwoStartsEveryEnemyAtThirtyArcana() {
        Character e2 = swan(2);
        Enemy first = BattleFixture.dummy();
        Enemy second = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(e2), List.of(first, second), alwaysRoll(0.99));
        Assertions.assertEquals(30, stacks(first), "E2: opening enemy enters at thirty Arcana");
        Assertions.assertEquals(30, stacks(second), "both opening enemies");

        Enemy newcomer = BattleFixture.dummy();
        battle.addEnemy(newcomer);
        battle.processRequests();
        Assertions.assertEquals(30, stacks(newcomer), "a newcomer also enters at thirty");

        Enemy e1Enemy = BattleFixture.dummy();
        Battle e1Battle = BattleFixture.started(List.of(swan(1)), List.of(e1Enemy), alwaysRoll(0.99));
        Assertions.assertEquals(0, stacks(e1Enemy),
                "E1 has no thirty-stack entry (and the 65% trace roll 0.99 fails); the old kill-spread clause is gone");
    }

    /** 强化后星魂 6: teammate attacks scale each hit target; her own attack is not 「队友」; Epiphany's 50% adds on top. */
    @Test
    public void eidolonSixAnswersATeammatesAttack() {
        Assertions.assertEquals(2, afterTeammateAttack(6, false, false, new double[]{0.0, 0.0, 0.0, 0.0}),
                "E6, no Epiphany: one base layer + the deterministic E6 extra layer = 2");
        Assertions.assertEquals(0, afterTeammateAttack(5, false, false, new double[]{0.0, 0.0, 0.0, 0.0}),
                "E5: the teammate-stack clause is gated min_eidolon: 6, so no layer at all");
        Assertions.assertEquals(0, afterTeammateAttack(6, true, false, new double[]{0.0, 0.0, 0.0, 0.0}),
                "her own attack is not 「队友的攻击」");
        Assertions.assertEquals(3, afterTeammateAttack(6, false, true, new double[]{0.0, 0.0, 0.0, 0.0, 0.0}),
                "E6 + Epiphany + a successful 50% fixed roll: 1 base + 1 chance + 1 E6 = 3");
        Assertions.assertEquals(2, afterTeammateAttack(6, false, true, new double[]{0.0, 0.0, 0.0, 0.0, 0.9}),
                "E6 + Epiphany with the 50% chance failing: 1 base + 1 E6 = 2");
        Assertions.assertEquals(0, afterTeammateAttack(0, false, true, new double[]{0.0, 0.0, 0.0, 0.0}),
                "E0 has no teammate-stack rule even with Epiphany");
    }

    /**
     * @param bySelf       actor is Black Swan herself instead of the ally
     * @param epiphany     the enemy holds 【揭露】
     * @param rolls        the RNG sequence: the opening rules draw first, then the ally's attack and the 50% roll
     */
    private static int afterTeammateAttack(int eidolon, boolean bySelf, boolean epiphany, double[] rolls) {
        Character swan = swan(eidolon);
        Character ally = CharacterFactory.create(1002, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(swan, ally), List.of(enemy), sequence(rolls));
        clearArcana(battle);
        if (epiphany) {
            seedEpiphany(enemy);
        }
        battle.fire(TriggerPayload.Cast.of(TriggerEvent.ALLY_ATTACK, bySelf ? swan : ally, enemy, 1, 0,
                SkillCategory.NORMAL, 1, 0, List.of(enemy)));
        battle.processRequests();
        return stacks(enemy);
    }

    /** 「每陷入1层【奥迹】时，有50%的固定概率使本次叠加层数额外提高1层」: per layer, fixed chance, no re-entry. */
    @Test
    public void epiphanyGivesEachAppliedLayerAFiftyPercentChanceOfOneMore() {
        Assertions.assertEquals(2, oneSeededLayerThenStackGained(true, 0.0),
                "Epiphany + successful 50% fixed roll: the base layer plus one extra");
        Assertions.assertEquals(1, oneSeededLayerThenStackGained(true, 0.9),
                "Epiphany + failed 50% roll: just the base layer");
        Assertions.assertEquals(1, oneSeededLayerThenStackGained(false, 0.0),
                "no Epiphany: no chance extra even on a roll of zero");
        // The extra layer's own STACK_GAINED is guarded: no cascade beyond the one extra per base layer.
        Assertions.assertEquals(2, oneSeededLayerThenStackGained(true, 0.0),
                "the guard keeps the chance echo from firing on its own extra layer");
    }

    private static int oneSeededLayerThenStackGained(boolean epiphany, double roll) {
        Character swan = swan(0);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.battle(List.of(swan), List.of(enemy), alwaysRoll(roll));
        if (epiphany) {
            seedEpiphany(enemy);
        }
        enemy.getBuffManager().addBuff(new StackBuff(ARCA, 99, true, 500));
        battle.fireStackGained(enemy, ARCA);
        battle.processRequests();
        return stacks(enemy);
    }

    // ==================================================================
    // 强化后行迹 烛影朕兆 / 秘技 / 星魂 1 / 星魂 3
    // ==================================================================

    /** 强化后 烛影朕兆: all allies get min(72%, 60% of Black Swan's Effect Hit) live, and she herself too. */
    @Test
    public void theTraceGivesEveryAllySixtyPercentOfHerEffectHitCappedAtSeventyTwo() {
        Character swan = swan(0);
        swan.setAttribute(AttributeType.EFFECT_HIT_RATE, new DoubleValue(1.0));
        Character ally = CharacterFactory.create(1001, LEVEL);
        Battle battle = BattleFixture.started(List.of(swan, ally), List.of(BattleFixture.monster()), alwaysRoll(0.0));
        Assertions.assertEquals(0.6, boost(swan), 1e-9, "Black Swan herself gets 60% of her 1.0 Effect Hit");
        Assertions.assertEquals(0.6, boost(ally), 1e-9, "the ally gets the same amount (强化后 使我方全体)");

        swan.setAttribute(AttributeType.EFFECT_HIT_RATE, new DoubleValue(2.0));
        Assertions.assertEquals(0.72, boost(swan), 1e-9, "capped at 72% on herself");
        Assertions.assertEquals(0.72, boost(ally), 1e-9, "and live on the ally too (value_live)");

        Character zero = swan(0);
        zero.setAttribute(AttributeType.EFFECT_HIT_RATE, new DoubleValue(0.0));
        Character zeroAlly = CharacterFactory.create(1001, LEVEL);
        BattleFixture.started(List.of(zero, zeroAlly), List.of(BattleFixture.monster()), alwaysRoll(0.0));
        Assertions.assertEquals(0.0, boost(zero), 1e-9, "zero Effect Hit gives zero boost");
        Assertions.assertEquals(0.0, boost(zeroAlly), 1e-9, "and zero to the ally");
    }

    private static double boost(Character unit) {
        var value = unit.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST);
        return value.get() - value.baseValue();
    }

    /** 秘技: 150% base chance, each success re-rolls at 50% of the previous base chance until failure. */
    @Test
    public void theTechniqueRollsUntilItFails() {
        Assertions.assertEquals(2, techniqueLayers(new double[]{0.0, 0.99, 0.0, 0.5, 0.9}),
                "roll 0 @150% lands; 0.5 @75% lands; 0.9 @37.5% fails: two application layers from the technique");
        Assertions.assertEquals(1, techniqueLayers(new double[]{0.0, 0.99, 0.0, 0.9}),
                "one success then a failure at 75%: one application layer");
        Assertions.assertEquals(1, countWithTechnique(new double[]{0.0, 0.99, 0.0, 0.0, 0.0}, false),
                "without the technique state only the 65% battle-entry trace layer lands, no technique layers");
    }

    /** Technique layers = (with sys:technique) minus (without), both on the same RNG sequence. */
    private static int techniqueLayers(double[] rolls) {
        return countWithTechnique(rolls, true) - countWithTechnique(rolls, false);
    }

    private static int countWithTechnique(double[] rolls, boolean technique) {
        Character swan = swan(0);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.battle(List.of(swan), List.of(enemy), sequence(rolls));
        if (technique) {
            battle.markTechniqueUsed(swan);
        }
        battle.startBattle();
        battle.processRequests();
        return stacks(enemy);
    }

    private static Random sequence(double[] values) {
        return new Random() {
            private int at;

            @Override
            public double nextDouble() {
                double value = values[Math.min(at, values.length - 1)];
                at++;
                return value;
            }
        };
    }

    private static Random alwaysRoll(double value) {
        return new Random() {
            @Override
            public double nextDouble() {
                return value;
            }
        };
    }

    /** 强化后 E3 raises SKILL to Lv12; the skil's defence-shred rule reads SKILL:3 and becomes 22%. */
    @Test
    public void eidolonThreeRaisesTheSkillRowValuesItReads() {
        Character e3 = swan(3);
        Enemy enemy = BattleFixture.monster();
        double base = enemy.getAttribute(AttributeType.DEFENCE).get();
        BattleFixture.started(List.of(e3), List.of(enemy), alwaysRoll(0.0));
        Assertions.assertEquals(0.22, (base - enemy.getAttribute(AttributeType.DEFENCE).get()) / base, 1e-9,
                "E3 raises SKILL to Lv12, so SKILL:3 is 0.22; the opening trace's defence shred reads the raised row");

        Character e0 = swan(0);
        Enemy plain = BattleFixture.monster();
        double plainBase = plain.getAttribute(AttributeType.DEFENCE).get();
        BattleFixture.started(List.of(e0), List.of(plain), alwaysRoll(0.0));
        Assertions.assertEquals(0.208, (plainBase - plain.getAttribute(AttributeType.DEFENCE).get()) / plainBase, 1e-9,
                "control E0 reads Lv10's 0.208");
    }

    /** 星魂 1: a victim carrying a DoT state gets the matching elemental RES reduction by a quarter. */
    @Test
    public void eidolonOneLowersTheMatchingResistanceByAQuarter() {
        Assertions.assertEquals(1.25, settledOnDummy(1, DamageElement.WIND) / settledOnDummy(0, DamageElement.WIND), 1e-9,
                "wind res -25% for a wind-shear victim: the same hit settles at 125%");
        Assertions.assertEquals(settledOnDummy(0, DamageElement.ICE), settledOnDummy(1, DamageElement.ICE), 1e-9,
                "an ICE hit does not read the wind reduction");
        Assertions.assertEquals(0, debuffsOnDummy(0), "control: no rule, no negative effect on the victim");
        Assertions.assertEquals(1, debuffsOnDummy(1),
                "the reduction IS a negative effect: a rule counting the victim's debuffs sees it");
    }

    private record Fight(Battle battle, Enemy victim, Character caster) {
    }

    private static Fight windShearFight(int eidolon) {
        Character swan = swan(eidolon);
        Enemy victim = BattleFixture.dummy();
        Battle battle = BattleFixture.battle(List.of(swan), List.of(victim), alwaysRoll(0.99));
        victim.getBuffManager().addBuff(new StateBuff("dot:wind_shear", 2));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, victim, victim, 0, 0));
        battle.processRequests();
        return new Fight(battle, victim, swan);
    }

    private static double settledOnDummy(int eidolon, DamageElement element) {
        Fight fight = windShearFight(eidolon);
        return fight.battle().applyDamage(fight.victim(),
                new Damage(fight.caster(), fight.victim(), element, DamageType.NORMAL, 1000));
    }

    private static int debuffsOnDummy(int eidolon) {
        return windShearFight(eidolon).victim().getBuffManager().debuffCount();
    }

    /** 强化后【奥迹】itself answers to all four DoT states; E1 then gives all four resistances -25%. */
    @Test
    public void arcanaCountsAsAllFourDots() {
        Character swan = swan(1);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(swan), List.of(enemy), alwaysRoll(0.99));
        clearArcana(battle);
        seedArcana(enemy, 1);
        Assertions.assertTrue(enemy.getBuffManager().hasState("dot:wind_shear"), "Arcana counts as wind shear");
        Assertions.assertTrue(enemy.getBuffManager().hasState("dot:bleed"), "Arcana counts as bleed");
        Assertions.assertTrue(enemy.getBuffManager().hasState("dot:burn"), "Arcana counts as burn");
        Assertions.assertTrue(enemy.getBuffManager().hasState("dot:shock"), "Arcana counts as shock");
        fire(battle, TriggerEvent.TURN_START, enemy, enemy);
        Assertions.assertArrayEquals(new double[]{0.25, 0.25, 0.25, 0.25}, fourReductions(enemy), 1e-9,
                "each of the four matching resistances is lowered by 25%");

        Enemy bare = BattleFixture.monster();
        Battle bareBattle = BattleFixture.started(List.of(swan(1)), List.of(bare), alwaysRoll(0.99));
        fire(bareBattle, TriggerEvent.TURN_START, bare, bare);
        Assertions.assertArrayEquals(new double[]{0, 0, 0, 0}, fourReductions(bare), 1e-9,
                "control: an enemy without Arcana gets none of the four reductions");
    }

    private static double[] fourReductions(Enemy enemy) {
        return new double[]{
                enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION_WIND).get(),
                enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION_PHYSICAL).get(),
                enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION_FIRE).get(),
                enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION_THUNDER).get(),
        };
    }

    /** 星魂 1: 「当黑天鹅处于可战斗状态时」 — once she falls, the four resistance reductions go with her. */
    @Test
    public void eidolonOneResistancesEndWhenSheFalls() {
        Character swan = swan(1);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(swan), List.of(enemy), alwaysRoll(0.99));
        clearArcana(battle);
        seedArcana(enemy, 1);
        fire(battle, TriggerEvent.TURN_START, enemy, enemy);
        Assertions.assertArrayEquals(new double[]{0.25, 0.25, 0.25, 0.25}, fourReductions(enemy), 1e-9,
                "precondition: while she is alive the four reductions are on");

        fire(battle, TriggerEvent.DEATH, swan, swan);
        Assertions.assertArrayEquals(new double[]{0, 0, 0, 0}, fourReductions(enemy), 1e-9,
                "when Black Swan falls the four named modifiers are removed from every enemy");
    }
}
