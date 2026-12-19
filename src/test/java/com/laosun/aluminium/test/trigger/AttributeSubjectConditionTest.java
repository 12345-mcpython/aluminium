package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code summon_attr:<ATTRIBUTE>} and {@code actor_attr:<ATTRIBUTE>} as CONDITION variables: 1402 Eidolon 6 needs the
 * Garmentmaker's own speed, which is neither the owner's attribute nor the event target's. The two readers must answer
 * "no summon / no actor" as false rather than as zero.
 */
public class AttributeSubjectConditionTest {
    private static final int AGLAEA = 1402;
    private static final int LEVEL = 80;

    /** Attack rises by the rule's 10% when the condition holds. */
    private static double attackAfterDamage(Character aglaea, Battle battle, com.laosun.aluminium.entity.CanHit attacker) {
        Enemy enemy = battle.enemyUnits().getFirst();
        double before = aglaea.getAttribute(AttributeType.ATTACK).get();
        battle.applyDamage(enemy, new Damage(attacker, enemy, DamageElement.THUNDER, DamageType.NORMAL, 100));
        battle.processRequests();
        return aglaea.getAttribute(AttributeType.ATTACK).get() - before;
    }

    private static Battle battleWith(String condition) {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        TriggerSpec rule = TriggerSpecs.rule("DEALING_DAMAGE", List.of(condition),
                TriggerSpecs.modifyAttr("ATTACK", 0.1, 1));
        aglaea.setTriggerTable(new TriggerTable(AGLAEA, List.of(rule)));
        return BattleFixture.started(List.of(aglaea), List.of(BattleFixture.monster()),
                BattleFixture.alwaysRoll(0.0));
    }

    @Test
    public void summonAttrReadsTheOwnersMemospriteAndFailsWithoutOne() {
        Battle battle = battleWith("summon_attr:SPEED >= 30");
        Character aglaea = battle.characters().getFirst();

        Assertions.assertEquals(0.0, attackAfterDamage(aglaea, battle, aglaea), 1e-9,
                "no memosprite means the condition cannot be read");
        battle.summonMemosprite(aglaea);
        battle.processRequests();
        Assertions.assertTrue(attackAfterDamage(aglaea, battle, aglaea) > 0,
                "the Garmentmaker's 35.7 speed satisfies the unary condition once it is on the field");
    }

    @Test
    public void actorAttrReadsTheEventActor() {
        Battle battle = battleWith("actor_attr:SPEED >= 100");
        Character aglaea = battle.characters().getFirst();
        battle.summonMemosprite(aglaea);
        battle.processRequests();
        var garmentmaker = battle.summonOf(aglaea);

        Assertions.assertEquals(0.0, attackAfterDamage(aglaea, battle, garmentmaker), 1e-9,
                "the Garmentmaker's speed is below 100, so the actor condition fails");
        Assertions.assertTrue(attackAfterDamage(aglaea, battle, aglaea) > 0,
                "Aglaea's 102 speed passes the actor condition");
    }
}
