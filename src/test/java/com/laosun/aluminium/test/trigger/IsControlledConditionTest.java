package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.buff.ControlBuff;
import com.laosun.aluminium.buff.StatModifierBuff;
import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code is_controlled}: the unit carries a control-class buff, not merely any debuff. Negation asks the opposite.
 */
public class IsControlledConditionTest {
    private static final int OWNER = 1003;
    private static final int LEVEL = 80;
    private static final double BASE = 1000;
    private static final double EPS = 1e-9;

    @Test
    public void positiveAndNegatedConditionsCountOnlyControlBuffs() {
        double plain = damage(null, Condition.CLEAN);
        Assertions.assertEquals(plain, damage("target is_controlled", Condition.CLEAN), EPS,
                "a clean target is not controlled");
        Assertions.assertEquals(1.4, damage("target is_controlled", Condition.CONTROL) / plain, 1e-6,
                "a control buff makes the positive condition true");
        Assertions.assertEquals(plain, damage("target is_controlled", Condition.SLOW_ONLY), EPS,
                "a non-control debuff (slow) is not a control");

        Assertions.assertEquals(1.4, damage("!target is_controlled", Condition.CLEAN) / plain, 1e-6,
                "the negation is true for an uncontrolled target");
        Assertions.assertEquals(plain, damage("!target is_controlled", Condition.CONTROL), EPS,
                "the negation is false while a control buff is attached");
        Assertions.assertEquals(1.4, damage("!target is_controlled", Condition.SLOW_ONLY) / plain, 1e-6,
                "a slow alone still leaves the target uncontrolled");
    }

    @Test
    public void anArgumentAfterTheKeywordIsRefusedAtLoad() {
        IllegalArgumentException refused = Assertions.assertThrows(IllegalArgumentException.class,
                () -> tableOf("self is_controlled now"));
        Assertions.assertTrue(refused.getMessage().contains("is_controlled"), refused.getMessage());
    }

    @Test
    public void anUnknownPartyIsRefusedAtLoad() {
        IllegalArgumentException refused = Assertions.assertThrows(IllegalArgumentException.class,
                () -> tableOf("everyone is_controlled"));
        Assertions.assertTrue(refused.getMessage().contains("everyone"), refused.getMessage());
    }

    private enum Condition { CLEAN, CONTROL, SLOW_ONLY }

    private static double damage(String condition, Condition state) {
        Character owner = CharacterFactory.create(OWNER, LEVEL);
        owner.setTriggerTable(condition == null
                ? new TriggerTable(OWNER, List.of())
                : new TriggerTable(OWNER, List.of(TriggerSpecs.rule(
                        "DEALING_DAMAGE", List.of(condition), boost(0.4)))));
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(owner), List.of(enemy), BattleFixture.alwaysRoll(0.99));
        battle.startBattle();
        if (state == Condition.CONTROL) {
            enemy.getBuffManager().addBuff(new ControlBuff(Constant.CONTROL_EFFECTS.get("FROZEN"), 2));
        } else if (state == Condition.SLOW_ONLY) {
            enemy.getBuffManager().addBuff(StatModifierBuff.percentDebuff(AttributeType.SPEED, -0.12, 2));
        }
        enemy.heal(enemy.getMaxHp());
        return battle.applyDamage(enemy, new Damage(owner, enemy, DamageElement.WIND, DamageType.NORMAL, BASE,
                SkillCategory.NORMAL));
    }

    private static TriggerTable tableOf(String condition) {
        Character owner = CharacterFactory.create(OWNER, LEVEL);
        owner.setTriggerTable(new TriggerTable(OWNER,
                List.of(TriggerSpecs.rule("DEALING_DAMAGE", List.of(condition), boost(0.4)))));
        return owner.getTriggerTable();
    }

    private static EffectSpec boost(double percent) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "BOOST_DAMAGE");
        TriggerSpecs.set(effect, "percent", percent);
        return effect;
    }
}
