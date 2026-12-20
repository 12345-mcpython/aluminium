package com.laosun.aluminium.test.trigger.damage;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** A repeating DAMAGE funded by a named stack counter spends only for instances it truly delivers. */
public class StackCostDamageTest {
    private static final int CARRIER = 1204;
    private static final int LEVEL = 80;
    private static final String FUEL = "fuel";
    private static final String MARK = "marked-target";
    private static final String LEDGER = "spent-ledger";

    @Test
    public void aLayerFinancedDamageRepeatsWhileItCanPayAndResetsItsLedger() {
        Character carrier = carrier();
        Enemy enemy = durable(MARK);
        Battle battle = started(carrier, List.of(enemy));
        List<Damage> hits = observe(battle, carrier);
        addFuel(carrier, 9);
        carrier.getResources().register(LEDGER, 99, 0).setExactValue(555);

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, carrier, enemy, 1, 0));
        Assertions.assertEquals(2, hits.size(), "9 layers pay for floor(9 / 4) = 2 delivered instances without times");
        Assertions.assertEquals(1, carrier.getBuffManager().stacksOf(FUEL), "8 layers were spent, 1 remains");
        Assertions.assertEquals(8, carrier.getResources().value(LEDGER), "the ledger records the 8 layers actually removed");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, carrier, enemy, 1, 0));
        Assertions.assertEquals(2, hits.size(), "1 remaining layer cannot pay for another hit");
        Assertions.assertEquals(1, carrier.getBuffManager().stacksOf(FUEL), "the failed attempt leaves the last layer alone");
        Assertions.assertEquals(0, carrier.getResources().value(LEDGER), "the ledger is reset even when no hit is delivered");
    }

    @Test
    public void layersAreNotSpentAfterTheLastLivingMarkedTargetIsGone() {
        Character carrier = carrier();
        Enemy first = fragile(MARK);
        Enemy second = fragile(MARK);
        Enemy unmarkedSurvivor = durable("not-a-target");
        Battle battle = started(carrier, List.of(first, second, unmarkedSurvivor));
        List<Damage> hits = observe(battle, carrier);
        addFuel(carrier, 12);
        carrier.getResources().register(LEDGER, 99, 0);

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, carrier, first, 1, 0));
        Assertions.assertTrue(first.isDeath() && second.isDeath(), "precondition: the two marked targets die");
        Assertions.assertFalse(unmarkedSurvivor.isDeath(), "the unmarked enemy is never selected");
        Assertions.assertEquals(2, hits.size(), "only the two living marked targets take a hit");
        Assertions.assertEquals(4, carrier.getBuffManager().stacksOf(FUEL),
                "12 layers: two delivered hits cost 4 each; the unspent 4 stay on the carrier");
        Assertions.assertEquals(8, carrier.getResources().value(LEDGER),
                "the ledger counts only the two hits that were actually delivered");
    }

    @Test
    public void aStackCostRequiresBothItsCounterAndAPositivePerHitAmount() {
        com.laosun.aluminium.op.DamageOp op = new com.laosun.aluminium.op.DamageOp();
        EffectSpec missingAmount = oneHit();
        TriggerSpecs.set(missingAmount, "stackCostPerHit", null);
        com.laosun.aluminium.model.TriggerSpec missingRule =
                TriggerSpecs.rule(TriggerEvent.ULT_CAST.name(), null, missingAmount);
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> op.validate(op.parse(missingAmount), missingAmount, missingRule),
                "a cost counter without the layers per hit is an incomplete payment");

        EffectSpec zero = oneHit();
        TriggerSpecs.set(zero, "stackCostPerHit", 0);
        com.laosun.aluminium.model.TriggerSpec zeroRule =
                TriggerSpecs.rule(TriggerEvent.ULT_CAST.name(), null, zero);
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> op.validate(op.parse(zero), zero, zeroRule),
                "zero cost could repeat without ever spending a layer");
    }

    private static Character carrier() {
        Character carrier = CharacterFactory.create(CARRIER, LEVEL);
        carrier.setTriggerTable(new TriggerTable(9940, List.of(
                TriggerSpecs.rule(TriggerEvent.ULT_CAST.name(), null, oneHit()))));
        return carrier;
    }

    private static EffectSpec oneHit() {
        EffectSpec damage = new EffectSpec();
        TriggerSpecs.set(damage, "op", "DAMAGE");
        TriggerSpecs.set(damage, "scale", "self_attr:ATTACK");
        TriggerSpecs.set(damage, "percent", 1.0);
        TriggerSpecs.set(damage, "element", "Physical");
        TriggerSpecs.set(damage, "target", "all_enemies_with_state:" + MARK);
        TriggerSpecs.set(damage, "stackCostBuff", FUEL);
        TriggerSpecs.set(damage, "stackCostPerHit", 4);
        TriggerSpecs.set(damage, "stackCostRecord", LEDGER);
        return damage;
    }

    private static Battle started(Character carrier, List<Enemy> enemies) {
        Battle battle = BattleFixture.started(List.of(carrier), enemies, BattleFixture.alwaysRoll(0.999));
        battle.processRequests();
        return battle;
    }

    private static Enemy durable(String state) {
        Enemy enemy = Enemy.fromAttributes("Durable-" + state, 1_000_000, 0, 100, 100);
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff(state, 99, true));
        return enemy;
    }

    private static Enemy fragile(String state) {
        Enemy enemy = Enemy.fromAttributes("Fragile-" + state, 1, 0, 100, 100);
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff(state, 99, true));
        return enemy;
    }

    private static void addFuel(Character carrier, int layers) {
        for (int i = 0; i < layers; i++) {
            carrier.getBuffManager().addBuff(new StackBuff(FUEL, 99, true, 99));
        }
    }

    private static List<Damage> observe(Battle battle, Character carrier) {
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == carrier && damage.getType() == DamageType.ADDITIONAL) {
                hits.add(damage);
            }
        });
        return hits;
    }
}
