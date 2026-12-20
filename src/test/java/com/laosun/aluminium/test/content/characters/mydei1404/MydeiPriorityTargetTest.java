package com.laosun.aluminium.test.content.characters.mydei1404;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 1404 Mydei: 「下一次【弑神登神】优先攻击指定敌方单体，该效果仅对最新目标生效」. */
public class MydeiPriorityTargetTest {
    private static final int MYDEI = 1404;
    private static final int LEVEL = 80;
    private static final String CHARGE = "internal:1404/talent_charge";
    private static final String MARK = "char:1404/godslayer_priority";

    @Test
    public void theLatestUltimateTargetIsPreferredByTheNextGodslayerAndConsumedByIt() {
        Scene s = new Scene();
        s.ultimateAt(0);
        s.ultimateAt(2);
        Assertions.assertTrue(s.enemies.get(2).getBuffManager().hasState(MARK), "the latest ultimate target is marked");
        for (int i = 0; i < 4; i++) {
            if (i != 2) {
                Assertions.assertFalse(s.enemies.get(i).getBuffManager().hasState(MARK),
                        "the older target's mark was replaced, not kept: enemy " + i);
            }
        }
        s.clear(); // drop the two ultimates' own hits; what follows must be the Godslayer's damage alone
        s.chargeTo(150);
        Assertions.assertTrue(s.baseOn(2) > s.baseOn(0), "the marked enemy is the Blast's centre (not the first enemy)");
        Assertions.assertEquals(0, s.lossOn(0), 1e-9, "the non-adjacent first enemy was not reached by the Blast");
        Assertions.assertTrue(s.baseOn(2) > s.baseOn(1) && s.baseOn(1) > 0,
                "the marked target takes the centre share; its neighbour takes the smaller adjacent share");
        for (Enemy enemy : s.enemies) {
            Assertions.assertFalse(enemy.getBuffManager().hasState(MARK), "the mark is consumed by that Godslayer");
        }

        s.clear();
        s.chargeTo(150);
        Assertions.assertTrue(s.lossOn(0) > 0 && s.lossOn(2) == 0,
                "without a new ultimate the next Godslayer is back to the default first target");
    }

    @Test
    public void aDeadMarkedTargetFallsBackToALivingEnemy() {
        Scene s = new Scene();
        s.ultimateAt(2);
        s.battle.applyTrueDamage(s.him, s.enemies.get(2), DamageElement.ICE, s.enemies.get(2).getCurrentHp() * 2);
        s.battle.processRequests();
        Assertions.assertTrue(s.enemies.get(2).isDeath(), "precondition: the marked target fell");
        s.clear();
        s.chargeTo(150);
        Assertions.assertTrue(s.totalLoss() > 0, "the cast still lands on a living enemy instead of failing");
    }

    private static final class Scene {
        final Character him = CharacterFactory.create(MYDEI, LEVEL, false, null, null, 0);
        final List<Enemy> enemies = List.of(BattleFixture.monster(), BattleFixture.monster(),
                BattleFixture.monster(), BattleFixture.monster());
        final Battle battle = BattleFixture.started(List.of(him), enemies, BattleFixture.alwaysRoll(1.0));
        final Map<Integer, Damage> base = new LinkedHashMap<>();
        final Map<Integer, Double> loss = new LinkedHashMap<>();

        Scene() {
            battle.processRequests();
            him.getBuffManager().addBuff(new StateBuff("char:1404/blood_feud", 9, true));
            battle.processRequests();
            battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
                if (damage.getAttacker() != him || damage.getType() != DamageType.NORMAL || hpLoss <= 0) {
                    return;
                }
                int index = enemies.indexOf(damage.getDefender());
                base.putIfAbsent(index, damage);
                loss.merge(index, hpLoss, Double::sum);
            });
        }

        void ultimateAt(int enemy) {
            Assertions.assertTrue(battle.castImmediate(him.getSkills().get(SkillType.ULTRA), him,
                    List.of(enemies.get(enemy))), "precondition: the ultimate lands");
            battle.processRequests();
        }

        void chargeTo(int amount) {
            int need = amount - him.getResources().value(CHARGE);
            Assertions.assertTrue(need > 0, "precondition: charge needs to rise to " + amount);
            him.getResources().gain(CHARGE, need);
            battle.noteChangedResource(CHARGE);
            battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, him, CHARGE, need));
            battle.processRequests();
        }

        void clear() {
            base.clear();
            loss.clear();
        }

        double baseOn(int enemy) {
            Damage damage = base.get(enemy);
            return damage == null ? 0 : damage.getSkillBaseValue();
        }

        double lossOn(int enemy) {
            return loss.getOrDefault(enemy, 0.0);
        }

        double totalLoss() {
            return loss.values().stream().mapToDouble(Double::doubleValue).sum();
        }
    }
}
