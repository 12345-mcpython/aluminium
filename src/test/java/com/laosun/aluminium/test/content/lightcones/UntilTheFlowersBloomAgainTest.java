package com.laosun.aluminium.test.content.lightcones;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.TriggerEvent;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.*;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Light cone 23058: while the wearer casts an ELATION skill, every enemy takes 15% more damage for 2 turns (its crit
 * damage / energy / energy-cap clauses are the row's and are registered).
 *
 * <p>The op is {@code MODIFY_DAMAGE_TAKEN} WITHOUT a damage type: the sentence says "受到的伤害", not elation damage --
 * unlike 21064, which names elation explicitly. The reading compares an ORDINARY instance, so a wrong damage_type
 * scoping would show up.
 *
 * <p>Its energy clause reads 邂逅于下一个花季 (23058): 「能量恢复效率提高 #4%。装备者的能量上限大于 120 时，每超出 10 点能量上限额外使能量恢复效率
 * 提高 #6%，最多计入 360 点超出的能量上限」. <b>What it needed.</b> Two things. First, the two shares must ADD; two same-attribute
 * {@code MODIFY_ATTR}s with no name replace each other (measured), so both effects carry the same {@code buff} name and
 * {@code max_stacks} - they are then two stackable instances and add. Second, the stair counts a cap that is not an attribute,
 * so the interpreter's {@code counterValue} gained {@code max_energy}.
 *
 * <p>Threshold: 「大于 120」 means 120 exactly is still zero layers (the same "above the line" arithmetic as 23001).
 */
public class UntilTheFlowersBloomAgainTest {
    private static final int CONE = 23058;
    private static final int WEARER = 1205;
    private static final int LEVEL = 80;
    private static final double SHARE = 0.15;
    private static final int CONE_WEARER = 1002;

    private Character wearer;
    private Enemy enemy;

    private Battle battle(boolean withCone) {
        wearer = withCone
                ? CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(CONE, LEVEL, false, 1))
                : CharacterFactory.create(WEARER, LEVEL);
        wearer.getAttribute(AttributeType.CRIT_CHANCE)
                .addModifier(DoubleValue.Modifier.pure(-1.0, DoubleValue.Modifier.ModifierSource.BUFF, 230580));
        enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(wearer), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        return battle;
    }

    private double ordinaryHit(Battle battle) {
        return battle.applyDamage(enemy, new Damage(wearer, enemy, DamageElement.FIRE, DamageType.NORMAL, 1000));
    }

    private void elationCast(Battle battle, SkillCategory category) {
        var skill = wearer.getSkills().values().iterator().next();
        var token = battle.beginCast(skill, wearer);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.CAST_SETUP, wearer, enemy, 0, 0, category, 0, 0, java.util.List.of()));
        battle.endCastOutcome();
        battle.endCast(token);
    }

    @Test
    public void anElationCastRaisesOrdinaryDamageTakenToo() {
        Battle battle = battle(true);
        double before = ordinaryHit(battle);
        elationCast(battle, SkillCategory.ELATION_DAMAGE);
        double after = ordinaryHit(battle);
        System.out.println("[23058] ordinary instance before=" + before + " after=" + after
                + " ratio=" + (after / before));
        Assertions.assertEquals(1 + SHARE, after / before, 1e-6,
                "the sentence says DMG taken (受到的伤害) -- 15% on EVERY damage type, not elation only");
    }

    @Test
    public void aNonElationCastDoesNot() {
        Battle battle = battle(true);
        double before = ordinaryHit(battle);
        elationCast(battle, SkillCategory.ULTRA);
        System.out.println("[23058] after an ULTRA cast: before=" + before);
        Assertions.assertEquals(before, ordinaryHit(battle), 1e-9, "the clause names an ELATION skill (false case)");
    }

    /**
     * The spec half: op, share, duration and the target set pinned, so a wrong duration has something to break.
     */
    @Test
    public void theSpecPinsTheNumbers() {
        Battle battle = battle(true);
        int pinned = 0;
        for (var rule : wearer.getTriggerTable().matching(TriggerEvent.CAST_SETUP,
                new TriggerTable.TriggerContext(wearer, wearer, enemy, 0, 0, null, battle,
                        SkillCategory.ELATION_DAMAGE))) {
            for (var effect : rule.effects()) {
                if (!"MODIFY_DAMAGE_TAKEN".equals(effect.getOp())) {
                    continue;
                }
                pinned++;
                System.out.println("[23058] spec percent=" + effect.getPercent() + " damageType=" + effect.getDamageType()
                        + " turns=" + effect.getTurns() + " target=" + effect.getTarget());
                Assertions.assertEquals(0.15, effect.getPercent(), 1e-9, "15% at rank 1");
                Assertions.assertNull(effect.getDamageType(), "no damage type -- the sentence says DMG taken (受到的伤害)");
                Assertions.assertEquals(2, effect.getTurns(), "for 2 turns");
                Assertions.assertEquals("all_enemies", effect.getTarget(), "on every enemy");
            }
        }
        Assertions.assertEquals(1, pinned, "exactly one such rule from this cone");
    }

    @Test
    public void withoutTheConeNothingMoves() {
        Battle battle = battle(false);
        double before = ordinaryHit(battle);
        elationCast(battle, SkillCategory.ELATION_DAMAGE);
        System.out.println("[23058] without the cone: before=" + before);
        Assertions.assertEquals(before, ordinaryHit(battle), 1e-9, "no cone, no change (false case)");
    }

    /**
     * The fixed share plus the stair, at the ranks' own #4 values.
     */
    @Test
    public void theFixedShareAndTheStairAdd() {
        Assertions.assertEquals(0.10, err(1, 120), 1e-9,
                "at exactly 120: 「大于 120」 does not hold, so only the fixed 10%");
        Assertions.assertEquals(0.106, err(1, 140), 1e-9,
                "140 -> two 10-point steps above 120 -> 0.10 + 2 x 0.003");
        Assertions.assertEquals(0.118, err(1, 180), 1e-9, "180 -> six steps");
        Assertions.assertEquals(0.16 + 0.006, err(5, 140), 1e-9,
                "rank 5's fixed share is 16% and the step is the same 0.3%");
    }

    /**
     * 「最多计入 360 点」: past the cap the stair stops, at 36 steps.
     */
    @Test
    public void theStairStopsAtThreeHundredSixtyPoints() {
        Assertions.assertEquals(0.208, err(1, 480), 1e-9,
                "480 is exactly 360 above 120 -> 36 steps");
        Assertions.assertEquals(0.208, err(1, 600), 1e-9,
                "600 is 480 above 120, but only the first 360 count");
    }

    // ==================================================================

    private static double err(int rank, double maxEnergy) {
        Character wearer = CharacterFactory.create(CONE_WEARER, LEVEL, true, Weapon.build(CONE, LEVEL, false, rank));
        wearer.setMaxEnergy(maxEnergy);
        Battle battle = new Battle(new ArrayList<>(List.of(wearer, CharacterFactory.create(1001, LEVEL))),
                new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.seeded());
        battle.startBattle();
        return wearer.getAttribute(AttributeType.ENERGY_REGENERATION_RATE).get();
    }
}
