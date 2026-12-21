package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code on_any}: a rule that listens to several events fires <b>once per event it listens to</b>, and only on the
 * events it names.
 *
 * <p><b>What was measured.</b> The table used to copy the whole primary bucket into each extra event, so every
 * earlier rule of the same primary event fired again on the extra event - once per {@code on_any} rule in the file.
 * Two rules on {@code TURN_START} + {@code on_any: [DEATH]} each fired twice on one DEATH (1321's Eidolon 6 landed its
 * +150% Break Effect twice), and a rule that named a different extra event inherited its neighbours'.
 */
public class OnAnyFiresOncePerEventTest {
    private static final int OWNER = 1001;

    /**
     * Two rules on the same primary event, both also listening to DEATH, plus one that listens to TURN_START only.
     */
    @Test
    public void eachRuleFiresOnceOnEveryEventItNames() {
        Character owner = owner(List.of(listening(List.of("DEATH"), 1), listening(List.of("DEATH"), 2),
                listening(null, 4)));
        Battle battle = BattleFixture.started(List.of(owner), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        double atStart = owner.getCurrentEnergy();

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.DEATH, owner, enemyOf(battle), 0, 0));
        battle.processRequests();
        double afterDeath = owner.getCurrentEnergy();
        System.out.println("[on_any] DEATH " + atStart + " -> " + afterDeath);
        Assertions.assertEquals(3.0, afterDeath - atStart, 1e-9,
                "one DEATH fires each of the two listeners exactly once, and the TURN_START-only rule not at all");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, owner, owner, 0, 0));
        battle.processRequests();
        double afterTurn = owner.getCurrentEnergy();
        System.out.println("[on_any] TURN_START " + afterDeath + " -> " + afterTurn);
        Assertions.assertEquals(7.0, afterTurn - afterDeath, 1e-9,
                "the primary event still fires all three, once each");
    }

    /**
     * A rule must not inherit another rule's extra event: both share the primary event, and each names its own.
     */
    @Test
    public void aRuleDoesNotInheritAnotherRulesExtraEvent() {
        Character owner = owner(List.of(listening(List.of("DEATH"), 1), listening(List.of("KILL"), 2)));
        Battle battle = BattleFixture.started(List.of(owner), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        double atStart = owner.getCurrentEnergy();

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.DEATH, owner, enemyOf(battle), 0, 0));
        battle.processRequests();
        double afterDeath = owner.getCurrentEnergy();
        System.out.println("[on_any] only-DEATH " + atStart + " -> " + afterDeath);
        Assertions.assertEquals(1.0, afterDeath - atStart, 1e-9,
                "DEATH fires only the rule that named it");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.KILL, owner, enemyOf(battle), 0, 0));
        battle.processRequests();
        double afterKill = owner.getCurrentEnergy();
        System.out.println("[on_any] only-KILL " + afterDeath + " -> " + afterKill);
        Assertions.assertEquals(2.0, afterKill - afterDeath, 1e-9,
                "KILL fires only the rule that named it");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, owner, owner, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(3.0, owner.getCurrentEnergy() - afterKill, 1e-9,
                "and the primary event fires both");
    }

    /**
     * The load-time refusal that keeps a rule from listing its own primary event twice is untouched: that one really
     * would double-fire in a single trigger.
     */
    @Test
    public void repeatingThePrimaryEventInOnAnyIsStillRefused() {
        TriggerSpec rule = listening(List.of("TURN_START"), 1);
        Character owner = CharacterFactory.create(OWNER, 80);
        boolean threw = false;
        try {
            owner.setTriggerTable(new TriggerTable(OWNER, List.of(rule)));
        } catch (IllegalArgumentException | IllegalStateException expected) {
            threw = true;
            System.out.println("[on_any] refused: " + expected.getMessage());
            Assertions.assertTrue(String.valueOf(expected.getMessage()).contains("on_any"),
                    "the message must name the field it refused");
        }
        Assertions.assertTrue(threw, "a rule that repeats its own primary event in on_any is refused, not doubled");
    }

    private static Character owner(List<TriggerSpec> rules) {
        Character owner = CharacterFactory.create(OWNER, 80);
        owner.setTriggerTable(new TriggerTable(OWNER, rules));
        return owner;
    }

    /**
     * A TURN_START rule that also listens to {@code extras} (or to nothing else when {@code extras} is null) and pays
     * {@code energy} each time it fires - an energy gain is countable and cannot be mistaken for the other rule's.
     */
    private static TriggerSpec listening(List<String> extras, double energy) {
        TriggerSpec rule = TriggerSpecs.rule("TURN_START", List.of(), TriggerSpecs.gainEnergy(energy));
        if (extras != null) {
            TriggerSpecs.set(rule, "onAny", extras);
        }
        return rule;
    }

    private static Enemy enemyOf(Battle battle) {
        return battle.enemyUnits().get(0);
    }
}