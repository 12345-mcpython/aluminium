package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Instance-scoped resistance penetration ({@code MODIFY_ATTR ... instance: true} on {@code DEALING_DAMAGE}):
 * "发动【勘破•斩】或【勘破•灭】造成伤害时…物理属性抗性穿透提高20%" is a property of THIS hit, not a
 * permanent stat of its wearer. {@code Damage.getExtraPenetration()} carries it into the resistance zone.
 */
public class InstancePenetrationModifierTest {
    private static final int HERO = 1001;
    private static final int LEVEL = 80;
    private static final double EPS = 1e-6;

    @Test
    public void physicalPenetrationAppliesToTheOneHitOnly() {
        Scene without = hit(null);
        Scene with = hit("DAMAGE_PENETRATION_PHYSICAL");
        System.out.println("[instance-pen] without=" + without.settled + " with=" + with.settled
                + " extra=" + with.damage.getExtraPenetration());
        Assertions.assertEquals(0.0, without.damage.getExtraPenetration(), EPS, "control: no rider, no penetration");
        Assertions.assertEquals(0.2, with.damage.getExtraPenetration(), EPS, "the instance carries +20% penetration");
        Assertions.assertEquals(1.2, with.settled / without.settled, EPS,
                "against a 0% Physical RES target the hit is raised by a fifth, as penetration allows");

        // The NEXT hit from the same unit is untouched: the rider is per-instance, not a stat on the wearer.
        Scene next = hitOnSameBattle(with, null);
        Assertions.assertEquals(without.settled, next.settled, EPS,
                "a later hit of the same character gets no penetration from the previous instance");
        Assertions.assertEquals(0.0, next.damage.getExtraPenetration(), EPS);
    }

    @Test
    public void allTypePenetrationUsesTheSameInstanceSlot() {
        Scene without = hit(null);
        Scene with = hit("DAMAGE_PENETRATION");
        Assertions.assertEquals(0.2, with.damage.getExtraPenetration(), EPS);
        Assertions.assertEquals(1.2, with.settled / without.settled, EPS,
                "the all-type penetration attribute uses the same instance slot");
    }

    private record Scene(Battle battle, Character hero, Enemy enemy, Damage damage, double settled) {
    }

    private static Scene hit(String penetrationAttribute) {
        Character hero = CharacterFactory.create(HERO, LEVEL);
        hero.setTriggerTable(new TriggerTable(HERO, penetrationAttribute == null
                ? List.of()
                : List.of(rider(penetrationAttribute, 0.2))));
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(hero), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        Damage[] seen = new Damage[1];
        battle.addDamageObserver((damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == hero) {
                seen[0] = damage;
            }
        });
        double settled = battle.applyAdditionalDamage(hero, enemy, DamageElement.PHYSICAL, 1000);
        Assertions.assertNotNull(seen[0], "the observer saw the settled instance");
        return new Scene(battle, hero, enemy, seen[0], settled);
    }

    /** A second hit in the SAME battle after clearing the rider from the table. */
    private static Scene hitOnSameBattle(Scene prior, String ignored) {
        prior.hero.setTriggerTable(new TriggerTable(HERO, List.of()));
        Damage[] seen = new Damage[1];
        prior.battle.addDamageObserver((damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == prior.hero) {
                seen[0] = damage;
            }
        });
        double settled = prior.battle.applyAdditionalDamage(prior.hero, prior.enemy, DamageElement.PHYSICAL, 1000);
        return new Scene(prior.battle, prior.hero, prior.enemy, seen[0], settled);
    }

    private static com.laosun.aluminium.model.TriggerSpec rider(String attribute, double percent) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "MODIFY_ATTR");
        TriggerSpecs.set(effect, "attribute", attribute);
        TriggerSpecs.set(effect, "percent", percent);
        TriggerSpecs.set(effect, "instance", true);
        TriggerSpecs.set(effect, "permanent", true);
        TriggerSpecs.set(effect, "target", "self");
        return TriggerSpecs.rule("DEALING_DAMAGE", List.of("actor == self"), effect);
    }
}
