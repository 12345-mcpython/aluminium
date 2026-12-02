package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.data.TriggerTables;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * "ignores X% of the target's defence" as data - {@code DEFENCE_IGNORE} reached from a rule for the first time.
 *
 * <p><b>What already existed, and what did not.</b> The attribute has been read by
 * {@code Battle.assemble}'s defence zone for a long time, and {@code Damage.DefenceArea} clamps it to
 * {@code [0,1]} while shrinking {@code effectiveDefence} - both covered by {@code DamagePipelineTest} and
 * {@code DamageZoneTest}. What had <b>never</b> run is the path in the middle: <b>no shipped rule file
 * granted it</b>, so "a rule can raise this attribute and the hit really gets bigger" was an untested
 * belief. That is the gap this class closes; Jade (翡翠)'s eidolon 4 is the first user.
 *
 * <p><b>Why the attribute is the right route here, and where it stops.</b> The text says
 * "makes the damage dealt by Jade ignore 12% of the enemy target's defence, lasting 3 turns" - a property of the wearer's damage <em>for a
 * while</em>, which is exactly an attribute buff. That covers most of the game's "ignore defence" family
 * (Boothill (波提欧) / Sunday (星期日) / Ruan Mei (阮-梅) / Jade (翡翠) all phrase it as a lasting effect on a unit), and it is worth recording
 * because the roadmap had listed "a DEF-ignore op" as the missing capability. It does <b>not</b> cover the
 * minority that scopes the ignore to <em>one attack</em> - Argenti (银枝)'s "when casting the ultimate ...", Yunli (云璃)'s
 * "when launching a counter and dealing damage ...", relic set 119's break damage - because a turn-based buff would leak onto whatever
 * else that unit does in the same window. Those stay registered and need the instance-scoped form plus a way
 * to ask what kind of damage the pending instance is.
 */
public class DefenceIgnoreTest {
    private static final double EPS = 1e-6;

    /**
     * Jade (翡翠) - no other test uses this id, so a rule file for her cannot invalidate anyone's premise.
     */
    private static final int JADE = 1314;
    /**
     * Himeko (姬子), a plain attacker with no rule file of her own.
     */
    private static final int ATTACKER = 1003;
    private static final int LEVEL = 80;
    /**
     * Ice Edge (冰锋): a real monster with real defence, so the zone arithmetic is not on a hand-made number.
     */
    private static final int MONSTER = 1002011;
    private static final int MONSTER_LEVEL = 90;

    // ==================================================================
    // 1. The path: a rule raises the attribute, and the hit gets bigger
    // ==================================================================

    /**
     * The whole damage-path scenario: a rule-granted {@code DEFENCE_IGNORE} really raises a later hit, two
     * plain grants <b>replace</b> each other unless the rule asks for stacks, and the defence zone clamps at
     * "ignore everything".
     *
     * <p>Same character, same target, same base damage throughout - the only differences are the percentages
     * and the {@code max_stacks} the rules ask for. If {@code assemble} stopped reading the attribute, or
     * {@code MODIFY_ATTR} silently failed to land on a ratio attribute, this is where it shows. The
     * replacement half is worth pinning: authoring Boothill (波提欧)'s 16% and Ruan Mei (阮-梅)'s 20% as two
     * plain rules gives <b>20%</b>, not 36%, because {@code MODIFY_ATTR} defaults to
     * {@code max_stacks: 1} - "re-application replaces", the engine's long-standing convention, stated in
     * {@code TriggerInterpreter}'s op table and pinned for other attributes by
     * {@code StatModifierStackingTest}. A content author who wants sources to add says so with
     * {@code max_stacks}, which the stacked clause here measures; otherwise the symptom is a character who
     * is quietly weaker than the game with nothing to see.
     */
    @Test
    public void aRuleGrantedDefenceIgnoreShapesTheSettledHit() {
        double without = damageWithGrant(null);
        double withTwentyPercent = damageWithGrant(0.2);
        double onePlain = damageWithGrant(0.3);
        double twoPlain = damageWithGrants(1, 0.3, 0.3);
        double twoStacked = damageWithGrants(2, 0.3, 0.3);
        double sixtyPercent = damageWithGrant(0.6);
        double fullIgnore = damageWithGrant(1.0);
        double overFullIgnore = damageWithGrant(1.5);
        double ninetyPercent = damageWithGrant(0.9);

        Assertions.assertAll("defence ignore raised from a rule",
                () -> Assertions.assertTrue(withTwentyPercent > without,
                        "raise: ignoring 20% of the target's DEF must raise the settled hit: "
                                + withTwentyPercent + " vs " + without),
                // The defence zone is (200 + 10L) / (def + 200 + 10L), so ignoring part of def raises damage by a
                // fraction of it -- more than nothing, well under the full 20%. A tighter bound would just restate
                // the formula, which DamageZoneTest already pins.
                () -> Assertions.assertTrue(withTwentyPercent < without * 1.2,
                        "bounded raise: and it is a defence-zone effect, not a flat +20% damage: "
                                + withTwentyPercent + " vs " + without),
                () -> Assertions.assertEquals(onePlain, twoPlain, EPS,
                        "replace: two plain 0.3 grants land on one 0.3, because the second replaces the first"),
                () -> Assertions.assertEquals(sixtyPercent, twoStacked, EPS,
                        "stack: with max_stacks: 2 the same two grants add up to 0.6"),
                () -> Assertions.assertTrue(sixtyPercent > onePlain,
                        "more ignore: …so more ignore really is more damage, and the replacement above is not hiding a no-op"),
                () -> Assertions.assertEquals(fullIgnore, overFullIgnore, EPS,
                        "clamp: 1.5 (or any larger number) clamps to 1.0 in the defence zone"),
                () -> Assertions.assertTrue(fullIgnore > ninetyPercent,
                        "clamp not swallowing: and full ignore is still more than 90%, so the clamp is not swallowing real values"));
    }

    /**
     * It is a <b>timed</b> buff: once its turns run out the bonus is gone.
     *
     * <p>Worth pinning because "ignore DEF" is exactly the kind of effect one is tempted to model as
     * {@code permanent} - Jade's text gives a turn count, and a permanent grant would be a silently stronger
     * character with nothing to show for it.
     */
    @Test
    public void theGrantExpiresWithItsTurnCount() {
        Character attacker = attackerWith(defenceIgnoreRule(0.5, 3));
        Enemy target = freshMonster();
        Battle battle = new Battle(List.of(attacker), List.of(target), BattleFixture.seeded());
        battle.startBattle();
        double whileBuffed = hit(battle, attacker);
        double granted = attacker.getAttribute(AttributeType.DEFENCE_IGNORE).get();
        for (int turn = 0; turn < 3; turn++) {
            attacker.getBuffManager().beforeMove();
            attacker.getBuffManager().afterMove();
        }
        double afterExpiry = attacker.getAttribute(AttributeType.DEFENCE_IGNORE).get();
        double afterExpiryHit = hit(battle, attacker);

        Assertions.assertAll("timed defence-ignore grant",
                () -> Assertions.assertEquals(0.5, granted, EPS,
                        "grant on: precondition: the 3-turn grant is on"),
                () -> Assertions.assertEquals(0, afterExpiry, EPS,
                        "grant gone: after three of its owner's turns the grant is gone"),
                () -> Assertions.assertTrue(afterExpiryHit < whileBuffed,
                        "hit shrinks: so the same hit is smaller again"));
    }

    // ==================================================================
    // 2. The shipped content
    // ==================================================================

    /**
     * Jade's (翡翠) eidolon 4 is really shipped content: authored with the numbers from her text, gated on
     * the rank, and found by the ordinary per-character loader (it is data, not a test fixture).
     *
     * <p>The rule is read back through a context that satisfies every gate, so a wrong attribute, a wrong
     * percentage or a lost {@code min_eidolon} fails here instead of in a battle nobody measures.
     */
    @Test
    public void herEidolonFourIsAuthoredAndReadByTheLoader() {
        Character jade = jadeAt(4);
        List<TriggerTable.CompiledRule> rules = jade.getTriggerTable()
                .matching(TriggerEvent.ULT_CAST, new TriggerTable.TriggerContext(jade, jade, null, 0, 0));
        TriggerTable shipped = TriggerTables.of(JADE);

        Assertions.assertAll("Jade's shipped eidolon 4 rule",
                () -> Assertions.assertEquals(1, rules.size(),
                        "one rule: her table has exactly the one rule"),
                () -> Assertions.assertEquals(4, rules.getFirst().minEidolon(),
                        "rank gate: it IS an Eidolon 4 ability, so the gate sits next to the mechanic"),
                () -> Assertions.assertEquals("MODIFY_ATTR",
                        rules.getFirst().effects().getFirst().getOp(),
                        "op: the shipped rule modifies an attribute"),
                () -> Assertions.assertEquals("DEFENCE_IGNORE",
                        rules.getFirst().effects().getFirst().getAttribute(),
                        "attribute: the shipped rule names DEFENCE_IGNORE"),
                () -> Assertions.assertEquals(0.12, rules.getFirst().effects().getFirst().getPercent(), EPS,
                        "percent: param #1 is 0.12"),
                () -> Assertions.assertEquals(3, rules.getFirst().effects().getFirst().getTurns(),
                        "turns: param #2 is 3 turns"),
                () -> Assertions.assertNull(rules.getFirst().effects().getFirst().getTarget(),
                        "self target: the effect is about the damage SHE deals, so it is a buff on herself (absent means self)"),
                () -> Assertions.assertFalse(shipped.isEmpty(),
                        "classpath file: 1314.json must be on the classpath"),
                () -> Assertions.assertEquals(1, shipped.ruleCount(TriggerEvent.ULT_CAST),
                        "loader count: the shipped file carries exactly one ULT_CAST rule"));
    }

    /**
     * At rank four the Ultimate grants it - through the event, not by reaching into the attribute.
     */
    @Test
    public void atRankFourTheUltimateGrantsIt() {
        Character jade = jadeAt(4);
        Battle battle = new Battle(List.of(jade), List.of(freshMonster()), BattleFixture.seeded());
        battle.startBattle();

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, jade, null, 0, 0));

        Assertions.assertEquals(0.12, jade.getAttribute(AttributeType.DEFENCE_IGNORE).get(), EPS,
                "event grant: the Ultimate lands Jade's authored 0.12 on the attribute");
    }

    /**
     * Below the rank the rule is silent, which is what makes it an Eidolon ability.
     */
    @Test
    public void belowRankFourNothingIsGranted() {
        Character jade = jadeAt(3);
        Battle battle = new Battle(List.of(jade), List.of(freshMonster()), BattleFixture.seeded());
        battle.startBattle();

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, jade, null, 0, 0));

        Assertions.assertEquals(0, jade.getAttribute(AttributeType.DEFENCE_IGNORE).get(), EPS,
                "rank gate: at Eidolon 3 the ability does not exist yet");
    }

    /**
     * Someone else's Ultimate does not grant it.
     */
    @Test
    public void anAllyUltimateDoesNotGrantIt() {
        Character jade = jadeAt(4);
        Character ally = CharacterFactory.create(ATTACKER, LEVEL);
        Battle battle = new Battle(List.of(jade, ally), List.of(freshMonster()), BattleFixture.seeded());
        battle.startBattle();

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, ally, null, 0, 0));

        Assertions.assertEquals(0, jade.getAttribute(AttributeType.DEFENCE_IGNORE).get(), EPS,
                "actor gate: the text says when casting the ultimate -- HER ultimate, so `actor == self` is doing its job");
    }

    // ==================================================================
    // Fixture
    // ==================================================================

    /**
     * The damage one identical hit settles for a character whose battle-start rule grants
     * {@code DEFENCE_IGNORE percent}, or for one whose rule never fires when {@code percent} is null.
     *
     * <p>Note: A <b>fresh</b> attacker every call, never a reused one: {@code startBattle()} re-fires the
     * battle-start rules, so measuring twice with the same character would stack the grant and compare a
     * number against itself plus one more stack.
     */
    private static double damageWithGrant(Double percent) {
        return damageWithGrants(1, percent == null ? new Double[0] : new Double[]{percent});
    }

    /**
     * The same, with {@code rules} rules each granting every percent in {@code percents}.
     */
    private static double damageWithGrants(int maxStacks, Double... percents) {
        Character attacker = percents.length == 0
                ? attackerWith(neverFiringRule())
                : attackerWith(java.util.Arrays.stream(percents)
                .map(p -> defenceIgnoreRule(p, null, maxStacks))
                .toArray(TriggerSpec[]::new));
        Enemy target = freshMonster();
        Battle battle = new Battle(List.of(attacker), List.of(target), BattleFixture.seeded());
        battle.startBattle();
        return hit(battle, attacker);
    }

    /**
     * One hit settled through the pipeline's single entry point, and the damage it really had effect with.
     *
     * <p>Uses {@code applyDamage}'s return value rather than a before/after HP diff: the return value is
     * defined as "shield absorbed + HP really lost", which is the same thing for an unshielded monster and
     * the quantity the engine itself calls settled damage.
     */
    private static double hit(Battle battle, Character attacker) {
        Enemy target = battle.enemyUnits().getFirst();
        return battle.applyDamage(target, new Damage(attacker, target, DamageElement.PHYSICAL,
                DamageType.NORMAL, 10_000));
    }

    private static Character jadeAt(int eidolonRank) {
        return CharacterFactory.create(JADE, LEVEL, true, null, null, eidolonRank);
    }

    private static Character attackerWith(TriggerSpec... specs) {
        Character attacker = CharacterFactory.create(ATTACKER, LEVEL);
        attacker.setTriggerTable(new TriggerTable(ATTACKER, List.of(specs)));
        return attacker;
    }

    /**
     * {@code BATTLE_START} -> grant {@code DEFENCE_IGNORE}.
     *
     * <p>A null turn count means "for the rest of the battle": the loader requires exactly one of
     * {@code turns} / {@code permanent}, and there is no default - a rule that said neither would be a
     * permanent buff by accident, which is the sort of silent-forever effect the validation exists to stop.
     */
    private static TriggerSpec defenceIgnoreRule(double percent, Integer turns) {
        return defenceIgnoreRule(percent, turns, 1);
    }

    private static TriggerSpec defenceIgnoreRule(double percent, Integer turns, int maxStacks) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "MODIFY_ATTR");
        TriggerSpecs.set(effect, "attribute", "DEFENCE_IGNORE");
        TriggerSpecs.set(effect, "percent", percent);
        TriggerSpecs.set(effect, "turns", turns);
        TriggerSpecs.set(effect, "maxStacks", maxStacks);
        if (turns == null) {
            TriggerSpecs.set(effect, "permanent", true);
        }
        return TriggerSpecs.rule("BATTLE_START", null, effect);
    }

    /**
     * A rule with the same shape that subscribes to an event this fixture never fires.
     */
    private static TriggerSpec neverFiringRule() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "MODIFY_ATTR");
        TriggerSpecs.set(effect, "attribute", "DEFENCE_IGNORE");
        TriggerSpecs.set(effect, "percent", 0.2);
        TriggerSpecs.set(effect, "turns", 2);
        return TriggerSpecs.rule("KILL", null, effect);
    }

    /**
     * A fresh instance every time: HP is state, and two hits must start from the same point.
     */
    private static Enemy freshMonster() {
        return EnemyFactory.create(MONSTER, MONSTER_LEVEL, 1);
    }
}
