package com.laosun.aluminium.test.content.characters.gallagher;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * `DEALING_DAMAGE` carries the skill key, verified through the shipped clause it was built for.
 *
 * <p>Gallagher's enhanced basic attack says "并使目标攻击力降低15.00%，持续2回合". That sentence cannot live on
 * `ALLY_ATTACK` - that event deliberately carries no aim - so it needed an event with <b>both</b> a target and the skill key.
 * `DEALING_DAMAGE` has the target, and this round taught its instance to carry the key.
 *
 * <p>Note: Both preconditions are asserted first (round 109's lesson), and the deeper one too (round 113's): the swapped skill
 * must actually LOAD, otherwise the attack does nothing at all and a failure below would be blamed on the wrong thing.
 */
public class GallagherEnhancedAttackTest {
    private static final int GALLAGHER = 1301;
    private static final int LEVEL = 80;

    @Test
    public void theEnhancedAttackLowersTheTargetsAttack() {
        Fixture f = new Fixture();
        f.battle.castImmediate(f.gallagher.getSkills().get(SkillType.ULTRA), f.gallagher, List.of(f.enemy));

        var enhanced = f.gallagher.getSkills().get(SkillType.COMMON);
        Assertions.assertEquals(SkillCategory.NORMAL, enhanced.getData().getCategory(),
                "⚠ deep precondition: the swapped skill LOADS (a data-row id would have been EMPTY)");
        Assertions.assertTrue(enhanced.getSkillSlot() == 8, "the enhanced row lives under loader key 8");

        double before = f.enemy.getAttribute(AttributeType.ATTACK).get();
        f.battle.castImmediate(enhanced, f.gallagher, List.of(f.enemy));
        f.battle.fireAfterAttack(f.gallagher, f.enemy, List.of(f.enemy), 1.0);

        Assertions.assertTrue(f.enemy.getAttribute(AttributeType.ATTACK).get() < before,
                "「并使目标攻击力降低 15.00%，持续 2 回合」 (and lowers the target's ATK by 15.00% for 2 turns) — an ordinary basic attack would not have done this");
    }

    /**
     * Note: The negative control: the ordinary basic attack must NOT lower anything.
     */
    @Test
    public void theOrdinaryBasicAttackDoesNothing() {
        Fixture f = new Fixture();
        double before = f.enemy.getAttribute(AttributeType.ATTACK).get();

        f.battle.castImmediate(f.gallagher.getSkills().get(SkillType.COMMON), f.gallagher, List.of(f.enemy));
        f.battle.fireAfterAttack(f.gallagher, f.enemy, List.of(f.enemy), 1.0);

        Assertions.assertEquals(before, f.enemy.getAttribute(AttributeType.ATTACK).get(), 1e-9,
                "row 130101 is not the enhanced one, so `from_skill_id == 8` must not match it");
    }

    private static final class Fixture {
        private final Character gallagher = CharacterFactory.create(GALLAGHER, LEVEL);
        private final Enemy enemy = BattleFixture.monster();
        private final Battle battle = new Battle(List.of(gallagher), List.of(enemy), new Random() {
            @Override
            public double nextDouble() {
                return 0.0;
            }
        });

        private Fixture() {
            battle.startBattle();
        }
    }

    /**
     * 行迹 敬请干杯:「加拉赫施放【酒花奔涌】攻击陷入【酩酊】状态的目标时，使此次天赋提供的生命回复效果对我方队友也会生效」.
     *
     * <p>The talent heals the ATTACKER; this trace widens the same heal to the whole party. Measured as "a teammate that was
     * not the attacker gains HP", which is exactly what the sentence adds - and the negative control is the ordinary basic
     * attack, which must not heal anybody.
     */
    @Test
    public void theToastTraceHealsTheWholeParty() {
        Assertions.assertTrue(partyHealedByEnhanced(true) > 0,
                "「…生命回复效果对我方队友也会生效」 — the bystander gains HP");
        Assertions.assertEquals(0.0, partyHealedByEnhanced(false), 1e-9,
                "and the ordinary basic attack (no 酒花奔涌) heals nobody");
    }

    /** How much HP a teammate OTHER than the attacker gains from one attack against a 【酩酊】 target. */
    private static double partyHealedByEnhanced(boolean enhanced) {
        Character gallagher = CharacterFactory.create(GALLAGHER, LEVEL);
        Character bystander = CharacterFactory.create(1001, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(gallagher, bystander), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1301/intoxication", 3));
        if (enhanced) {
            // The enhanced basic lives in the COMMON slot only while the Ultimate's swap is on.
            battle.castImmediate(gallagher.getSkills().get(SkillType.ULTRA), gallagher, List.of(enemy));
        }
        // A wound on the bystander, so a heal has somewhere to show.
        battle.applyDamage(bystander, new com.laosun.aluminium.damage.Damage(enemy, bystander,
                com.laosun.aluminium.enums.DamageElement.FIRE, com.laosun.aluminium.enums.DamageType.NORMAL, 300));
        battle.processRequests();
        double before = bystander.getCurrentHp();
        battle.castImmediate(gallagher.getSkills().get(SkillType.COMMON), gallagher, List.of(enemy));
        battle.processRequests();
        return bystander.getCurrentHp() - before;
    }
}
