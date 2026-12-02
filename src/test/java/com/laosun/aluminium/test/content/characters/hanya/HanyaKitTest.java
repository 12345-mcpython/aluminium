package com.laosun.aluminium.test.content.characters.hanya;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * Hanya (寒鸦) (1215): the ultimate, Eidolons 1/2/3/5.
 *
 * <p><b>What her kit needed from the engine.</b> The SPD share is a <b>derived</b> magnitude read off her own panel
 * (`scale: self_attr:SPEED`), the ATK boost and the level raises are ordinary content, and Eidolon 1's "持有<b>终结技效果</b>
 * 的我方目标消灭敌方目标时" ("when one of our targets holding the <b>Ultimate's effect</b> defeats an enemy target") is readable only because the ultimate also plants a marker <b>state</b> - a named modifier
 * is invisible to `has_state`.
 *
 * <p><b>What is registered instead of approximated</b> (see the file's own note): the whole [承负] family - it needs a
 * state counter with a threshold ("每 2 次…恢复1个战技点"/"触发 2 次后自动解除" - "every 2 times ... restore 1 skill point"/"automatically removed after triggering 2 times") - plus Eidolons 4 and 6, which need a way to
 * raise another rule's effect value or duration.
 */
public class HanyaKitTest {
    private static final int HANYA = 1215;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final double EPS = 1e-6;

    /**
     * One cast: the ally's SPD grows by 20% of <b>her</b> SPD, the ATK by 60%, and the marker state lands.
     */
    @Test
    public void herUltimateBuffsTheAimedAllyNotHerself() {
        Fixture f = new Fixture(0);
        double herSpeed = f.hanya.getAttribute(AttributeType.SPEED).get();
        double allySpeedBefore = f.ally.getAttribute(AttributeType.SPEED).get();
        double allyAttackBefore = f.ally.getAttribute(AttributeType.ATTACK).get();
        double herAttackBefore = f.hanya.getAttribute(AttributeType.ATTACK).get();

        f.castUltimateOn(f.ally);

        Assertions.assertEquals(allySpeedBefore + 0.2 * herSpeed, f.ally.getAttribute(AttributeType.SPEED).get(), 1.0,
                "「提高数值等同于寒鸦速度的20%」 (raises by an amount equal to 20% of Hanya's SPD): a derived share of HER panel, not a percentage of the ally's speed");
        Assertions.assertTrue(f.ally.getAttribute(AttributeType.ATTACK).get() > allyAttackBefore, "…plus a flat 60% ATK");
        Assertions.assertTrue(f.ally.getBuffManager().hasState("char:1215/edict"),
                "and the effect is also a STATE, which is the only way Eidolon 1's 「持有终结技效果的我方目标」 (an ally holding the Ultimate's effect) is readable");
        Assertions.assertEquals(herAttackBefore, f.hanya.getAttribute(AttributeType.ATTACK).get(), EPS,
                "「指定我方单体」 (a designated single ally): a self-cast is not a target (target != self)");
    }

    /**
     * Eidolon 1: the ally who carries her ultimate gets a kill to she advances; once per turn.
     */
    @Test
    public void herFirstEidolonAdvancesHerWhenTheCarrierGetsAKill() {
        Fixture f = new Fixture(1);
        f.castUltimateOn(f.ally);
        double before = remainingWait(f, f.hanya);

        f.allyKills();

        double after = remainingWait(f, f.hanya);
        Assertions.assertTrue(after < before,
                "\"when an ally holding the Ultimate's effect kills an enemy target, Hanya advances her action by 15%\" (「持有终结技效果的我方目标消灭敌方目标时，寒鸦行动提前15%」) (" + before + " -> " + after + ")");

        double afterFirst = after;
        f.allyKills();
        Assertions.assertEquals(afterFirst, remainingWait(f, f.hanya), 1.0,
                "「该效果每回合只能触发1次」 (this effect can only trigger once per turn): per_turn: 1");
    }

    /**
     * Note: The other half of Eidolon 1: a kill by somebody <b>without</b> her ultimate's effect does not advance her.
     *
     * <p>This case exists because the gate `actor has_state 敕令` (the decree state, 敕令) is <b>not covered</b> by the positive test alone -
     * removing the condition left every assertion green (measured mutation m1, 0 red), which is exactly the
     * "a test that cannot fail" shape this project keeps hunting.
     */
    @Test
    public void aKillBySomebodyWithoutHerUltimateDoesNothing() {
        Fixture f = new Fixture(1);
        double before = remainingWait(f, f.hanya);

        f.allyKills();

        Assertions.assertEquals(before, remainingWait(f, f.hanya), 1.0,
                "the ally never received the decree state (char:1215/edict), so 「持有终结技效果的我方目标消灭敌方目标时」 (when an ally holding the Ultimate's effect kills an enemy target) does not apply");
    }

    /**
     * Eidolon 2: her own Skill raises her speed for a turn.
     */
    @Test
    public void herSecondEidolonSpeedsHerUpAfterASkill() {
        Fixture f = new Fixture(2);
        double before = f.hanya.getAttribute(AttributeType.SPEED).get();

        f.castSkill();

        Assertions.assertTrue(f.hanya.getAttribute(AttributeType.SPEED).get() > before,
                "「施放战技后，速度提高20%，持续1回合」 (after casting the Skill, SPD is raised by 20% for 1 turn)");
    }

    /**
     * Eidolon 3 / 5: the level raises, and the talent's base level composes with them.
     */
    @Test
    public void herEidolonLevelRaisesAreStated() {
        // Every slot starts at the file's own convention (+9, the Lv10 row), so an Eidolon's raise is read as the
        // difference to rank 0 rather than as the absolute bonus.
        int base = new Fixture(0).hanya.skillLevelBonus(SkillType.SKILL);
        Fixture atThree = new Fixture(3);
        Assertions.assertEquals(base + 2, atThree.hanya.skillLevelBonus(SkillType.SKILL), "Eidolon 3 「战技等级+2」 (Skill Lv. +2)");
        int commonBase = new Fixture(0).hanya.skillLevelBonus(SkillType.COMMON);
        Assertions.assertEquals(commonBase + 1, atThree.hanya.skillLevelBonus(SkillType.COMMON), "…\"Basic ATK Lv. +1\" (「普攻等级+1」)");

        Fixture atFive = new Fixture(5);
        Assertions.assertEquals(base + 2, atFive.hanya.skillLevelBonus(SkillType.ULTRA), "Eidolon 5 「终结技等级+2」 (Ultimate Lv. +2)");
        Assertions.assertEquals(2, atFive.hanya.skillLevelBonus(SkillType.TALENT),
                "…「天赋等级+2」 (Talent Lv. +2); the base level of 10 is DATA now, not a battle-start raise");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private static final class Fixture {
        private final Character hanya;
        private final Character ally;
        private final Enemy enemy;
        private final Battle battle;

        private Fixture(int eidolon) {
            hanya = CharacterFactory.create(HANYA, LEVEL, true, null, null, eidolon);
            ally = CharacterFactory.create(ALLY, LEVEL);
            enemy = BattleFixture.monster();
            battle = new Battle(List.of(hanya, ally), List.of(enemy), fixed());
            battle.startBattle();
        }

        private void castUltimateOn(Character target) {
            battle.castImmediate(hanya.getSkills().get(SkillType.ULTRA), hanya, List.of(target));
        }

        private void castSkill() {
            battle.castImmediate(hanya.getSkills().get(SkillType.SKILL), hanya, List.of(enemy));
        }

        /**
         * The ally lands the killing blow: a KILL event whose actor is the ally.
         */
        private void allyKills() {
            enemy.takeDamage(enemy.getMaxHp() - 1);
            battle.applyDamage(enemy, new Damage(ally, enemy, com.laosun.aluminium.enums.DamageElement.PHYSICAL,
                    com.laosun.aluminium.enums.DamageType.NORMAL, 1_000,
                    com.laosun.aluminium.enums.SkillCategory.NORMAL));
            Assertions.assertTrue(enemy.isDeath(), "precondition: the ally's hit killed it");
        }
    }

    private static double remainingWait(Fixture f, Character unit) {
        Signal signal = f.battle.queue().snapshot().stream()
                .filter(s -> s.getCanHit() == unit)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no signal"));
        return f.battle.queue().getTimeRemaining(signal);
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}
