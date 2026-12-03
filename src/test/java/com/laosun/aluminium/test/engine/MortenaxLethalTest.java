package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's Ultimate, last clause: 「若受到致命攻击时，不会陷入无法战斗状态，但会解除结界退出【无量忿怒】状态并回复等同于
 * 自身 50% 生命上限的生命值」.
 *
 * <p>No deferral state and no new event: the engine already fires {@code LETHAL_DAMAGE} <em>before</em> it commits the death,
 * so a rule that heals the bar back above zero on that event keeps the unit alive and the {@code died} flag false.
 */
public class MortenaxLethalTest {
    private static final int MORTENAX = 1507;
    private static final int LEVEL = 80;
    private static final String FURY = "char:1507/infinite_fury";

    @Test
    public void aLethalBlowCostsTheFormAndLeavesHalfABar() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        Assertions.assertTrue(mortenax.getBuffManager().hasState(FURY), "precondition: the form is up");
        double maxHp = mortenax.getMaxHp();

        // Settled damage >= current HP is lethal (the pipeline marks it as such), three bars overkill it further.
        battle.applyDamage(mortenax, new Damage(enemy, mortenax, DamageElement.PHYSICAL, DamageType.NORMAL, maxHp * 3));
        battle.processRequests();

        Assertions.assertFalse(mortenax.isDeath(), "「不会陷入无法战斗状态」");
        Assertions.assertEquals(maxHp * 0.5, mortenax.getCurrentHp(), 1e-6, "「回复等同于自身 50% 生命上限」");
        Assertions.assertFalse(mortenax.getBuffManager().hasState(FURY), "「退出【无量忿怒】状态」");
        Assertions.assertEquals(1, mortenax.getSkills().get(SkillType.COMMON).getSkillSlot(), "the swaps are gone with it");
        Assertions.assertEquals(3, mortenax.getSkills().get(SkillType.ULTRA).getSkillSlot());
        Assertions.assertTrue(battle.countdownsOf(mortenax).isEmpty(),
                "「解除结界」 - the countdown comes off the action bar too, not just the states");
    }

    /**
     * Control: the same blow without the form is simply lethal.
     */
    @Test
    public void withoutTheFormTheBlowKills() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();

        battle.applyDamage(mortenax, new Damage(enemy, mortenax, DamageElement.PHYSICAL, DamageType.NORMAL,
                mortenax.getMaxHp() * 3));
        battle.processRequests();

        Assertions.assertTrue(mortenax.isDeath(), "control: only the form saves him");
        Assertions.assertEquals(mortenax.getMaxHp() * 0.75, Math.max(mortenax.getCurrentHp(), mortenax.getMaxHp() * 0.75),
                1e-6, "and it is not a heal - the bar stays where the blow left it");
    }
}
