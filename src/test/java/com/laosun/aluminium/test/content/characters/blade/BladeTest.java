package com.laosun.aluminium.test.content.characters.blade;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.SkillCastability;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 1205 刃 (Blade) — the current (强化后) kit in one class.
 *
 * <p><b>Why one class.</b> The criteria were seven files, each written against one clause; merging them puts one
 * character's readings side by side in document order. The file now covers the enhancement as well: every damage
 * share is based on Max HP (Basic, Enhanced Basic, Ultimate, Talent follow-up, Technique), the Talent follow-up also
 * restores 15 Energy, and the Skill raises his Aggro and leaves the current turn open.
 *
 * <p><b>Hellscape.</b> 「无法施放战技」 is `blocks: skill`; the +40% is a follow-the-state modifier (`while_state`);
 * the Basic swap lands on slot 8. The current version adds `AGGRO_ADDED_RATIO ratio 10` and `INSERT_ACTION` for
 * 「施放该战技后，本回合不会结束」. The Skill's 30% HP cost and the 10% Enhanced-Basic cost both enter the Talent,
 * the tally and Eidolon 4 as `HP_CONSUMED`.
 *
 * <p><b>Ultimate and tally.</b> `SET_HP` runs at CAST_SETUP before damage, so Blade's 50% conversion is in the tally
 * when the Ultimate calculates (and when Eidolon 1 adds its 150%). The tally is `HP_LOST` + `HP_CONSUMED` + 25% of
 * healing received, capped at 90% of current Max HP, and 行迹 无尽形寿 clears 50% after the attack. The Enhanced Basic's
 * current 130% Max HP row is installed through `REPLACE_SKILL` and must keep the enhanced skill table.
 *
 * <p><b>Talent and traces.</b> Charge comes from damage (`TAKING_HIT`, `per_attack: 1`) and HP consumption; at 5 (4 at
 * E6) it launches one 130% Max HP AoE follow-up that heals 25% (30% with 吞忍百死's +20% healing taken), restores 15
 * Energy once, and consumes every layer. 坏劫隳亡 boosts that follow-up by 20%. E6 adds 0.5 x Max HP after the zones.
 *
 * <p><b>Eidolons.</b> E1 covers both the Ultimate and the Enhanced Basic (designated target only, once per attack);
 * E2 is gated on Hellscape; E3/E5 raise levels (E5's Basic +1 rides the COMMON slot whose replacement is the Enhanced
 * Basic); E4 is the downward HP crossing on both `HP_LOST` and `HP_CONSUMED`; E6 lowers the charge cap to 4 and adds
 * half of Max HP to the follow-up.
 */
public class BladeTest {
    private static final int BLADE = 1205;
    private static final int LEVEL = 80;
    private static final String STATE = "char:1205/hellscape";
    private static final String TALLY = "internal:1205/hp_lost_this_battle";
    private static final String CHARGE = "char:1205/charge";

    // ==================================================================
    /**
     * 「该战技**无法恢复能量**」: the statement used to be registered as unwritable because the note said
     * {@code blocks: energy_gain} had no reader. It HAS one ({@code Battle.grantSkillEnergy} asks
     * {@code BuffManager.suppresses("energy_gain")}), and 1315 already spells it, so the clause is one field - pinned here.
     */
    @Test
    public void theStateAlsoBlocksTheCastsOwnEnergy() {
        Fixture f = new Fixture();
        f.enterHellscape();

        Assertions.assertTrue(f.blade.getBuffManager().suppresses("energy_gain"),
                "「该战技无法恢复能量」 rides the same `blocks` list as 「无法施放战技」");
        Assertions.assertTrue(f.blade.getBuffManager().suppresses("skill"), "and the Skill slot is still banned");
    }

    // 【地狱变】 - the state and its three clauses
    // ==================================================================

    /**
     * 「无法施放战技」: the Skill slot is refused while the state holds, and only that slot.
     */
    @Test
    public void theStateForbidsTheSkillSlotAlone() {
        Fixture f = new Fixture();
        Assertions.assertTrue(SkillCastability.allows(f.skill(), f.blade, f.battle),
                "before the state the Skill is castable");

        f.enterHellscape();

        Assertions.assertFalse(SkillCastability.allows(f.skill(), f.blade, f.battle),
                "「处于【char:1205/hellscape】状态时无法施放战技」");
        Assertions.assertTrue(SkillCastability.allows(f.blade.getSkills().get(SkillType.COMMON), f.blade, f.battle),
                "only the Skill is banned - the Basic still works");
    }

    /**
     * 「使自身造成的伤害提高 40%」 - and it follows the state, not a timer of its own.
     */
    @Test
    public void theDamageBoostLastsOnlyAsLongAsTheState() {
        Fixture f = new Fixture();
        double before = f.boost();
        f.enterHellscape();
        Assertions.assertEquals(0.4, f.boost() - before, 1e-9, "「伤害提高 40%」");

        f.blade.getBuffManager().removeState(STATE);
        f.battle.setCurrentMove(new Signal(f.blade));
        f.battle.beforeMove();

        Assertions.assertEquals(before, f.boost(), 1e-9,
                "the modifier is gated on the state (`while_state`), so the next turn boundary drops it");
    }

    /**
     * 「普攻【支离剑】强化为【无间剑树】」: the Basic slot is swapped to data slot 8.
     */
    @Test
    public void theStateSwapsTheBasicForTheEnhancedRow() {
        Fixture f = new Fixture();
        Assertions.assertEquals(1, f.blade.getSkills().get(SkillType.COMMON).getSkillSlot(),
                "precondition: the ordinary Basic");

        f.enterHellscape();

        Assertions.assertEquals(8, f.blade.getSkills().get(SkillType.COMMON).getSkillSlot(),
                "the Basic slot now carries 【无间剑树】 (skills.json slot 8)");
    }

    // ==================================================================
    // Eidolon 2
    // ==================================================================

    @Test
    public void theSecondEidolonRaisesCritRateOnlyWhileTheStateHolds() {
        double with = gain(true);
        double without = gain(false);
        System.out.println("[1205] withState=" + with + " withoutState=" + without);
        Assertions.assertEquals(0.15, with, 1e-6, "the eidolon row's own value");
        Assertions.assertEquals(0.0, without, 1e-9, "no state, no clause");
    }

    // ==================================================================
    // Basic / Enhanced Basic - Max-HP base (the current rows)
    // ==================================================================

    @Test
    public void theBasicAttackScalesWithMaxHp() {
        // Normal Basic: the enhanced 1205/1 row at COMMON Lv6 is [0.5] = 50% Max HP, not the old 100% ATK.
        Character plain = CharacterFactory.create(BLADE, LEVEL);
        Enemy plainEnemy = BattleFixture.dummy();
        Battle plainBattle = BattleFixture.started(List.of(plain), List.of(plainEnemy), fixed());
        var basic = plain.getSkills().get(SkillType.COMMON);
        double normalShare = basic.getData().getSkills().get(plain.skillLevel(basic) - 1).getFirst();
        Assertions.assertEquals(0.5, normalShare, 1e-9, "enhanced 1205/1 at COMMON Lv6 is 50% Max HP");
        double plainBefore = plainEnemy.getCurrentHp();
        plainBattle.castImmediate(basic, plain, List.of(plainEnemy));
        plainBattle.processRequests();
        double normalDamage = plainBefore - plainEnemy.getCurrentHp();
        double normalRaw = rawWind(plainBattle, plain, plainEnemy, 1000);
        double normalExpected = normalRaw * (normalShare * plain.getMaxHp() / 1000);
        Assertions.assertEquals(normalExpected, normalDamage, Math.max(1e-6, normalExpected * 1e-6),
                "「对指定敌方单体造成等同于刃50%生命上限的风属性伤害」 (the old ATK reading is gone)");

        // Enhanced Basic: entering Hellscape installs slot 8; the 1205/8 row at COMMON Lv6 is [0.1, 1.3, 0.52, ...].
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        battle.castImmediate(blade.getSkills().get(SkillType.SKILL), blade, List.of(enemy));
        battle.processRequests();
        var enhanced = blade.getSkills().get(SkillType.COMMON);
        Assertions.assertEquals(8, enhanced.getSkillSlot(), "the State swaps the Basic for slot 8");
        double mainShare = enhanced.getData().getSkills().get(blade.skillLevel(enhanced) - 1).get(1);
        Assertions.assertEquals(1.3, mainShare, 1e-9, "enhanced 1205/8 at COMMON Lv6 is 130% Max HP");
        double before = enemy.getCurrentHp();
        battle.castImmediate(enhanced, blade, List.of(enemy));
        battle.processRequests();
        double settled = before - enemy.getCurrentHp();
        double raw = rawWind(battle, blade, enemy, 1000);
        double expected = raw * (mainShare * blade.getMaxHp() / 1000);
        Assertions.assertEquals(expected, settled, Math.max(1e-6, expected * 1e-6),
                "the enhanced Basic's main target is 130% Max HP; the 50% ATK term and the 56% ATK/140% HP split are gone");
    }

    // ==================================================================
    // The state entered, the Technique's opening, and the charge cap
    // ==================================================================

    /**
     * Note: The Skill enters the state.
     */
    @Test
    public void theSkillEntersHellscape() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());

        battle.castImmediate(blade.getSkills().get(com.laosun.aluminium.enums.SkillType.SKILL), blade, List.of(enemy));

        Assertions.assertTrue(blade.getBuffManager().hasState("char:1205/hellscape"),
                "「进入【char:1205/hellscape】状态」 (enters the Hellscape (【char:1205/hellscape】) state)");
    }

    /**
     * Note: The technique's 40% of his Max HP, measured against a hand-built 50% in the same pipeline, and the control.
     */
    @Test
    public void theTechniqueDealsFortyPercentOfHisMaxHp() {
        double content = openingLoss(true);
        double reference = referenceLoss();
        double undeclared = openingLoss(false);

        Assertions.assertEquals(0.0, undeclared, 1e-9, "「使用秘技后」 (after using the Technique) -- undeclared, so nothing");
        Assertions.assertTrue(reference > 0, "the reference must deal damage");
        Assertions.assertEquals(0.4 / 0.5, content / reference, 0.05,
                "content " + content + " vs reference " + reference + " (expected " + (0.4 / 0.5) + ")");
    }

    /**
     * Note: The charge cap, tested by exceeding it.
     *
     * <p>⚠ Since the talent's follow-up landed (2026-11-10), reaching the cap CONSUMES every layer - so the counter is
     * 0 right after the fifth hit, never 5. What still holds is the cap itself: the counter must never read more than
     * five, and the fifth layer is what pays the follow-up (the Talent's cases below measure that side).
     */
    @Test
    public void theChargeNeverExceedsFive() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());

        for (int i = 0; i < 12; i++) {
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, blade, 0, 0));
            battle.fireAfterAttack(enemy, blade, List.of(blade), 0, 0);
            Assertions.assertTrue(blade.getBuffManager().stacksOf("char:1205/charge") <= 5,
                    "「最多叠加5层」 (stacks at most 5 times) - hit " + (i + 1) + " read "
                            + blade.getBuffManager().stacksOf("char:1205/charge"));
        }
        // And the layers are still being gained: four hits must read four (the follow-up empties them at five).
        Character fresh = CharacterFactory.create(BLADE, LEVEL);
        Battle second = BattleFixture.started(List.of(fresh), List.of(BattleFixture.dummy()), fixed());
        for (int i = 0; i < 4; i++) {
            second.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT,
                    second.enemies().getFirst(), fresh, 0, 0));
            second.fireAfterAttack(second.enemies().getFirst(), fresh, List.of(fresh), 0, 0);
        }
        Assertions.assertEquals(4, fresh.getBuffManager().stacksOf("char:1205/charge"),
                "below the cap every hit still adds a layer");
    }

    // ==================================================================
    // The Talent's follow-up and the two halves of Eidolon 6
    // ==================================================================

    /**
     * E5: four layers are not the cap; the fifth pays one follow-up and empties the counter.
     */
    @Test
    public void theFifthLayerPaysTheFollowupAndConsumesEveryCharge() {
        Run run = new Run(5);
        run.hit(4);
        Assertions.assertEquals(4, run.blade.getBuffManager().stacksOf(CHARGE), "four layers, cap is five");
        Assertions.assertEquals(0.0, run.enemyLoss(), 1e-9, "「当充能叠加至上限时」 - not yet");

        run.hit(1);
        Assertions.assertTrue(run.enemyLoss() > 0, "the fifth layer is the cap, so the follow-up lands");
        Assertions.assertEquals(0, run.blade.getBuffManager().stacksOf(CHARGE),
                "「施放追加攻击后，消耗所有充能」");
    }

    /**
     * Talent's other half: 「…或**消耗生命值时**，获得 1 层充能」.
     *
     * <p>Spent HP is its own event ({@code HP_CONSUMED}, raised by {@code CONSUME_HP}), so the same shape hangs off it.
     * The cap variants are the hit path's: four payments hold four layers at E5, while at E6 the fourth IS the cap - the
     * follow-up pays and empties the counter.
     */
    @Test
    public void theChargeComesFromSpendingHealthToo() {
        Assertions.assertEquals(4, chargeAfterSpending(5, 4), "E5: four payments, cap five");
        Assertions.assertEquals(0, chargeAfterSpending(6, 4),
                "E6: the fourth payment reaches the cap, pays the follow-up and empties the counter");
    }

    /** 【充能】's layers after {@code payments} HP-consumption events at the asked rank. */
    private static int chargeAfterSpending(int eidolon, int payments) {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        blade.setEidolonRank(eidolon);
        Battle battle = BattleFixture.started(List.of(blade), List.of(BattleFixture.dummy()), fixed());
        battle.processRequests();
        for (int i = 0; i < payments; i++) {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.HP_CONSUMED, blade, blade, 0, 100));
            battle.processRequests();
        }
        return blade.getBuffManager().stacksOf("char:1205/charge");
    }

    /**
     * E6: 「充能的层数上限降低至 4 层」 - the cap, and the threshold that follows from it, are four.
     */
    @Test
    public void theSixthEidolonLowersTheChargeCapToFour() {
        Run run = new Run(6);
        run.hit(3);
        Assertions.assertEquals(3, run.blade.getBuffManager().stacksOf(CHARGE), "three layers, cap is four");
        Assertions.assertEquals(0.0, run.enemyLoss(), 1e-9, "not at the cap yet");

        run.hit(1);
        Assertions.assertTrue(run.enemyLoss() > 0, "the fourth layer is the cap at E6");
        Assertions.assertEquals(0, run.blade.getBuffManager().stacksOf(CHARGE),
                "and the follow-up still consumes every charge");

        // And the counter cannot hold five any more.
        run.hit(20);
        Assertions.assertTrue(run.blade.getBuffManager().stacksOf(CHARGE) <= 4,
                "「最多叠加 4 层」 - twenty more hits must never read 5");
    }

    /**
     * E6's damage half: 「天赋触发追加攻击造成的伤害额外提高，提高数值等同于刃 50% 的生命上限」.
     */
    @Test
    public void theSixthEidolonAddsHalfHisMaxHpToTheFollowup() {
        Run e5 = new Run(5);
        e5.hit(5);
        Run e6 = new Run(6);
        e6.hit(4);
        double delta = e6.enemyLoss() - e5.enemyLoss();
        // The follow-up is an AoE: ONE instance per victim, and each instance carries the same absolute raise.
        double expected = 0.5 * e6.blade.getMaxHp() * e6.enemies.size();
        System.out.println("[1205-E6] followup E5=" + e5.enemyLoss() + " E6=" + e6.enemyLoss()
                + " delta=" + delta + " expected=" + expected);
        Assertions.assertEquals(expected, delta, 1e-6,
                "the raise is 50% of Max HP per instance, added after the zones - no crit, no defence, no resistance");
    }

    /**
     * 「并回复等同于刃生命上限 25% 的生命值」 + 当前强化行迹 吞忍百死 「受到治疗时的回复量提高 20%」.
     */
    @Test
    public void theFollowupHealsAQuarterOfHisMaxHp() {
        Run run = new Run(5);
        run.blade.takeDamage(run.blade.getMaxHp() * 0.6);
        double before = run.blade.getCurrentHp();
        run.hit(5);
        double healed = run.blade.getCurrentHp() - before;
        Assertions.assertEquals(0.25 * 1.2 * run.blade.getMaxHp(), healed, 1e-6,
                "the heal is 25% of his own Max HP, raised by the enhanced 吞忍百死's +20% healing taken (30%)");
    }

    // ==================================================================
    // Eidolon 4 - the crossing, the two channels and the cap
    // ==================================================================

    /**
     * One crossing raises Max HP by 20% of base; at E3 the same crossing changes nothing.
     */
    @Test
    public void aCrossingRaisesHisMaxHpOnlyAtEidolonFour() {
        double e3 = crossOnce(3, 0.60);
        double e4 = crossOnce(4, 0.60);
        System.out.println("[1205-E4] raise / base HP: E3=" + e3 + " ; E4=" + e4);
        Assertions.assertEquals(0.0, e3, 1e-9, "E3 states no such raise");
        Assertions.assertEquals(0.2, e4, 1e-9, "「生命上限提高 20%」");
    }

    /**
     * Two crossings pay two layers, and a third stops at the cap.
     */
    @Test
    public void theRaiseStacksTwiceAndThenStops() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        blade.setEidolonRank(4);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = fixture(blade, enemy);
        double maxHp = blade.getMaxHp();
        double baseHp = baseHp(blade);
        bringTo(blade, 0.60);

        crossByDamage(battle, blade, enemy);
        Assertions.assertEquals(maxHp + 0.2 * baseHp, blade.getMaxHp(), 1e-6, "first layer");

        // A second hit while he is already below half is NOT a crossing.
        battle.applyDamage(blade, damage(enemy, blade, 0.05));
        Assertions.assertEquals(maxHp + 0.2 * baseHp, blade.getMaxHp(), 1e-6,
                "「降到」is the crossing, not the state");

        blade.heal(maxHp * 2);
        bringTo(blade, 0.60);
        crossByDamage(battle, blade, enemy);
        Assertions.assertEquals(maxHp + 0.4 * baseHp, blade.getMaxHp(), 1e-6, "second layer - still additive");

        // A third crossing must stop at the cap.
        bringTo(blade, 0.60);
        crossByDamage(battle, blade, enemy);
        Assertions.assertEquals(maxHp + 0.4 * baseHp, blade.getMaxHp(), 1e-6, "「最多叠加 2 层」");
    }

    /**
     * His own HP cost is the second channel: the Skill pays 30% of Max HP, which can push him across the line.
     */
    @Test
    public void payingHpWithTheSkillAlsoCrossesTheLine() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        blade.setEidolonRank(4);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = fixture(blade, enemy);
        double maxHp = blade.getMaxHp();
        double baseHp = baseHp(blade);
        // 60% -> the Skill's 30% cost lands at 30%, i.e. across half.
        blade.takeDamage(maxHp * 0.4);

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, blade, enemy, 0, 0));

        Assertions.assertTrue(blade.getCurrentHp() / blade.getMaxHp() <= 0.5,
                "precondition: the cost took him below half: " + (blade.getCurrentHp() / blade.getMaxHp()));
        Assertions.assertEquals(maxHp + 0.2 * baseHp, blade.getMaxHp(), 1e-6,
                "「消耗生命值」is still 「当前生命值百分比降低」 - the same sentence, the other channel");
    }

    // ==================================================================
    // Eidolon 1 - the Ultimate's designated target and the tally
    // ==================================================================

    @Test
    public void theDesignatedTargetTakesExactlyOneAndAHalfTimesTheTally() {
        int tally = 1000;
        Reading without = cast(0, tally);
        Reading with = cast(1, tally);
        System.out.println("[1205-E1] tally=" + tally
                + " centre " + without.centre + " -> " + with.centre
                + " ; neighbour " + without.neighbour + " -> " + with.neighbour
                + " ; base without tally " + cast(1, 0).centre);

        Assertions.assertEquals(1.5 * tally, with.centre - without.centre, 1e-6,
                "「提高数值等同于刃 150% 本场战斗中累计的已损失生命值」 - the raise is the settled amount's, not a factor");
        Assertions.assertEquals(0.0, with.neighbour - without.neighbour, 1e-9,
                "「指定敌方单体」 - the neighbours are the other sentence");
        Assertions.assertNotEquals(0.0, with.centre - without.centre,
                "if the deltas coincided, the criterion could not tell the two batches apart");
    }

    /**
     * Two-sided: with no accumulated loss the Eidolon pays nothing, and its own share is the <b>extra</b> 150% - the
     * Ultimate's current row already carries 120% of the tally as one of its two base terms, which is the other sentence.
     */
    @Test
    public void noTallyMeansNoRaiseAndTheShareIsTheExtraHalf() {
        Assertions.assertEquals(0.0, cast(1, 0).centre - cast(0, 0).centre, 1e-9,
                "「累计已损失生命值」 = 0 gives a raise of 0");
        // Note: E0 with a tally is NOT the same as E0 without one: the current enhanced 120503 row already reads #5 =
        // 120% of the tally. What this Eidolon adds is the extra 150%, which is exactly the delta measured.
        Assertions.assertEquals(1.5 * 800, cast(1, 800).centre - cast(0, 800).centre, 1e-6,
                "the row's 100% and the Eidolon's 150% are two different terms of the same cast");
    }

    // ==================================================================
    // Current (enhanced) clauses added with the migration
    // ==================================================================

    @Test
    public void theEnhancedBasicCostsTenPercentOfMaxHp() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        battle.castImmediate(blade.getSkills().get(SkillType.SKILL), blade, List.of(enemy));
        battle.processRequests();
        var enhanced = blade.getSkills().get(SkillType.COMMON);
        Assertions.assertEquals(8, enhanced.getSkillSlot());
        Assertions.assertEquals(0.0, enhanced.getData().getBpAdd(), 1e-9,
                "「【无间剑树】无法恢复战技点」 — the current row's BPAdd is 0 (the policy reads it)");
        double before = blade.getCurrentHp();
        battle.castImmediate(enhanced, blade, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(before - 0.1 * blade.getMaxHp(), blade.getCurrentHp(), 1e-6,
                "「消耗等同于刃生命上限10%的生命值」; 1-point floor is CONSUME_HP's own");
    }

    @Test
    public void theTechniqueCostsTwentyPercentOfMaxHp() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(blade), List.of(enemy), fixed());
        battle.markTechniqueUsed(blade);
        double before = blade.getCurrentHp();
        battle.startBattle();
        battle.processRequests();
        Assertions.assertEquals(before - 0.2 * blade.getMaxHp(), blade.getCurrentHp(), 1e-6,
                "「进入战斗后消耗等同于刃生命上限20%的生命值」 — the cost is the other half of the opening");
    }

    @Test
    public void theSkillRaisesAggroAndInsertsTheFreeAction() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        double before = battle.aggroOf(blade);
        battle.castImmediate(blade.getSkills().get(SkillType.SKILL), blade, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(10.0, blade.getAttribute(AttributeType.AGGRO_ADDED_RATIO).get(), 1e-9,
                "当前强化行第 5 格 = 10; AGGRO_ADDED_RATIO is a ratio, so ×11");
        Assertions.assertTrue(battle.aggroOf(blade) > before,
                "「被敌方目标攻击的概率大幅提高」");
        Assertions.assertTrue(battle.queue().hasPendingInsertedAction(),
                "「施放该战技后，本回合不会结束」 — INSERT_ACTION leaves the free action pending");
    }

    @Test
    public void theUltimateSetsHisHpToHalfBeforeDealingDamage() {
        Character e0 = CharacterFactory.create(BLADE, LEVEL);
        Enemy e0Enemy = BattleFixture.dummy();
        Battle b0 = BattleFixture.started(List.of(e0), List.of(e0Enemy), fixed());
        double before0 = e0Enemy.getCurrentHp();
        b0.castImmediate(e0.getSkills().get(SkillType.ULTRA), e0, List.of(e0Enemy));
        b0.processRequests();
        double d0 = before0 - e0Enemy.getCurrentHp();

        Character e1 = CharacterFactory.create(BLADE, LEVEL);
        e1.setEidolonRank(1);
        Enemy e1Enemy = BattleFixture.dummy();
        Battle b1 = BattleFixture.started(List.of(e1), List.of(e1Enemy), fixed());
        double before1 = e1Enemy.getCurrentHp();
        b1.castImmediate(e1.getSkills().get(SkillType.ULTRA), e1, List.of(e1Enemy));
        b1.processRequests();
        double d1 = before1 - e1Enemy.getCurrentHp();

        Assertions.assertEquals(0.5 * e0.getMaxHp(), e0.getCurrentHp(), 1e-6,
                "「将刃的当前生命值转化为生命上限的50%」");
        // HP counters settle in whole points, while the panel's Max HP is fractional; allow one/two points of
        // rounding on the tally and its 150% rider (the game's own HP bar is integral).
        Assertions.assertEquals(0.25 * e0.getMaxHp(), e0.getResources().value(TALLY), 1.5,
                "SET_HP's 50% loss enters the tally, then 行迹 无尽形寿 clears 50% of it → 25% remains");
        Assertions.assertEquals(0.75 * e1.getMaxHp(), d1 - d0, 2.0,
                "E1's 150% of the 50% SetHP tally (0.75 MaxHP) is already in the tally when the Ultimate hits");
    }

    @Test
    public void theTallyIsCappedAtNinetyPercentOfHisMaxHp() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        double maxHp = blade.getMaxHp();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.HP_LOST, blade, blade, 0, 2 * maxHp));
        battle.processRequests();
        double tally = blade.getResources().value(TALLY);
        Assertions.assertTrue(tally <= 0.9 * maxHp + 1e-6,
                "「最高不超过刃生命上限的90%」 — got " + tally + " vs " + (0.9 * maxHp));
        Assertions.assertTrue(tally > 0.9 * maxHp - 2.0,
                "the clamp removes the excess, not most of the tally: " + tally);
    }

    @Test
    public void theUltimateClearsHalfTheTallyAfterDamage() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        blade.takeDamage(blade.getMaxHp() * 0.5);       // silent write, so SET_HP changes nothing
        blade.getResources().gain(TALLY, 1000);
        battle.castImmediate(blade.getSkills().get(SkillType.ULTRA), blade, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(500.0, blade.getResources().value(TALLY), 1e-6,
                "行迹 无尽形寿 clears 50% (not all) of the tally after the Ultimate's attack");
    }

    @Test
    public void theSecondTraceConvertsHealingIntoTheTally() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        blade.takeDamage(blade.getMaxHp() * 0.9);       // silent, current HP = 10%
        double before = blade.getCurrentHp();
        double healed = battle.heal(blade, blade, 1000);
        battle.processRequests();
        Assertions.assertEquals(1200.0, healed, 1e-6,
                "行迹 吞忍百死's +20% healing taken raises 1000 to 1200");
        Assertions.assertEquals(before + 1200.0, blade.getCurrentHp(), 1e-6);
        Assertions.assertEquals(300.0, blade.getResources().value(TALLY), 1e-6,
                "25% of the healed amount becomes the Ultimate tally");
    }

    @Test
    public void theTalentFollowupRestoresFifteenEnergyAndIsBoostedByTwentyPercent() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy first = BattleFixture.dummy();
        Enemy second = BattleFixture.dummy();
        Enemy third = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(first, second, third), fixed());
        double energyBefore = blade.getCurrentEnergy();
        double enemyBefore = first.getCurrentHp();
        for (int i = 0; i < 5; i++) {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, first, blade, 0, 0));
            battle.fireAfterAttack(first, blade, List.of(blade), 0, 0);
        }
        double followup = enemyBefore - first.getCurrentHp();
        double raw = rawWind(battle, blade, first, 1000);
        double expected = raw * (1.3 * blade.getMaxHp() * 1.2 / 1000);
        Assertions.assertEquals(15.0, blade.getCurrentEnergy() - energyBefore, 1e-6,
                "行迹 坏劫隳亡: the Talent follow-up additionally regenerates 15 Energy once across all three targets");
        Assertions.assertEquals(expected, followup, Math.max(1e-6, expected * 1e-6),
                "the follow-up's 130% Max HP damage is raised by 坏劫隳亡's +20% (a TALENT-only boost)");
    }

    @Test
    public void theTalentChargeIsGainedOncePerAttack() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, blade, 0, 0));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, blade, 0, 0));
        Assertions.assertEquals(1, blade.getBuffManager().stacksOf(CHARGE),
                "「该效果每次受到攻击最多叠加1层」 — two instances in ONE attack pay one layer");
        battle.fireAfterAttack(enemy, blade, List.of(blade), 0, 0);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemy, blade, 0, 0));
        Assertions.assertEquals(2, blade.getBuffManager().stacksOf(CHARGE),
                "a new attack pays its own layer");
    }

    @Test
    public void theFifthEidolonRaisesTheEnhancedBasicsLevelWithTheBasicSlot() {
        Character e4 = CharacterFactory.create(BLADE, LEVEL);
        e4.setEidolonRank(4);
        Character e5 = CharacterFactory.create(BLADE, LEVEL);
        e5.setEidolonRank(5);
        Enemy e4Enemy = BattleFixture.dummy();
        Enemy e5Enemy = BattleFixture.dummy();
        Battle b4 = BattleFixture.started(List.of(e4), List.of(e4Enemy), fixed());
        Battle b5 = BattleFixture.started(List.of(e5), List.of(e5Enemy), fixed());
        b4.castImmediate(e4.getSkills().get(SkillType.SKILL), e4, List.of(e4Enemy));
        b4.processRequests();
        b5.castImmediate(e5.getSkills().get(SkillType.SKILL), e5, List.of(e5Enemy));
        b5.processRequests();
        var basic4 = e4.getSkills().get(SkillType.COMMON);
        var basic5 = e5.getSkills().get(SkillType.COMMON);
        Assertions.assertEquals(8, basic4.getSkillSlot());
        Assertions.assertEquals(8, basic5.getSkillSlot());
        Assertions.assertEquals(6, e4.skillLevel(basic4),
                "E4 has the base COMMON level 6 for the enhanced Basic");
        Assertions.assertEquals(7, e5.skillLevel(basic5),
                "E5's Basic +1 rides the COMMON slot that REPLACE_SKILL installed the enhanced row into");
    }

    @Test
    public void theFirstEidolonAlsoBoostsTheEnhancedBasicsDesignatedTarget() {
        Character e0 = CharacterFactory.create(BLADE, LEVEL);
        Character e1 = CharacterFactory.create(BLADE, LEVEL);
        e1.setEidolonRank(1);
        Enemy e0Enemy = BattleFixture.dummy();
        Enemy e1Enemy = BattleFixture.dummy();
        Battle b0 = BattleFixture.started(List.of(e0), List.of(e0Enemy), fixed());
        Battle b1 = BattleFixture.started(List.of(e1), List.of(e1Enemy), fixed());
        b0.castImmediate(e0.getSkills().get(SkillType.SKILL), e0, List.of(e0Enemy));
        b0.processRequests();
        b1.castImmediate(e1.getSkills().get(SkillType.SKILL), e1, List.of(e1Enemy));
        b1.processRequests();
        // Clear the 30% Skill cost's tally so only the enhanced Basic's 10% cost enters the R1 amount.
        e0.getResources().get(TALLY).setExactValue(0);
        e1.getResources().get(TALLY).setExactValue(0);
        double before0 = e0Enemy.getCurrentHp();
        double before1 = e1Enemy.getCurrentHp();
        b0.castImmediate(e0.getSkills().get(SkillType.COMMON), e0, List.of(e0Enemy));
        b0.processRequests();
        b1.castImmediate(e1.getSkills().get(SkillType.COMMON), e1, List.of(e1Enemy));
        b1.processRequests();
        double delta = (before1 - e1Enemy.getCurrentHp()) - (before0 - e0Enemy.getCurrentHp());
        double tallyAfter = e1.getResources().value(TALLY);
        Assertions.assertEquals(0.1 * e1.getMaxHp(), tallyAfter, 1.0,
                "the enhanced Basic's 10% Max HP cost enters the tally (health rounding is within a point)");
        Assertions.assertEquals(1.5 * tallyAfter, delta,
                Math.max(1e-6, 1.5 * tallyAfter * 1e-6),
                "E1's 150% of the tally is applied once to the enhanced Basic's designated target");
    }

    @Test
    public void theUltimateUsesTheCurrentHpAndTallyFormula() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy left = BattleFixture.dummy();
        Enemy centre = BattleFixture.dummy();
        Enemy right = BattleFixture.dummy();
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(blade)),
                new ArrayList<>(List.of(left, centre, right)), fixed());
        blade.takeDamage(blade.getMaxHp() * 0.5);       // silent, so SET_HP adds nothing
        blade.getResources().gain(TALLY, 1000);
        double centreBefore = centre.getCurrentHp();
        double leftBefore = left.getCurrentHp();
        battle.castImmediate(blade.getSkills().get(SkillType.ULTRA), blade, List.of(centre));
        battle.processRequests();
        double centreDamage = centreBefore - centre.getCurrentHp();
        double leftDamage = leftBefore - left.getCurrentHp();
        double raw = rawWind(battle, blade, centre, 1000);
        double expectedCentre = raw * ((1.5 * blade.getMaxHp() + 1.2 * 1000) / 1000);
        double expectedLeft = raw * ((0.6 * blade.getMaxHp() + 0.6 * 1000) / 1000);
        Assertions.assertEquals(expectedCentre, centreDamage, Math.max(1e-6, expectedCentre * 1e-6),
                "current Ultimate: 150% Max HP + 120% of the tally to the designated target");
        Assertions.assertEquals(expectedLeft, leftDamage, Math.max(1e-6, expectedLeft * 1e-6),
                "current Ultimate: 60% Max HP + 60% of the tally to each adjacent target");
    }

    @Test
    public void theUltimateRaisesToHalfWithoutHealingTriggers() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        blade.takeDamage(blade.getMaxHp() * 0.7);       // silent, current HP = 30%
        Assertions.assertTrue(blade.getCurrentHp() < 0.5 * blade.getMaxHp(), "precondition: below half");
        battle.castImmediate(blade.getSkills().get(SkillType.ULTRA), blade, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(0.5 * blade.getMaxHp(), blade.getCurrentHp(), 1e-6,
                "「将刃的当前生命值转化为生命上限的50%」 raises the bar to half");
        Assertions.assertEquals(0.0, blade.getResources().value(TALLY), 1e-6,
                "SET_HP raising is silent: no HEALED, no +20% healing, no 25% healing→tally conversion");
    }

    @Test
    public void theUltimateHpConversionAlsoCrossesTheLineAtEidolonFour() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        blade.setEidolonRank(4);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        double maxHp = blade.getMaxHp();
        double baseHp = baseHp(blade);
        battle.castImmediate(blade.getSkills().get(SkillType.ULTRA), blade, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(maxHp + 0.2 * baseHp, blade.getMaxHp(), 1e-6,
                "the Ultimate's HP_CONSUMED crosses from above 50% to 50% and pays Eidolon 4's +20% Max HP");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private static Random fixed() {
        return BattleFixture.alwaysRoll(1.0);
    }

    /**
     * A 1000-base Wind NORMAL hit from the same attacker, used to calibrate a Max-HP share against the same
     * defence/level/resistance zones (the shared factor cancels in the ratio).
     */
    private static double rawWind(Battle battle, Character attacker, Enemy target, double base) {
        double before = target.getCurrentHp();
        battle.applyDamage(target, new Damage(attacker, target, DamageElement.WIND, DamageType.NORMAL, base));
        return before - target.getCurrentHp();
    }

    /**
     * Runs the opening with or without the technique marker.
     */
    private static double openingLoss(boolean declared) {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blade), List.of(enemy), fixed());
        if (declared) {
            battle.markTechniqueUsed(blade);
        }
        double before = enemy.getCurrentHp();
        battle.startBattle();
        return before - enemy.getCurrentHp();
    }

    /**
     * A hand-built 50%-Max-HP instance in the same pipeline, as the ratio's denominator.
     */
    private static double referenceLoss() {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "DAMAGE");
        TriggerSpecs.set(effect, "scale", "owner_max_hp");
        TriggerSpecs.set(effect, "percent", 0.5);
        TriggerSpecs.set(effect, "element", "Wind");
        TriggerSpecs.set(effect, "target", "all_enemies");
        blade.setTriggerTable(new TriggerTable(BLADE, List.of(TriggerSpecs.rule(
                TriggerEvent.BATTLE_START.name(), List.of("self has_state sys:technique"), effect))));
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blade), List.of(enemy), fixed());
        battle.markTechniqueUsed(blade);
        double before = enemy.getCurrentHp();
        battle.startBattle();
        return before - enemy.getCurrentHp();
    }

    private static double gain(boolean state) {
        Character unit = CharacterFactory.create(BLADE, LEVEL);
        unit.setEidolonRank(2);   // 星魂 gated: the rule carries min_eidolon
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(unit), List.of(enemy), BattleFixture.seeded());
        if (state) {
            unit.getBuffManager().addBuff(new StateBuff(STATE, 3));
        }
        double before = unit.getAttribute(AttributeType.CRIT_CHANCE).get();
        battle.setCurrentMove(new Signal(unit));
        battle.beforeMove();
        return unit.getAttribute(AttributeType.CRIT_CHANCE).get() - before;
    }

    /** How much one crossing raised Max HP, in units of base HP. */
    private static double crossOnce(int eidolon, double startFraction) {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        blade.setEidolonRank(eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = fixture(blade, enemy);
        double maxHp = blade.getMaxHp();
        double baseHp = baseHp(blade);
        blade.takeDamage(maxHp * (1 - startFraction));
        crossByDamage(battle, blade, enemy);
        return (blade.getMaxHp() - maxHp) / baseHp;
    }

    private static double baseHp(Character blade) {
        return blade.getAttribute(AttributeType.HEALTH).baseValue();
    }

    /** Full HP, then down to the stated fraction by a RAW hit - the fixture must not run the clause while it is set up. */
    private static void bringTo(Character unit, double fraction) {
        unit.heal(unit.getMaxHp());
        unit.takeDamage(unit.getMaxHp() * (1 - fraction));
    }

    private static void crossByDamage(Battle battle, Character blade, Enemy enemy) {
        battle.applyDamage(blade, damage(enemy, blade, 0.5));
    }

    private static Damage damage(Enemy from, Character to, double maxHpShare) {
        return new Damage(from, to, DamageElement.PHYSICAL, DamageType.NORMAL, to.getMaxHp() * maxHpShare);
    }

    private static Battle fixture(Character blade, Enemy enemy) {
        Battle battle = BattleFixture.started(List.of(blade), List.of(enemy), fixed());
        return battle;
    }

    private record Reading(double centre, double neighbour) {
    }

    /**
     * One cast of the Ultimate onto the middle of three dummies, returning what the centre and one neighbour lost.
     */
    private static Reading cast(int eidolon, int tally) {
        Character blade = CharacterFactory.create(BLADE, LEVEL);
        blade.setEidolonRank(eidolon);
        Enemy left = BattleFixture.dummy();
        Enemy centre = BattleFixture.dummy();
        Enemy right = BattleFixture.dummy();
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(blade)),
                new ArrayList<>(List.of(left, centre, right)), BattleFixture.alwaysRoll(0.0));
        // Isolate the Eidolon's extra amount: the Ultimate's own SET_HP would otherwise add 50% of Max HP to the
        // tally before the damage. A silent direct write (no HP_LOST/HP_CONSUMED event) puts him at the 50% target.
        blade.takeDamage(blade.getMaxHp() * 0.5);
        if (tally > 0) {
            blade.getResources().gain(TALLY, tally);
        }
        battle.processRequests();

        var ultimate = blade.getSkills().get(SkillType.ULTRA);
        Assertions.assertNotNull(ultimate, "precondition: Blade has an Ultimate");
        double centreBefore = centre.getCurrentHp();
        double neighbourBefore = left.getCurrentHp();
        battle.castImmediate(ultimate, blade, List.of(centre));
        battle.processRequests();
        return new Reading(centreBefore - centre.getCurrentHp(), neighbourBefore - left.getCurrentHp());
    }

    // ==================================================================
    // Fixtures
    // ==================================================================

    private static final class Fixture {
        private final Character blade = CharacterFactory.create(BLADE, LEVEL);
        private final Enemy enemy = BattleFixture.dummy();
        private final Battle battle = new Battle(List.of(blade), List.of(enemy), fixed());

        Fixture() {
            battle.startBattle();
        }

        com.laosun.aluminium.skill.Skill skill() {
            return blade.getSkills().get(SkillType.SKILL);
        }

        void enterHellscape() {
            battle.castImmediate(skill(), blade, List.of(enemy));
            battle.processRequests();
        }

        double boost() {
            return blade.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        }
    }

    /** One battle: Blade at the named eidolon rank, three dummies, and a way to land N hits on him. */
    private static final class Run {
        private final Character blade;
        private final Enemy first;
        private final List<Enemy> enemies;
        private final Battle battle;
        private final double enemyHpBefore;

        Run(int eidolon) {
            blade = CharacterFactory.create(BLADE, LEVEL);
            blade.setEidolonRank(eidolon);
            first = BattleFixture.dummy();
            Enemy second = BattleFixture.dummy();
            Enemy third = BattleFixture.dummy();
            enemies = List.of(first, second, third);
            battle = BattleFixture.started(new ArrayList<>(List.of(blade)), new ArrayList<>(enemies),
                    BattleFixture.alwaysRoll(0.0));
            battle.processRequests();
            enemyHpBefore = enemyHp();
        }

        void hit(int times) {
            for (int i = 0; i < times; i++) {
                battle.fire(TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, enemies.getFirst(), blade, 0, 0));
                battle.fireAfterAttack(enemies.getFirst(), blade, List.of(blade), 0, 0);
            }
        }

        double enemyLoss() {
            return enemyHpBefore - enemyHp();
        }

        private double enemyHp() {
            double total = 0;
            for (Enemy enemy : enemies) {
                total += enemy.getCurrentHp();
            }
            return total;
        }
    }
}
