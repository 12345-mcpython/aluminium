package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** {@code enemy_with_state_else_first_enemy}: prefer the state holder, else the first living opponent. */
public class EnemyWithStateFallbackTest {
    private static final int CASTER = 1003;
    private static final int LEVEL = 80;
    private static final String MARK = "test/priority_mark";

    @Test
    public void theHolderIsChosenAheadOfTheFirstEnemy() {
        Scene s = new Scene();
        s.enemies.get(2).getBuffManager().addBuff(new StateBuff(MARK, 1, true));
        s.fire();
        Assertions.assertTrue(s.loss.get(2) > 0, "the marked enemy is the commanded cast's main target");
        Assertions.assertEquals(0, s.loss.get(0), 1e-9, "the first enemy is not chosen while a holder exists");
    }

    @Test
    public void noHolderOrADeadHolderFallsBackToTheFirstLivingEnemy() {
        Scene fresh = new Scene();
        fresh.fire();
        Assertions.assertTrue(fresh.loss.get(0) > 0, "unmarked: first living enemy");
        Assertions.assertEquals(0, fresh.loss.get(1), 1e-9, "single-target cast did not reach the others");

        Scene dead = new Scene();
        dead.enemies.get(2).getBuffManager().addBuff(new StateBuff(MARK, 1, true));
        dead.battle.applyTrueDamage(dead.caster, dead.enemies.get(2), DamageElement.ICE,
                dead.enemies.get(2).getCurrentHp() * 2);
        dead.battle.processRequests();
        Assertions.assertTrue(dead.enemies.get(2).isDeath(), "precondition: the holder fell");
        dead.fire();
        Assertions.assertTrue(dead.loss.get(0) > 0, "dead holder: fallback to first living enemy");
    }

    private static final class Scene {
        final Character caster = CharacterFactory.create(CASTER, LEVEL);
        final List<Enemy> enemies = List.of(BattleFixture.monster(), BattleFixture.monster(), BattleFixture.monster());
        final Battle battle;
        final List<Double> loss = new ArrayList<>(List.of(0.0, 0.0, 0.0));

        Scene() {
            EffectSpec cast = new EffectSpec();
            TriggerSpecs.set(cast, "op", "CAST_SKILL");
            TriggerSpecs.set(cast, "skill", "COMMON");
            TriggerSpecs.set(cast, "target", "self");
            TriggerSpecs.set(cast, "castTarget", "enemy_with_state_else_first_enemy");
            TriggerSpecs.set(cast, "requireState", MARK);
            TriggerSpec rule = TriggerSpecs.rule("ULT_CAST", List.of("actor == self"), cast);
            TriggerSpecs.set(rule, "id", "aim_the_marked_enemy");
            caster.setTriggerTable(new TriggerTable(CASTER, List.of(rule)));
            battle = BattleFixture.started(List.of(caster), enemies, BattleFixture.alwaysRoll(1.0));
            battle.processRequests();
            battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
                if (damage.getAttacker() == caster && hpLoss > 0) {
                    int index = enemies.indexOf(damage.getDefender());
                    if (index >= 0) {
                        loss.set(index, loss.get(index) + hpLoss);
                    }
                }
            });
        }

        void fire() {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, caster, enemies.get(0), 0, 0));
            battle.processRequests();
        }
    }
}
