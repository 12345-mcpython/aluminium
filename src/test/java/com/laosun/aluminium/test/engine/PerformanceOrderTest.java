package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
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
 * {@code self_performance_order} / {@code actor_performance_order}: the two condition variables that make
 * 「当欢愉技的参演编号小于绯英的队友…」 (1505 绯英 行迹 瞰众乐) askable.
 *
 * <p><b>Why there are two of them, and why nothing else was added.</b> The sentence COMPARES two units, and the DSL
 * already compares two numeric variables ({@code target_hp_percent >= self_hp_percent},
 * {@code from_skill_id != last_elation_skill_id}) - so a subject prefix per side was the whole capability, not a new
 * comparison language.
 *
 * <p><b>What this file pins.</b>
 * <ul>
 *   <li>each side reads ITS OWN unit's number, and the two are not swapped;</li>
 *   <li>the pair compares both ways, and an equal pair is smaller than nothing (strict {@code <});</li>
 *   <li>⭐ a unit with no number - undeclared, or not a character at all - makes the clause FAIL rather than compare
 *       against a silent {@code 0}: {@code 0} would be before everybody, which is the opposite of 1511 阿哈's
 *       「无视参演编号，始终在阿哈时刻最后施放」;</li>
 *   <li>⭐ the number is read off the UNIT, not off the rules table: every probe below runs on a hand-built table that
 *       declares no number of its own, so a passing comparison cannot have come from the table.</li>
 * </ul>
 */
public class PerformanceOrderTest {
    private static final int OWNER = 1102;
    private static final int ALLY = 1101;
    private static final int LEVEL = 80;

    @Test
    public void eachVariableReadsItsOwnUnitsNumber() {
        Assertions.assertTrue(holds(200, 100, "self_performance_order == 200"),
                "self_* reads the rule owner's number");
        Assertions.assertFalse(holds(200, 100, "self_performance_order == 100"),
                "and not the actor's");
        Assertions.assertTrue(holds(200, 100, "actor_performance_order == 100"),
                "actor_* reads the event actor's number");
        Assertions.assertFalse(holds(200, 100, "actor_performance_order == 200"),
                "and not the owner's");
    }

    @Test
    public void theTwoNumbersAreComparedBothWays() {
        Assertions.assertTrue(holds(200, 100, "actor_performance_order < self_performance_order"),
                "100 is before 200");
        Assertions.assertFalse(holds(200, 100, "self_performance_order < actor_performance_order"),
                "and 200 is not before 100");
        Assertions.assertFalse(holds(100, 200, "actor_performance_order < self_performance_order"),
                "the same pair read the other way round");
        Assertions.assertTrue(holds(100, 200, "self_performance_order < actor_performance_order"),
                "so the two spellings really are the two directions");
    }

    /**
     * ⭐ The half that keeps the shipped rule from ringing: 绯英 herself has 146, and 146 is not smaller than 146.
     */
    @Test
    public void theSameNumberIsNotSmallerThanItself() {
        Assertions.assertFalse(holds(146, 146, "actor_performance_order < self_performance_order"),
                "strictly smaller - a unit's own number never satisfies it");
        Assertions.assertFalse(holds(146, 146, "self_performance_order < actor_performance_order"),
                "in either direction");
    }

    /**
     * ⭐ The unreadable half: no number is {@code NaN}, and every comparison against {@code NaN} is false.
     */
    @Test
    public void aUnitWithoutANumberMakesTheClauseFail() {
        Assertions.assertFalse(holds(0, 100, "actor_performance_order < self_performance_order"),
                "an owner that declares none cannot be compared");
        Assertions.assertFalse(holds(200, 0, "actor_performance_order < self_performance_order"),
                "nor can an actor that declares none");
        Assertions.assertFalse(holds(200, 0, true, "actor_performance_order < self_performance_order"),
                "nor can a unit that is not a character at all");
        Assertions.assertFalse(holds(0, 100, "self_performance_order == 0"),
                "and an undeclared number is NOT zero - that is the whole point of answering NaN");
        Assertions.assertFalse(holds(200, 0, "actor_performance_order == 0"),
                "the same for the actor's side");
        Assertions.assertTrue(holds(200, 0, true, "self_performance_order == 200"),
                "control: the owner's own number is still readable in that very setup, so the failures above are the "
                        + "unreadable side and not a probe that never fires");
    }

    /**
     * ⭐ The number lives on the unit. The probe table below is hand-built and declares no {@code performance_order},
     * so if the variables read the TABLE every comparison in this file would fail.
     */
    @Test
    public void theNumberIsReadOffTheUnitNotOffTheRulesTable() {
        TriggerTable probeTable = new TriggerTable(OWNER, List.of(probe("self_performance_order == 200")));
        Assertions.assertEquals(0, probeTable.getPerformanceOrder(),
                "precondition: the probe table declares no number of its own");
        Assertions.assertTrue(holds(200, 100, "self_performance_order == 200"),
                "so the 200 the clause read came from the character");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private static boolean holds(int ownerOrder, int actorOrder, String condition) {
        return holds(ownerOrder, actorOrder, false, condition);
    }

    /**
     * Whether {@code condition} holds for an owner carrying {@code ownerOrder} and an actor carrying
     * {@code actorOrder} - answered by a probe rule that pays the owner one fixed point of energy when it fires.
     *
     * @param actorIsAnEnemy fire the event with an ENEMY as the actor (a unit that is not a character at all)
     */
    private static boolean holds(int ownerOrder, int actorOrder, boolean actorIsAnEnemy, String condition) {
        Character owner = CharacterFactory.create(OWNER, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy foe = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(owner, ally), List.of(foe), BattleFixture.seeded());
        battle.processRequests();
        owner.setPerformanceOrder(ownerOrder);
        ally.setPerformanceOrder(actorOrder);
        owner.setTriggerTable(new TriggerTable(OWNER, List.of(probe(condition))));

        double before = owner.getCurrentEnergy();
        CanHit actor = actorIsAnEnemy ? foe : ally;
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ELATION_GIFT_GAINED, actor, actor, 0, 1));
        battle.processRequests();
        boolean held = owner.getCurrentEnergy() > before + 0.5;
        System.out.println("[performance-order] owner=" + ownerOrder + " actor=" + actorOrder
                + (actorIsAnEnemy ? " (enemy)" : "") + " '" + condition + "' -> " + held);
        return held;
    }

    /** One rule on the gift event that pays the owner a single fixed energy point when {@code condition} holds. */
    private static TriggerSpec probe(String condition) {
        EffectSpec pay = TriggerSpecs.gainEnergy(1.0);
        TriggerSpecs.set(pay, "fixed", true);
        TriggerSpecs.set(pay, "target", "self");
        TriggerSpec spec = TriggerSpecs.rule("ELATION_GIFT_GAINED", List.of(condition), pay);
        TriggerSpecs.set(spec, "id", "probe");
        return spec;
    }
}
