package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Two `on_any` readers: 21004 (break effect, plus energy after any attack, once per turn) and 20012 (energy after an attack or after being hit, once per turn).
 *
 * <p>Each claim is asserted on its own fixture, so a mutation can only satisfy the test by matching the content: the FIRST event of a turn must grant (which
 * fails if `on_any` is missing), a SECOND event in the same turn must grant nothing (which fails if `per_turn` is missing), and the size of the gain is pinned
 * to the rank's own number.
 *
 * <p>⚠ <b>What changed on 2026-10-19 (the cone audit).</b> 20012 used to be one unconditional rule, which got the 「受到攻击」 half
 * but ALSO paid for a TEAMMATE's basic attack / skill / ultimate (every event is fired at every ally's table). It now carries
 * `actor == self`, so that half is gone and registered: the two halves need `actor == self` and `target == self`, conditions are
 * ANDed, and splitting the rule would double its `per_turn: 1` limit.
 */
public class ConeAttackEnergyTest {
    private static final int WEARER = 1001;
    private static final int LEVEL = 80;

    @Test
    public void cone21004GivesTheRankShareOfBreakEffect() {
        // The share is the cone PROPERTY, applied when the weapon is assembled - not at battle start. A rule repeating it
        // read DOUBLE; it is gone, and this judge compares against a bare wearer instead of a battle-start delta.
        Character withCone = CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(21004, LEVEL, false, 1));
        Character bare = CharacterFactory.create(WEARER, LEVEL);
        Assertions.assertEquals(0.28, withCone.getAttribute(AttributeType.BREAKING_EFFECT).get()
                - bare.getAttribute(AttributeType.BREAKING_EFFECT).get(), 1e-6, "break effect from the property");
    }

    @Test
    public void cone21004GrantsEnergyOncePerTurnAcrossEvents() {
        Assertions.assertEquals(4.0, firstEventGain(21004, TriggerEvent.SKILL_CAST), 1e-6,
                "a skill as the FIRST event of the turn must grant -- this is the on_any path");
        Assertions.assertEquals(0.0, secondEventGain(21004), 1e-6,
                "and a second event in the same turn must grant nothing");
    }

    @Test
    public void cone20012GrantsEnergyOncePerTurnAcrossEvents() {
        Assertions.assertEquals(4.0, firstEventGain(20012, TriggerEvent.BASIC_ATTACK), 1e-6, "after a basic attack");
        Assertions.assertEquals(4.0, firstEventGain(20012, TriggerEvent.SKILL_CAST), 1e-6, "after a skill, via on_any");
        // ⚠ The 「受到攻击」 half is NOT asserted here any more: the rule now says `actor == self` (without it, a teammate's
        // every attack paid the wearer), and `TAKING_HIT` carries the ATTACKER as `actor`, so that half cannot be expressed in
        // the same rule. Registered in §4.3; the new `LightConeAuditBatchThreeTest` carries the witness for what being hit pays. 
        Assertions.assertEquals(0.0, secondEventGain(20012), 1e-6, "and only once per turn");
    }

    private static Character wearer(int cone) {
        return CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(cone, LEVEL, false, 1));
    }

    private static Battle turnBattle(Character unit, Enemy enemy) {
        Battle battle = new Battle(List.of(unit), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        battle.setCurrentMove(new Signal(unit));
        battle.beforeMove();
        return battle;
    }

    private static double firstEventGain(int cone, TriggerEvent event) {
        Character unit = wearer(cone);
        Enemy enemy = BattleFixture.monster();
        Battle battle = turnBattle(unit, enemy);
        double before = unit.getCurrentEnergy();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(event, unit, enemy, 0, 0));
        return unit.getCurrentEnergy() - before;
    }

    private static double secondEventGain(int cone) {
        Character unit = wearer(cone);
        Enemy enemy = BattleFixture.monster();
        Battle battle = turnBattle(unit, enemy);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.BASIC_ATTACK, unit, enemy, 0, 0));
        double afterFirst = unit.getCurrentEnergy();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, unit, enemy, 0, 0));
        return unit.getCurrentEnergy() - afterFirst;
    }
}
