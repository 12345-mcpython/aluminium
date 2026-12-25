package com.laosun.aluminium.test.content.enemies;

import com.google.gson.Gson;
import com.laosun.aluminium.battle.AutoPolicy;
import com.laosun.aluminium.data.EnemyKits;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.entity.EnemySkill;
import com.laosun.aluminium.model.EnemyKit;
import com.laosun.aluminium.test.support.BattleFixture;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The current-arbitration enemies use authored moves and the reference policy rotates through them.
 */
public class EnemyActionKitTest {

    private static final double EPS = 1e-9;

    @Test
    public void currentArbitrationMainEnemiesHaveAuthoredMoves() {
        for (int id : List.of(2013010, 3013010, 3024020, 2023030, 8003020, 4013010,
                2023020, 2013020, 402301001, 5024010, 503501202)) {
            EnemyKit kit = EnemyKits.of(id);
            Assertions.assertFalse(kit.isEmpty(), "missing authored move kit for " + id);
            Enemy enemy = EnemyFactory.create(id, 90, 3);
            Assertions.assertEquals(kit.rotation().size(), enemy.getActionRotation().size(),
                    "factory must wire the authored rotation for " + id);
            for (int i = 0; i < kit.rotation().size(); i++) {
                int moveId = kit.rotation().get(i);
                var move = kit.moves().stream()
                        .filter(candidate -> candidate.id() == moveId)
                        .findFirst().orElseThrow();
                EnemySkill skill = enemy.getActionRotation().get(i);
                Assertions.assertEquals(move.multiplier(), skill.getMultiplier(), EPS);
                Assertions.assertEquals(move.hits(), skill.getHits());
                Assertions.assertEquals(move.element(), skill.getElement());
                Assertions.assertEquals(move.sweep(), skill.getSweep());
                Assertions.assertEquals(move.neighbourMultiplier(), skill.getNeighbourMultiplier());
                Assertions.assertEquals(move.packetMultipliers(), skill.getPacketMultipliers());
            }
        }
    }

    @Test
    public void aKitMayDeclareItsPerTurnExtraActionAllowance() {
        Gson gson = new Gson();
        EnemyKit absent = gson.fromJson("{\"moves\":[],\"rotation\":[],\"modes\":[]}", EnemyKit.class);
        Assertions.assertEquals(0, absent.extraActionsPerTurn(),
                "the allowance is optional and defaults to none for every existing kit");
        EnemyKit declared = gson.fromJson(
                "{\"moves\":[],\"rotation\":[],\"modes\":[],\"extra_actions_per_turn\":2}",
                EnemyKit.class);
        Assertions.assertEquals(2, declared.extraActionsPerTurn());
        Assertions.assertEquals(0, EnemyKit.EMPTY.extraActionsPerTurn(),
                "sanity: the empty kit starts at zero, so the declared value came from the JSON name");
    }

    @Test
    public void theReferencePolicyUsesTheRotationInOrder() {
        Enemy enemy = EnemyFactory.create(3024020, 95, 3);
        List<Character> team = List.of(
                Character.fromAttributes("left", 100_000, 100, 100, 100),
                Character.fromAttributes("middle", 100_000, 100, 100, 100),
                Character.fromAttributes("right", 100_000, 100, 100, 100));
        Battle battle = BattleFixture.started(team, List.of(enemy));
        AutoPolicy policy = new AutoPolicy();

        Assertions.assertEquals(2.0, ((EnemySkill) policy.choose(battle, enemy).skill()).getMultiplier(), EPS);
        Assertions.assertEquals(2.2, ((EnemySkill) policy.choose(battle, enemy).skill()).getMultiplier(), EPS);
        Assertions.assertEquals(1.8, ((EnemySkill) policy.choose(battle, enemy).skill()).getMultiplier(), EPS);
        Assertions.assertEquals(2.7, ((EnemySkill) policy.choose(battle, enemy).skill()).getMultiplier(), EPS);
        Assertions.assertEquals(2.0, ((EnemySkill) policy.choose(battle, enemy).skill()).getMultiplier(), EPS,
                "the rotation wraps after its last row");
    }

    @Test
    public void aVariablePacketAttackExecutesThroughItsOwnBranch() {
        Enemy enemy = EnemyFactory.create(2013010, 95, 3);
        Character target = Character.fromAttributes("target", 100_000, 100, 100, 100);
        Battle battle = BattleFixture.started(List.of(target), List.of(enemy));
        EnemySkill grab = enemy.getActionRotation().get(2);

        Assertions.assertEquals(List.of(1.0, 4.0), grab.getPacketMultipliers());
        grab.execute(battle, enemy, List.of(target));

        Assertions.assertTrue(target.getCurrentHp() < 100_000, "the variable-packets branch dealt damage");
    }
}
