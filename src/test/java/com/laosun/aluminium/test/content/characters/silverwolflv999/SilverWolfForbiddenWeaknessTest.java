package com.laosun.aluminium.test.content.characters.silverwolflv999;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** 1506 Silver Wolf LV.999 E6's 【禁限弱点】, on initial and later-arriving enemies. */
public class SilverWolfForbiddenWeaknessTest {
    private static final int WOLF = 1506;
    private static final int LEVEL = 80;

    @Test
    public void eidolonSixImplantsEveryWeaknessAndRewritesBaseResistance() {
        Enemy enemy = resistedEnemy();
        Battle battle = start(eidolon(6), enemy);
        battle.processRequests();

        Assertions.assertTrue(enemy.hasRestrictedWeakness(), "the battle-start implant is present");
        for (DamageElement element : DamageElement.values()) {
            Assertions.assertTrue(enemy.isWeakTo(element),
                    "【禁限弱点】 grants all seven elemental weaknesses, missing " + element);
        }
        Assertions.assertEquals(7, enemy.weaknessCount(), "all seven weaknesses count, even where data had none");
        Assertions.assertTrue(enemy.hasAddedWeakness(), "the implant is an effect-added weakness");
        Assertions.assertEquals(0.0, enemy.baseResistanceAgainst(DamageElement.PHYSICAL), 1e-12,
                "a positive base resistance (40%) is lowered to zero");
        Assertions.assertEquals(0.0, enemy.baseResistanceAgainst(DamageElement.ICE), 1e-12,
                "another positive base resistance (20%) also becomes zero");
        Assertions.assertEquals(-0.2, enemy.baseResistanceAgainst(DamageElement.FIRE), 1e-12,
                "where base resistance was already zero, Fire resistance is lowered by 20% instead");
        Assertions.assertEquals(-0.2, enemy.baseResistanceAgainst(DamageElement.WIND), 1e-12,
                "the rule applies to every element whose base resistance is zero");
    }

    @Test
    public void eidolonFiveLeavesTheEnemyUntouched() {
        Enemy enemy = resistedEnemy();
        Battle battle = start(eidolon(5), enemy);
        battle.processRequests();
        Assertions.assertFalse(enemy.hasRestrictedWeakness(), "E5 does not have this clause");
        Assertions.assertFalse(enemy.isWeakTo(DamageElement.PHYSICAL), "its original weakness table remains authoritative");
        Assertions.assertTrue(enemy.isWeakTo(DamageElement.QUANTUM), "the data's original Quantum weakness remains");
        Assertions.assertEquals(1, enemy.weaknessCount());
        Assertions.assertEquals(0.4, enemy.baseResistanceAgainst(DamageElement.PHYSICAL), 1e-12);
        Assertions.assertEquals(0.0, enemy.baseResistanceAgainst(DamageElement.FIRE), 1e-12);
    }

    @Test
    public void aLaterArrivingEnemyIsAlsoImplanted() {
        Enemy first = resistedEnemy();
        Battle battle = start(eidolon(6), first);
        battle.processRequests();
        Enemy late = resistedEnemy();
        Assertions.assertFalse(late.hasRestrictedWeakness(), "precondition: the new arrival has not been implanted");
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ENEMY_ENTERED, null, late, 0, 0));
        Assertions.assertTrue(late.hasRestrictedWeakness(), "ENEMY_ENTERED implants the late arrival too");
        Assertions.assertTrue(late.isWeakTo(DamageElement.WIND));
        Assertions.assertEquals(0.0, late.baseResistanceAgainst(DamageElement.PHYSICAL), 1e-12);
        Assertions.assertEquals(-0.2, late.baseResistanceAgainst(DamageElement.FIRE), 1e-12);

        // A repeat trigger is harmless and does not overwrite the first implant's fallback number.
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ENEMY_ENTERED, null, late, 0, 0));
        Assertions.assertEquals(-0.2, late.baseResistanceAgainst(DamageElement.FIRE), 1e-12);
    }

    @Test
    public void theImplantChangesRealDamageFromTheEffectiveResistance() {
        Enemy e5Enemy = resistedEnemy();
        Battle e5 = start(eidolon(5), e5Enemy);
        e5.processRequests();
        Enemy e6Enemy = resistedEnemy();
        Battle e6 = start(eidolon(6), e6Enemy);
        e6.processRequests();
        Character probe5 = Character.fromAttributes("probe", 10_000, 100, 100, 100);
        Character probe6 = Character.fromAttributes("probe", 10_000, 100, 100, 100);
        double physicalBefore = e5.applyDamage(e5Enemy,
                new com.laosun.aluminium.damage.Damage(probe5, e5Enemy, DamageElement.PHYSICAL, DamageType.NORMAL, 1000));
        double physicalAfter = e6.applyDamage(e6Enemy,
                new com.laosun.aluminium.damage.Damage(probe6, e6Enemy, DamageElement.PHYSICAL, DamageType.NORMAL, 1000));
        Assertions.assertTrue(physicalAfter > physicalBefore * 1.3,
                "40% resistance lowered to 0 removes its mitigation: " + physicalBefore + " -> " + physicalAfter);
        // Fire had base zero: E6 turns 0% resistance into -20%, which amplifies rather than merely removing mitigation.
        Enemy plain = resistedEnemy();
        Battle neutral = start(eidolon(5), plain);
        neutral.processRequests();
        Character probeNeutral = Character.fromAttributes("probe", 10_000, 100, 100, 100);
        double fireNeutral = neutral.applyDamage(plain,
                new com.laosun.aluminium.damage.Damage(probeNeutral, plain, DamageElement.FIRE, DamageType.NORMAL, 1000));
        double fireE6 = e6.applyDamage(e6Enemy,
                new com.laosun.aluminium.damage.Damage(probe6, e6Enemy, DamageElement.FIRE, DamageType.NORMAL, 1000));
        Assertions.assertTrue(fireE6 > fireNeutral,
                "zero base sent to -20% takes MORE damage, not just equality: " + fireNeutral + " -> " + fireE6);
    }

    private static Character eidolon(int rank) {
        return CharacterFactory.create(WOLF, LEVEL, false, null, null, rank);
    }

    private static Battle start(Character wolf, Enemy enemy) {
        return BattleFixture.started(List.of(wolf), List.of(enemy), BattleFixture.alwaysRoll(0.999));
    }

    private static Enemy resistedEnemy() {
        Enemy enemy = Enemy.fromAttributes("forbidden weakness probe", 1_000_000, 100, 100, 100);
        enemy.setStanceWeak(Set.of(DamageElement.QUANTUM));
        enemy.setDamageResist(Map.of(
                DamageElement.PHYSICAL, 0.4,
                DamageElement.ICE, 0.2));
        return enemy;
    }
}
