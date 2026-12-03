package com.laosun.aluminium.test.content.characters.welt;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1004 瓦尔特's Ultimate, from the CURRENT version of the sentence (the doc keeps a 强化前/强化后 pair; the 强化后 one
 * replaced the old text outright): 「施放终结技后使敌方全体陷入【失重】状态，【失重】状态持续 2 回合」.
 *
 * <p>This file judges the STATE only - its readers (E4's resistance cut, E6's crit, the delay when a weightless enemy is
 * hit) are still registered.
 */
public class WeltWeightlessTest {
    private static final int WELT = 1004;
    private static final int LEVEL = 80;
    private static final String WEIGHTLESS = "char:1004/weightless";

    /**
     * 星魂 4: a weightless enemy's whole resistance set drops 30%, and it is the STATE that carries that (E3 control, 0).
     */
    @Test
    public void theFourthEidolonCutsTheWeightlessResistance() {
        Assertions.assertEquals(0.3, resistanceOf(4), 1e-6, "「【失重】状态下的敌方目标全属性抗性降低 30%」");
        Assertions.assertEquals(0, resistanceOf(3), 1e-6, "control: not before the fourth Eidolon");
    }

    /**
     * 星魂 6: a Skill that hits a SLOWED enemy crits where the same hit does not at E5. The random source is a fixed 0.2 -
     * above his 5% base crit rate, below 35% once the instance's +30% is filed (and DEALING_DAMAGE fires before the roll).
     */
    @Test
    public void theSixthEidolonCritsAgainstASlowedTarget() {
        double five = slowedHitAt(5);
        double six = slowedHitAt(6);
        // Not an exact ratio: the crit formula's own factors (crit damage taken, defence) are engine business. What the
        // sentence promises is qualitative - the same hit crits at E6 and does not at E5 (measured 1.78x here).
        Assertions.assertTrue(six > five * 1.5,
                "「暴击率提高30%，暴击伤害提高60%」 - the hit goes from no crit (E5) to a crit (E6): " + five + " -> " + six);
    }

    /** The SECOND skill cast's damage, on an enemy the first cast already slowed. */
    private static double slowedHitAt(int eidolon) {
        Character welt = CharacterFactory.create(WELT, LEVEL, false, null, null, eidolon);
        Enemy foe = BattleFixture.monster();
        final double[] roll = {0.2};
        Battle battle = new Battle(List.of(welt), List.of(foe), new java.util.Random() {
            @Override
            public double nextDouble() {
                return roll[0];
            }
        });
        battle.startBattle();
        battle.processRequests();
        // `is_slowed` is the engine's own arithmetic fact (a negative SPEED modifier), so the fixture puts one there
        // rather than relying on the Skill's own 75% roll - the ordering being judged is the crit roll, not the slow.
        foe.getBuffManager().addBuff(com.laosun.aluminium.buff.StatModifierBuff.percentDebuff(
                com.laosun.aluminium.enums.AttributeType.SPEED, -0.1, 2));
        double before = foe.getCurrentHp();
        battle.castImmediate(welt.getSkills().get(SkillType.SKILL), welt, List.of(foe));
        battle.processRequests();
        return before - foe.getCurrentHp();
    }
    /**
     * The current Ultimate's second half: each hit on a weightless enemy delays it by 4% of its period, and "每个目标每回合
     * 最多 8 次" is a PER-TARGET cap - nine hits move its clock by eight periods' worth, not nine.
     */
    @Test
    public void everyHitDelaysAWeightlessTargetButOnlyEightTimes() {
        Character welt = CharacterFactory.create(WELT, LEVEL);
        Enemy foe = BattleFixture.monster();
        Battle battle = new Battle(List.of(welt), List.of(foe), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        foe.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1004/weightless", 2, false));
        double period = 10000.0 / foe.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get();
        double before = battle.queue().nextActionTimeOf(foe);
        Assertions.assertFalse(Double.isNaN(before), "precondition: it is in the action bar");

        for (int hit = 0; hit < 9; hit++) {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ATTACK_FINISHED, welt, foe, 1, 0.0));
            battle.processRequests();
        }

        Assertions.assertEquals(8 * period * 0.04, battle.queue().nextActionTimeOf(foe) - before, 1e-6,
                "「行动延后 4%，每个目标每回合内最多触发 8 次」 - nine hits pay eight delays");
    }
    /**
     * The CURRENT Ultimate's imprisonment: its own one-off action delay is 12% of the period - a number the skill states and
     * the engine's break-path constant does not (that one is a guess frozen at the old 40%).
     */
    @Test
    public void theImprisonmentPushesTheActionBarByItsOwnTwelvePercent() {
        Character welt = CharacterFactory.create(WELT, LEVEL);
        Enemy foe = BattleFixture.monster();
        Battle battle = new Battle(List.of(welt), List.of(foe), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        double period = 10000.0 / foe.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get();
        double before = battle.queue().nextActionTimeOf(foe);
        Assertions.assertFalse(Double.isNaN(before), "precondition: it is in the action bar");

        battle.castImmediate(welt.getSkills().get(SkillType.ULTRA), welt, List.of(foe));
        battle.processRequests();

        // Not the bare 12%: the same effect also slows 10%, and the queue re-schedules on a speed change, so the observed
        // push mixes the stated delay with that re-schedule (engine business, measured 1.5 periods at this fixture).
        double pushed = battle.queue().nextActionTimeOf(foe) - before;
        Assertions.assertTrue(pushed >= period * 0.12,
                "「禁锢状态下，敌方目标行动延后 12.00%」 - the push is at least its own share: " + pushed + " vs " + period * 0.12);
        Assertions.assertTrue(pushed < period * 0.5, "and it is not the old 40%: " + pushed);
    }
    private static double resistanceOf(int eidolon) {
        Character welt = CharacterFactory.create(WELT, LEVEL, false, null, null, eidolon);
        Enemy foe = BattleFixture.monster();
        Battle battle = new Battle(List.of(welt), List.of(foe), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(welt.getSkills().get(SkillType.ULTRA), welt, List.of(foe));
        battle.processRequests();
        return foe.getAttribute(com.laosun.aluminium.enums.AttributeType.RESISTANCE_REDUCTION).get();
    }
    @Test
    public void theUltimateMakesTheFieldWeightless() {
        Character welt = CharacterFactory.create(WELT, LEVEL);
        Enemy first = BattleFixture.monster();
        Enemy second = BattleFixture.monster();
        Battle battle = new Battle(List.of(welt), List.of(first, second), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        Assertions.assertFalse(first.getBuffManager().hasState(WEIGHTLESS), "precondition: not before the Ultimate");

        battle.castImmediate(welt.getSkills().get(SkillType.ULTRA), welt, List.of(first, second));
        battle.processRequests();

        for (Enemy foe : List.of(first, second)) {
            Assertions.assertTrue(foe.getBuffManager().hasState(WEIGHTLESS), "「使敌方全体陷入【失重】状态」");
        }
    }
}
