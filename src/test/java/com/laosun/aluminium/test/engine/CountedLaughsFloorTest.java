package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.NumberProvider;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code counted_laughs_at_least}: 「至少计入等同于 X 的【好活当赏】」 - a FLOOR on the laugh count one instance folds with.
 *
 * <p>⚠ Why it is a second field. {@code counted_laughs} REPLACES the battle's snapshot with a fixed number
 * (「固定计入 99 点」, pinned in {@code CountedLaughsTest}); the sentence 1505 Evanescia (绯英) states is the opposite -
 * 「终结技造成欢愉伤害时**至少**计入等同于能量上限的【好活当赏】」 - so the count that would be used anyway is raised,
 * never lowered. It is a number provider, so the floor reads whatever the sentence names.
 *
 * <p>What this file pins, and the load-bearing one is the second case:
 * <ul>
 *   <li>a floor raises a snapshot below it, and raises a DECLARED count below it;</li>
 *   <li>⭐ and it never lowers one above it - without this a floor could quietly be 「固定计入」 under another name, which
 *       is exactly what 「至少」 denies;</li>
 *   <li>the floor reads the owner's own Max Energy (the reader 1505 uses);</li>
 *   <li>a negative floor is refused loudly, an op that folds no laugh count refuses the field at load, and an instance
 *       that settles as anything but Elation refuses it at run time.</li>
 * </ul>
 */
public class CountedLaughsFloorTest {
    private static final int MINE = 1506;
    private static final int ALLY = 1204;
    private static final String LAUGH = "elation:punchline";
    private static final double EPS = 1e-9;

    /** The curve itself: {@code 1 + 笑点×5/(笑点+240)}, written out here so the expectation is not the code under test. */
    private static double curve(double laughs) {
        return 1 + laughs * 5.0 / (laughs + 240);
    }

    /**
     * 「至少计入 99 点」 with nothing counted yet: the instance folds 99, exactly as a declared 99 would.
     */
    @Test
    public void theFloorRaisesASnapshotBelowIt() {
        double plain = damage(null, null, 0);
        double floored = damage(null, constant(99), 0);
        System.out.println("[floor] no field = " + plain + " ; floor 99 over a 0 snapshot = " + floored
                + " ; ratio = " + (floored / plain) + " ; expected " + curve(99));
        Assertions.assertEquals(curve(99), floored / plain, 1e-9,
                "「至少计入 99 点」 over a snapshot of 0 is the factor for 99 points, and everything else cancels");
    }

    /**
     * ⭐ The half that makes it a FLOOR and not a second 「固定计入」: a snapshot above the floor is left alone.
     */
    @Test
    public void theFloorNeverLowersASnapshotAboveIt() {
        double snapshot = damage(null, null, 300);
        double floored = damage(null, constant(99), 300);
        System.out.println("[floor] 300 snapshot = " + snapshot + " ; with a floor of 99 = " + floored);
        Assertions.assertEquals(snapshot, floored, EPS,
                "「至少」 - a floor must not lower a count that is already above it");
    }

    /**
     * The same two halves against a DECLARED count, which is what a rule that states both means.
     */
    @Test
    public void theFloorRaisesADeclaredCountBelowIt() {
        double declared = damage(20.0, null, 0);
        double floored = damage(20.0, constant(99), 0);
        System.out.println("[floor] declared 20 = " + declared + " ; declared 20 under a floor of 99 = " + floored
                + " ; ratio = " + (floored / declared) + " ; expected " + (curve(99) / curve(20)));
        Assertions.assertEquals(curve(99) / curve(20), floored / declared, 1e-9,
                "a declared count below the floor is raised to the floor");
    }

    @Test
    public void theFloorLeavesADeclaredCountAboveItAlone() {
        double declared = damage(300.0, null, 0);
        double floored = damage(300.0, constant(99), 0);
        System.out.println("[floor] declared 300 = " + declared + " ; under a floor of 99 = " + floored);
        Assertions.assertEquals(declared, floored, EPS,
                "a declared count above the floor is untouched");
    }

    /**
     * The reader 1505 uses: 「等同于能量上限」 is the OWNER's own cap, read through the number-provider vocabulary.
     */
    @Test
    public void theFloorReadsTheOwnersMaxEnergy() {
        double max = CharacterFactory.create(MINE, 80).getMaxEnergy();
        double plain = damage(null, null, 0);
        double floored = damage(null, maxEnergy(), 0);
        System.out.println("[floor] owner max energy = " + max + " ; no field = " + plain + " ; floored = " + floored
                + " ; ratio = " + (floored / plain) + " ; expected " + curve(max));
        Assertions.assertTrue(max > 0, "precondition: the fixture's owner has an energy cap");
        Assertions.assertEquals(curve(max), floored / plain, 1e-9,
                "「等同于能量上限」 reads the owner's own Max Energy, not a literal");
    }

    /**
     * A negative floor is a rule error, not a zero.
     */
    @Test
    public void aNegativeFloorIsRefused() {
        IllegalStateException error = Assertions.assertThrows(IllegalStateException.class,
                () -> damage(null, constant(-1), 0));
        System.out.println("[floor] negative refused: " + error.getMessage());
        Assertions.assertTrue(error.getMessage().contains("cannot be negative"), "the message says what is wrong");
    }

    /**
     * An op that folds no laugh count refuses the field at LOAD, rather than dropping it silently.
     */
    @Test
    public void anOpThatFoldsNoLaughCountRefusesTheField() {
        EffectSpec effect = TriggerSpecs.gainEnergy(5.0);
        TriggerSpecs.set(effect, "countedLaughsAtLeast", constant(99));
        IllegalArgumentException error = Assertions.assertThrows(IllegalArgumentException.class,
                () -> new TriggerTable(MINE, List.of(
                        TriggerSpecs.rule("BATTLE_START", null, effect))));
        System.out.println("[floor] load refused: " + error.getMessage());
        Assertions.assertTrue(error.getMessage().contains("counted_laughs_at_least"),
                "the message names the field the op cannot read");
    }

    /**
     * And an instance that settles as anything but Elation refuses it at RUN time: a laugh count is folded into Elation
     * damage and nowhere else, so the floor would be a number nobody reads.
     */
    @Test
    public void anInstanceThatIsNotElationRefusesTheFloor() {
        IllegalStateException error = Assertions.assertThrows(IllegalStateException.class,
                CountedLaughsFloorTest::nonElationInstanceWithAFloor);
        System.out.println("[floor] non-Elation refused: " + error.getMessage());
        Assertions.assertTrue(error.getMessage().contains("counted_laughs_at_least"),
                "the message names the field the instance cannot fold");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /** The settled damage of one rule-driven Elation instance (fixture copied from {@code CountedLaughsTest}). */
    private static double damage(Double counted, NumberProvider floor, int poolLaughs) {
        Character mine = CharacterFactory.create(MINE, 80);
        Enemy enemy = Enemy.fromAttributes("dummy", 1_000_000, 0, 100, 100);
        Battle battle = BattleFixture.started(List.of(mine, CharacterFactory.create(ALLY, 80)), List.of(enemy),
                BattleFixture.seeded());
        battle.processRequests();
        battle.partyResource(LAUGH).gain(poolLaughs);
        battle.noteElationGift(mine, 2);        // freeze the pool into the snapshot, the way the state does

        EffectSpec instance = TriggerSpecs.damage(null, 0, null, "target");
        TriggerSpecs.set(instance, "scale", "elation_base");
        TriggerSpecs.set(instance, "percent", 1.0);
        TriggerSpecs.set(instance, "element", "Ice");
        TriggerSpecs.set(instance, "damageType", "ELATION");
        if (counted != null) {
            TriggerSpecs.set(instance, "countedLaughs", counted);
        }
        if (floor != null) {
            TriggerSpecs.set(instance, "countedLaughsAtLeast", floor);
        }
        mine.setTriggerTable(new TriggerTable(MINE, List.of(
                TriggerSpecs.rule("ULT_CAST", List.of("actor == self"), instance))));

        double before = enemy.getCurrentHp();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, mine, enemy, 0, 0));
        battle.processRequests();
        return before - enemy.getCurrentHp();
    }

    /** A rule-driven instance that states the floor and settles as ordinary damage. */
    private static void nonElationInstanceWithAFloor() {
        Character mine = CharacterFactory.create(MINE, 80);
        Enemy enemy = Enemy.fromAttributes("dummy", 1_000_000, 0, 100, 100);
        Battle battle = BattleFixture.started(List.of(mine, CharacterFactory.create(ALLY, 80)), List.of(enemy),
                BattleFixture.seeded());
        battle.processRequests();

        EffectSpec instance = TriggerSpecs.damage(null, 0, null, "target");
        TriggerSpecs.set(instance, "scale", "self_attr:ATTACK");
        TriggerSpecs.set(instance, "percent", 1.0);
        TriggerSpecs.set(instance, "element", "Ice");
        TriggerSpecs.set(instance, "countedLaughsAtLeast", constant(99));
        mine.setTriggerTable(new TriggerTable(MINE, List.of(
                TriggerSpecs.rule("ULT_CAST", List.of("actor == self"), instance))));

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, mine, enemy, 0, 0));
        battle.processRequests();
    }

    private static NumberProvider constant(double value) {
        NumberProvider provider = new NumberProvider();
        provider.setType("const");
        provider.setValue(value);
        return provider;
    }

    private static NumberProvider maxEnergy() {
        NumberProvider provider = new NumberProvider();
        provider.setType("energy");
        provider.setWhose("owner");
        provider.setRelation("max");
        return provider;
    }
}