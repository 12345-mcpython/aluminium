package com.laosun.aluminium.test.engine;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * `once_per_attack` -- the firing limit scoped to ONE attack.
 *
 * <p>Readers: relic set 115's 4-piece, cone 23008 ("每次攻击最多通过该方式恢复 3 次能量") and cone 21031
 * ("该效果每次攻击只可触发 1 次"). The point of the field is that an attack can settle MANY instances, so a
 * per-turn count cannot express it -- and two attacks in one turn must both be allowed.
 */
public class OncePerAttackLimitTest {
    private static final int OWNER = 1205;
    private static final int LEVEL = 80;
    // Note: Kept as fields: Battle exposes no "give me my party" accessor (measured), and every reading here needs
    // the same two units.
    private Character owner;
    private Enemy enemy;

    private Battle battleWith(TriggerSpec rule) {
        owner = CharacterFactory.create(OWNER, LEVEL);
        owner.setTriggerTable(new TriggerTable(OWNER, List.of(rule)));
        enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(owner), List.of(enemy), BattleFixture.seeded());
        return battle;
    }

    private int fire(Battle battle) {
        return battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.DEALING_DAMAGE, owner, enemy, 0, 0));
    }

    private void endAttack(Battle battle) {
        battle.fireAfterAttack(owner, enemy, List.of(enemy), 1000);
    }

    @Test
    public void oneFiringPerAttackAndTheNextAttackFiresAgain() {
        TriggerSpec rule = TriggerSpecs.rule("DEALING_DAMAGE", null, TriggerSpecs.gainEnergy(1));
        TriggerSpecs.set(rule, "oncePerAttack", true);
        Battle battle = battleWith(rule);
        int first = fire(battle);
        int second = fire(battle);
        endAttack(battle);
        int third = fire(battle);
        System.out.println("[limit] once_per_attack: first=" + first + " second(same attack)=" + second
                + " third(next attack, same turn)=" + third);
        Assertions.assertEquals(1, first, "the attack's first instance fires");
        Assertions.assertEquals(0, second, "a later instance of the SAME attack does not");
        Assertions.assertEquals(1, third, "the next attack fires again -- still the same turn");
    }

    @Test
    public void withoutTheFieldEveryInstanceFires() {
        TriggerSpec rule = TriggerSpecs.rule("DEALING_DAMAGE", null, TriggerSpecs.gainEnergy(1));
        Battle battle = battleWith(rule);
        int first = fire(battle);
        int second = fire(battle);
        endAttack(battle);
        int third = fire(battle);
        System.out.println("[limit] no limit: " + first + " / " + second + " / " + third);
        Assertions.assertEquals(1, first, "no limit: every instance is its own firing");
        Assertions.assertEquals(1, second, "no limit: the second instance too");
        Assertions.assertEquals(1, third, "no limit: and after the attack boundary");
    }

    @Test
    public void perAttackThreeLetsExactlyThreeFiringsThrough() {
        TriggerSpec rule = TriggerSpecs.rule("DEALING_DAMAGE", null, TriggerSpecs.gainEnergy(1));
        TriggerSpecs.set(rule, "perAttack", 3);
        Battle battle = battleWith(rule);
        int total = 0;
        for (int i = 0; i < 6; i++) {
            total += fire(battle);
        }
        System.out.println("[limit] per_attack=3, six instances in ONE attack: fired=" + total);
        Assertions.assertEquals(3, total, "three firings per attack, then the cap holds");
        endAttack(battle);
        int after = 0;
        for (int i = 0; i < 6; i++) {
            after += fire(battle);
        }
        System.out.println("[limit] per_attack=3, six instances in the NEXT attack: fired=" + after);
        Assertions.assertEquals(3, after, "the counter is per attack, so the next attack gets three more");
    }

    /* perAttackThree is named so the reason this file exists stays visible when it fails. */
    /**
     * The contrast that proves the field is not `per_turn`: two attacks in ONE turn.
     */
    @Test
    public void perTurnIsNotTheSameThing() {
        TriggerSpec rule = TriggerSpecs.rule("DEALING_DAMAGE", null, TriggerSpecs.gainEnergy(1));
        TriggerSpecs.set(rule, "perTurn", 1);
        Battle battle = battleWith(rule);
        int first = fire(battle);
        endAttack(battle);
        int second = fire(battle);
        System.out.println("[limit] per_turn=1: first=" + first + " secondAttackSameTurn=" + second);
        Assertions.assertEquals(1, first, "per_turn lets the first firing through");
        Assertions.assertEquals(0, second,
                "but a SECOND attack in the same turn is blocked -- which once_per_attack allows");
    }

    /**
     * Opening a cast is a new per-attack window before CAST_SETUP. Previously the sequence only moved when the prior
     * attack finished, so its after-attack events and the next action's pre-cast HP payment shared one number: a
     * {@code per_attack: 1} talent recorded by the former wrongly rejected the latter.
     */
    @Test
    public void openingACastStartsANewAttackWindowBeforePreCastEvents() {
        TriggerSpec rule = TriggerSpecs.rule("HP_CONSUMED", null, TriggerSpecs.gainEnergy(1));
        TriggerSpecs.set(rule, "oncePerAttack", true);
        Battle battle = battleWith(rule);
        int first = battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.HP_CONSUMED, owner, owner, 0, 5));
        Assertions.assertEquals(1, first, "the first HP payment fires");
        int same = battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.HP_CONSUMED, owner, owner, 0, 5));
        Assertions.assertEquals(0, same, "a second HP payment in the same window is capped");

        endAttack(battle);
        int afterAttack = battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.HP_CONSUMED, owner, owner, 0, 5));
        Assertions.assertEquals(1, afterAttack, "after-attack events get the fresh window opened by fireAfterAttack");
        int stillAfterAttack = battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.HP_CONSUMED, owner, owner, 0, 5));
        Assertions.assertEquals(0, stillAfterAttack, "more after-attack payments remain capped in that window");

        Battle.PendingCast cast = battle.beginCast(null, owner);
        try {
            int beforeSetup = battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                    TriggerEvent.HP_CONSUMED, owner, owner, 0, 5));
            Assertions.assertEquals(1, beforeSetup,
                    "the next cast's pre-hit payment belongs to a new window, not the previous cast's after-attack one");
        } finally {
            battle.endCast(cast);
        }
    }
}
