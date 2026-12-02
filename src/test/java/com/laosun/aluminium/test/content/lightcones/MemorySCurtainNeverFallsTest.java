package com.laosun.aluminium.test.content.lightcones;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Light cone 24005: after the wearer casts a Skill, the WHOLE party deals 8% more damage for 3 turns.
 *
 * <p>The ally is the attributable reading: the wearer is 1205 (whose own kit moves too), and the sentence says all of us (我方全体).
 */
public class MemorySCurtainNeverFallsTest {
    private static final int CONE = 24005;
    private static final int WEARER = 1205;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final double BOOST = 0.08;

    private Character wearer;
    private Character ally;
    private Enemy enemy;

    private Battle battle(boolean withCone) {
        wearer = withCone
                ? CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(CONE, LEVEL, false, 1))
                : CharacterFactory.create(WEARER, LEVEL);
        ally = CharacterFactory.create(ALLY, LEVEL);
        enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(wearer, ally), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        return battle;
    }

    /**
     * The ALLY's boost - the attributable reading.
     *
     * <p>⚠ Not the party sum: the wearer's OWN kit also moves its panel now (1205's Skill enters 【地狱变】, which grants
     * him +40% damage), so a sum cannot isolate the cone's 8%. The ally is the unit only this cone's rule touches.
     */
    private double allyBoost() {
        return ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
    }

    @Test
    public void aSkillLiftsTheWholeParty() {
        Battle battle = battle(true);
        double before = allyBoost();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, wearer, enemy, 0, 0));
        double after = allyBoost();
        System.out.println("[24005] party damage boost before=" + before + " after a Skill=" + after);
        Assertions.assertEquals(BOOST, after - before, 1e-9, "8% each for the wearer and the ally");
    }

    @Test
    public void somebodyElsesSkillDoesNotCount() {
        Battle battle = battle(true);
        double before = allyBoost();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, ally, enemy, 0, 0));
        System.out.println("[24005] after the ALLY's Skill: +" + (allyBoost() - before));
        Assertions.assertEquals(0.0, allyBoost() - before, 1e-9, "the wearer's own cast (false case)");
    }

    @Test
    public void theSpecPinsTheShareTheTurnsAndTheTargets() {
        Battle battle = battle(true);
        int pinned = 0;
        for (var rule : wearer.getTriggerTable().matching(TriggerEvent.SKILL_CAST,
                new TriggerTable.TriggerContext(wearer, wearer, enemy, 0, 0, null, battle, null))) {
            if (!rule.id().startsWith("cone24005_")) {
                continue;
            }
            for (var effect : rule.effects()) {
                pinned++;
                System.out.println("[24005] spec attribute=" + effect.getAttribute() + " percent=" + effect.getPercent()
                        + " turns=" + effect.getTurns() + " target=" + effect.getTarget());
                Assertions.assertEquals("ALL_DAMAGE_TYPE_BOOST", effect.getAttribute(), "damage, not speed");
                Assertions.assertEquals(0.08, effect.getPercent(), 1e-9, "8% at rank 1");
                Assertions.assertEquals(3, effect.getTurns(), "for 3 turns");
                Assertions.assertEquals("all_allies", effect.getTarget(), "the whole party");
            }
        }
        Assertions.assertEquals(1, pinned, "one rule from this cone");
    }

    @Test
    public void withoutTheConeNothingMoves() {
        Battle battle = battle(false);
        double before = allyBoost();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, wearer, enemy, 0, 0));
        System.out.println("[24005] without the cone: +" + (allyBoost() - before));
        Assertions.assertEquals(0.0, allyBoost() - before, 1e-9, "no cone, no boost (false case)");
    }
}
