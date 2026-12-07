package com.laosun.aluminium.test.engine;


import com.laosun.aluminium.buff.DotBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

/**
 * The per-action marks ({@code lostHpThisAction} / {@code hpLostThisAction} / {@code lethallyHitThisAction}) are
 * closed at EVERY turn boundary, not only at the ones where the unit goes on to act.
 *
 * <p><b>Why this is worth a judge.</b> {@code Battle.beforeMove()} clears them on its main path, but three
 * branches leave the method early -- a suspended turn, a unit killed by its own turn-start settlement, and a unit
 * killed by the buff tick that follows -- and none of them cleared anything. {@code TurnLoop} still calls
 * {@code afterMove()} for those turns, so the previous action's marks stayed readable through that turn's
 * {@code TURN_END} and its {@code processRequests()}. The readers are shipped selectors and magnitudes
 * ({@code all_allies_lost_hp_this_action}, {@code all_allies_lethally_hit_this_action}, the per-action HP-loss sum),
 * so a stale mark answers for an action that is already over.
 *
 * <p><b>What must NOT change.</b> The clear stays where the action window opens: turn-start settlement (a DOT
 * tick) is settled BEFORE that point and must not leak into the action's own marks. The last case pins that.
 */
public class TurnBoundaryClearsActionMarksTest {

    private static final int OWNER = 1001;
    private static final int LEVEL = 80;

    /**
     * A unit killed by its own turn-start DOT takes no action, and the previous action's marks are gone anyway.
     */
    @Test
    public void aTurnKilledByItsOwnSettlementClosesThePreviousAction() {
        Fixture f = new Fixture();
        f.actOn(f.first);
        Assertions.assertTrue(f.battle.hpLostThisAction(f.first) > 0.0,
                "precondition: the ally's action marked the first enemy");

        f.second.getBuffManager().addBuff(new DotBuff(f.owner, DamageElement.FIRE, 999_999_999.0, 3));
        f.beginTurnOf(f.second);
        Assertions.assertTrue(f.second.isDeath(), "precondition: the DOT killed it, so the turn produced no action");

        f.assertTheFirstEnemysMarksAreGone();
    }

    /**
     * A suspended turn (the [协奏] shape) passes without the unit, and closes the previous action all the same.
     */
    @Test
    public void aSuspendedTurnClosesThePreviousAction() {
        Fixture f = new Fixture();
        f.actOn(f.first);
        Assertions.assertTrue(f.battle.hpLostThisAction(f.first) > 0.0,
                "precondition: the ally's action marked the first enemy");

        DotBuff suspending = new DotBuff(f.owner, DamageElement.FIRE, 1.0, 3);
        suspending.setSuspendsTurns(true);
        f.second.getBuffManager().addBuff(suspending);
        Assertions.assertTrue(f.second.getBuffManager().suspendsTurns(),
                "precondition: the state carries the flag, so its turn passes without it");
        f.beginTurnOf(f.second);

        f.assertTheFirstEnemysMarksAreGone();
    }

    /**
     * The other side of the boundary: the clear belongs where the action window OPENS, so a DOT that settles at
     * the start of the turn is settled before it and does not become part of the action's own marks.
     */
    @Test
    public void turnStartSettlementStaysOutOfTheActionWindow() {
        Fixture f = new Fixture();
        double hpBefore = f.second.getCurrentHp();
        f.second.getBuffManager().addBuff(new DotBuff(f.owner, DamageElement.FIRE, 5_000.0, 3));

        f.beginTurnOf(f.second);

        Assertions.assertTrue(f.second.getCurrentHp() < hpBefore,
                "precondition: the DOT really settled at the start of the turn");
        Assertions.assertEquals(0.0, f.battle.hpLostThisAction(f.second), 1e-9,
                "the action window opens after the turn-start settlement, so that settlement is not part of it");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private static final class Fixture {
        private final Character owner = CharacterFactory.create(OWNER, LEVEL);
        private final Enemy first = BattleFixture.dummy();
        private final Enemy second = BattleFixture.dummy();
        private final Battle battle =
                BattleFixture.started(List.of(owner), List.of(first, second), BattleFixture.alwaysRoll(0.0));

        /**
         * The ally takes a whole turn and hits {@code target}, which is what fills the per-action marks.
         */
        private void actOn(Enemy target) {
            battle.setCurrentMove(signalOf(battle, owner));
            battle.beforeMove();
            battle.performAction(Objects.requireNonNull(owner.getSkills().get(SkillType.COMMON),
                    "the owner must have a basic attack"), List.of(target));
            battle.afterMove();
        }

        /**
         * Opens {@code unit}'s turn and stops there, so the marks can be read at the boundary itself.
         */
        private void beginTurnOf(CanHit unit) {
            battle.setCurrentMove(signalOf(battle, unit));
            battle.beforeMove();
        }

        private void assertTheFirstEnemysMarksAreGone() {
            Assertions.assertAll("a turn that produces no action still closes the previous action's window",
                    () -> Assertions.assertEquals(0.0, battle.hpLostThisAction(first), 1e-9,
                            "the previous action's HP loss is not readable in this turn"),
                    () -> Assertions.assertFalse(battle.lostHpThisAction().contains(first),
                            "...and the previous action's victim is not in this turn's set"));
        }
    }

    private static Signal signalOf(Battle battle, CanHit unit) {
        return battle.queue().snapshot().stream()
                .filter(signal -> signal.getCanHit() == unit)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no signal for " + unit.getName()));
    }
}
