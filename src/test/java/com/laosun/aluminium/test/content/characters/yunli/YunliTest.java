package com.laosun.aluminium.test.content.characters.yunli;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1221 Yunli, from her own file: the heal's derived-plus-flat amount, and the counter that reaches THE ATTACKER.
 */
public class YunliTest {
    private static final int YUNLI = 1221;
    private static final int LEVEL = 80;

    /**
     * Note: The heal is 30% of her ATTACK plus a flat 200, and it heals HER.
     */
    @Test
    public void theSkillHealsHerByASharePlusAFlatAmount() {
        Character yunli = CharacterFactory.create(YUNLI, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(yunli), List.of(enemy), fixed());
        // Spend some HP first, so the heal has room to show.
        battle.applyDamage(yunli, new com.laosun.aluminium.damage.Damage(enemy, yunli,
                com.laosun.aluminium.enums.DamageElement.PHYSICAL, com.laosun.aluminium.enums.DamageType.NORMAL, yunli.getMaxHp() * 0.5));
        double before = yunli.getCurrentHp();
        double expected = yunli.getAttribute(AttributeType.ATTACK).get() * 0.3 + 200;

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, yunli, enemy, 0, 0));

        Assertions.assertEquals(expected, yunli.getCurrentHp() - before, expected * 0.02,
                "「恢复等同于云璃30.00%攻击力+200的生命值」 (restores HP equal to 30.00% of Yunli's ATK + 200): expected " + expected);
    }

    /**
     * Note: The counter reaches the ATTACKER and nobody else, and its 120% is pinned against a hand-built 240% reference.
     */
    @Test
    public void theCounterHitsTheAttackerOnly() {
        double shipped = counterLoss(true);
        double reference = counterLoss(false);

        Character yunli = CharacterFactory.create(YUNLI, LEVEL);
        Enemy attacker = BattleFixture.monster();
        Enemy bystander = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(yunli), List.of(attacker, bystander), fixed());
        double attackerBefore = attacker.getCurrentHp();
        double bystanderBefore = bystander.getCurrentHp();
        double energyBefore = yunli.getCurrentEnergy();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, attacker, yunli, 0, 100));
        Assertions.assertEquals(15.0, yunli.getCurrentEnergy() - energyBefore, 1e-6,
                "「额外恢复15点能量」 (restores 15 extra Energy)");
        double attackerLoss = attackerBefore - attacker.getCurrentHp();
        Assertions.assertEquals(0.5, (bystanderBefore - bystander.getCurrentHp()) / attackerLoss, 1e-6,
                "「对其相邻目标造成等同于云璃60%攻击力的物理属性伤害」 - the bystander adjacent to the attacker takes half");
        Assertions.assertEquals(0.5, shipped / reference, 0.05,
                "120% against a hand-built 240% reference: " + shipped + " vs " + reference
                        + " -- the ratio is what pins the MAGNITUDE (a surviving mutation proved a bare \"> 0\" did not)");
    }

    /**
     * The damage the counter deals to the attacker: the shipped file, or a hand-built 240% reference rule.
     */
    private static double counterLoss(boolean shipped) {
        Character yunli = CharacterFactory.create(YUNLI, LEVEL);
        if (!shipped) {
            com.laosun.aluminium.model.EffectSpec effect = new com.laosun.aluminium.model.EffectSpec();
            TriggerSpecs.set(effect, "op", "DAMAGE");
            TriggerSpecs.set(effect, "scale", "self_attr:ATTACK");
            TriggerSpecs.set(effect, "percent", 2.4);
            TriggerSpecs.set(effect, "element", "Physical");
            TriggerSpecs.set(effect, "target", "attacker");
            // The same 真刚 trace buff the shipped rule applies before its counter, so the 2.4x reference is
            // measured at the same ATK (otherwise the shipped 1.2x would look larger by the +30% ATK trace).
            com.laosun.aluminium.model.EffectSpec attackTrace =
                    TriggerSpecs.modifyAttr("ATTACK", 0.3, 1, null, null, null, "self");
            yunli.setTriggerTable(new TriggerTable(YUNLI, List.of(TriggerSpecs.rule(
                    TriggerEvent.TAKING_HIT.name(), List.of("target == self"), attackTrace, effect))));
        }
        Enemy attacker = BattleFixture.monster();
        Enemy bystander = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(yunli), List.of(attacker, bystander), fixed());
        double before = attacker.getCurrentHp();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.TAKING_HIT, attacker, yunli, 0, 100));
        return before - attacker.getCurrentHp();
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}
