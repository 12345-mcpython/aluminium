package com.laosun.aluminium.test.engine;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.model.DoubleValue;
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
 * A <b>stated</b> crit on a damage instance: "this damage's CRIT Rate is fixed at 100%, and its CRIT DMG is fixed at 150%" (知更鸟's [协奏] addendum).
 *
 * <p><b>The gap it closes.</b> {@code Damage.fixedCrit(boolean, double)} has existed for a while - the crit zone skips
 * the roll for an instance that already knows its outcome - but <b>no op could state it</b>, so the sentence could not
 * be written at all. This is the content spelling: {@code crit_rate: 1} + {@code crit_damage: 1.5} on a {@code DAMAGE}.
 *
 * <p>Note: The cases pin the two halves that a careless spelling would get wrong: the instance really is forced to crit
 * (with a fixed RNG that would never crit on its own), and the stated crit damage is used <b>instead of</b> the
 * attacker's own crit damage stat.
 *
 * <p>Note: <b>{@code crit_damage} may be left out</b>, and that is the sentence which fixes the RATE only (8007/8008
 * Eidolon 6). The roll then does not happen and the crit damage stays the attacker's own sheet, read after
 * {@code DEALING_DAMAGE} so an instance-level crit-damage rider still applies.
 */
public class FixedCritTest {
    private static final double EPS = 1e-6;

    private static final int MARCH = 1001;
    private static final int LEVEL = 80;

    /**
     * With {@code crit_rate: 1} the instance crits even though the RNG never would.
     */
    @Test
    public void theInstanceCritsAlthoughTheRollWouldNot() {
        double normal = damage(null, null);
        double fixed = damage(1.0, 1.5);

        Assertions.assertTrue(fixed > normal,
                "a stated crit must beat an instance that (with this RNG) does not crit: " + normal + " vs " + fixed);
        // Note: The engine states crit damage the way the panel does - as the STAT (1.5 = 150%), and the crit zone
        // multiplies by (1 + stat). So a stated 150% shows up as 2.5 x , exactly like a panel crit damage of 0.5 shows
        // up as 1.5 x . Reading the field as "the multiplier" would have been a silent 1.5 vs 2.5 disagreement.
        Assertions.assertEquals(1 + 1.5, fixed / normal, 1e-3,
                "…and by exactly the stated crit damage (150% means ×2.5 in this engine's convention)");
    }

    /**
     * The stated crit damage is what applies, and the panel's own {@code CRIT_ATTACK} is <b>not</b> it.
     *
     * <p>Note: The precondition is the evidence: her base crit damage is 0.5 (so the case cannot pass by accident), while
     * the rule states 1.5 - and the measured ratio must be 1.5.
     */
    @Test
    public void theStatedCritDamageWinsOverTheStat() {
        Character hero = CharacterFactory.create(MARCH, LEVEL);
        double stat = hero.getAttribute(AttributeType.CRIT_ATTACK).get();
        Assertions.assertNotEquals(1.5, stat, 1e-9,
                "precondition: the panel's crit damage is NOT the stated number, so the ratio below cannot be a "
                        + "coincidence");

        double normal = damage(null, null);
        double fixed = damage(1.0, 1.5);

        Assertions.assertEquals(1 + 1.5, fixed / normal, 1e-3,
                "the sentence states 150%, so the panel's own crit damage (" + stat
                        + ") is not what it uses (×2.5, not ×1.5)");
    }

    /**
     * The shape is refused at load: a crit damage with no rate, a rate that is not 1.0, a non-positive crit damage.
     *
     * <p>Note: {@code crit_rate} ALONE is legal since the rate-only sentence landed; the readings it must produce are
     * pinned below.
     */
    @Test
    public void theShapeIsRefusedAtLoad() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> table(rule(null, 1.5)),
                "a crit damage without a rate says which number to use for a roll nobody described");
        Assertions.assertThrows(IllegalArgumentException.class, () -> table(rule(0.5, 1.5)),
                "a probabilistic rate is the CRIT_CHANCE attribute, not this");
        Assertions.assertThrows(IllegalArgumentException.class, () -> table(rule(1.0, 0.0)), "not a crit damage");
    }

    /**
     * {@code crit_rate: 1} alone: the roll does not happen and the crit damage stays the attacker's own sheet.
     *
     * <p>Note: The precondition is the evidence, as in the stated-pair case: her panel crit damage is not 1.5, so the
     * ratio cannot be a coincidence.
     */
    @Test
    public void theRateAloneCritsWithTheAttackersOwnCritDamage() {
        Character hero = CharacterFactory.create(MARCH, LEVEL);
        double stat = hero.getAttribute(AttributeType.CRIT_ATTACK).get();

        double normal = damage(null, null);
        double rateOnly = damage(1.0, null);

        Assertions.assertEquals(1 + stat, rateOnly / normal, 1e-3,
                "the sentence fixes the RATE only, so the crit damage is the panel's own " + stat);
    }

    /**
     * A fixed rate does not consult the dice at all: a roll that would fail and one that would succeed settle the same
     * number, while the ROLLED instance moves with them (the control half).
     */
    @Test
    public void theFixedRateDoesNotRoll() {
        double rateOnlyFailingRoll = damage(1.0, null, BattleFixture.alwaysRoll(0.999));
        double rateOnlySucceedingRoll = damage(1.0, null, BattleFixture.alwaysRoll(0.0));
        double rolledFailingRoll = damage(null, null, BattleFixture.alwaysRoll(0.999));
        double rolledSucceedingRoll = damage(null, null, BattleFixture.alwaysRoll(0.0));

        Assertions.assertAll(
                () -> Assertions.assertEquals(rateOnlyFailingRoll, rateOnlySucceedingRoll, EPS,
                        "a fixed rate settles the same number whatever the dice say"),
                () -> Assertions.assertTrue(rolledSucceedingRoll > rolledFailingRoll,
                        "control: the rolled instance DOES move with the dice (" + rolledFailingRoll + " vs "
                                + rolledSucceedingRoll + ")"));
    }

    /**
     * {@code crit_rate: 0} alone: never crits, and the dice that would have critted do not get a say.
     */
    @Test
    public void theRateAloneNeverCritsAtZero() {
        double normal = damage(null, null);
        double zeroRate = damage(0.0, null, BattleFixture.alwaysRoll(0.0));

        Assertions.assertEquals(normal, zeroRate, EPS,
                "a fixed 0% rate settles the non-crit number even when the dice would have critted");
    }

    /**
     * An instance-level crit-damage rider still applies to a rate-only instance: the crit damage is read after
     * {@code DEALING_DAMAGE}, which is what resolving it at construction would silently drop.
     */
    @Test
    public void theRateAloneStillTakesAnInstanceCritDamageRider() {
        Character hero = CharacterFactory.create(MARCH, LEVEL);
        double stat = hero.getAttribute(AttributeType.CRIT_ATTACK).get();

        double normal = damage(null, null);
        double withRider = damage(1.0, null, fixed(), List.of(critDamageRider(0.6)));

        Assertions.assertEquals(1 + stat + 0.6, withRider / normal, 1e-3,
                "the rider fired on DEALING_DAMAGE, so the crit damage is read after it (panel " + stat + " + 0.6)");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /**
     * A rule-driven attack from her ultimate's row, settled, measured as the enemy's HP loss.
     */
    private static double damage(Double critRate, Double critDamage) {
        return damage(critRate, critDamage, fixed());
    }

    private static double damage(Double critRate, Double critDamage, Random rng) {
        return damage(critRate, critDamage, rng, List.of());
    }

    private static double damage(Double critRate, Double critDamage, Random rng, List<TriggerSpec> extraRules) {
        Character hero = CharacterFactory.create(MARCH, LEVEL);
        List<TriggerSpec> rules = new ArrayList<>(extraRules);
        rules.add(rule(critRate, critDamage));
        hero.setTriggerTable(new TriggerTable(MARCH, rules));
        Enemy enemy = BattleFixture.monster();
        enemy.setAttribute(AttributeType.EFFECT_RESISTANCE, new DoubleValue(0));
        Battle battle = new Battle(List.of(hero), List.of(enemy), rng);
        battle.startBattle();

        double before = enemy.getCurrentHp();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, hero, enemy, 0, 0));
        return before - enemy.getCurrentHp();
    }

    /**
     * An instance-scoped crit-damage rider: "this hit's crit damage is raised by {@code percent}", the shape 1220's
     * trace uses.
     */
    private static TriggerSpec critDamageRider(double percent) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "MODIFY_ATTR");
        TriggerSpecs.set(effect, "attribute", "CRIT_ATTACK");
        TriggerSpecs.set(effect, "percent", percent);
        TriggerSpecs.set(effect, "instance", true);
        TriggerSpecs.set(effect, "permanent", true);
        TriggerSpecs.set(effect, "target", "self");
        return TriggerSpecs.rule(TriggerEvent.DEALING_DAMAGE.value(), List.of("actor == self"), effect);
    }

    private static TriggerSpec rule(Double critRate, Double critDamage) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "DAMAGE");
        TriggerSpecs.set(effect, "skill", "ULTRA");
        TriggerSpecs.set(effect, "damageParam", 0);
        TriggerSpecs.set(effect, "critRate", critRate);
        TriggerSpecs.set(effect, "critDamage", critDamage);
        TriggerSpecs.set(effect, "target", "target");
        return TriggerSpecs.rule(TriggerEvent.ALLY_ATTACK.value(), null, effect);
    }

    private static TriggerTable table(TriggerSpec rule) {
        return new TriggerTable(MARCH, List.of(rule));
    }

    /**
     * An RNG that never rolls a crit on its own -- so anything that crits did so because it was told to.
     */
    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.999);
    }
}
