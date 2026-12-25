package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.battle.AutoPolicy;
import com.laosun.aluminium.battle.BattleListener;
import com.laosun.aluminium.battle.TurnLoop;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * An enemy's per-turn extra-action allowance (the source's {@code OneMorePerTurn}): the ordinary turn may append
 * a fixed number of extra turns.
 *
 * <p>The turn loop is the reference {@code TurnLoop.policyDriven} one, so the extra turns use the same
 * {@code AutoPolicy} enemy rotation as ordinary ones. The counters are installed on the enemy itself; they pin
 * that the extra turn is a real extra-turn boundary, not merely a second call to the skill.
 */
public class EnemyExtraActionTest {

    private static final double EPS = 1e-9;
    private static final String EXTRA_STARTED = "extra_started";
    private static final String ENEMY_CASTS = "enemy_casts";
    private static final int FAST_ENEMY = 2013010;

    @Test
    public void aOneActionAllowanceAppendsExactlyOneExtraTurnAndResetsNextTurn() {
        Enemy enemy = enemy(1);
        List<CanHit> actors = new ArrayList<>();
        Battle battle = battleWith(enemy);
        TurnLoop loop = loop(battle, actors);

        Assertions.assertTrue(loop.step(1));
        Assertions.assertSame(enemy, actors.get(0));
        Assertions.assertEquals(0, enemy.getResources().value(EXTRA_STARTED), EPS,
                "an ordinary turn is not an extra turn");
        Assertions.assertEquals(1, enemy.getResources().value(ENEMY_CASTS), EPS);
        Assertions.assertSame(enemy, battle.getExtraTurnActor(), "the real action earned one extra turn");

        Assertions.assertTrue(loop.step(2));
        Assertions.assertSame(enemy, actors.get(1), "the extra turn is the enemy's own next move");
        Assertions.assertEquals(1, enemy.getResources().value(EXTRA_STARTED), EPS,
                "it is announced as an extra turn, not as another ordinary one");
        Assertions.assertEquals(2, enemy.getResources().value(ENEMY_CASTS), EPS);
        Assertions.assertNull(battle.getExtraTurnActor(), "the allowance of one is now spent");

        // The enemy is much faster than the hero, so its next move is its ordinary turn again and the
        // allowance is renewed there.
        Assertions.assertTrue(loop.step(3));
        Assertions.assertSame(enemy, actors.get(2));
        Assertions.assertEquals(1, enemy.getResources().value(EXTRA_STARTED), EPS,
                "the renewed allowance has not produced a turn yet");
        Assertions.assertSame(enemy, battle.getExtraTurnActor(), "a new ordinary turn resets the allowance");
        Assertions.assertTrue(loop.step(4));
        Assertions.assertEquals(2, enemy.getResources().value(EXTRA_STARTED), EPS);
        Assertions.assertEquals(4, enemy.getResources().value(ENEMY_CASTS), EPS);
    }

    @Test
    public void anAllowanceOfTwoCarriesAcrossItsOwnExtraTurnsAndStopsWhenSpent() {
        Enemy enemy = enemy(2);
        List<CanHit> actors = new ArrayList<>();
        Battle battle = battleWith(enemy);
        TurnLoop loop = loop(battle, actors);

        Assertions.assertTrue(loop.step(1));
        Assertions.assertSame(enemy, battle.getExtraTurnActor(), "one extra action is granted after the ordinary turn");
        Assertions.assertTrue(loop.step(2));
        Assertions.assertEquals(1, enemy.getResources().value(EXTRA_STARTED), EPS);
        Assertions.assertSame(enemy, battle.getExtraTurnActor(),
                "the extra turn must not reset the allowance: the second extra action is still owed");
        Assertions.assertTrue(loop.step(3));
        Assertions.assertEquals(2, enemy.getResources().value(EXTRA_STARTED), EPS);
        Assertions.assertEquals(3, enemy.getResources().value(ENEMY_CASTS), EPS);
        Assertions.assertNull(battle.getExtraTurnActor(), "two extra actions paid for three turns: now it stops");

        // The next ordinary turn renews the allowance from the start.
        Assertions.assertTrue(loop.step(4));
        Assertions.assertEquals(2, enemy.getResources().value(EXTRA_STARTED), EPS);
        Assertions.assertSame(enemy, battle.getExtraTurnActor());
        Assertions.assertEquals(1, enemy.getExtraActionsRemaining(),
                "the ordinary turn reset the allowance to two, and the grant just spent one");
    }

    /**
     * A turn that passed without casting (as {@code TestTurns.take} or a skipped policy turn does) is not an
     * action: it must not schedule a free turn that never had a cast behind it.
     */
    @Test
    public void aTurnWithoutACastEarnsNothing() {
        Enemy enemy = enemy(1);
        Battle battle = battleWith(enemy);

        battle.stepForward();
        Assertions.assertSame(enemy, battle.currentMove().getCanHit());
        battle.beforeMove();
        battle.afterMove();
        Assertions.assertEquals(0, enemy.getResources().value(ENEMY_CASTS), EPS, "nothing was cast");
        Assertions.assertNull(battle.getExtraTurnActor(), "an empty turn earns no extra action");
        Assertions.assertEquals(0, enemy.getResources().value(EXTRA_STARTED), EPS);

        // The ordinary turn that does cast still earns its allowance.
        battle.stepForward();
        Assertions.assertSame(enemy, battle.currentMove().getCanHit());
        battle.beforeMove();
        battle.performAction(enemy.nextActionSkill(), List.of(battle.allies().getFirst()));
        battle.afterMove();
        Assertions.assertEquals(1, enemy.getResources().value(ENEMY_CASTS), EPS);
        Assertions.assertSame(enemy, battle.getExtraTurnActor());
    }

    private static Enemy enemy(int allowance) {
        Enemy enemy = EnemyFactory.create(FAST_ENEMY, 90, 3);
        enemy.setExtraActionsPerTurn(allowance);
        enemy.setTriggerTable(new TriggerTable(0, List.of(
                TriggerSpecs.rule(TriggerEvent.EXTRA_TURN_STARTED.name(),
                        List.of("actor == self"), gain(EXTRA_STARTED)),
                TriggerSpecs.rule(TriggerEvent.ENEMY_SKILL_CAST.name(), List.of(), gain(ENEMY_CASTS)))));
        enemy.getResources().register(EXTRA_STARTED, 50, 0);
        enemy.getResources().register(ENEMY_CASTS, 50, 0);
        return enemy;
    }

    private static Battle battleWith(Enemy enemy) {
        Character hero = Character.fromAttributes("hero", 100_000_000, 100, 100, 1);
        return BattleFixture.started(List.of(hero), List.of(enemy));
    }

    private static TurnLoop loop(Battle battle, List<CanHit> actors) {
        return TurnLoop.policyDriven(battle, new AutoPolicy(), new BattleListener() {
            @Override
            public void onTurnStart(CanHit actor, int turn) {
                actors.add(actor);
            }
        });
    }

    private static EffectSpec gain(String resource) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "GAIN_RESOURCE");
        TriggerSpecs.set(effect, "resource", resource);
        TriggerSpecs.set(effect, "amount", 1.0);
        TriggerSpecs.set(effect, "target", "self");
        return effect;
    }
}
