package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 「我方角色施放终结技造成伤害时，被视为发动了追加攻击」 (1507's Eidolon 2): the TYPE side of the clause.
 *
 * <p>The sentence is a reclassification, and the engine keeps "is this a follow-up" in the damage TYPE:
 * {@code BattleDamage} pays {@code FOLLOW_UP_DAMAGE_BOOST} on {@code ADDITIONAL}/{@code TALENT}. So an ultimate that
 * "counts as a follow-up" must settle as {@code ADDITIONAL} while keeping its cast category (the ultimate's own scoped
 * boost) and its "counts as an attack" status.
 *
 * <p>The marker is content-applied ({@code sys:ultimate_counts_as_follow_up}, E2-gated in 1507's file), so this judge
 * tests the ENGINE half: the same cast with and without the marker on the attacker, with the follow-up boost held at
 * +40% in both runs. A harness that boosted everything would pass the first assertion alone, so the second case pins
 * the scope: a Skill is not reclassified.
 */
public class UltimateCountsAsFollowUpTest {
    /** Himeko: a real character whose data carries a damaging Ultimate and Skill. */
    private static final int HERO = 1003;
    private static final int LEVEL = 80;
    private static final double BOOST = 0.4;
    private static final double EPS = 1e-6;

    @Test
    public void theMarkerMakesTheUltimateCollectTheFollowUpBoost() {
        double without = settledDamage(SkillType.ULTRA, false);
        double with = settledDamage(SkillType.ULTRA, true);
        Assertions.assertEquals(without * (1 + BOOST), with, EPS,
                "the marker reclassifies the ultimate, so it collects the +" + (BOOST * 100) + "% follow-up boost");
    }

    @Test
    public void theMarkerLeavesANonUltimateCastAlone() {
        double without = settledDamage(SkillType.SKILL, false);
        double with = settledDamage(SkillType.SKILL, true);
        Assertions.assertEquals(without, with, EPS,
                "「施放终结技造成伤害时」: only ULTRA casts are reclassified, so a Skill is untouched");
    }

    /**
     * Settles one real cast on a dummy, with the follow-up boost fixed and every other additive boost removed, so the
     * only variable is whether the marker is on the attacker.
     *
     * @param slot   the cast to settle
     * @param marker whether {@code sys:ultimate_counts_as_follow_up} is on the attacker
     * @return the dummy's HP loss
     */
    private static double settledDamage(SkillType slot, boolean marker) {
        Character hero = CharacterFactory.create(HERO, LEVEL);
        Enemy dummy = Enemy.fromAttributes("dummy", 1_000_000, 100, 100, 100);
        Battle battle = new Battle(List.of(hero), List.of(dummy), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        // The boost zone is ADDITIVE, so the baselines are removed and the follow-up share is the only one left.
        // Crit is zeroed for the same reason: two runs must be comparable to the last bit.
        hero.setAttribute(AttributeType.CRIT_CHANCE, new DoubleValue(0));
        hero.setAttribute(AttributeType.FIRE_DAMAGE_BOOST, new DoubleValue(0));
        hero.setAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST, new DoubleValue(0));
        hero.setAttribute(AttributeType.ULTIMATE_DAMAGE_BOOST, new DoubleValue(0));
        hero.setAttribute(AttributeType.SKILL_DAMAGE_BOOST, new DoubleValue(0));
        hero.getAttribute(AttributeType.FOLLOW_UP_DAMAGE_BOOST).addModifier(
                DoubleValue.Modifier.pure(BOOST, DoubleValue.Modifier.ModifierSource.BUFF, 1));
        if (marker) {
            hero.getBuffManager().addBuff(new StateBuff(Battle.ULTIMATE_COUNTS_AS_FOLLOW_UP_STATE, 1, true));
        }
        Skill skill = hero.getSkills().get(slot);
        Assertions.assertNotNull(skill, "precondition: the hero carries the " + slot + " slot");
        double before = dummy.getCurrentHp();
        battle.castImmediate(skill, hero, List.of(dummy));
        return before - dummy.getCurrentHp();
    }
}
