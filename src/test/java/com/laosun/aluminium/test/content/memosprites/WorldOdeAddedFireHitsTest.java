package com.laosun.aluminium.test.content.memosprites;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.skill.DefaultSkill;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1415's memosprite skill 21, the added-damage clause: "施放攻击后，造成 #3 次附加伤害，每次伤害对敌方随机单体造成等同于卡厄斯兰那 #4% 攻击力的火属性附加伤害".
 * <p>
 * Five independent settlements of 10% of his ATTACK (Lv6 #4), each on a random enemy -- the shipped shape of 1003's "额外造成2次伤害".
 * The rule is on ATTACK_FINISHED: capture 20261224_165717_154 has 19 Skill hits in cast 45 followed by only 5 fire hits.
 * Two-sided: the hits only happen while he holds [永续的燃烧], which his own transformation grants.
 */
public class WorldOdeAddedFireHitsTest {
    private static final int LEVEL = 80;
    private static final int PHAINON = 1408;
    private static final int CYRENE = 1415;

    /**
     * Capture 20261224_165717_154: one multi-instance attack yields ONE batch of five hits at the Lv6 share (0.10).
     * The old literal 0.05 was the Lv1 parameter; the old DAMAGE_SETTLED trigger paid once per hit.
     */
    @Test
    public void oneMultiHitAttackSettlesOneBatchOfFiveHitsAtTheLevelSixShare() {
        Character him = CharacterFactory.create(PHAINON, LEVEL);
        Battle battle = BattleFixture.started(List.of(him),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        him = battle.characters().getFirst();
        var odeSprite = battle.summonServant(CharacterFactory.create(CYRENE, LEVEL));
        battle.processRequests();
        var ode = odeSprite.skillAt(21);
        Assertions.assertNotNull(ode, "precondition: slot 21");
        SkillExecutor.execute(battle, ode, odeSprite, List.of(him));
        battle.processRequests();
        var ult = him.getSkills().get(SkillType.ULTRA);
        Assertions.assertNotNull(ult, "precondition: he has an ultimate");
        SkillExecutor.execute(battle, ult, him, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        him = battle.characters().getFirst();
        Assertions.assertTrue(him.getBuffManager().stacksOf("char:1408/everlasting_burn") > 0,
                "precondition: the transformation granted the state");
        final Character caster = him;
        double attack = caster.getAttribute(AttributeType.ATTACK).get();
        List<Damage> observed = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> observed.add(damage));
        // data slot 8 = 140808 创生•血棘渡亡, a multi-hit Blast (the capture's cast 47 has 6 Basic hits, only 5 extra fires).
        Skill skill = new DefaultSkill(PHAINON, 8, 6);
        SkillExecutor.execute(battle, skill, caster, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        List<Damage> fire = observed.stream()
                .filter(d -> d.getType() == DamageType.ADDITIONAL && d.getElement() == DamageElement.FIRE
                        && d.getAttacker() == caster)
                .toList();
        Assertions.assertEquals(5, fire.size(),
                "one attack pays five added fire hits, not five per settled instance; got " + fire.size());
        for (Damage hit : fire) {
            Assertions.assertEquals(attack * 0.10, hit.getSkillBaseValue(), Math.max(1e-6, attack * 1e-9),
                    "Lv6 #4 is 0.10: the captured Additional fire raw is 813.300136 = 8133.001356 x 0.10");
        }
    }

    /**
     * Two-sided: one real attack deals more while he holds 【char:1408/everlasting_burn】 than without the state.
     */
    @Test
    public void theAttackIsFollowedByFiveFireHits() {
        double with = damageOfOneAttack(true);
        double without = damageOfOneAttack(false);
        System.out.println("[fire_hits] one attack deals " + with + " while holding the state ; " + without + " without it");
        Assertions.assertTrue(with > without + 1e-6,
                "the five added hits must land while he holds 【char:1408/everlasting_burn】 (Eternal Ignition)");
    }

    /**
     * What one real COMMON attack deals to a full-HP enemy, with or without the ever-burning state.
     */
    private static double damageOfOneAttack(boolean transform) {
        Character him = CharacterFactory.create(PHAINON, LEVEL);
        Battle battle = BattleFixture.started(List.of(him),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        him = battle.characters().getFirst();
        if (transform) {
            // The ode grants [永续的燃烧], so it must land before his transformation.
            var odeSprite = battle.summonServant(CharacterFactory.create(CYRENE, LEVEL));
            battle.processRequests();
            var ode = odeSprite.skillAt(21);
            Assertions.assertNotNull(ode, "precondition: slot 21");
            SkillExecutor.execute(battle, ode, odeSprite, List.of(battle.characters().getFirst()));
            battle.processRequests();
            var ult = him.getSkills().get(SkillType.ULTRA);
            Assertions.assertNotNull(ult, "precondition: he has an ultimate");
            SkillExecutor.execute(battle, ult, him, List.of(battle.enemies().getFirst()));
            battle.processRequests();
            him = battle.characters().getFirst();
            Assertions.assertTrue(him.getBuffManager().stacksOf("char:1408/everlasting_burn") > 0,
                    "precondition: the transformation granted the state");
        }
        var enemy = battle.enemies().getFirst();
        double before = enemy.getCurrentHp();
        // ONE actual attack, driven by the engine's own entry point: the rule hangs on ATTACK_FINISHED.
        SkillExecutor.execute(battle, him.getSkills().get(SkillType.COMMON), him, List.of(enemy));
        battle.processRequests();
        return before - battle.enemies().getFirst().getCurrentHp();
    }
}
