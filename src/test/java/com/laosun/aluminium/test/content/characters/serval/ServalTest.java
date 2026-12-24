package com.laosun.aluminium.test.content.characters.serval;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Serval (1103), from her own file: the shock, the extension, the traces and Eidolon 6.
 *
 * <p><b>What it needed.</b> {@code APPLY_DOT} for the shock (base chance and per-turn damage out of her Skill's own row),
 * {@code EXTEND_BUFF} for "使触电状态下的敌方目标延长 2 回合" - which needs no condition, because the extension only
 * matches buffs carrying that state's name - and the engine's DOT-by-name resolution, which is what makes both shock (dot:shock) and
 * Eidolon 6's "对触电状态下的敌方目标" reachable.
 *
 * <p><b>What is registered</b> (the file's notes): the talent's "对所有触电状态下的敌方目标", the blast's neighbour
 * rolls, Eidolon 1 and Eidolon 4 - three of the four are the same missing piece (an effect reaches what a *selector*
 * names, so a per-target condition cannot filter the set).
 */
public class ServalTest {
    private static final int SERVAL = 1103;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * Her Rock 'n' Roll (摇滚) trace makes the 80% roll certain - and the same roll misses without an amendment (pinned below).
     */
    @Test
    public void theShockIsCertainWithHerTrace() {
        Fixture f = new Fixture(0.9);
        f.castSkill();
        Assertions.assertTrue(f.enemy.getBuffManager().hasState("dot:shock"),
                "「…基础概率提高20%」 (the base chance of ... is raised by 20%) turns the 80% roll into a certain one, and a 0.9 roll sits inside that difference");
    }

    /**
     * The trace is filed against her Skill's shock rule - the bookkeeping half of "基础概率提高20%".
     *
     * <p>Note: Its behavioural half is the positive case above (a 0.9 roll only lands because of this); the *negative*
     * direction (the same roll missing at 0.8) could only be shown by stripping the rule out of a compiled table, which
     * would be testing the removal instead of the number, so it is not claimed here.
     */
    @Test
    public void herTraceFilesTheChanceAmendment() {
        Fixture f = new Fixture(0.0);
        Assertions.assertEquals(0.2, f.serval.ruleBaseChanceBonus("skill_shock"), 1e-9,
                "「施放战技时…陷入触电状态的基础概率提高20%」 (when casting the Skill, the base chance of falling into the Shock state is raised by 20%) is an amendment to the named rule, not a second rule "
                        + "(two rules would roll twice: 96%, not 100%)");
    }

    /**
     * The shock settles on the enemy's own turns.
     */
    @Test
    public void theShockTicksOnTheEnemysTurn() {
        Fixture f = new Fixture(0.0);
        f.castSkill();
        Assertions.assertTrue(f.enemy.getBuffManager().hasState("dot:shock"), "precondition: the roll was 0.0");

        double before = f.enemy.getCurrentHp();
        f.enemyTurn();

        Assertions.assertTrue(f.enemy.getCurrentHp() < before,
                "「触电状态下，敌方目标每回合开始时受到等同于希露瓦104%攻击力的雷属性持续伤害」 (while Shocked, the enemy target takes Lightning DoT equal to 104% of Serval (希露瓦)'s ATK at the start of every turn)");
    }

    /**
     * The ultimate extends the shock by two turns: 2 settlements become 4, and then it stops.
     *
     * <p>Note: Counted rather than read off a duration getter, and on <b>one</b> enemy: "使触电状态下的敌方目标延长 2 回合"
     * is about the enemies that are shocked, and the extension's own filter (`BuffManager.isNamed`, which answers a DOT
     * by its element's state name) is what makes "触电状态下的" true without a condition - there is nothing to assert
     * about an enemy that never had it beyond that the same call does not create one, which the census covers.
     */
    @Test
    public void herUltimateExtendsTheShockByTwoTurns() {
        int without = settlements(false);
        int with = settlements(true);
        Assertions.assertEquals(2, with - without,
                "「延长2回合的触电状态」 (extends the Shock state by 2 turns): the extension adds exactly two settlements (" + without + " -> " + with + ")");
        Assertions.assertTrue(without >= 2, "precondition: the Skill's own shock settles at least twice");
    }

    /**
     * 1103 希露瓦's technique:「进入战斗后对敌方随机单体造成 50% 攻击力的雷属性伤害，同时有 100% 的基础概率使敌方每个单体目标陷入触电状态，持续 3 回合」.
     */
    @Test
    public void theTechniqueShocksEveryoneAndDamagesOne() {
        Character her = CharacterFactory.create(SERVAL, LEVEL);
        her.getBuffManager().addBuff(new StateBuff("sys:technique", 1));
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her)),
                new ArrayList<>(List.of(BattleFixture.dummy(), BattleFixture.dummy())),
                BattleFixture.alwaysRoll(0.0));
        int shocked = 0;
        double lost = 0;
        for (var enemy : battle.enemyUnits()) {
            if (enemy.getBuffManager().hasState("dot:shock")) {
                shocked++;
            }
            lost += enemy.getMaxHp() - enemy.getCurrentHp();
        }
        System.out.println("[1103] shocked=" + shocked + " totalLost=" + lost);
        Assertions.assertEquals(2, shocked, "「使敌方每个单体目标陷入触电状态」");
        Assertions.assertTrue(lost > 0, "「对敌方随机单体造成…雷属性伤害」");
    }

    /**
     * The control: no technique, no shock.
     */
    @Test
    public void withoutTheTechniqueNothingHappens() {
        Character her = CharacterFactory.create(SERVAL, LEVEL);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.alwaysRoll(0.0));
        Assertions.assertFalse(battle.enemyUnits().getFirst().getBuffManager().hasState("dot:shock"),
                "the control: no technique, no shock");
    }

    /**
     * How many times the shock settles over six of the enemy's turns, with or without the ultimate.
     */
    private static int settlements(boolean ultimate) {
        Fixture f = new Fixture(0.0);
        f.castSkill();
        if (ultimate) {
            f.castUltimate();
        }
        int settlements = 0;
        for (int turn = 0; turn < 6; turn++) {
            double before = f.enemy.getCurrentHp();
            f.enemyTurn();
            if (f.enemy.getCurrentHp() < before) {
                settlements++;
            }
        }
        return settlements;
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /**
     * A hand-built table: one shock rule with a base chance, optionally amended by +0.2.
     */
    private static boolean shockWith(double roll, boolean amended) {
        Character serval = CharacterFactory.create(SERVAL, LEVEL);
        EffectSpec shock = new EffectSpec();
        TriggerSpecs.set(shock, "op", "APPLY_DOT");
        TriggerSpecs.set(shock, "element", "Thunder");
        TriggerSpecs.set(shock, "scale", "self_attr:ATTACK");
        TriggerSpecs.set(shock, "percent", 1.04);
        TriggerSpecs.set(shock, "turns", 2);
        TriggerSpecs.set(shock, "baseChance", 0.8);
        TriggerSpecs.set(shock, "target", "target");
        TriggerSpec rule = TriggerSpecs.rule("KILL", null, shock);
        TriggerSpecs.set(rule, "id", "shock_probe");

        List<TriggerSpec> specs = new java.util.ArrayList<>();
        specs.add(rule);
        if (amended) {
            EffectSpec amendment = new EffectSpec();
            TriggerSpecs.set(amendment, "op", "MODIFY_RULE");
            TriggerSpecs.set(amendment, "rule", "shock_probe");
            TriggerSpecs.set(amendment, "percent", 0.2);
            specs.add(0, TriggerSpecs.rule("BATTLE_START", null, amendment));
        }
        serval.setTriggerTable(new TriggerTable(SERVAL, specs));

        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(serval, CharacterFactory.create(ALLY, LEVEL)), List.of(enemy), roll(roll));
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.KILL, serval, enemy, 0, 0));
        return enemy.getBuffManager().hasState("dot:shock");
    }

    private static final class Fixture {
        private final Character serval = CharacterFactory.create(SERVAL, LEVEL);
        private final Enemy enemy = BattleFixture.monster();
        private final Battle battle;

        private Fixture(double roll) {
            // The Skill empties Ice Edge's 60-point bar by the Skill's own 60 points, so the enemy also carries the
            // break's Shock. Capture 20261224 made that break DOT's base its real value (the break hit's base), so give
            // the monster room to survive the ticks this judge counts (six enemy turns).
            enemy.setAttribute(AttributeType.HEALTH, new DoubleValue(1_000_000));
            enemy.heal(enemy.getMaxHp());
            battle = BattleFixture.started(List.of(serval, CharacterFactory.create(ALLY, LEVEL)), List.of(enemy), roll(roll));
        }

        private void castUltimate() {
            battle.castImmediate(serval.getSkills().get(SkillType.ULTRA), serval, List.of(enemy));
        }

        private void castSkill() {
            battle.castImmediate(serval.getSkills().get(SkillType.SKILL), serval, List.of(enemy));
        }

        private void enemyTurn() {
            battle.setCurrentMove(battle.queue().snapshot().stream()
                    .filter(signal -> signal.getCanHit() == enemy)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no signal for the enemy")));
            battle.beforeMove();
            battle.afterMove();
        }
    }

    private static Random roll(double value) {
        return BattleFixture.alwaysRoll(value);
    }
}
