package com.laosun.aluminium.test.content.characters.blackswan;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 130Black Swan, from her own file: the Arcana stack with its 50 cap, and the Skill's defence shred.
 */
public class BlackSwanTest {
    private static final int BLACK_SWAN = 1307;
    private static final int LEVEL = 80;

    /**
     * Note: One Arcana per Skill, stopped at the document's fifty, and exactly 20.80% of the enemy's own defence.
     */
    @Test
    public void theSkillStacksArcanaAndShredsDefence() {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), fixed());
        battle.startBattle();
        clearArcanaAtStart(battle);
        double defenceBefore = enemy.getAttribute(AttributeType.DEFENCE).get();
        Assertions.assertTrue(defenceBefore > 0, "the fixture must have defence to shred: " + defenceBefore);
        Assertions.assertEquals(0, enemy.getBuffManager().stacksOf("char:1307/arcana"), "nothing before the Skill");

        battle.fire(skillCast(blackSwan, enemy));
        Assertions.assertEquals(1, enemy.getBuffManager().stacksOf("char:1307/arcana"),
                "「使目标…陷入1层【char:1307/arcana】」 (puts the target ... into 1 stack of [char:1307/arcana])");
        Assertions.assertEquals(0.208, (defenceBefore - enemy.getAttribute(AttributeType.DEFENCE).get()) / defenceBefore, 1e-6,
                "「防御力降低20.80%」 (lowers DEF by 20.80%) of its own defence");

        for (int i = 0; i < 60; i++) {
            battle.fire(skillCast(blackSwan, enemy));
        }
        Assertions.assertEquals(50, enemy.getBuffManager().stacksOf("char:1307/arcana"),
                "「【char:1307/arcana】最多叠加50层」 ([char:1307/arcana] stacks at most 50 times) -- sixty-one casts must still read fifty");
    }

    /**
     * 「使目标**与相邻目标**陷入 1 层【奥迹】…防御力降低 20.80%」 — the adjacent halves, which the file used to register as
     * unwritable because it thought adjacency was only a damage shape. It is a SELECTOR ({@code adjacent_enemies}), so the 1 layer
     * and the shred reach the neighbours of the aimed enemy, and nobody else.
     */
    @Test
    public void theSkillReachesTheNeighboursOfTheAimedEnemy() {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy left = BattleFixture.monster();
        Enemy aimed = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(left, aimed, right), fixed());
        battle.startBattle();
        clearArcanaAtStart(battle);
        double aimedDefence = aimed.getAttribute(AttributeType.DEFENCE).get();
        double leftDefence = left.getAttribute(AttributeType.DEFENCE).get();

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.SKILL_CAST, blackSwan, aimed, 0, 0,
                com.laosun.aluminium.enums.SkillCategory.BPSKILL, 130702, 0, List.of()));

        Assertions.assertEquals(1, aimed.getBuffManager().stacksOf("char:1307/arcana"), "the aimed enemy");
        Assertions.assertEquals(1, left.getBuffManager().stacksOf("char:1307/arcana"), "「与相邻目标」 — the neighbour too");
        Assertions.assertEquals(1, right.getBuffManager().stacksOf("char:1307/arcana"), "both neighbours");
        Assertions.assertEquals(0.208, (leftDefence - left.getAttribute(AttributeType.DEFENCE).get()) / leftDefence, 1e-6,
                "the neighbour's defence is lowered by the same 20.80%");
        Assertions.assertTrue(aimedDefence > 0, "the fixture must have defence to shred");
    }

    /**
     * 行迹 杯底端倪, first sentence: 「在敌方目标进入战斗时，有 65% 的基础概率陷入 1 层【奥迹】」.
     */
    @Test
    public void theFieldEntersWithAChanceOfArcana() {
        Assertions.assertEquals(1, arcanaAtBattleStart(0.0), "roll 0: every enemy enters with one layer");
        Assertions.assertEquals(0, arcanaAtBattleStart(0.99), "roll 0.99 fails the 65% chance");
    }

    private static int arcanaAtBattleStart(double roll) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), BattleFixture.alwaysRoll(roll));
        battle.startBattle();
        battle.processRequests();
        return enemy.getBuffManager().stacksOf("char:1307/arcana");
    }

    /**
     * 天赋 强化前 / 行迹 杯底端倪, shared second sentence: a DoT tick on an enemy may add a layer (65%), capped at three per
     * attack. The rule used to require the victim to ALREADY carry 【奥迹】 - neither sentence states that gate, so a tick on
     * a bare target now qualifies; the enemy-side control keeps the 「我方」 qualifier load-bearing.
     */
    @Test
    public void eachDotTickMayAddAnArcana() {
        Assertions.assertEquals(1, arcanaAfterDotTick(true), "our DoT tick passes the 65% chance");
        Assertions.assertEquals(0, arcanaAfterDotTick(false),
                "control: a DoT applied by the enemy side is not 「我方」");
    }

    private static int arcanaAfterDotTick(boolean fromOurSide) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        clearArcanaAtStart(battle);
        com.laosun.aluminium.damage.Damage dot = new com.laosun.aluminium.damage.Damage(
                fromOurSide ? blackSwan : enemy, enemy, DamageElement.WIND,
                com.laosun.aluminium.enums.DamageType.DOT, 1000);
        battle.applyDamage(enemy, dot);
        battle.processRequests();
        return enemy.getBuffManager().stacksOf("char:1307/arcana");
    }

    /** The 杯底端倪 start layer is 65% per enemy: tests that read a counter from zero clear it here. */
    private static void clearArcanaAtStart(Battle battle) {
        for (com.laosun.aluminium.entity.CanHit enemy : battle.enemies()) {
            enemy.getBuffManager().removeNamedStacks("char:1307/arcana", Integer.MAX_VALUE);
        }
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }

    /**
     * A 【战技】 cast, which is what the file's skill rules are gated on ({@code from_skill SKILL}).
     *
     * <p>Why a payload with a category: 「施放战技攻击…」 is about the slot, so a bare {@code SKILL_CAST} payload (which
     * carries no cast) would answer "not the Skill slot" and silently fire nothing - the very mismatch that let these
     * rules run on basic attacks before the gate was added.
     */
    private static com.laosun.aluminium.trigger.TriggerPayload.Cast skillCast(Character actor, Enemy target) {
        return com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.SKILL_CAST, actor, target, 0, 0,
                com.laosun.aluminium.enums.SkillCategory.BPSKILL, 130702, 0, List.of());
    }

    /**
     * 普攻 130701 / 行迹 脏中躁动: 「攻击陷入风化、裂伤、灼烧、触电状态的目标后，分别各有 65% 的基础概率额外使目标陷入 1 层【奥迹】」.
     *
     * <p>The extra layer is a second, rolled stack on top of the cast's own one; it reads the state the target had BEFORE
     * the attack, so the file order puts these rules ahead of the base one (「【奥迹】被视为风化」 would otherwise let the
     * first attack pay twice). Cases cover: no state at all (1), a DoT state (2), a pre-existing 【奥迹】 via the alias
     * (2), and a failing roll (0).
     */
    @Test
    public void theExtraArcanaLayerPerDotState() {
        Assertions.assertAll("「分别各有 65% 的基础概率额外使目标陷入 1 层【奥迹】」",
                () -> Assertions.assertEquals(1, arcanaAfter(TriggerEvent.BASIC_ATTACK, null, 0, 0.0),
                        "basic with no state: only its own layer"),
                () -> Assertions.assertEquals(2, arcanaAfter(TriggerEvent.BASIC_ATTACK, "dot:burn", 0, 0.0),
                        "basic on a burning target: own layer + extra"),
                () -> Assertions.assertEquals(2, arcanaAfter(TriggerEvent.BASIC_ATTACK, null, 1, 0.0),
                        "basic on a target already carrying 【奥迹】: the wind-shear alias qualifies"),
                () -> Assertions.assertEquals(0, arcanaAfter(TriggerEvent.BASIC_ATTACK, "dot:burn", 0, 0.99),
                        "roll 0.99 fails both 65% chances"),
                () -> Assertions.assertEquals(1, arcanaAfter(TriggerEvent.SKILL_CAST, null, 0, 0.0),
                        "control: the Skill's own layer only"),
                () -> Assertions.assertEquals(2, arcanaAfter(TriggerEvent.SKILL_CAST, "dot:shock", 0, 0.0),
                        "the trace's Skill version adds one more too"));
    }

    private static int arcanaAfter(TriggerEvent event, String dotState, int preArcana, double roll) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), BattleFixture.alwaysRoll(roll));
        battle.startBattle();
        clearArcanaAtStart(battle);
        battle.processRequests();
        for (int i = 0; i < preArcana; i++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StackBuff("char:1307/arcana", 1, true, 50));
        }
        if (dotState != null) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff(dotState, 2, true));
        }
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(event, blackSwan, enemy, 0, 0));
        battle.processRequests();
        return enemy.getBuffManager().stacksOf("char:1307/arcana");
    }

    /**
     * 天赋: 「【奥迹】状态下，敌方目标每回合开始时受到等同于黑天鹅 240% 攻击力的风属性持续伤害，每层【奥迹】使此伤害倍率提高 12%」.
     *
     * <p>The per-layer part is the sentence's whole point, so the test compares the settled damage at two layer counts against the
     * SAME enemy: five layers must be 240% × (1 + 0.6), one layer 240% × (1 + 0.12).
     */
    @Test
    public void theTalentDotScalesWithTheArcanaLayers() {
        double one = dotDamageAt(1);
        double five = dotDamageAt(5);
        Assertions.assertTrue(one > 0, "the dot lands at all");
        Assertions.assertEquals((1 + 0.12 * 5) / (1 + 0.12), five / one, 1e-6,
                "each layer raises the ratio by 12% (" + one + " at 1 layer, " + five + " at 5)");
    }

    private static double dotDamageAt(int layers) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), fixed());
        battle.startBattle();
        clearArcanaAtStart(battle);
        for (int i = 0; i < layers; i++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StackBuff("char:1307/arcana", 99, true, 50));
        }
        double[] settled = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled[0] += applied);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();
        return settled[0];
    }

    /**
     * 天赋: 「大于等于 7 层：使本次造成的持续伤害无视该目标及其相邻目标 20% 的防御力」.
     *
     * <p>What is asserted is the threshold, not the scope: at six layers the attacker has no defence ignore, at seven it does. The
     * 「本次」 scope is an APPROXIMATION the rule records — the modifier lands on her rather than on that one instance.
     */
    @Test
    public void sevenLayersTurnOnTheDefenceIgnore() {
        // Five and eight, not six and seven: the turn start itself can add a layer before the threshold rule is asked, so the two samples are chosen to stay on their own side of seven.
        Assertions.assertEquals(0.0, defenceIgnoreAt(5), 1e-9, "five layers is below the threshold");
        Assertions.assertEquals(0.2, defenceIgnoreAt(8), 1e-9, "「大于等于 7 层…无视 20% 的防御力」");
    }

    private static double defenceIgnoreAt(int layers) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        // Three enemies and the middle one carries the layers: with a single enemy the 「≥3 层」 branch's adjacent selector
        // resolves back onto it and adds a seventh layer, which quietly moved the threshold this test is about.
        Enemy left = BattleFixture.monster();
        Enemy enemy = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        // Rolls are made to FAIL the 65% layer chance, so nothing else moves the count either.
        Battle battle = new Battle(List.of(blackSwan), List.of(left, enemy, right), BattleFixture.alwaysRoll(0.99));
        battle.startBattle();
        clearArcanaAtStart(battle);
        for (int i = 0; i < layers; i++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StackBuff("char:1307/arcana", 99, true, 50));
        }
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();
        return blackSwan.getAttribute(AttributeType.DEFENCE_IGNORE).get();
    }

    /**
     * 终结技: 「使敌方全体陷入【揭露】，持续 2 回合」 and the +25% damage taken that rides it.
     *
     * <p>Both approximate the sentence in ways the rule records: the modifier's lifetime is a 2-turn clock beside the state rather
     * than a gate on the holder's state, and 「自身回合内」 is not distinguished from any other moment in the window.
     */
    @Test
    public void theUltimateMarksEveryEnemyAndTheyTakeMore() {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy left = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(left, right), fixed());
        battle.startBattle();
        clearArcanaAtStart(battle);
        double before = hitFor(blackSwan, left);

        battle.castImmediate(blackSwan.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                blackSwan, List.of(left, right));
        battle.processRequests();

        Assertions.assertTrue(left.getBuffManager().hasState("char:1307/epiphany"), "「使敌方全体陷入【char:1307/epiphany】」");
        Assertions.assertTrue(right.getBuffManager().hasState("char:1307/epiphany"), "both of them");
        Assertions.assertTrue(hitFor(blackSwan, left) > before,
                "「受到的伤害提高 25%」 (" + before + " -> " + hitFor(blackSwan, left) + ")");
    }

    /** One fixed hit, measured as the HP it actually removes. */
    private static double hitFor(Character attacker, Enemy enemy) {
        double before = enemy.getCurrentHp();
        new Battle(List.of(attacker), List.of(enemy), fixed()).applyDamage(enemy,
                new com.laosun.aluminium.damage.Damage(attacker, enemy,
                        com.laosun.aluminium.enums.DamageElement.WIND,
                        com.laosun.aluminium.enums.DamageType.NORMAL, 1000));
        return before - enemy.getCurrentHp();
    }

    /**
     * 星魂 4: 「每回合开始时…使黑天鹅恢复 8 点能量」，with 「在【揭露】持续时间内最多触发 1 次」 as a counted allowance.
     */
    @Test
    public void eidolonFourPaysEightEnergyOncePerEpiphany() {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL, false, null, null, 4);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), fixed());
        battle.startBattle();
        clearArcanaAtStart(battle);
        double start = blackSwan.getCurrentEnergy();
        battle.castImmediate(blackSwan.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                blackSwan, List.of(enemy));
        battle.processRequests();
        double afterUlt = blackSwan.getCurrentEnergy();

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();
        double afterFirstTurn = blackSwan.getCurrentEnergy();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();

        Assertions.assertTrue(afterFirstTurn > afterUlt, "the first turn start pays (from " + start + ")");
        Assertions.assertEquals(afterFirstTurn, blackSwan.getCurrentEnergy(), 1e-9,
                "「最多触发 1 次」 — the second turn start pays nothing until char:1307/epiphany is applied again");
    }

    /**
     * 星魂 4: the other half of the energy clause — 「或被消灭时」 — sharing the same allowance, so a window pays once whichever half
     * comes first.
     */
    @Test
    public void eidolonFourSharesOneAllowanceBetweenTheTwoTriggers() {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL, false, null, null, 4);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), fixed());
        battle.startBattle();
        clearArcanaAtStart(battle);
        battle.castImmediate(blackSwan.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                blackSwan, List.of(enemy));
        battle.processRequests();

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();
        double afterTurn = blackSwan.getCurrentEnergy();

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.KILL, enemy, enemy, 0, 0));
        battle.processRequests();

        Assertions.assertEquals(afterTurn, blackSwan.getCurrentEnergy(), 1e-9,
                "「在【char:1307/epiphany】持续时间内最多触发 1 次」 — the turn start already spent the window's allowance");
    }

    /**
     * 天赋: 「随后重置为 1 层」 — the layers are spent back down to one by the same turn start that deals the dot.
     *
     * <p>Two things had to be true at once for this to be writable: a {@code const:} scale (so {@code SET_STACKS} could say
     * "one"), and the reset sitting LAST on the event (so the dot and the two threshold branches all read the count before it
     * moves).
     */
    @Test
    public void theTalentResetsTheLayersToOne() {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), fixed());
        battle.startBattle();
        clearArcanaAtStart(battle);
        for (int i = 0; i < 12; i++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StackBuff("char:1307/arcana", 99, true, 50));
        }
        Assertions.assertEquals(12, enemy.getBuffManager().stacksOf("char:1307/arcana"), "precondition");

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();

        Assertions.assertTrue(enemy.getCurrentHp() < enemy.getMaxHp() || enemy.isDeath(), "the dot still landed");
        // Exactly one, not "at most one": this assertion used to say `<= 1`, and that was loose enough to hide a real
        // defect - `SET_STACKS` went through `removeState`, which takes the WHOLE counter off, so twelve layers became
        // ZERO (measured 2026-11-04). "1 layer left" and "no layer left" are different games: with zero, the dot does
        // not come back on the next turn and nothing carries the 「视为风化」 alias.
        Assertions.assertEquals(1, enemy.getBuffManager().stacksOf("char:1307/arcana"),
                "「随后重置为 1 层」 — twelve layers are spent down to one, got "
                        + enemy.getBuffManager().stacksOf("char:1307/arcana"));
    }

    /**
     * Diagnostic for the Eidolon 6 allowance: does the grant rule fire, and does it fire in a SECOND fixture too?
     *
     * <p>The earlier probe printed 1 then 0 for two identically built battles, which is what moved the suspicion away from
     * the comparison operator and onto the rule's reach.
     */
    @Test
    public void theUltimateGrantsOneKeepAtEveryEidolonRank() {
        Assertions.assertEquals(1, allowanceAfterUlt(1), "E1 - the sentence is the ULTIMATE's, so the rank does not matter");
        Assertions.assertEquals(1, allowanceAfterUlt(6), "E6 grants the same one keep, not a different rule");
    }

    private static int allowanceAfterUlt(int eidolon) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL, false, null, null, eidolon);
        // Three enemies, so the 「≥3 层」 branch's adjacent stack lands on the neighbours instead of back on the target (with a
        // single enemy it resolves onto itself and adds a layer, which made the first version of this count read 13).
        Enemy left = BattleFixture.monster();
        Enemy enemy = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(left, enemy, right), BattleFixture.alwaysRoll(0.99));
        battle.startBattle();
        clearArcanaAtStart(battle);
        battle.castImmediate(blackSwan.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                blackSwan, List.of(enemy));
        battle.processRequests();
        return blackSwan.getBuffManager().stacksOf("internal:1307/arcana_keep_allowance");
    }

    /**
     * 终结技: 「【奥迹】每回合开始造成伤害后不会重置层数…在【揭露】持续时间内最多触发 1 次」.
     *
     * <p>The control is a fight WITHOUT the Ultimate: the same twelve layers then reset on the first turn start. That
     * side is what tells "the window keeps them" apart from "the reset never happens at all".
     */
    @Test
    public void theEpiphanyKeepsTheLayersForOneTurnStart() {
        // > 1 rather than exactly 12: the 65% dot-tick rule can add a layer too, and what this test is about is that the RESET did not happen.
        Assertions.assertTrue(layersAfterTurnStarts(true, 1) > 1, "the window keeps the layers instead of resetting them");
        Assertions.assertEquals(1, layersAfterTurnStarts(true, 2),
                "「最多触发 1 次」 — the next turn start resets to exactly one");
        Assertions.assertEquals(1, layersAfterTurnStarts(false, 1),
                "control: without char:1307/epiphany the reset happens on the first turn start");
    }

    /** Layers left after firing {@code turnStarts} turn starts, with or without an Ultimate first. */
    private static int layersAfterTurnStarts(boolean withEpiphany, int turnStarts) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        // Three enemies, so the 「≥3 层」 branch's adjacent stack lands on the neighbours instead of back on the target (with a
        // single enemy it resolves onto itself and adds a layer, which made the first version of this count read 13).
        Enemy left = BattleFixture.monster();
        Enemy enemy = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(left, enemy, right), BattleFixture.alwaysRoll(0.99));
        battle.startBattle();
        clearArcanaAtStart(battle);
        if (withEpiphany) {
            battle.castImmediate(blackSwan.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                    blackSwan, List.of(enemy));
            battle.processRequests();
        }
        for (int i = 0; i < 12; i++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StackBuff("char:1307/arcana", 99, true, 50));
        }
        for (int i = 0; i < turnStarts; i++) {
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                    TriggerEvent.TURN_START, enemy, enemy, 0, 0));
            battle.processRequests();
        }
        return Math.max(0, enemy.getBuffManager().stacksOf("char:1307/arcana"));
    }

    /**
     * 普攻: 「有 65% 的基础概率使目标陷入 1 层【奥迹】」.
     *
     * <p>Two rolls, because one number cannot tell a rule that rolls from a rule that always attaches. The control also
     * pins the {@code from_skill} gate: with the Skill rules ungated they would stack a layer here too, and the failing
     * roll would come back as 1 instead of 0.
     */
    @Test
    public void theBasicAttackRollsForOneLayer() {
        Assertions.assertEquals(1, arcanaAfterBasicAttack(0.0), "the 65% roll succeeds ⇒ one layer");
        Assertions.assertEquals(0, arcanaAfterBasicAttack(0.99), "and it is a ROLL: a failed one applies nothing");
    }

    private static int arcanaAfterBasicAttack(double roll) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), BattleFixture.alwaysRoll(roll));
        battle.startBattle();
        clearArcanaAtStart(battle);
        battle.castImmediate(blackSwan.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON),
                blackSwan, List.of(enemy));
        battle.processRequests();
        return enemy.getBuffManager().stacksOf("char:1307/arcana");
    }

    /**
     * 星魂 6 (强化前): 「当敌方目标受到黑天鹅的**队友**的攻击时，黑天鹅有 65% 的基础概率使目标陷入 1 层【奥迹】」.
     *
     * <p>Three arms, because two of them are the condition: a teammate's attack at E6 lands a layer, the same attack at
     * E5 lands none, and <b>her own</b> attack lands none at E6 either (「队友」 is not 「有人」).
     */
    @Test
    public void eidolonSixAnswersATeammatesAttack() {
        Assertions.assertEquals(1, arcanaAfterTeammateAttack(6, true), "E6 + a teammate's attack ⇒ one layer");
        Assertions.assertEquals(0, arcanaAfterTeammateAttack(5, true), "E5: the rule is not in the table at all");
        Assertions.assertEquals(0, arcanaAfterTeammateAttack(6, false), "her own attack is not 「队友的攻击」");
    }

    /** Layers on the enemy after one attack by {@code byTeammate ? ally : herself}. */
    private static int arcanaAfterTeammateAttack(int eidolon, boolean byTeammate) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(1002, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan, ally), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        clearArcanaAtStart(battle);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.ALLY_ATTACK, byTeammate ? ally : blackSwan, enemy, 1, 0));
        battle.processRequests();
        return enemy.getBuffManager().stacksOf("char:1307/arcana");
    }

    /**
     * 行迹 烛影朕兆: 「使自身造成的伤害提高，提高数值等同于效果命中的 60%，最多使造成的伤害提高 72%」.
     *
     * <p>Two points on the curve: 1.0 effect hit gives 0.6 (the share), 2.0 would give 1.2 but the sentence stops at
     * 0.72. The second number is what tells a capped read from an uncapped one.
     */
    @Test
    public void theTraceTurnsEffectHitIntoDamage() {
        Assertions.assertEquals(0.6, boostAtEffectHit(1.0), 1e-9, "「等同于效果命中的 60%」");
        Assertions.assertEquals(0.72, boostAtEffectHit(2.0), 1e-9, "「最多使造成的伤害提高 72%」 — the ceiling, not 1.2");
    }

    /** Her own all-type damage boost at a given effect hit rate. */
    private static double boostAtEffectHit(double effectHit) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        blackSwan.setAttribute(AttributeType.EFFECT_HIT_RATE, new com.laosun.aluminium.model.DoubleValue(effectHit));
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        clearArcanaAtStart(battle);
        var boost = blackSwan.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST);
        return boost.get() - boost.baseValue();
    }

    /**
     * 星魂 1: 「处于风化、dot:bleed、dot:burn、触电状态下的敌方目标对应的风、物理、火、雷属性抗性分别降低 25%」.
     *
     * <p>Measured on the <b>settled instance</b>, not on the modifier it leaves behind: the same hit lands 25% harder in the
     * element the sentence names and does not move in an element it does not name. The two sides differ only in the eidolon
     * rank - the victim carries the dot state in both - so the reduction is the only thing that can move the ratio.
     *
     * <p>The direction is the attribute's own: {@code RESISTANCE_REDUCTION_*} is a <b>reduction</b>, so a positive value
     * means "the victim's resistance is lower", exactly like the all-type {@code RESISTANCE_REDUCTION}. Measured before the
     * sign was fixed: the same hit settled at 75% (a -0.25 had been read as +25 resistance).
     */
    @Test
    public void eidolonOneLowersTheMatchingResistanceByAQuarter() {
        Assertions.assertEquals(1.25, settledOnDummy(1, DamageElement.WIND) / settledOnDummy(0, DamageElement.WIND), 1e-9,
                "「对应的风属性抗性降低 25%」: the wind instance settles at 125% of the same instance without the reduction");
        Assertions.assertEquals(settledOnDummy(0, DamageElement.ICE), settledOnDummy(1, DamageElement.ICE), 1e-9,
                "「对应的风属性」 - an ice instance reads another constant and does not move");
        Assertions.assertEquals(0, debuffsOnDummy(0), "control: no rule, no negative effect on the victim");
        Assertions.assertEquals(1, debuffsOnDummy(1),
                "the reduction IS a negative effect: a rule counting the victim's debuffs (1006's Eidolon 6 family) sees it");
    }

    /** A victim in the wind state, which is the prerequisite the four reductions share. */
    private record Fight(Battle battle, Enemy victim, Character caster) {
    }

    /**
     * The same fixture at either eidolon rank: the victim carries the dot state in both arms, so the only difference is the
     * rule. {@code alwaysRoll(1.0)} keeps crits out of the comparison.
     */
    private static Fight windShearFight(int eidolon) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL, false, null, null, eidolon);
        Enemy victim = BattleFixture.dummy();
        Battle battle = new Battle(List.of(blackSwan), List.of(victim), BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        clearArcanaAtStart(battle);
        victim.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("dot:wind_shear", 2));
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, victim, victim, 0, 0));
        battle.processRequests();
        return new Fight(battle, victim, blackSwan);
    }

    private static double settledOnDummy(int eidolon, DamageElement element) {
        Fight fight = windShearFight(eidolon);
        return fight.battle().applyDamage(fight.victim(), new com.laosun.aluminium.damage.Damage(
                fight.caster(), fight.victim(), element, com.laosun.aluminium.enums.DamageType.NORMAL, 1000));
    }

    private static int debuffsOnDummy(int eidolon) {
        return windShearFight(eidolon).victim().getBuffManager().debuffCount();
    }

    /**
     * 终结技: the +25% now rides the VICTIM's own state — the modifier is dropped when the state is, instead of running on a
     * parallel two-turn clock that could outlive it or die before it.
     */
    @Test
    public void theEpiphanyBonusEndsWithTheState() {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        clearArcanaAtStart(battle);
        battle.castImmediate(blackSwan.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                blackSwan, List.of(enemy));
        battle.processRequests();
        Assertions.assertTrue(enemy.getBuffManager().hasState("char:1307/epiphany"), "precondition: the state is on the victim");
        Assertions.assertEquals(1, enemy.getBuffManager().allBuffsOf(com.laosun.aluminium.buff.VulnerabilityBuff.class).size(),
                "precondition: the +25% sits on the victim");

        enemy.getBuffManager().removeState("char:1307/epiphany");
        enemy.getBuffManager().beforeMove();

        Assertions.assertEquals(0, enemy.getBuffManager().allBuffsOf(com.laosun.aluminium.buff.VulnerabilityBuff.class).size(),
                "the +25% went with the state");
    }

    /**
     * 星魂 1 carries its REAL condition: the reduction is applied at the turn start of a victim that is in the matching dot state,
     * and the holder gate takes it back off when that state leaves.
     */
    @Test
    public void eidolonOneReductionsFollowTheVictimsState() {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL, false, null, null, 1);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        clearArcanaAtStart(battle);
        var wind = com.laosun.aluminium.enums.AttributeType.RESISTANCE_REDUCTION_WIND;

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(0.0, enemy.getAttribute(wind).get(), 1e-9,
                "「处于风化…的敌方目标」 — no state, no reduction");

        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("dot:wind_shear", 2));
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(0.25, enemy.getAttribute(wind).get(), 1e-9,
                "with the state it applies, stored positive: the attribute IS the reduction");

        enemy.getBuffManager().removeState("dot:wind_shear");
        enemy.getBuffManager().beforeMove();
        Assertions.assertEquals(0.0, enemy.getAttribute(wind).get(), 1e-9, "and the gate takes it off again");
    }

    /**
     * 「处于【奥迹】状态时，也会被视为陷入了风化状态」 (the 【奥迹】 keyword block): the alias is what makes a rule asking about
     * dot:wind_shear see an enemy that only has Arcana.
     *
     * <p>Measured through 星魂 1, whose four reductions are gated on the victim's own state - the only place in this kit
     * where "does it count as dot:wind_shear" has a number attached. The control is the same fixture without the Skill, so the
     * two numbers differ only by whether Arcana was applied.
     */
    @Test
    public void arcanaCountsAsWindShear() {
        Assertions.assertEquals(0.0, windReductionAfterTurnStart(false), 1e-9,
                "control: no Arcana, so nothing is 视为风化 and no reduction lands");
        Assertions.assertEquals(0.25, windReductionAfterTurnStart(true), 1e-9,
                "「被视为陷入了风化状态」 - the Arcana layers alone answer for dot:wind_shear");
    }

    /** The wind reduction on a victim after one of its turn starts, with or without Arcana from the Skill. */
    private static double windReductionAfterTurnStart(boolean withArcana) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL, false, null, null, 1);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        clearArcanaAtStart(battle);
        if (withArcana) {
            // Through the Skill's own rule: that is where the alias is declared, so applying the stack by hand would
            // test the alias's plumbing only if the test remembered to stamp it - which is exactly what is under test.
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                    TriggerEvent.SKILL_CAST, blackSwan, enemy, 0, 0));
            battle.processRequests();
            Assertions.assertTrue(enemy.getBuffManager().stacksOf("char:1307/arcana") >= 1, "precondition: the Skill applies Arcana");
        }
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();
        return enemy.getAttribute(com.laosun.aluminium.enums.AttributeType.RESISTANCE_REDUCTION_WIND).get();
    }

    /**
     * 终结技: 「当敌方目标处于【奥迹】状态时，也会被视为同时陷入了风化、dot:bleed、dot:burn、触电状态」.
     *
     * <p>Two numbers per side, and the control is the one that matters: 揭露 on its own must <b>not</b> grant the three
     * extra names (the sentence requires Arcana), so the same fixture without the Skill keeps all four at zero.
     */
    @Test
    public void epiphanyMakesOnlyTheArcanaTargetsCount() {
        double[] epiphanyOnly = resistancesAfterEpiphany(false);
        Assertions.assertArrayEquals(new double[]{0, 0, 0, 0}, epiphanyOnly, 1e-9,
                "control: char:1307/epiphany without char:1307/arcana is not 「处于【char:1307/arcana】状态」, so none of the four names applies");

        double[] both = resistancesAfterEpiphany(true);
        for (int i = 0; i < both.length; i++) {
            Assertions.assertEquals(0.25, both[i], 1e-9,
                    "「会被视为同时陷入了风化、dot:bleed、dot:burn、dot:shock」 - every one of the four, index " + i);
        }
    }

    /** The four reductions (风/物理/火/雷) on a victim after a turn start, with or without Arcana. */
    private static double[] resistancesAfterEpiphany(boolean withArcana) {
        Character blackSwan = CharacterFactory.create(BLACK_SWAN, LEVEL, false, null, null, 1);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(blackSwan), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        clearArcanaAtStart(battle);
        battle.castImmediate(blackSwan.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                blackSwan, List.of(enemy));
        battle.processRequests();
        Assertions.assertTrue(enemy.getBuffManager().hasState("char:1307/epiphany"), "precondition: the Ultimate marks the enemy");
        if (withArcana) {
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                    TriggerEvent.SKILL_CAST, blackSwan, enemy, 0, 0));
            battle.processRequests();
            Assertions.assertTrue(enemy.getBuffManager().stacksOf("char:1307/arcana") >= 1, "precondition: the Skill applies Arcana");
        }
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, enemy, enemy, 0, 0));
        battle.processRequests();
        return new double[]{
                enemy.getAttribute(com.laosun.aluminium.enums.AttributeType.RESISTANCE_REDUCTION_WIND).get(),
                enemy.getAttribute(com.laosun.aluminium.enums.AttributeType.RESISTANCE_REDUCTION_PHYSICAL).get(),
                enemy.getAttribute(com.laosun.aluminium.enums.AttributeType.RESISTANCE_REDUCTION_FIRE).get(),
                enemy.getAttribute(com.laosun.aluminium.enums.AttributeType.RESISTANCE_REDUCTION_THUNDER).get()};
    }
}
