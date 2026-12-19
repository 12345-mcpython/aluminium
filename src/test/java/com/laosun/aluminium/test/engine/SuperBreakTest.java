package com.laosun.aluminium.test.engine;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.StubEnemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.utils.CharacterFactory;
import com.laosun.aluminium.model.DoubleValue;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * The pair the biggest remaining family needs: the <b>"弱点击破状态"</b> condition and the
 * <b>toughness to super-break conversion</b> ({@code SUPER_BREAK}).
 *
 * <p>"对处于<b>弱点击破状态</b>的敌方目标造成伤害后，会将本次伤害的<b>削韧值</b>转化为 1 次 X% 的超击破伤害" (1321's clauses, and the
 * half of 8006's ultimate that was registered) - neither half has a reader without the other, which is why they landed
 * together.
 *
 * <p><b>What is pinned here.</b> That breaking really flips the state on and off, that the conversion lands exactly on
 * broken targets and only there, and that the op refuses to attach anywhere but {@code DEALING_DAMAGE}.
 */
public class SuperBreakTest {
    private static final int CID = 1321;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * The state tracks the toughness bar: false while it stands, true once it is emptied.
     */
    @Test
    public void theBrokenStateFollowsTheToughnessBar() {
        Char enemy = strongEnemy();
        Assertions.assertFalse(enemy.enemy.getBuffManager().hasState("break:weakness"), "a healthy enemy is not broken");

        enemy.breakIt();

        Assertions.assertTrue(enemy.enemy.getBuffManager().hasState("break:weakness"),
                "「韧性被削减至 0」 (toughness is reduced to 0) is what the state means -- it is a fact about the field, not a buff anyone applied");
        Assertions.assertFalse(CharacterFactory.create(ALLY, LEVEL).getBuffManager().hasState("break:weakness"),
                "…and a character is never in it");
    }

    /**
     * Note: The conversion lands on a broken target and nowhere else.
     */
    @Test
    public void theConversionLandsOnlyOnBrokenTargets() {
        double plain = damageWith(false, rule(2.0));
        double converted = damageWith(true, rule(2.0));
        double brokenWithoutRule = damageWith(true, null);

        Assertions.assertTrue(brokenWithoutRule > 0, "precondition: the attack lands");
        // ⚠ The healthy target takes the toughness damage reduction and the broken one does not, so the healthy reading is
        // the broken one DISCOUNTED by it - the rule itself still adds nothing (the author's ruling; the conversion needs
        // 「处于弱点击破状态」).
        Assertions.assertEquals(brokenWithoutRule * (1 - com.laosun.aluminium.content.Constant.TOUGHNESS_DAMAGE_REDUCTION),
                plain, 1e-6,
                "the same rule against a HEALTHY target adds nothing beyond the toughness reduction that target takes: ");
        Assertions.assertTrue(converted > brokenWithoutRule,
                "against a broken target the same attack is followed by the converted super-break instance");
    }

    /**
     * Note: The magnitude is the instance's toughness reduction, not its damage: doubling the percentage doubles the extra.
     */
    @Test
    public void theConversionScalesWithTheStanceValue() {
        double once = damageWith(true, rule(1.0));
        double twice = damageWith(true, rule(2.0));
        double none = damageWith(true, null);

        Assertions.assertEquals(2 * (once - none), twice - none, 1.0,
                "\"converted into 1 instance of X% Super Break DMG\" (「转化为 1 次 X% 的超击破伤害」): the extra damage is proportional to X (and to the Toughness Reduction (削韧值), which is the same "
                        + "in both runs)");
    }

    /**
     * The conversion uses the attack's actor (not the rule owner's panel) and the real super-break formula; it is
     * also a SUPER_BREAK instance, so the damage-boost zone does not double it.
     */
    @Test
    public void theConvertedHitUsesTheAttackerAndTheRealSuperBreakFormula() {
        ActorRun plain = actorRun(true, false);
        ActorRun plainNoRule = actorRun(false, false);
        ActorRun boosted = actorRun(true, true);
        ActorRun boostedNoRule = actorRun(false, true);
        double extraPlain = plain.loss - plainNoRule.loss;
        double extraBoosted = boosted.loss - boostedNoRule.loss;

        double breakBase = com.laosun.aluminium.damage.BreakDamageCalculator.breakBaseOf(plain.actor);
        double stance = plain.actor.getSkills().get(SkillType.COMMON).getData().getStanceList().single();
        double breakEffect = plain.actor.getAttribute(AttributeType.BREAKING_EFFECT).get();
        double efficiency = plain.actor.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get();
        double expected = breakBase * (1 + breakEffect) * stance * (1 + efficiency);

        Assertions.assertEquals(expected, extraPlain, 1e-6,
                "the converted instance is breakBase x (1 + BE) x toughness reduction x conversion share, "
                        + "read from the ATTACKER (1002), not from the rule owner (1003)");
        Assertions.assertEquals(extraPlain, extraBoosted, 1e-6,
                "a SUPER_BREAK instance ignores the damage-boost zone (ALL_DAMAGE_TYPE_BOOST)");
    }

    /**
     * Note: The op is refused anywhere but DEALING_DAMAGE: it reads the instance being settled.
     */
    @Test
    public void theOpIsRefusedOnOtherEvents() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "SUPER_BREAK");
        TriggerSpecs.set(effect, "percent", 2.0);
        TriggerSpecs.set(effect, "target", "target");
        TriggerSpec wrongEvent = TriggerSpecs.rule("BATTLE_START", List.of("hp_percent >= 0"), effect);

        IllegalArgumentException refused = Assertions.assertThrows(IllegalArgumentException.class,
                () -> new TriggerTable(CID, List.of(wrongEvent)));
        Assertions.assertTrue(refused.getMessage().contains("DEALING_DAMAGE"), refused.getMessage());
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private static TriggerSpec rule(double percent) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "SUPER_BREAK");
        TriggerSpecs.set(effect, "percent", percent);
        TriggerSpecs.set(effect, "target", "target");
        return TriggerSpecs.rule("DEALING_DAMAGE", List.of("target has_state break:weakness"), effect);
    }

    /**
     * Settles her basic attack against a (optionally broken) weak enemy and reports the damage it did.
     */
    private static double damageWith(boolean broken, TriggerSpec extra) {
        Char c = strongEnemy();
        if (broken) {
            c.breakIt();
        }
        List<TriggerSpec> specs = extra == null ? List.of() : List.of(extra);
        c.hero.setTriggerTable(new TriggerTable(CID, specs));
        c.battle.setCurrentMove(null);
        double before = c.enemy.getCurrentHp();
        c.battle.castImmediate(c.hero.getSkills().get(SkillType.COMMON), c.hero, List.of(c.enemy));
        return before - c.enemy.getCurrentHp();
    }

    /**
     * A hero, a battle and an enemy that the hero's element can actually reduce.
     */
    private static Char strongEnemy() {
        Character hero = CharacterFactory.create(CID, LEVEL);
        DamageElement element = hero.getSkills().get(SkillType.COMMON).getData().getElement();
        // Note: The candidate is BROKEN by this fixture, so it has to survive its own break damage: an earlier version
        // took the first element-weak id and happened to survive by a narrow margin (break base 3103against 16498
        // Max HP), which made the test fail the moment anything raised that damage -- e.g. a 20% resistance reduction,
        // measured (the fixture's hero is 1321, whose aura reduces enemies' resistance). Picking the
        // element-weak candidate with the LARGEST Max HP is what makes the fixture say what it means.
        // A super-break hit now carries the real break formula, so the fixture must survive it: a real
        // monster would die and clamp the two readings the scaling case compares.
        Enemy enemy = StubEnemy.named("super-break-dummy")
                .withHealth(10_000_000)
                .withDefence(0)
                .withToughness(100)
                .weakTo(element)
                .build();
        Battle battle = BattleFixture.started(List.of(hero, CharacterFactory.create(ALLY, LEVEL)), List.of(enemy), fixed());
        return new Char(hero, enemy, battle);
    }

    private record Char(Character hero, Enemy enemy, Battle battle) {
        /**
         * Empties the toughness bar through the engine's own entry point.
         */
        private void breakIt() {
            DamageElement element = hero.getSkills().get(SkillType.COMMON).getData().getElement();
            battle.reduceToughness(hero, enemy, element, 999);
        }
    }

    private record ActorRun(Character actor, Enemy enemy, Battle battle, double loss) {
    }

    /**
     * One ally attacks from another character's table: the owner is 1003, the attacker is 1002 with +100% Break Effect.
     */
    private static ActorRun actorRun(boolean withRule, boolean boosted) {
        Character owner = CharacterFactory.create(1003, LEVEL);
        Character actor = CharacterFactory.create(1002, LEVEL);
        actor.getAttribute(AttributeType.BREAKING_EFFECT).addModifier(DoubleValue.Modifier.pure(1.0));
        if (boosted) {
            actor.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).addModifier(DoubleValue.Modifier.pure(1.0));
        }
        DamageElement element = actor.getSkills().get(SkillType.COMMON).getData().getElement();
        Enemy enemy = StubEnemy.named("super-break-actor-dummy")
                .withHealth(10_000_000)
                .withDefence(0)
                .withToughness(100)
                .weakTo(element)
                .build();
        owner.setTriggerTable(new TriggerTable(1003, withRule ? List.of(rule(1.0)) : List.of()));
        actor.setTriggerTable(new TriggerTable(1002, List.of()));
        Battle battle = BattleFixture.started(List.of(owner, actor), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.reduceToughness(actor, enemy, element, 999);
        double before = enemy.getCurrentHp();
        battle.castImmediate(actor.getSkills().get(SkillType.COMMON), actor, List.of(enemy));
        return new ActorRun(actor, enemy, battle, before - enemy.getCurrentHp());
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}
