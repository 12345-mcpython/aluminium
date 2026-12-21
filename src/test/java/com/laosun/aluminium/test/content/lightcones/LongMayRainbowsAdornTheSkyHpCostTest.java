package com.laosun.aluminium.test.content.lightcones;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import com.laosun.aluminium.equipment.Weapon;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Cone 23042 愿虹光永驻天空's last clause: 「施放普攻/战技/终结技时，<b>消耗我方全体当前生命值 1%</b>，并使忆灵的<b>下一次攻击后</b>额外造成 1
 * 次数值为<b>消耗总量 2.5%</b> 的附加伤害，随后清空。」.
 *
 * <p><b>What had to exist first.</b> Three things the engine did not have: a scale for <b>current</b> HP (`target_current_hp`,
 * where the family only had `*_max_hp`), a way for the next effect of the same rule to read <b>how much the consumption
 * took</b> (`amountFromPrevious`, which only resource-moving ops filled), and a light cone that can <b>declare its own
 * counter</b> (two-sided declarations were refused outright).
 */
public class LongMayRainbowsAdornTheSkyHpCostTest {

    private static final int WEARER = 1415;
    private static final int ALLY = 1001;
    private static final int CONE = 23042;
    private static final double EPS = 1e-6;

    private record Scene(Battle battle, Character wearer, Character ally, List<Damage> settled) {
    }

    private static Scene scene() {
        Character wearer = CharacterFactory.create(WEARER, 80, true, Weapon.build(CONE, 80, false, 1));
        Character ally = CharacterFactory.create(ALLY, 80);
        Battle battle = BattleFixture.started(List.of(wearer, ally), List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        return new Scene(battle, wearer, ally, settled);
    }

    /**
     * A cast consumes 1% of <b>current</b> HP from every ally, and the counter holds the sum.
     */
    @Test
    public void aCastConsumesOnePercentOfCurrentHpAndAccumulatesIt() {
        Scene scene = scene();
        double before = scene.wearer.getCurrentHp() + scene.ally.getCurrentHp();

        SkillExecutor.execute(scene.battle, scene.wearer.getSkills().get(SkillType.SKILL), scene.wearer,
                List.of(scene.battle.enemies().getFirst()));
        scene.battle.processRequests();

        double after = scene.wearer.getCurrentHp() + scene.ally.getCurrentHp();
        double consumed = before - after;
        Assertions.assertTrue(consumed > 0, "「消耗我方全体当前生命值 1%」: something was consumed");
        Assertions.assertEquals(0.01 * before, consumed, 0.01 * before * 0.01,
                "1% of the CURRENT total, not of Max HP");
        Assertions.assertEquals(consumed, scene.wearer.getResources().get("internal:23042/iridescence_spent").exactValue(), 0.5,
                "「消耗总量」: the counter carries what the cast took, for the next memosprite attack");
    }

    /**
     * The memosprite's next attack pays 2.5% of the counter out to EVERY enemy the attack hit (the game's
     * {@code AttackTargetList}), one additional instance each, then clears the pool.
     */
    @Test
    public void theNextMemospriteAttackPaysItOutOnce() {
        Character wearer = CharacterFactory.create(WEARER, 80, true, Weapon.build(CONE, 80, false, 1));
        Character ally = CharacterFactory.create(ALLY, 80);
        Enemy first = BattleFixture.dummy();
        Enemy second = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(wearer, ally), List.of(first, second), BattleFixture.seeded());
        battle.processRequests();
        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        battle.summonMemosprite(wearer);
        Summon servant = battle.summonOf(wearer);
        Assertions.assertNotNull(servant, "her memosprite is out");

        SkillExecutor.execute(battle, wearer.getSkills().get(SkillType.SKILL), wearer,
                List.of(battle.enemies().getFirst()));
        battle.processRequests();
        double pooled = wearer.getResources().get("internal:23042/iridescence_spent").exactValue();
        Assertions.assertTrue(pooled > 0, "precondition: the cast pooled something");

        // The attack hit two enemies: the rider lands on EACH of them (AttackTargetList), not only on the aim point.
        battle.fire(TriggerPayload.Cast.of(TriggerEvent.SUMMON_ATTACK, servant, first, 2, 0, null, 0, 0,
                List.of(first, second)));
        battle.processRequests();

        List<Damage> riders = settled.stream().filter(d -> d.getType() == DamageType.ADDITIONAL).toList();
        Assertions.assertEquals(2, riders.size(), "one additional instance per enemy the attack hit");
        for (Damage rider : riders) {
            Assertions.assertEquals(0.025 * pooled, rider.breakdown().get("base"), 0.5,
                    "2.5% of the pooled total");
        }
        Assertions.assertEquals(0, wearer.getResources().get("internal:23042/iridescence_spent").exactValue(), EPS,
                "「随后清空」: the pool is spent");

        int before = settled.size();
        battle.fire(TriggerPayload.Cast.of(TriggerEvent.SUMMON_ATTACK, servant, first, 1, 0, null, 0, 0,
                List.of(first)));
        battle.processRequests();
        Assertions.assertEquals(before, settled.size(),
                "a second attack has an empty pool, so it pays out nothing");
    }
}
