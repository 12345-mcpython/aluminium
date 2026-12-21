package com.laosun.aluminium.test.engine;

import com.google.gson.Gson;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.StubEnemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.NumberProvider;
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
 * The two capabilities 1321 The Dahlia's file needed and no op could express:
 *
 * <ul>
 *   <li>{@code REDUCE_TOUGHNESS} - a FIXED number of points off a toughness bar with no damage instance behind it
 *       (「额外造成 20 点火属性固定削韧」), plus the {@code toughness} number provider its Eidolon 1 scales by
 *       (「等同于其韧性上限 25%」);</li>
 *   <li>{@code ADD_ELEMENTAL_WEAKNESS} with a {@code holders_of:<STATE>} element source - 「添加所有【共舞者】属性的弱点」.</li>
 * </ul>
 *
 * <p>Both are exercised through hand-built tables, so nothing here depends on which character ships them.
 */
public class ReduceToughnessTest {

    private static final String STATE = "test/partner";

    /**
     * The points come off the bar and nothing else happens: no HP loss, no damage instance.
     */
    @Test
    public void fixedPointsComeOffTheBarWithoutAnyDamage() {
        Character owner = owner();
        Enemy enemy = enemy(1000, DamageElement.PHYSICAL);
        Battle battle = BattleFixture.started(List.of(owner), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        owner.setTriggerTable(new TriggerTable(1, List.of(rule(reduce(20.0, "Physical", null)))));
        double hpBefore = enemy.getCurrentHp();

        fire(battle, owner, enemy);

        System.out.println("[reduce-toughness] stance " + 1000 + " -> " + enemy.getStance()
                + " hp " + hpBefore + " -> " + enemy.getCurrentHp());
        Assertions.assertEquals(980.0, enemy.getStance(), 1e-9, "20 points off a 1000-point bar");
        Assertions.assertEquals(hpBefore, enemy.getCurrentHp(), 1e-9, "「固定削韧」 carries no damage");
    }

    /**
     * The engine's one weakness rule still governs it, unless the clause says the points come off regardless.
     */
    @Test
    public void theWeaknessRuleStillGovernsUnlessTheClauseSaysOtherwise() {
        Character notWeak = owner();
        Enemy target = enemy(1000, DamageElement.PHYSICAL);
        Battle battle = BattleFixture.started(List.of(notWeak), List.of(target), BattleFixture.alwaysRoll(0.9999));
        notWeak.setTriggerTable(new TriggerTable(1, List.of(rule(reduce(20.0, "Fire", null)))));

        fire(battle, notWeak, target);

        Assertions.assertEquals(1000.0, target.getStance(), 1e-9,
                "a Fire clause against an enemy weak only to Physical shaves nothing");

        Character ignoring = owner();
        Enemy other = enemy(1000, DamageElement.PHYSICAL);
        Battle ignoringBattle = BattleFixture.started(List.of(ignoring), List.of(other),
                BattleFixture.alwaysRoll(0.9999));
        ignoring.setTriggerTable(new TriggerTable(1, List.of(rule(reduce(20.0, "Fire", Boolean.TRUE)))));

        fire(ignoringBattle, ignoring, other);

        Assertions.assertEquals(980.0, other.getStance(), 1e-9,
                "ignoreWeakness: the points come off even without a matching weakness");
    }

    /**
     * Emptying the bar through it really breaks the enemy - the same judgement a skill's own reduction uses.
     */
    @Test
    public void emptyingTheBarThroughItBreaksTheEnemy() {
        Character owner = owner();
        Enemy enemy = enemy(30, DamageElement.PHYSICAL);
        Battle battle = BattleFixture.started(List.of(owner), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        owner.setTriggerTable(new TriggerTable(1, List.of(rule(reduce(30.0, "Physical", null)))));
        double hpBefore = enemy.getCurrentHp();

        fire(battle, owner, enemy);

        Assertions.assertEquals(0.0, enemy.getStance(), 1e-9, "the bar is empty");
        Assertions.assertTrue(enemy.getBuffManager().hasState("break:weakness"), "…so the enemy is broken");
        Assertions.assertTrue(hpBefore > enemy.getCurrentHp(), "and the break itself dealt damage");
    }

    /**
     * The {@code toughness} provider: {@code max} by default (the number a sentence scales by), {@code current} on
     * request, and both refuse a unit that has no bar rather than answering zero.
     */
    @Test
    public void theToughnessProviderReadsTheBarItself() {
        Character owner = owner();
        Enemy enemy = enemy(400, DamageElement.PHYSICAL);
        Battle battle = BattleFixture.started(List.of(owner), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        owner.setTriggerTable(new TriggerTable(1, List.of(rule(reduceWithValue(
                "{\"type\":\"mul\",\"inputs\":[{\"type\":\"toughness\",\"whose\":\"target\"},{\"type\":\"const\",\"value\":0.25}]}")))));

        fire(battle, owner, enemy);

        Assertions.assertEquals(100.0, 400 - enemy.getStance(), 1e-9,
                "「等同于其韧性上限 25%」: relation defaults to max, so 25% of 400");

        Character current = owner();
        Enemy other = enemy(400, DamageElement.PHYSICAL);
        Battle currentBattle = BattleFixture.started(List.of(current), List.of(other),
                BattleFixture.alwaysRoll(0.9999));
        other.reduceStance(300);
        current.setTriggerTable(new TriggerTable(1, List.of(rule(reduceWithValue(
                "{\"type\":\"mul\",\"inputs\":[{\"type\":\"toughness\",\"whose\":\"target\",\"relation\":\"current\"},{\"type\":\"const\",\"value\":0.5}]}")))));

        fire(currentBattle, current, other);

        Assertions.assertEquals(50.0, 100 - other.getStance(), 1e-9,
                "relation: current reads the points still on the bar (100), not the maximum");

        Character askingACharacter = owner();
        Character ally = owner();
        Battle noBar = BattleFixture.started(List.of(askingACharacter, ally), List.of(enemy(400, DamageElement.PHYSICAL)),
                BattleFixture.alwaysRoll(0.9999));
        askingACharacter.setTriggerTable(new TriggerTable(1, List.of(
                TriggerSpecs.rule("ALLY_ATTACK", List.of(),
                        withTarget(reduceWithValue(
                                "{\"type\":\"toughness\",\"whose\":\"target\"}"), "actor")))));

        IllegalStateException refused = Assertions.assertThrows(IllegalStateException.class,
                () -> fire(noBar, askingACharacter, ally));
        Assertions.assertTrue(refused.getMessage().contains("toughness"), refused.getMessage());
    }

    /**
     * A clause that states no number is refused at load, not silently a no-op.
     */
    @Test
    public void aClauseWithoutANumberIsRefusedAtLoad() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "REDUCE_TOUGHNESS");
        TriggerSpecs.set(effect, "element", "Fire");
        TriggerSpecs.set(effect, "target", "target");

        IllegalArgumentException refused = Assertions.assertThrows(IllegalArgumentException.class,
                () -> new TriggerTable(1, List.of(rule(effect))));
        Assertions.assertTrue(refused.getMessage().contains("points"), refused.getMessage());
    }

    /**
     * {@code holders_of:<STATE>}: every living holder's element is inserted, an element the enemy already has is
     * not inserted twice (and re-fires no event), and nobody holding the state is a legal state of the world.
     */
    @Test
    public void holdersOfAddsEveryHoldersElementAndSkipsTheOnesAlreadyThere() {
        Character owner = owner();
        Character fireHolder = quiet(1003);
        Character iceHolder = quiet(1001);
        Character windBystander = quiet(1002);
        Character watcher = owner();
        fireHolder.getBuffManager().addBuff(new StateBuff(STATE, 1));
        iceHolder.getBuffManager().addBuff(new StateBuff(STATE, 1));
        Enemy enemy = enemy(1000, DamageElement.PHYSICAL);
        Battle battle = BattleFixture.started(List.of(owner, fireHolder, iceHolder, windBystander, watcher),
                List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        watcher.setTriggerTable(new TriggerTable(2, List.of(TriggerSpecs.rule("WEAKNESS_ADDED", List.of(),
                skillPoint()))));
        owner.setTriggerTable(new TriggerTable(1, List.of(rule(weaknessOfHolders(4)))));
        Assertions.assertNotEquals(fireHolder.getElement(), iceHolder.getElement(),
                "precondition: the two holders have different elements");
        Assertions.assertNotEquals(windBystander.getElement(), fireHolder.getElement(),
                "precondition: the bystander has a third element");
        int pointsBefore = battle.getSkillPoints();
        int weaknessesBefore = enemy.weaknessCount();

        fire(battle, owner, enemy);

        System.out.println("[holders-of] weaknesses " + weaknessesBefore + " -> " + enemy.weaknessCount()
                + " events=" + (battle.getSkillPoints() - pointsBefore));
        Assertions.assertTrue(enemy.isWeakTo(fireHolder.getElement()), "the Fire holder's element is inserted");
        Assertions.assertTrue(enemy.isWeakTo(iceHolder.getElement()), "so is the Ice holder's");
        Assertions.assertFalse(enemy.isWeakTo(windBystander.getElement()),
                "a unit that does not hold the state contributes nothing");
        Assertions.assertEquals(weaknessesBefore + 2, enemy.weaknessCount(), "two real insertions");
        Assertions.assertEquals(2, battle.getSkillPoints() - pointsBefore,
                "one WEAKNESS_ADDED per real insertion");

        int pointsAfterFirst = battle.getSkillPoints();
        fire(battle, owner, enemy);
        Assertions.assertEquals(pointsAfterFirst, battle.getSkillPoints(),
                "an element the enemy already has is not an insertion, so no event re-fires");
        Assertions.assertEquals(weaknessesBefore + 2, enemy.weaknessCount(), "and no weakness is duplicated");

        Character nobody = owner();
        Character alone = owner();
        Enemy untouched = enemy(1000, DamageElement.PHYSICAL);
        Battle empty = BattleFixture.started(List.of(nobody, alone), List.of(untouched),
                BattleFixture.alwaysRoll(0.9999));
        nobody.setTriggerTable(new TriggerTable(1, List.of(rule(weaknessOfHolders(4)))));

        fire(empty, nobody, untouched);

        Assertions.assertEquals(1, untouched.weaknessCount(), "nobody holds the state: nothing is added, and no error");
    }

    // ================================================================== helpers

    private static Character owner() {
        return Character.fromAttributes("owner", 1000, 200, 300, 100);
    }

    /**
     * A real character whose own table is emptied, so only the rule under test can fire.
     */
    private static Character quiet(int cid) {
        Character character = CharacterFactory.create(cid, 80);
        character.setTriggerTable(new TriggerTable(cid, List.of()));
        return character;
    }

    private static Enemy enemy(double toughness, DamageElement weakness) {
        return StubEnemy.named("toughness-dummy")
                .withHealth(10_000_000)
                .withDefence(0)
                .withToughness(toughness)
                .weakTo(weakness)
                .build();
    }

    private static TriggerSpec rule(EffectSpec... effects) {
        return TriggerSpecs.rule("ALLY_ATTACK", List.of(), effects);
    }

    private static EffectSpec reduce(Double amount, String element, Boolean ignoreWeakness) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "REDUCE_TOUGHNESS");
        TriggerSpecs.set(effect, "amount", amount);
        TriggerSpecs.set(effect, "element", element);
        TriggerSpecs.set(effect, "ignoreWeakness", ignoreWeakness);
        TriggerSpecs.set(effect, "target", "target");
        return effect;
    }

    private static EffectSpec reduceWithValue(String providerJson) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "REDUCE_TOUGHNESS");
        TriggerSpecs.set(effect, "element", "Physical");
        TriggerSpecs.set(effect, "value", new Gson().fromJson(providerJson, NumberProvider.class));
        TriggerSpecs.set(effect, "target", "target");
        return effect;
    }

    private static EffectSpec withTarget(EffectSpec effect, String target) {
        TriggerSpecs.set(effect, "target", target);
        return effect;
    }

    private static EffectSpec weaknessOfHolders(int turns) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "ADD_ELEMENTAL_WEAKNESS");
        TriggerSpecs.set(effect, "element", "holders_of:" + STATE);
        TriggerSpecs.set(effect, "turns", turns);
        TriggerSpecs.set(effect, "target", "all_enemies");
        return effect;
    }

    private static EffectSpec skillPoint() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "GAIN_SKILL_POINT");
        TriggerSpecs.set(effect, "amount", 1.0);
        return effect;
    }

    private static void fire(Battle battle, Character actor, com.laosun.aluminium.entity.CanHit target) {
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, actor, target, 1, 0));
        battle.processRequests();
    }
}
