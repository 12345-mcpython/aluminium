package com.laosun.aluminium.test.content.characters.silverwolflv999;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** 1506 enhanced basic: the advertised 100-hit split settles as Elation damage, not 101 Normal instances. */
public class SilverWolfEnhancedBasicDamageTest {
    @Test
    public void theEnhancedBasicSettlesOneHundredElationInstancesAtTheDividedShare() {
        Character wolf = CharacterFactory.create(1506, 80);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(wolf)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        wolf.setCurrentEnergy(wolf.getMaxEnergy());
        battle.castImmediate(wolf.getSkills().get(SkillType.ULTRA), wolf, List.of());
        battle.processRequests();
        List<com.laosun.aluminium.damage.Damage> hits = new ArrayList<>();
        battle.addDamageObserver((d, a, l, s, died) -> {
            if (d.getAttacker() == wolf) {
                hits.add(d);
            }
        });
        battle.castImmediate(wolf.getSkills().get(SkillType.COMMON), wolf,
                List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        Assertions.assertEquals(100, hits.size(),
                "「均分为100段伤害弹射」 is 100 total instances; the old auto-read made 101 (100 additional + 1 base)");
        Assertions.assertTrue(hits.stream().allMatch(d -> d.getType() == DamageType.ELATION),
                "「技能伤害改为相同倍率的欢愉伤害」: every enhanced-basic instance is Elation, not Normal");
        double atk = wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ATTACK).get();
        double elation = (1 + wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ELATION_DAMAGE_BOOST).get())
                * (1 + wolf.getAttribute(com.laosun.aluminium.enums.AttributeType.ELATION_DAMAGE_AMP).get());
        Assertions.assertEquals(0.0336 * atk * elation, hits.getFirst().getSkillBaseValue(), 1e-6,
                "Lv10 total 336% split over 100: each hit carries 3.36% of ATK then the Elation factors");
    }
}
