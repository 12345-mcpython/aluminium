package com.laosun.aluminium.test.engine;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.beans.EffectSpec;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DebuffClass;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.buff.ClassResistBuff;
import com.laosun.aluminium.buff.ControlBuff;
import com.laosun.aluminium.buff.DotBuff;
import com.laosun.aluminium.buff.TauntBuff;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TestTurns;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * "the probability of resisting <b>control-class</b> debuffs is increased by 35%" / "immune to <b>control-class</b> debuffs" - protection against a whole <b>family</b>.
 *
 * <p><b>Why the vocabulary needed it.</b> The engine could already be resistant to <i>one named state</i>
 * ({@code STAT_CTRL_Frozen} and friends, straight from a monster's own data). The corpus asks for something else:
 * 8 of the 9 documents say a unit is <b>immune to the control class</b> (Mydei (万敌)'s [血仇], Khaslana (卡厄斯兰那), Evernight (长夜月)'s memosprite
 * "长夜", Silver Wolf LV.999 (银狼LV.999)'s [防火墙], Little Ica (小伊卡) ...) and two more say it is <b>35% / 50% more likely to resist</b> a class
 * (Clara (克拉拉) Under Protection (守护), 1008 Tenacity (坚韧)). A list of keys cannot say that - a control written tomorrow would fall outside the list.
 *
 * <p><b>One mechanism, both spellings.</b> A class resistance multiplies the remaining chance by {@code 1 - r}, so
 * {@code percent: 0.35} is "increased by 35%" and {@code percent: 1.0} is immunity - the same mechanic at its limit, which is why
 * one op covers both.
 *
 * <p>Note: The roll lives in {@code Battle.tryApplyDebuff} and happens <b>even when a rule states no probability</b>: an
 * unstated chance is a 100% <i>base</i> chance, and without that rule every "immune to control-class debuffs" clause would have been
 * silently ineffective against exactly the controls the documents write without a number.
 *
 * <p>Note: <b>What the corpus says about the class itself</b>: "control-class debuffs" is defined
 * <b>in the documents</b>, 28 times, always as the same twelve names (Frozen, Entanglement, Imprisonment, Domination, Enraged Noise, Strong Shock, Strange Dream, Binding,
 * Fear, Action Lock, Blissful Puppet, Grudgefire Burning). That is why this is a <i>class</i> and not a list of resistance keys - the list is
 * the game's, it is long, and it grows with the next character. It is also why Taunt is <b>not</b> covered (it is in
 * none of the twelve) and why the class protects against exactly what the engine can apply today (three of the
 * twelve; the rest are registered).
 *
 * <p><b>L3:</b> the clauses that share a fixture are grouped into the four scenarios below, one {@code assertAll}
 * per scenario so a failing clause still names itself. The taunt's own effect-resistance roll and the two load-time
 * rejection paths stay their own tests: an {@code assertThrows} is not a positive clause and must not hide behind one.
 */
public class DebuffResistTest {
    private static final double EPS = 1e-9;

    private static final int OWNER = 1002;
    private static final int LEVEL = 80;

    /**
     * Note: Not 1002011. That one is Ice Edge (冰锋), whose own data carries {@code STAT_CTRL_Frozen = 1.0} - a "the state lands"
     * assertion on it would pass for the wrong reason: immunity would be indistinguishable
     * from the monster's data. 1003010 has no specific resistances, like {@code ControlTest}'s landing cases.
     */
    private static final int MONSTER = 1003010;

    /**
     * The arithmetic, driven through the real pipeline with a <b>pinned generator</b>.
     *
     * <p>With the base chance at 1.0 and the enemy's effect resistance at 0, the roll is {@code rng < (1 - classResistance)}: a
     * generator that always answers 0.therefore lands with no resistance, and fails to land at 0.35 (0.65 left) or
     * 1.0 (nothing left). That is the whole claim - and it fails if the resistance is added anywhere but the roll.
     */
    @Test
    public void theClassResistanceRemovesThatShareOfTheChance() {
        Assertions.assertAll(
                () -> Assertions.assertTrue(freezeLands(0.0, 0.7), "no resistance: 0.7 < 1.0, so it lands"),
                () -> Assertions.assertFalse(freezeLands(0.35, 0.7), "35% resisted leaves 0.65, and 0.7 is above it"),
                () -> Assertions.assertTrue(freezeLands(0.35, 0.6), "…while 0.6 is below 0.65 and therefore still lands"),
                () -> Assertions.assertFalse(freezeLands(1.0, 0.0), "1.0 is immunity: nothing lands, not even on a 0 roll"));
    }

    /**
     * What a class immunity covers: exactly the control class, and nothing else.
     *
     * <p>Three clauses on the one fixture (a rule granting a full {@code percent: 1.0} class resistance): a burn is
     * damage-over-time, not control; a control the rule states <b>no</b> probability for is still rolled and stopped;
     * and Taunt, which is in no class, is left alone. (The taunt's own roll is a separate case below.)
     */
    @Test
    public void aClassImmunityCoversExactlyTheControlClass() {
        Fixture burn = new Fixture(0.0, resist(1.0), TriggerSpecs.dot("Fire", 500.0, null, null, 2, null));
        burn.fire();

        Fixture unstatedControl = new Fixture(0.0, resist(1.0),
                TriggerSpecs.applyControl("ctrl:frozen", 1, null, "target"));
        unstatedControl.fire();

        Fixture taunt = new Fixture(0.0, resist(1.0), TriggerSpecs.taunt(1));
        taunt.fire();

        Assertions.assertAll(
                () -> Assertions.assertEquals(1, burn.enemy.getBuffManager().countBuffs(DotBuff.class),
                        "「immune to control-class debuffs」 is about control, and a burn is damage-over-time class"),
                () -> Assertions.assertEquals(0, unstatedControl.enemy.getBuffManager().countBuffs(ControlBuff.class),
                        "a control the rule states no probability for is still stopped"),
                () -> Assertions.assertFalse(unstatedControl.enemy.getBuffManager().hasState("ctrl:frozen"),
                        "and the frozen state is not there"),
                () -> Assertions.assertTrue(unstatedControl.enemy.getBuffManager().canAct(),
                        "and the victim keeps its turn"),
                () -> Assertions.assertEquals(1, taunt.enemy.getBuffManager().countBuffs(TauntBuff.class),
                        "Taunt is in no class, so 「immune to the control class」 leaves it alone — the documents' 12-name list does not "
                                + "include it"));
    }

    /**
     * How several contributions of one class relate: they <b>add</b> (35% + 35% = 70%, and 105% is still total),
     * and each is identified by (class, <b>applier</b>) — a re-application from one applier refreshes <b>its own</b>
     * contribution instead of adding a second one, while the other applier's stands.
     *
     * <p>That is what keeps Clara (克拉拉)'s permanent 35% ward alive when a one-turn [防火墙] (Firewall)-style
     * immunity lands on her and later expires: with class alone as the identity, the timed 100% would replace the
     * trace and take it with it. The numbers below are chosen so a fourth buff would be visible (0.2 + 0.3 = 0.5,
     * and 0.2 + 0.3 + 0.2 = 0.).
     */
    @Test
    public void classResistanceContributionsAddAndRefreshPerApplier() {
        // Two appliers add: 35% + 35% is 70%, not two independent rolls (a different curve); a third clamps at total.
        Fixture adding = new Fixture();
        adding.resist(DebuffClass.CONTROL, 0.35, adding.owner);
        adding.resist(DebuffClass.CONTROL, 0.35, adding.applier(2));
        double afterTwoAppliers = adding.enemy.getBuffManager().debuffResistOf(DebuffClass.CONTROL);
        adding.resist(DebuffClass.CONTROL, 0.35, adding.applier(3));
        double afterThreeAppliers = adding.enemy.getBuffManager().debuffResistOf(DebuffClass.CONTROL);
        double otherClass = adding.enemy.getBuffManager().debuffResistOf(DebuffClass.DOT);

        // Identity is the applier: the same one again refreshes its own number, a stronger one replaces it.
        Fixture refreshing = new Fixture();
        refreshing.resist(DebuffClass.CONTROL, 0.2, refreshing.owner);
        refreshing.resist(DebuffClass.CONTROL, 0.3, refreshing.applier(2));
        double afterTwoContributors = refreshing.enemy.getBuffManager().debuffResistOf(DebuffClass.CONTROL);
        refreshing.resist(DebuffClass.CONTROL, 0.2, refreshing.owner);
        double afterSameApplier = refreshing.enemy.getBuffManager().debuffResistOf(DebuffClass.CONTROL);
        int buffsAfterSameApplier = refreshing.enemy.getBuffManager().countBuffs(ClassResistBuff.class);
        refreshing.resist(DebuffClass.CONTROL, 0.6, refreshing.applier(2));
        double afterStrongerApplier = refreshing.enemy.getBuffManager().debuffResistOf(DebuffClass.CONTROL);
        int buffsAfterStrongerApplier = refreshing.enemy.getBuffManager().countBuffs(ClassResistBuff.class);

        Assertions.assertAll(
                () -> Assertions.assertEquals(0.7, afterTwoAppliers, EPS, "35% + 35% adds to 70%"),
                () -> Assertions.assertEquals(1.0, afterThreeAppliers, EPS,
                        "0.35 × 3 = 1.05, and a resistance beyond total is still total"),
                () -> Assertions.assertEquals(0.0, otherClass, EPS, "the other class is untouched"),
                () -> Assertions.assertEquals(0.5, afterTwoContributors, EPS, "0.2 + 0.3 = 0.5"),
                () -> Assertions.assertEquals(0.5, afterSameApplier, EPS,
                        "the same applier again is a refresh, not a second contribution"),
                () -> Assertions.assertEquals(2, buffsAfterSameApplier, "the refresh did not add a buff"),
                () -> Assertions.assertEquals(0.8, afterStrongerApplier, EPS,
                        "…and a stronger one from that applier replaces its own previous number"),
                () -> Assertions.assertEquals(2, buffsAfterStrongerApplier,
                        "still one contribution per applier"));
    }

    /**
     * A class resistance is a <b>positive</b> buff with a duration: a timed one expires on its carrier's turns, a
     * permanent one is never ticked and holds for the whole fight, and "removes N negative effects" must not take
     * either off.
     */
    @Test
    public void aClassResistanceIsAPositiveBuffWithADuration() {
        // A timed resistance expires on its carrier's turns, like every other timed buff.
        Fixture timed = new Fixture(0.0, resist(1.0, 1));
        timed.fire();
        double whileTimed = timed.enemy.getBuffManager().debuffResistOf(DebuffClass.CONTROL);
        TestTurns.take(timed.battle, timed.enemy);
        double afterTick = timed.enemy.getBuffManager().debuffResistOf(DebuffClass.CONTROL);

        // A permanent one is never ticked, so it holds for the whole fight.
        Fixture permanent = new Fixture(0.0, resistPermanent(0.35));
        permanent.fire();
        TestTurns.take(permanent.battle, permanent.enemy);
        TestTurns.take(permanent.battle, permanent.enemy);
        double afterTwoTurns = permanent.enemy.getBuffManager().debuffResistOf(DebuffClass.CONTROL);

        // It is a positive effect on its bearer, so a cleanse ignores it.
        Fixture positive = new Fixture(0.0, resist(0.35));
        positive.fire();
        int debuffs = positive.enemy.getBuffManager().debuffCount();
        int cleansed = positive.enemy.getBuffManager().removeDebuffs(1);
        double stillCarried = positive.enemy.getBuffManager().debuffResistOf(DebuffClass.CONTROL);

        Assertions.assertAll(
                () -> Assertions.assertEquals(1.0, whileTimed, EPS,
                        "「while in the [internal:1506/firewall] (Firewall) state ... immune」 is up when granted"),
                () -> Assertions.assertEquals(0.0, afterTick, EPS,
                        "「while in the [internal:1506/firewall] (Firewall) state ... immune」 lasts a turn — a buff covers both that and a permanent trace"),
                () -> Assertions.assertEquals(0.35, afterTwoTurns, EPS, "a permanent trace is never ticked"),
                () -> Assertions.assertEquals(0, debuffs, "carrying it is good for you"),
                () -> Assertions.assertEquals(0, cleansed, "so a cleanse ignores it"),
                () -> Assertions.assertEquals(0.35, stillCarried, EPS, "and the resistance is still there"));
    }

    /**
     * Note: The taunt goes through the same pipeline now.
     *
     * <p>"makes the target enter the taunted state" states no probability, i.e. a 100% <b>base</b> chance - which the game still runs through
     * effect hit rate / effect resistance. No document says the marker is unconditional, and the roll is
     * pinned here by giving the victim full effect resistance.
     */
    @Test
    public void theTauntIsRolledLikeEveryOtherNegativeState() {
        Fixture f = new Fixture(0.0, TriggerSpecs.taunt(1));
        f.enemy.setAttribute(AttributeType.EFFECT_RESISTANCE, new DoubleValue(1.0));

        f.fire();

        Assertions.assertEquals(0, f.enemy.getBuffManager().countBuffs(TauntBuff.class),
                "an unconditional marker would still be there -- the roll is what keeps it out");
    }

    // ==================================================================
    // Fail fast
    // ==================================================================

    @Test
    public void theClassMustBeOneTheDocumentsName() {
        // CORRECTED (2026-10-18): omission used to be refused here. It is now MEANINGFUL for RESIST_DEBUFF --
        // 「免疫负面效果」 (1409's 小伊卡) names no family, and a null class covers every family INCLUDING the states
        // that belong to none. What must still fail is a class the documents do not name (the case below), which is
        // the misspelling this check exists to catch.
        Assertions.assertDoesNotThrow(() -> tableOf(resistEffect(null, 0.35, 1, null)),
                "a RESIST_DEBUFF with no kind is the any-family spelling");

        IllegalArgumentException unknown = Assertions.assertThrows(IllegalArgumentException.class,
                () -> tableOf(resistEffect("debuff", 0.35, 1, null)));
        Assertions.assertTrue(unknown.getMessage().contains("debuff"), unknown.getMessage());
        Assertions.assertTrue(unknown.getMessage().contains("control"), "the message lists the known classes");
    }

    @Test
    public void theResistanceMustBeAFractionOfOne() {
        IllegalArgumentException zero = Assertions.assertThrows(IllegalArgumentException.class,
                () -> tableOf(resistEffect("control", 0.0, 1, null)));
        Assertions.assertTrue(zero.getMessage().contains("percent"), zero.getMessage());

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> tableOf(resistEffect("control", 1.5, 1, null)), "more than total is not a probability");
    }

    // ==================================================================
    // helpers
    // ==================================================================

    /**
     * Whether a control lands on the fixture's enemy, with a class resistance standing and a pinned generator.
     *
     * <p>Note: effect resistance = 0 and effect hit rate = +100% so that "a certain base chance" really is certain: otherwise the case would
     * be measuring Ice Edge's own data. The generator is the only randomness left, which is what makes the boundary
     * (0.65 vs 0.) an assertion instead of a coin flip.
     */
    private static boolean freezeLands(double classResist, double roll) {
        Fixture f = new Fixture(roll, TriggerSpecs.applyControl("ctrl:frozen", 1, null, "target"));
        if (classResist > 0) {
            f.resist(DebuffClass.CONTROL, classResist);
        }
        f.fire();
        return f.enemy.getBuffManager().hasState("ctrl:frozen");
    }

    /**
     * One battle: the rule under test fires at the enemy, whose own numbers are stated rather than inherited.
     */
    private static final class Fixture {
        private final Character owner;
        private final Enemy enemy;
        private final Battle battle;

        /**
         * Stand-in appliers for the cases about how two contributions relate; see {@link #applier(int)}.
         */
        private final List<CanHit> standIns = new ArrayList<>();

        private Fixture(double roll, EffectSpec... effects) {
            this.owner = CharacterFactory.create(OWNER, LEVEL);
            this.owner.setAttribute(AttributeType.EFFECT_HIT_RATE, new DoubleValue(1.0));
            this.enemy = EnemyFactory.create(MONSTER, 90, 1);
            this.enemy.setAttribute(AttributeType.EFFECT_RESISTANCE, new DoubleValue(0));
            this.owner.setTriggerTable(effects.length == 0
                    ? new TriggerTable(OWNER, List.of())
                    : new TriggerTable(OWNER, List.of(TriggerSpecs.rule("ALLY_ATTACK", null, effects))));
            this.battle = new Battle(List.of(owner), List.of(enemy), fixed(roll));
            battle.startBattle();
        }

        private Fixture() {
            this(0.0, new EffectSpec[0]);
        }

        /**
         * Attaches a class resistance directly, for the cases that are about the resistance itself.
         */
        private void resist(DebuffClass kind, double percent) {
            resist(kind, percent, owner);
        }

        /**
         * Attaches one <b>contribution</b> from a named applier - the pair {@code ClassResistBuff} is identified by.
         *
         * @param source who grants it; a stand-in is enough, because nothing but its identity is ever compared
         */
        private void resist(DebuffClass kind, double percent, CanHit source) {
            ClassResistBuff buff = new ClassResistBuff(kind, percent, 5);
            buff.setSource(source);
            enemy.getBuffManager().addBuff(buff);
        }

        /**
         * A stand-in applier, <b>cached by index</b>: it never enters the battle, because only its identity matters.
         *
         * <p>Note: The cache is the point. {@code applier(2) == applier(2)} has to hold, or a rule about "the same
         * applier again refreshes" would be measuring two different ones.
         */
        private CanHit applier(int index) {
            while (standIns.size() < index) {
                standIns.add(EnemyFactory.create(MONSTER, 90, standIns.size() + 1));
            }
            return standIns.get(index - 1);
        }

        private int fire() {
            return battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, owner, enemy, 1, 0));
        }

        /**
         * A generator that always answers the same value, so a roll becomes an assertion.
         */
        private static Random fixed(double value) {
            return BattleFixture.alwaysRoll(value);
        }
    }

    /**
     * A {@code RESIST_DEBUFF} for the control class.
     */
    private static EffectSpec resist(double percent) {
        return resistEffect("control", percent, 1, null);
    }

    private static EffectSpec resist(double percent, int turns) {
        return resistEffect("control", percent, turns, null);
    }

    private static EffectSpec resistPermanent(double percent) {
        return resistEffect("control", percent, null, true);
    }

    /**
     * A {@code RESIST_DEBUFF} effect.
     *
     * @param kind      {@code "control"} / {@code "dot"}, or {@code null} to leave the field out
     * @param percent   the resistance fraction
     * @param turns     the duration, or {@code null} when {@code permanent} is used
     * @param permanent {@code true} for "the whole battle", or {@code null}
     */
    private static EffectSpec resistEffect(String kind, double percent, Integer turns, Boolean permanent) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "RESIST_DEBUFF");
        TriggerSpecs.set(effect, "kind", kind);
        TriggerSpecs.set(effect, "percent", percent);
        TriggerSpecs.set(effect, "turns", turns);
        TriggerSpecs.set(effect, "permanent", permanent);
        // Defaulted to the event's subject: "resists ..." protects the unit the rule is about, and self (the engine's
        // default when no target is stated) is invisible in a one-unit fixture.
        TriggerSpecs.set(effect, "target", "target");
        return effect;
    }

    /**
     * Compiles one effect into a table, which is where its validation runs.
     */
    private static TriggerTable tableOf(EffectSpec effect) {
        return new TriggerTable(OWNER, List.of(TriggerSpecs.rule("ALLY_ATTACK", null, effect)));
    }
}
