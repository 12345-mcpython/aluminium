package com.laosun.aluminium.test.content.lightcones;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.SkillType;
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
 * Light cone 20018: after a Skill, the wearer's NEXT basic attack deals extra damage equal to 60% of its own attack.
 *
 * <p>Two halves, because the clause is two rules on two different events: the spec half pins the ARMING rule (the spending one
 * only exists while the marker is up, i.e. in a transient state), and the behavioural half casts a Skill for real, then compares
 * a plain damage instance with and without the cone.
 *
 * <p>Also covers 匿影 (20018) 「施放战技后，使装备者的<b>下一次普攻</b>造成的伤害提高，提高数值等同于装备者攻击力的 <b>60%</b>」 from the
 * other side. Two things the old note got wrong, both measured here. 「战技后再接战技，总伤害也变大」 was a <b>within-instance
 * comparison</b> dominated by a weakness BREAK: the second skill broke the target, and the break instance is 4843.99 next to a
 * 557.38 normal hit -- the cone's own addend on that hit is 0. And the marker is NOT burned by the skill's own damage:
 * `SKILL_CAST` arms it, and it is still there when the basic lands -- the addend on the basic is exactly 0.6 x ATK.
 */
public class HiddenShadowTest {
    private static final int CONE = 20018;
    /**
     * The wearer must be a unit whose own kit does not move the same panel on the same event. It used to be 1205, but his
     * Skill now enters 【地狱变】 (+40% damage), which would be inside the measured "extra" and would dilute the two ranks'
     * ratio. 1001 (三月七)'s Skill only shields and raises aggro.
     */
    private static final int WEARER = 1001;
    private static final int LEVEL = 80;
    private static final double RANK_ONE = 0.6;
    private static final double RANK_TWO = 0.75;
    // From the merged HiddenShadowConeTest: its wearer is a DIFFERENT character id (the old class's WEARER, renamed).
    private static final int CONE_WEARER = 1204;

    private Character wearer;
    private Enemy enemy;

    private Battle battle(boolean withCone) {
        wearer = withCone
                ? CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(CONE, LEVEL, false, 1))
                : CharacterFactory.create(WEARER, LEVEL);
        enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(wearer), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        wearer.getAttribute(AttributeType.CRIT_CHANCE)
                .addModifier(DoubleValue.Modifier.pure(-1.0, DoubleValue.Modifier.ModifierSource.BUFF, 200181));
        return battle;
    }

    private double extraDamageAtRank(int rank) {
        Character unit = CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(CONE, LEVEL, false, rank));
        Enemy target = BattleFixture.monster();
        Battle battle = new Battle(List.of(unit), List.of(target), BattleFixture.seeded());
        battle.startBattle();
        unit.getAttribute(AttributeType.CRIT_CHANCE)
                .addModifier(DoubleValue.Modifier.pure(-1.0, DoubleValue.Modifier.ModifierSource.BUFF, 200183));
        double before = hitWith(battle, unit, target);
        var skill = unit.getSkills().values().stream()
                .filter(candidate -> candidate.getData() != null
                        && candidate.getData().getCategory() == SkillCategory.BPSKILL)
                .findFirst().orElseThrow();
        battle.castImmediate(skill, unit, List.of(target));
        double after = hitWith(battle, unit, target);
        return after - before;
    }

    private void castASkill(Battle battle) {
        var skill = wearer.getSkills().values().stream()
                .filter(candidate -> candidate.getData() != null
                        && candidate.getData().getCategory() == SkillCategory.BPSKILL)
                .findFirst().orElseThrow();
        battle.castImmediate(skill, wearer, List.of(enemy));
    }

    /**
     * One real BASIC ATTACK, read from its settled instance.
     *
     * <p>⚠ It used to be a hand-built {\pplyDamage\} of 1000: that instance carries no cast slot, so the cone's rider (which
     * now asks {\rom_skill COMMON\}) could never match it - the fixture was not measuring a basic attack at all.
     */
    private double hit(Battle battle) {
        return hitWith(battle, wearer, enemy);
    }

    private double hitWith(Battle battle, Character unit, Enemy target) {
        java.util.List<Damage> settled = new java.util.ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        battle.castImmediate(unit.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON), unit,
                java.util.List.of(target));
        battle.processRequests();
        return settled.isEmpty() ? 0 : settled.get(0).breakdown().get("final");
    }

    @Test
    public void theSpecPinsTheArmingRule() {
        Battle battle = battle(true);
        int pinned = 0;
        for (var rule : wearer.getTriggerTable().matching(TriggerEvent.SKILL_CAST,
                new TriggerTable.TriggerContext(wearer, wearer, enemy, 0, 0, null, battle, null))) {
            if (!rule.id().startsWith("cone20018_")) {
                continue;
            }
            for (var effect : rule.effects()) {
                pinned++;
                System.out.println("[20018] spec armed by " + rule.id() + " op=" + effect.getOp()
                        + " until=" + effect.getUntil() + " target=" + effect.getTarget());
                Assertions.assertEquals("ADD_STACK", effect.getOp(), "the arming rule marks the wearer");
                Assertions.assertTrue(String.valueOf(effect.getUntil()).contains("next_attack"),
                        "for the next attack only");
            }
        }
        Assertions.assertEquals(1, pinned, "the arming rule (the spending one is transient -- judged by behaviour)");
    }

    @Test
    public void theNextHitIsBigger() {
        Battle plain = battle(false);
        double plainHit = hit(plain);

        Battle armed = battle(true);
        double beforeAnySkill = hit(armed);
        castASkill(armed);
        double afterSkill = hit(armed);
        System.out.println("[20018] plain=" + plainHit + " ; with the cone before a Skill=" + beforeAnySkill
                + " after a Skill=" + afterSkill);
        // ⚠ Not a cross-fixture equality any more: the cone's own attack also enters a real basic attack's damage
        // (measured 413.20 armed vs 260.79 plain with the hand-built instance). What has to hold is that the rider has
        // not been paid yet, which the same-battle reading below shows.
        Assertions.assertTrue(beforeAnySkill > plainHit, "the cone's own stats are already in the panel");
        Assertions.assertTrue(afterSkill > beforeAnySkill,
                "after a real Skill cast the next hit carries the extra damage");
        // The SHARE, judged by scaling (discipline 200): a direction-only assertion holds for ANY non-zero share, so the
        // `60% -> 30%` mutation was 0 red. An absolute expectation is unavailable (the extra damage has its own defence zone),
        // and a HAND-BUILT half share is not comparable either -- its unit has a different table and a different attack
        // (measured: 245.95 vs .62, i.e. 3.2:1). Two RANKS of the SAME cone on the SAME wearer are comparable, so the ratio
        // of their extras must be the ratio of their shares.
        double full = afterSkill - beforeAnySkill;
        double otherRank = extraDamageAtRank(2);
        System.out.println("[20018] extra at rank 1 (" + RANK_ONE + ") = " + full + " ; rank 2 (" + RANK_TWO + ") = "
                + otherRank);
        // ⚠ Re-measured on the real-basic-attack fixture (the old hits were hand-built instances with no cast slot, so the
        // ratio was measured on numbers that never carried the rider).
        Assertions.assertEquals(RANK_TWO / RANK_ONE, otherRank / full, 0.05,
                "the two ranks' extras must be in the ratio of their shares");
    }

    @Test
    public void withoutTheConeNothingIsArmed() {
        Battle battle = battle(false);
        int pinned = 0;
        for (var rule : wearer.getTriggerTable().matching(TriggerEvent.SKILL_CAST,
                new TriggerTable.TriggerContext(wearer, wearer, enemy, 0, 0, null, battle, null))) {
            if (rule.id().startsWith("cone20018_")) {
                pinned++;
            }
        }
        System.out.println("[20018] without the cone, rules matching: " + pinned);
        Assertions.assertEquals(0, pinned, "no cone, no rule (false case)");
    }

    private static final class Run {
        private final Character wearer;
        private final Battle battle;
        private final Enemy enemy;
        private final List<Damage> settled = new ArrayList<>();

        Run() {
            wearer = CharacterFactory.create(CONE_WEARER, LEVEL, true, Weapon.build(20018, LEVEL, false, 1));
            enemy = BattleFixture.monster();
            battle = new Battle(new ArrayList<>(List.of(wearer)), new ArrayList<>(List.of(enemy)),
                    BattleFixture.seeded());
            battle.startBattle();
            battle.addDamageObserver((Damage damage, double applied, double hpLoss, double shield, boolean died) ->
                    settled.add(damage));
        }

        List<Damage> cast(SkillType slot) {
            settled.clear();
            battle.castImmediate(wearer.getSkills().get(slot), wearer, List.of(enemy));
            battle.processRequests();
            return List.copyOf(settled);
        }

        double flatOfNormal(List<Damage> instances) {
            return instances.stream().filter(d -> d.getType() == DamageType.NORMAL)
                    .mapToDouble(Damage::getFlatAddend).findFirst().orElse(0);
        }
    }

    /**
     * The skill's own hit carries nothing; the basic that follows carries 60% of her attack.
     */
    @Test
    public void theBonusGoesToTheNextBasicAndNotToTheSkillItself() {
        Run run = new Run();
        List<Damage> skill = run.cast(SkillType.SKILL);
        Assertions.assertEquals(0.0, run.flatOfNormal(skill), 1e-9,
                "「下一次**普攻**」 - the skill's own hit is not a basic attack");

        List<Damage> basic = run.cast(SkillType.COMMON);
        double expected = 0.6 * run.wearer.getAttribute(AttributeType.ATTACK).get();
        Assertions.assertEquals(expected, run.flatOfNormal(basic), 1e-6,
                "the basic carries 「等同于装备者攻击力的 60%」 as an addend (" + expected + ")");
    }
}
