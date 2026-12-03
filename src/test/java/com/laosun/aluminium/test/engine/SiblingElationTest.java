package com.laosun.aluminium.test.engine;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 8009 and 8010, the Elation Trailblazer pair: the chosen ally's +50% CRIT DMG, for both ids.
 *
 * <p>The gain is asserted against a hand-built reference at percent 1.0 in the SAME pipeline, so the ratio 0.5 is the claim and the engine's own factors cancel -
 * the round-19lesson, where asserting a share of a zero base compared nothing.
 */
public class SiblingElationTest {
    private static final int ALLY = 1002;
    /**
     * The ally whose kit really carries an Elation skill (data slot 20) -- the auto-cast's true side.
     */
    private static final int ELATION_ALLY = 1501;
    private static final int LEVEL = 80;

    /** An ally that both carries an Elation skill AND declares 【好活当赏】(1506), for the Eidolon-1 gift test. */
    private static final int GIFT_ALLY = 1513;

    /**
     * 星魂 1: 「施放战技后，下一次终结技使我方目标获得的【好活当赏】提高 2 点，该效果最多叠加 3 层」, for both ids.
     *
     * <p>Measured as the DIFFERENCE between E1 and E0 on the same fixture, so the ultimate's own 10-point grant cancels:
     * one Skill adds 2, three add 6, and the counter stops at three (five Skills still add 6).
     */
    @Test
    public void theFirstEidolonRaisesTheGiftOnTheNextUltimate() {
        for (int cid : new int[]{8009, 8010}) {
            Assertions.assertAll("cid " + cid + ": 「下一次终结技使我方目标获得的【好活当赏】提高2点，最多叠加3层」",
                    () -> Assertions.assertEquals(2, giftBonus(cid, 1), "one Skill -> +2"),
                    () -> Assertions.assertEquals(6, giftBonus(cid, 3), "three Skills -> +6"),
                    () -> Assertions.assertEquals(6, giftBonus(cid, 5), "the counter stops at three"));
        }
    }

    /** The E1-over-E0 gift difference after {@code skills} Skill casts and one Ultimate aimed at the gift ally. */
    private static int giftBonus(int cid, int skills) {
        return giftAfter(cid, 1, skills) - giftAfter(cid, 0, skills);
    }

    private static int giftAfter(int cid, int eidolon, int skills) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(GIFT_ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(trailblazer, ally), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        int before = ally.getResources().value("elation:certified_banger");
        for (int i = 0; i < skills; i++) {
            battle.castImmediate(trailblazer.getSkills().get(SkillType.SKILL), trailblazer, List.of(enemy));
            battle.processRequests();
        }
        battle.castImmediate(trailblazer.getSkills().get(SkillType.ULTRA), trailblazer, List.of(ally));
        battle.processRequests();
        return ally.getResources().value("elation:certified_banger") - before;
    }

    /**
     * 行迹 跟你爆了: 「自身暴击率提高 15%。施放终结技后，为我方恢复 1 个战技点。」, for both ids.
     */
    @Test
    public void traceRaisesCritAndRestoresASkillPoint() {
        for (int cid : new int[]{8009, 8010}) {
            double rawCrit = CharacterFactory.create(cid, LEVEL)
                    .getAttribute(AttributeType.CRIT_CHANCE).get();
            Character trailblazer = CharacterFactory.create(cid, LEVEL);
            Character ally = CharacterFactory.create(ELATION_ALLY, LEVEL);
            Battle battle = new Battle(List.of(trailblazer, ally),
                    List.of(BattleFixture.monster()), BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
            Assertions.assertEquals(0.15, trailblazer.getAttribute(AttributeType.CRIT_CHANCE).get() - rawCrit, 1e-9,
                    "cid " + cid + ": 「自身暴击率提高15%」");
            double before = battle.getSkillPoints();
            battle.castImmediate(trailblazer.getSkills().get(SkillType.ULTRA), trailblazer, List.of(ally));
            battle.processRequests();
            Assertions.assertEquals(before + 1, battle.getSkillPoints(), 1e-9,
                    "cid " + cid + ": 「施放终结技后，为我方恢复1个战技点」");
        }
    }

    /**
     * 行迹 快哉快哉: 「若开拓者的攻击力高于 1000 点，每超过 200 点攻击力可使自身欢愉度提高 10.00%，最多提高 60.00%」, for
     * both ids. Six exclusive brackets; the reading is the bracket the battle-start ATK falls in.
     */
    @Test
    public void traceQuickJoyStepsWithAttack() {
        for (int cid : new int[]{8009, 8010}) {
            Assertions.assertAll("cid " + cid + ": 「每超过200点攻击力可使自身欢愉度提高10.00%，最多提高60.00%」",
                    () -> Assertions.assertEquals(0.0, joyBoost(cid, 1100), 1e-9, "below 1200: no bracket"),
                    () -> Assertions.assertEquals(0.1, joyBoost(cid, 1300), 1e-9, "1200-1399: +10%"),
                    () -> Assertions.assertEquals(0.3, joyBoost(cid, 1700), 1e-9, "1600-1799: +30%"),
                    () -> Assertions.assertEquals(0.6, joyBoost(cid, 3000), 1e-9, "2200 and above: the 60% cap"));
        }
    }

    /** Elation boost gained at battle start with the panel ATK pinned to {@code attack}. */
    private static double joyBoost(int cid, double attack) {
        double raw = CharacterFactory.create(cid, LEVEL)
                .getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
        Character trailblazer = CharacterFactory.create(cid, LEVEL);
        trailblazer.setAttribute(AttributeType.ATTACK,
                new com.laosun.aluminium.model.DoubleValue(attack));
        Battle battle = new Battle(List.of(trailblazer, CharacterFactory.create(ELATION_ALLY, LEVEL)),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        return trailblazer.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get() - raw;
    }

    /**
     * 行迹 阿哈咬它！: 「我方目标施放欢愉技后，开拓者下一次施放战技时额外获得 2 点【好活当赏】」, for both ids.
     *
     * <p>An Elation skill fires no {@code SKILL_CAST}, so the clause hangs on its damage ({@code from_category
     * ELATION_DAMAGE}); the measured difference with and without such a cast is the 2 points on top of the Skill's own 20.
     */
    @Test
    public void traceAhaBiteItPaysOnTheNextSkill() {
        for (int cid : new int[]{8009, 8010}) {
            int without = skillGift(cid, false);
            int with = skillGift(cid, true);
            Assertions.assertEquals(20, without, "cid " + cid + ": the Skill's own 20");
            Assertions.assertEquals(2, with - without, "cid " + cid + ": 「额外获得2点」 after a teammate's Elation skill");
        }
    }

    /** The gift the next Skill pays, optionally preceded by a teammate's Elation-damage cast. */
    private static int skillGift(int cid, boolean elationCastFirst) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL);
        Character ally = CharacterFactory.create(ELATION_ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(trailblazer, ally), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        if (elationCastFirst) {
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(
                    TriggerEvent.DEALING_DAMAGE, ally, enemy, 0, 0,
                    com.laosun.aluminium.enums.SkillCategory.ELATION_DAMAGE, 0, 0, List.of()));
            battle.processRequests();
        }
        int before = trailblazer.getResources().value("elation:certified_banger");
        battle.castImmediate(trailblazer.getSkills().get(SkillType.SKILL), trailblazer, List.of(enemy));
        battle.processRequests();
        return trailblazer.getResources().value("elation:certified_banger") - before;
    }

    /**
     * 星魂 3 / 5 also raise the ELATION skill by one level (「欢愉技等级+1」), which the file's earlier note wrongly called
     * un-writable ("the enhanced rows have no SkillType"): {@code SkillType.ELATION_SKILL} exists, so the raise is spelleable.
     */
    @Test
    public void theLevelEidolonsRaiseTheElationSkillToo() {
        for (int cid : new int[]{8009, 8010}) {
            Assertions.assertEquals(1, elationLevel(cid, 3) - elationLevel(cid, 2), 1e-9,
                    "cid " + cid + ": 星魂 3 「欢愉技等级+1」");
            Assertions.assertEquals(1, elationLevel(cid, 5) - elationLevel(cid, 4), 1e-9,
                    "cid " + cid + ": 星魂 5 「欢愉技等级+1」");
        }
    }

    private static double elationLevel(int cid, int eidolon) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Battle battle = new Battle(List.of(trailblazer), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        var skill = trailblazer.getSkills().get(SkillType.ELATION_SKILL);
        Assertions.assertNotNull(skill, "cid " + cid + ": the pair carries an Elation skill");
        return trailblazer.skillLevel(skill);
    }

    /**
     * Note: The content's 0.5 against a reference 1.0, and the control, for BOTH ids.
     */
    @Test
    public void theUltimateRaisesTheChosenAllysCritDamage() {
        for (int cid : new int[]{8009, 8010}) {
            double content = ultimateGain(cid, 0);
            double reference = ultimateGain(cid, 1);

            Assertions.assertTrue(reference > 0, "cid " + cid + ": the reference must raise it at all");
            Assertions.assertEquals(0.5, content / reference, 0.05,
                    "cid " + cid + ": content " + content + " vs reference " + reference);
        }
    }

    /**
     * Note: "施放攻击后，固定恢复10点能量" -- and the document's number, not just "some energy".
     */
    @Test
    public void theTalentGivesTenEnergyPerAttack() {
        for (int cid : new int[]{8009, 8010}) {
            Character tb = CharacterFactory.create(cid, LEVEL);
            Enemy enemy = BattleFixture.monster();
            Battle battle = new Battle(List.of(tb), List.of(enemy), fixed());
            battle.startBattle();
            double before = tb.getCurrentEnergy();

            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, tb, enemy, 0, 0));

            Assertions.assertEquals(10.0, tb.getCurrentEnergy() - before, 1e-6,
                    "cid " + cid + ": \"after casting an attack, restores a fixed 10 Energy\" (「施放攻击后，固定恢复10点能量」)");
        }
    }

    /**
     * Census for both ids.
     */
    @Test
    public void theirFilesCarryTheClauses() {
        for (int cid : new int[]{8009, 8010}) {
            var table = com.laosun.aluminium.data.TriggerTables.of(cid);
            //: FIVE clauses now (2026-11-09): 星魂 2 added 「终结技额外使指定我方单体的欢愉度提高 12%，持续 2 回合」.
            // +2 on 2026-12-04: Eidolon 1's gift bonus pays on the next Ultimate and is spent by it (two ULT_CAST rules,
            // eidolon-gated; the Skill half is on SKILL_CAST, which this census does not count).
            // +1 on 2026-12-04: the 行迹 「跟你爆了」 pays a skill point after the Ultimate (8).
            Assertions.assertEquals(8, table.ruleCount(TriggerEvent.ULT_CAST),
                    "cid " + cid + ": the Ultimate has seven clauses -- the CRIT DMG buff, the action advance when there is no Elation Skill, "
                            + "gains 5 Punchline, \"if the target has an Elation Skill ... makes it immediately cast 1 Elation Skill\", E2's 「欢愉度提高 12%」, "
                            + "and E1's gift bonus + its spending");
            Assertions.assertEquals(2, table.ruleCount(TriggerEvent.ALLY_ATTACK),
                    "cid " + cid + ": the talent pays 3 elation:punchline on its own attack");
            // Four since 2026-11-02: the technique joined them on BATTLE_START (「下一次战斗开始时，使我方全体提高对应数值的
            // 欢愉度，持续3回合」).
            // +1 on 2026-12-04: the 行迹 「跟你爆了」 raises CRIT by 15% at battle start (4).
            // +6 on 2026-12-04: the 行迹 「快哉快哉」's six exclusive ATK brackets (10).
            Assertions.assertEquals(10, table.ruleCount(TriggerEvent.BATTLE_START), "cid " + cid);
        }
    }

    /**
     * The ultimate's THIRD sentence, end to end: "若目标不拥有欢愉技，使其行动提前50%".
     *
     * <p>No scaffold - 8010's OWN shipped file drives it - and the pair of measurements is the discrimination: 1501
     * carries an Elation skill (a real data row under slot 20) and Dan Heng (丹恒) does not, so the same cast must halve the
     * first one's remaining action value and leave the second's untouched. A guard that always passed would move
     * both; one that never passed would move neither.
     *
     * <p>Note: The value is read from the <b>action bar</b>, not from a buff: "行动提前 50%" is a fraction of the
     * target's <i>remaining</i> wait (the same reading {@code ADVANCE} already had for 1101 / 1210), so the honest
     * assertion is "what is left is half of what was left", not "the target acts".
     */
    @Test
    public void theUltimateAdvancesAnAllyWhoHasNoElationSkill() {
        Assertions.assertTrue(
                CharacterFactory.create(ELATION_ALLY, LEVEL).getSkills().get(SkillType.ELATION_SKILL)
                        .getData().isLoaded(),
                "precondition: " + ELATION_ALLY + " carries a REAL Elation row, which is the guard's true side");
        Assertions.assertFalse(
                CharacterFactory.create(ALLY, LEVEL).getSkills().get(SkillType.ELATION_SKILL).getData().isLoaded(),
                "precondition: " + ALLY + "'s slot 20 is the loader's placeholder, which is the false side");

        double[] plain = advanceAfterUltimate(ALLY);
        double[] elation = advanceAfterUltimate(ELATION_ALLY);

        Assertions.assertTrue(plain[0] > 0, "precondition: the ally still had action value to give away");
        Assertions.assertEquals(plain[0] / 2, plain[1], 1e-9,
                "\"advances its action by 50%\" (「使其行动提前50%」): " + plain[0] + " -> " + plain[1] + " (half of the REMAINING wait)");
        Assertions.assertEquals(elation[0], elation[1], 1e-9,
                "and an ally who HAS an Elation skill is the document's other branch: nothing may be advanced ("
                        + elation[0] + " -> " + elation[1] + ")");
    }

    /**
     * Fires 8010's ultimate at {@code allyCid}; returns {remaining action value before, after}.
     */
    private static double[] advanceAfterUltimate(int allyCid) {
        Character tb = CharacterFactory.create(8010, LEVEL);
        Character ally = CharacterFactory.create(allyCid, LEVEL);
        Battle battle = new Battle(List.of(tb, ally), List.of(BattleFixture.monster()), fixed());
        battle.startBattle();
        double before = timeRemaining(battle, ally);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, tb, ally, 0, 0));
        return new double[]{before, timeRemaining(battle, ally)};
    }

    /**
     * How much action value the unit still has - the action bar's own answer (same helper as the 1402 judge).
     */
    private static double timeRemaining(Battle battle, CanHit target) {
        for (Signal signal : battle.queue().snapshot()) {
            if (signal.getCanHit() == target) {
                return battle.queue().getTimeRemaining(signal);
            }
        }
        return Double.NaN;
    }

    /**
     * mode 0 = the shipped file, 1 = a hand-built 100% reference. Returns the chosen ally's CRIT DMG gain.
     */
    private static double ultimateGain(int cid, int mode) {
        Character tb = CharacterFactory.create(cid, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        if (mode == 1) {
            EffectSpec effect = new EffectSpec();
            TriggerSpecs.set(effect, "op", "MODIFY_ATTR");
            TriggerSpecs.set(effect, "attribute", "CRIT_ATTACK");
            TriggerSpecs.set(effect, "percent", 1.0);
            TriggerSpecs.set(effect, "turns", 3);
            TriggerSpecs.set(effect, "target", "target");
            tb.setTriggerTable(new TriggerTable(cid, List.of(TriggerSpecs.rule(
                    TriggerEvent.ULT_CAST.name(), List.of("actor == self"), effect))));
        }
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(tb, ally), List.of(enemy), fixed());
        battle.startBattle();
        double before = ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, tb, ally, 0, 0));
        return ally.getAttribute(AttributeType.CRIT_ATTACK).get() - before;
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(1.0);
    }
}

