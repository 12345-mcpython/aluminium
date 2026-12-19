package com.laosun.aluminium.test.content.characters.firefly1310;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.StubEnemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1310 流萤's 【完全燃烧】, and the Eidolons that hang off it.
 *
 * <p><b>Why the state came first.</b> Eidolons 2 / 4 / 6 are all written 「「完全燃烧」状态下…」, and before this the state did
 * not exist at all - so writing them would have been three rules gated on a name nothing ever applied.
 *
 * <p>What the state is made of is a set of effects that all carry {@code while_state}, which is what makes ONE
 * {@code REMOVE_STATE} enough: the enhanced slots, the +60 SPD and the Eidolon modifiers stop with it, with no "revert"
 * rules needed.
 */
public class FireflyCombustionTest {
    private static final int FIREFLY = 1310;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final String STATE = "char:1310/complete_combustion";

    /**
     * The Ultimate enters the state, swaps both slots, adds 60 SPD, and puts a 70-speed countdown on the order.
     */
    @Test
    public void theUltimateEntersCompleteCombustion() {
        Run run = new Run(0);
        double before = run.firefly.getAttribute(AttributeType.SPEED).get();

        run.ult();

        Assertions.assertTrue(run.firefly.getBuffManager().hasState(STATE), "「进入「char:1310/complete_combustion」状态」");
        Assertions.assertEquals(before + 60, run.firefly.getAttribute(AttributeType.SPEED).get(), 1e-6,
                "「速度提高 60 点」 - sixty POINTS, not a share");
        Assertions.assertEquals(8, run.firefly.getSkills().get(SkillType.COMMON).getSkillSlot(), "强化普攻 (row 8)");
        Assertions.assertEquals(9, run.firefly.getSkills().get(SkillType.SKILL).getSkillSlot(), "强化战技 (row 9)");
        Assertions.assertEquals(1, run.battle.countdownsOf(run.firefly).size(), "the char:1310/complete_combustion countdown is on the order");
    }

    /**
     * 「「完全燃烧」状态下装甲「萨姆」无法施放终结技」 - the state seals the Ultimate slot only.
     */
    @Test
    public void theStateSealsTheUltimate() {
        Run run = new Run(0);
        run.ult();
        Assertions.assertTrue(run.firefly.getBuffManager().suppresses("ultimate"),
                "「无法施放终结技」 - `blocks: \"ultimate\"`");
        Assertions.assertFalse(run.firefly.getBuffManager().suppresses("skill"),
                "a Skill is NOT sealed (it is the enhanced one)");
    }

    /**
     * The countdown's turn ends the state - and with it everything gated by {@code while_state}.
     */
    @Test
    public void theCountdownEndsTheStateAndEverythingRidingOnIt() {
        Run run = new Run(0);
        double before = run.firefly.getAttribute(AttributeType.SPEED).get();
        run.ult();
        Assertions.assertEquals(before + 60, run.firefly.getAttribute(AttributeType.SPEED).get(), 1e-6);

        run.countdownTurns();

        Assertions.assertFalse(run.firefly.getBuffManager().hasState(STATE), "「倒计时回合开始时…解除」");

        // The `while_state` modifiers are pruned at the next TURN BOUNDARY (the rule 1205 地狱变 follows), so the panel
        // has to cross one before it reads the baseline.
        run.battle.setCurrentMove(new com.laosun.aluminium.engine.Signal(run.firefly));
        run.battle.beforeMove();
        run.battle.processRequests();
        Assertions.assertEquals(before, run.firefly.getAttribute(AttributeType.SPEED).get(), 1e-6,
                "the +60 rides on `while_state`, so it leaves with the state");
        Assertions.assertEquals(1, run.firefly.getSkills().get(SkillType.COMMON).getSkillSlot(), "the base basic is back");
        Assertions.assertEquals(2, run.firefly.getSkills().get(SkillType.SKILL).getSkillSlot(), "the base Skill is back");
        Assertions.assertFalse(run.firefly.getBuffManager().suppresses("ultimate"), "and the Ultimate is castable again");
    }

    /**
     * 「施放强化普攻、强化战技时自身弱点击破效率提高 50%…持续至本次攻击结束」.
     */
    @Test
    public void anEnhancedCastBreaksFasterOnlyForThatCast() {
        Run run = new Run(0);
        run.ult();
        double bare = run.firefly.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get();

        run.battle.fire(TriggerPayload.Simple.of(TriggerEvent.CAST_SETUP, run.firefly, run.enemy, 0, 0));
        Assertions.assertEquals(0.5, run.firefly.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get() - bare, 1e-9,
                "「弱点击破效率提高 50%」");

        // A real cast closes its own window (`cast_end`), and the bonus goes with it.
        run.battle.castImmediate(new com.laosun.aluminium.skill.DefaultSkill(FIREFLY, 8, LEVEL), run.firefly,
                List.of(run.enemy));
        run.battle.processRequests();
        Assertions.assertEquals(0, run.firefly.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get() - bare, 1e-9,
                "「持续至本次攻击结束」 - the cast window closed it");
    }

    /**
     * Eidolon 4: +50% effect RES while in the state.
     */
    @Test
    public void theFourthEidolonResistsMoreInCombustion() {
        Run e3 = new Run(3);
        Run e4 = new Run(4);
        e3.ult();
        e4.ult();
        Assertions.assertEquals(0.5, e4.firefly.getAttribute(AttributeType.EFFECT_RESISTANCE).get()
                - e3.firefly.getAttribute(AttributeType.EFFECT_RESISTANCE).get(), 1e-9,
                "「效果抵抗提高 50%」");
    }

    /**
     * Eidolon 6: 20% FIRE penetration while in the state - per element, not all-type.
     */
    @Test
    public void theSixthEidolonPiercesMoreWithFire() {
        Run e5 = new Run(5);
        Run e6 = new Run(6);
        e5.ult();
        e6.ult();
        Assertions.assertEquals(0.2, e6.firefly.getAttribute(AttributeType.DAMAGE_PENETRATION_FIRE).get()
                - e5.firefly.getAttribute(AttributeType.DAMAGE_PENETRATION_FIRE).get(), 1e-9,
                "「火属性抗性穿透提高 20%」");
        Assertions.assertEquals(e5.firefly.getAttribute(AttributeType.DAMAGE_PENETRATION).get(),
                e6.firefly.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "per-element, not all-type");
    }

    /**
     * Eidolon 2: a kill in the state earns an extra turn; a break does too.
     */
    @Test
    public void theSecondEidolonEarnsATurnFromAKillorABreak() {
        Run kill = new Run(2);
        kill.ult();
        kill.battle.fire(TriggerPayload.Simple.of(TriggerEvent.KILL, kill.firefly, kill.enemy, 0, 0));
        kill.battle.processRequests();
        Assertions.assertSame(kill.firefly, kill.battle.getExtraTurnActor(), "「消灭敌方目标…立即获得 1 个额外回合」");

        Run breach = new Run(2);
        breach.ult();
        breach.battle.fire(TriggerPayload.Simple.of(TriggerEvent.BREAK, breach.firefly, breach.enemy, 0, 0));
        breach.battle.processRequests();
        Assertions.assertSame(breach.firefly, breach.battle.getExtraTurnActor(),
                "「…或使目标陷入弱点击破状态时」");
    }

    /**
     * 「使敌方目标受到装甲「萨姆」造成的**击破伤害**提高 20%」 - scoped to break damage by `damage_type: BREAK`, so an
     * ordinary hit is untouched.
     *
     * <p>⚠ This clause was registered as unwritable for a while (「`MODIFY_DAMAGE_TAKEN` only narrows by element」). That
     * was stale: the op has a `damage_type` scope, and it is listed in `TriggerVocabulary.DAMAGE_TYPE_READERS`.
     */
    @Test
    public void anEnhancedCastRaisesBreakDamageTakenOnly() {
        double plainBreak = damageOf(false, false);
        double inCombustion = damageOf(false, true);
        Assertions.assertEquals(1.2, inCombustion / plainBreak, 1e-6,
                "「击破伤害提高 20%」 - a BREAK instance takes 20% more while the cast window is open");

        double plainHit = damageOf(true, false);
        double hitInCombustion = damageOf(true, true);
        Assertions.assertEquals(plainHit, hitInCombustion, 1e-6,
                "an ordinary hit is NOT break damage, so the zone does not touch it");
    }

    @Test
    public void theTalentCapsDamageReductionInCombustion() {
        double plain = incomingLoss(false);
        double inCombustion = incomingLoss(true);
        Assertions.assertEquals(0.6, inCombustion / plain, 1e-6,
                "「完全燃烧」状态下减伤效果维持最大值: 40% reduction even at full HP");
    }

    @Test
    public void theTalentAndEidolonStackTheirEffectResistance() {
        Run base = new Run(0);
        double baseBefore = base.firefly.getAttribute(AttributeType.EFFECT_RESISTANCE).get();
        base.ult();
        Assertions.assertEquals(0.3,
                base.firefly.getAttribute(AttributeType.EFFECT_RESISTANCE).get() - baseBefore, 1e-9,
                "the talent raises Effect RES by 30% while in Complete Combustion");

        Run e4 = new Run(4);
        double e4Before = e4.firefly.getAttribute(AttributeType.EFFECT_RESISTANCE).get();
        e4.ult();
        Assertions.assertEquals(0.8,
                e4.firefly.getAttribute(AttributeType.EFFECT_RESISTANCE).get() - e4Before, 1e-9,
                "the talent (+30%) and Eidolon 4 (+50%) add while both are active");
    }

    @Test
    public void theEnhancedBasicHeals() {
        Run run = new Run(0);
        run.ult();
        double maxHp = run.firefly.getMaxHp();
        run.firefly.takeDamage(maxHp * 0.5);
        double before = run.firefly.getCurrentHp();

        Assertions.assertTrue(run.battle.castImmediate(
                        run.firefly.getSkills().get(SkillType.COMMON), run.firefly, List.of(run.enemy)),
                "the enhanced basic is castable");

        Assertions.assertEquals(0.2 * maxHp, run.firefly.getCurrentHp() - before, 1e-6,
                "「回复等同于自身20%生命上限的生命值」");
    }

    @Test
    public void theEnhancedSkillHealsAndAddsWeaknessToItsTargets() {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Enemy left = weakStub("firefly-left");
        Enemy main = weakStub("firefly-main");
        Enemy right = weakStub("firefly-right");
        Enemy far = weakStub("firefly-far");
        Battle battle = new Battle(List.of(firefly), List.of(left, main, right, far),
                BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        Assertions.assertTrue(battle.castImmediate(
                firefly.getSkills().get(SkillType.ULTRA), firefly, List.of(main)),
                "precondition: the Ultimate enters Complete Combustion");

        double maxHp = firefly.getMaxHp();
        firefly.takeDamage(maxHp * 0.5);
        double before = firefly.getCurrentHp();

        Assertions.assertTrue(battle.castImmediate(
                firefly.getSkills().get(SkillType.SKILL), firefly, List.of(main)),
                "precondition: the enhanced Skill is cast");

        Assertions.assertAll("enhanced Skill: 25% Max HP heal and Fire Weakness on the centre and its neighbours",
                () -> Assertions.assertEquals(0.25 * maxHp, firefly.getCurrentHp() - before, 1e-6,
                        "「回复等同于自身25%生命上限的生命值」"),
                () -> Assertions.assertTrue(main.isWeakTo(DamageElement.FIRE), "the aimed target gets Fire Weakness"),
                () -> Assertions.assertTrue(left.isWeakTo(DamageElement.FIRE), "the left neighbour gets Fire Weakness"),
                () -> Assertions.assertTrue(right.isWeakTo(DamageElement.FIRE), "the right neighbour gets Fire Weakness"),
                () -> Assertions.assertFalse(far.isWeakTo(DamageElement.FIRE),
                        "a target that is not adjacent does not get Fire Weakness"));
    }

    @Test
    public void theTraceAlphaRaisesBreakEffectAndResetsTheDelayCount() {
        Run run = new Run(0);
        double beforeBreakEffect = run.firefly.getAttribute(AttributeType.BREAKING_EFFECT).get();
        run.ult();
        Assertions.assertEquals(0.25,
                run.firefly.getAttribute(AttributeType.BREAKING_EFFECT).get() - beforeBreakEffect, 1e-9,
                "the enhanced trace raises Break Effect by 25% while in Complete Combustion");

        String resource = "char:1310/countdown_delays";
        Assertions.assertEquals(0, run.firefly.getResources().value(resource), 1e-9,
                "the countdown-delay counter starts each Complete Combustion at zero");
        CanHit countdown = run.battle.countdownsOf(run.firefly).getFirst();
        double delay = (10000.0 / 70.0) * 0.1;

        for (int i = 1; i <= 3; i++) {
            double before = remaining(run.battle, countdown);
            run.battle.fire(TriggerPayload.Simple.of(TriggerEvent.BREAK, run.firefly, run.enemy, 0, 0));
            run.battle.processRequests();
            Assertions.assertEquals(delay, remaining(run.battle, countdown) - before, 1e-6,
                    "break in Complete Combustion delays the 70-speed countdown by 10%");
            Assertions.assertEquals(i, run.firefly.getResources().value(resource), 1e-9,
                    "the delay counter rises once per break");
        }

        double beforeFourth = remaining(run.battle, countdown);
        run.battle.fire(TriggerPayload.Simple.of(TriggerEvent.BREAK, run.firefly, run.enemy, 0, 0));
        run.battle.processRequests();
        Assertions.assertEquals(beforeFourth, remaining(run.battle, countdown), 1e-9,
                "the fourth break in the same Complete Combustion does not delay the countdown");
        Assertions.assertEquals(3, run.firefly.getResources().value(resource), 1e-9,
                "the counter stays at its three-trigger ceiling");

        run.battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, run.firefly, run.enemy, 0, 0));
        run.battle.processRequests();
        Assertions.assertEquals(0, run.firefly.getResources().value(resource), 1e-9,
                "a new Complete Combustion resets the delay counter");
    }

    @Test
    public void theTraceBetaSuperBreaksAtTheTwoThresholds() {
        BetaRun none = betaRun(null);
        BetaRun low = betaRun(1.6);
        BetaRun high = betaRun(3.1);
        double plainLoss = attackLoss(none);

        Assertions.assertTrue(none.breakEffect < 1.5,
                "precondition: the baseline Break Effect is below the 150% gate");
        double lowExtra = attackLoss(low) - plainLoss;
        double highExtra = attackLoss(high) - plainLoss;
        Assertions.assertTrue(lowExtra > 0, "at 160% Break Effect the 100% super break fires (got " + lowExtra + ")");
        Assertions.assertEquals(expectedSuperBreak(low), lowExtra, 1e-6,
                "the low tier converts 100% of the attack's toughness reduction");
        Assertions.assertEquals(expectedSuperBreak(high), highExtra, 1e-6,
                "the high tier converts 150% of the attack's toughness reduction");
    }

    @Test
    public void theFirstEidolonIgnoresTargetDefence() {
        double plain = enhancedSkillDamage(0, false);
        double withE1 = enhancedSkillDamage(1, false);
        double manualFifteen = enhancedSkillDamage(0, true);

        Assertions.assertTrue(withE1 > plain,
                "Eidolon 1 raises the enhanced Skill's damage by piercing defence");
        Assertions.assertEquals(manualFifteen, withE1, 1e-6,
                "the instance DEF ignore is the same 15% as a manually granted DEF ignore");
    }

    @Test
    public void theFirstEidolonWaivesTheSkillPoint() {
        Assertions.assertTrue(castsEnhancedSkillAtZeroSp(1),
                "Eidolon 1 lets the enhanced Skill be cast with no skill points");
        Assertions.assertFalse(castsEnhancedSkillAtZeroSp(0),
                "without Eidolon 1 the same Skill is refused with no skill points");
    }

    @Test
    public void theSecondEidolonTriggersOncePerTurnAndResets() {
        Run run = new Run(2);
        run.ult();
        Assertions.assertNull(run.battle.getExtraTurnActor(), "precondition: no extra turn is pending");

        run.battle.fire(TriggerPayload.Simple.of(TriggerEvent.KILL, run.firefly, run.enemy, 0, 0));
        run.battle.processRequests();
        Assertions.assertSame(run.firefly, run.battle.getExtraTurnActor(),
                "a kill in Complete Combustion schedules the extra turn");

        run.battle.fire(TriggerPayload.Simple.of(TriggerEvent.BREAK, run.firefly, run.enemy, 0, 0));
        run.battle.processRequests();
        Assertions.assertSame(run.firefly, run.battle.getExtraTurnActor(),
                "the break shares the same single per-turn grant");

        run.battle.stepForward();
        run.battle.beforeMove();
        run.battle.afterMove();
        Assertions.assertNull(run.battle.getExtraTurnActor(),
                "one extra turn for the two triggers: the per-turn cap was shared across KILL and BREAK");

        run.battle.fire(TriggerPayload.Simple.of(TriggerEvent.KILL, run.firefly, run.enemy, 0, 0));
        run.battle.processRequests();
        Assertions.assertSame(run.firefly, run.battle.getExtraTurnActor(),
                "the counter resets at SAM's own turn start");
    }

    @Test
    public void theSixthEidolonAddsAnotherFiftyWeaknessBreakEfficiency() {
        Run e5 = new Run(5);
        Run e6 = new Run(6);
        e5.ult();
        e6.ult();
        double e5Base = e5.firefly.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get();
        double e6Base = e6.firefly.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get();

        e5.battle.fire(TriggerPayload.Simple.of(TriggerEvent.CAST_SETUP, e5.firefly, e5.enemy, 0, 0));
        e6.battle.fire(TriggerPayload.Simple.of(TriggerEvent.CAST_SETUP, e6.firefly, e6.enemy, 0, 0));

        Assertions.assertEquals(0.5,
                e5.firefly.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get() - e5Base, 1e-9,
                "the Ultimate's 50%");
        Assertions.assertEquals(1.0,
                e6.firefly.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get() - e6Base, 1e-9,
                "Eidolon 6 adds its own 50% on top of the Ultimate's 50%");
    }

    @Test
    public void theThirdAndFifthEidolonsRaiseTheEnhancedRows() {
        Run e0 = new Run(0);
        Run e3 = new Run(3);
        Run e5 = new Run(5);
        e0.ult();
        e3.ult();
        e5.ult();

        Assertions.assertAll("the level raises follow the slot into the enhanced rows",
                () -> Assertions.assertEquals(1, e3.firefly.skillLevel(
                                e3.firefly.getSkills().get(SkillType.COMMON))
                        - e0.firefly.skillLevel(e0.firefly.getSkills().get(SkillType.COMMON)),
                        "Eidolon 3 raises the enhanced basic from COMMON +1"),
                () -> Assertions.assertEquals(2, e3.firefly.skillLevel(
                                e3.firefly.getSkills().get(SkillType.SKILL))
                        - e0.firefly.skillLevel(e0.firefly.getSkills().get(SkillType.SKILL)),
                        "Eidolon 3 raises the enhanced Skill from SKILL +2"),
                () -> Assertions.assertEquals(2, e5.firefly.skillLevel(
                                e5.firefly.getSkills().get(SkillType.ULTRA))
                        - e0.firefly.skillLevel(e0.firefly.getSkills().get(SkillType.ULTRA)),
                        "Eidolon 5 raises the Ultimate"),
                () -> Assertions.assertEquals(2, e5.firefly.skillLevel(
                                e5.firefly.getSkills().get(SkillType.TALENT))
                        - e0.firefly.skillLevel(e0.firefly.getSkills().get(SkillType.TALENT)),
                        "Eidolon 5 raises the Talent"));
    }
    // ==================================================================

    /**
     * The damage one instance deals to a fresh dummy: a BREAK or an ORDINARY hit, with or without the cast window open.
     */
    private static double damageOf(boolean ordinary, boolean inCombustion) {
        Run run = new Run(0);
        if (inCombustion) {
            run.ult();
            run.battle.fire(TriggerPayload.Simple.of(TriggerEvent.CAST_SETUP, run.firefly, run.enemy, 0, 0));
        }
        double before = run.enemy.getCurrentHp();
        run.battle.applyDamage(run.enemy, new com.laosun.aluminium.damage.Damage(run.firefly, run.enemy,
                com.laosun.aluminium.enums.DamageElement.PHYSICAL,
                ordinary ? com.laosun.aluminium.enums.DamageType.NORMAL : com.laosun.aluminium.enums.DamageType.BREAK,
                1000));
        return before - run.enemy.getCurrentHp();
    }

    /**
     * HP lost to one ordinary enemy hit, with or without Complete Combustion active.
     */
    private static double incomingLoss(boolean combustion) {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(firefly), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        if (combustion) {
            battle.castImmediate(firefly.getSkills().get(SkillType.ULTRA), firefly, List.of(enemy));
        }
        double before = firefly.getCurrentHp();
        battle.applyDamage(firefly, new com.laosun.aluminium.damage.Damage(enemy, firefly,
                DamageElement.PHYSICAL, com.laosun.aluminium.enums.DamageType.NORMAL, 100));
        return before - firefly.getCurrentHp();
    }

    private static Enemy weakStub(String name) {
        return StubEnemy.named(name).withHealth(1_000_000).withDefence(0).withToughness(1000)
                .weakTo(DamageElement.ICE).build();
    }

    private static double remaining(Battle battle, CanHit unit) {
        for (Signal signal : battle.queue().snapshot()) {
            if (signal.getCanHit() == unit) {
                return battle.queue().getTimeRemaining(signal);
            }
        }
        throw new IllegalStateException("the unit is not in the action queue");
    }

    /**
     * One super-break fixture: target Break Effect (or the bare value), then a broken Fire-weak enemy.
     */
    private record BetaRun(Character firefly, Enemy enemy, Battle battle, double breakEffect) {
    }

    private static BetaRun betaRun(Double targetBreakEffect) {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Enemy enemy = StubEnemy.named("beta-dummy").withHealth(10_000_000).withDefence(0)
                .withToughness(1000).weakTo(DamageElement.FIRE).build();
        Battle battle = BattleFixture.started(List.of(firefly), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        battle.castImmediate(firefly.getSkills().get(SkillType.ULTRA), firefly, List.of(enemy));
        double baseBreakEffect = firefly.getAttribute(AttributeType.BREAKING_EFFECT).get();
        if (targetBreakEffect != null) {
            double delta = targetBreakEffect - baseBreakEffect;
            Assertions.assertTrue(delta > 0,
                    "precondition: target Break Effect " + targetBreakEffect + " is above the base "
                            + baseBreakEffect);
            firefly.getAttribute(AttributeType.BREAKING_EFFECT).addModifier(DoubleValue.Modifier.pure(delta));
        }
        double actualBreakEffect = firefly.getAttribute(AttributeType.BREAKING_EFFECT).get();
        battle.reduceToughness(firefly, enemy, DamageElement.FIRE, 9999);
        battle.processRequests();
        return new BetaRun(firefly, enemy, battle, actualBreakEffect);
    }

    private static double attackLoss(BetaRun run) {
        double before = run.enemy.getCurrentHp();
        Assertions.assertTrue(run.battle.castImmediate(
                run.firefly.getSkills().get(SkillType.COMMON), run.firefly, List.of(run.enemy)),
                "precondition: the enhanced basic is cast");
        return before - run.enemy.getCurrentHp();
    }

    /**
     * What the content's SUPER_BREAK should add: the break base x (1 + BE) x the attack's total toughness reduction
     * x the 50% weakness-break-efficiency bonus from Complete Combustion x the tier multiplier.
     */
    private static double expectedSuperBreak(BetaRun run) {
        double breakBase = com.laosun.aluminium.damage.BreakDamageCalculator.breakBaseOf(run.firefly);
        double stance = run.firefly.getSkills().get(SkillType.COMMON).getData().getStanceList().single();
        double tier = run.breakEffect >= 3.0 ? 1.5 : 1.0;
        return breakBase * (1 + run.breakEffect) * stance * (1 + 0.5) * tier;
    }

    /**
     * Enhanced-Skill damage against a real-DEF target: E0, E0 with a manual 15% DEF-ignore, or E1.
     */
    private static double enhancedSkillDamage(int eidolon, boolean manualFifteenPercent) {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        firefly.setEidolonRank(eidolon);
        if (manualFifteenPercent) {
            firefly.getAttribute(AttributeType.DEFENCE_IGNORE).addModifier(DoubleValue.Modifier.pure(0.15));
        }
        Enemy enemy = StubEnemy.named("defence-dummy").withHealth(10_000_000).withDefence(1000)
                .withToughness(100_000).weakTo(DamageElement.FIRE).build();
        Battle battle = BattleFixture.started(List.of(firefly), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        battle.castImmediate(firefly.getSkills().get(SkillType.ULTRA), firefly, List.of(enemy));
        double before = enemy.getCurrentHp();
        Assertions.assertTrue(battle.castImmediate(
                firefly.getSkills().get(SkillType.SKILL), firefly, List.of(enemy)),
                "precondition: the enhanced Skill is cast");
        return before - enemy.getCurrentHp();
    }

    private static boolean castsEnhancedSkillAtZeroSp(int eidolon) {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        firefly.setEidolonRank(eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(firefly), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        Assertions.assertTrue(battle.castImmediate(
                firefly.getSkills().get(SkillType.ULTRA), firefly, List.of(enemy)),
                "precondition: the Ultimate enters Complete Combustion");
        while (battle.spendSkillPoint()) {
            // drain the pool
        }
        Assertions.assertEquals(0, battle.getSkillPoints(), "precondition: no skill points left");
        battle.setCurrentMove(new Signal(firefly));
        boolean cast = battle.useSkill(firefly.getSkills().get(SkillType.SKILL), List.of(enemy));
        battle.processRequests();
        return cast;
    }

    private static final class Run {
        private final Character firefly;
        private final Character ally;
        private final Enemy enemy;
        private final Battle battle;

        Run(int eidolon) {
            firefly = CharacterFactory.create(FIREFLY, LEVEL);
            firefly.setEidolonRank(eidolon);
            ally = CharacterFactory.create(ALLY, LEVEL);
            enemy = BattleFixture.monster();
            battle = BattleFixture.started(List.of(firefly, ally), List.of(enemy), BattleFixture.seeded());
            battle.processRequests();
        }

        void ult() {
            battle.castImmediate(firefly.getSkills().get(SkillType.ULTRA), firefly, List.of(enemy));
            battle.processRequests();
        }

        /** The countdown's own turn, announced the way the engine announces it. */
        void countdownTurns() {
            com.laosun.aluminium.entity.CanHit countdown = battle.countdownsOf(firefly).getFirst();
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.COUNTDOWN_TURN, countdown, firefly, 0, 0));
            battle.processRequests();
        }
    }
}
