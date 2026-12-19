package com.laosun.aluminium.engine;

import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.content.Constant;

import com.laosun.aluminium.entity.CanHit;
import lombok.Getter;
import lombok.ToString;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/**
 * A turn-based action queue using absolute-time-based turn ordering.
 * <p><b>Thread-safety:</b> This class is NOT thread-safe. It is designed to be used
 * exclusively on the main game/logic thread. External synchronization is required
 * if accessed from multiple threads.
 *
 * <p>Each combatant's {@link Signal} stores a <b>next action time</b> (absolute global time).
 * The queue maintains a global {@link #elapsed} clock and a {@link PriorityQueue} ordered by
 * {@code nextActionTime}. This avoids per-frame O(n) iterations and O(n log n) re-sorts.
 *
 * <p><b>Algorithm:</b>
 * <ul>
 *   <li>{@link #move()} - peeks the smallest {@code nextActionTime}, advances {@code elapsed}
 *   to that point. No iteration needed.</li>
 *   <li>{@link #setTopZero()} - takes the combatant on top of the heap, resets it to
 *   {@code elapsed + cycleTime()}, and re-inserts. O(log n).</li>
 *   <li>{@link #initialize()} - resets elapsed to zero, computes the first
 *   {@code nextActionTime} for all combatants (first round  x 1.5). O(n log n).</li>
 *   <li>{@link #addCombatant(CanHit)} - computes {@code nextActionTime = elapsed + cycleTime()},
 *   offers to heap. O(log n).</li>
 * </ul>
 *
 * <p>Derived display properties:
 * <pre>{@code timeRemaining  = max(0, nextActionTime - elapsed)
 * actionLength    = max(0, 10000 - timeRemaining * speed)}</pre>
 *
 * <p>Usage:
 * <pre>{@code
 * Queue q = new Queue(List.of(char1, char2, char3));
 * q.initialize();
 * q.move();         // advance to next combatant's turn
 * q.setTopZero();   // reset the acting combatant's action cycle
 * }</pre>
 */
@Getter
@ToString
public final class Queue {
    private static final double ACTION_THRESHOLD = 10000;
    /**
     * Tiny quantity used for float comparison: attributes an {@code elapsed} that lands exactly
     * on a round boundary to the *previous* round (see {@link #getRound()}).
     */
    private static final double EPSILON = 1e-9;
    /**
     * Heap ordered by {@link Signal#nextActionTime} (ascending), with the E4 scheduling
     * sequence as tie-break so equal action values have a defined order.
     *
     * <p>The comparator is written as an explicit lambda (rather than relying on {@link Signal}'s
     * {@code Comparable} natural order): the intent is clear, and {@link #snapshot()} reuses the
     * exact same comparison rule, so the two can never drift apart.
     */
    private final PriorityQueue<Signal> heap = new PriorityQueue<>(Signal::compareTo);
    /**
     * Global elapsed time since simulation start.
     */
    private double elapsed;
    /**
     * The combatant currently at their action point (set by move(), cleared by setTopZero()).
     */
    private Signal currentActor;
    /**
     * Pending extra turn actor: the next {@link #move()} is performed by them,
     * and it does not advance the clock (so it consumes no action value and does not
     * change the round either).
     *
     * <p>{@code null} = no extra turn. Identity is compared with {@code ==}; {@code CanHit}
     * does not override equals.
     */
    private CanHit extraTurnActor;

    /**
     * How many extra turns {@link #extraTurnActor} still owes: a second grant to the SAME unit while one is already
     * pending is another extra turn, not a replacement.
     *
     * <p>Reader: 1506 Silver Wolf LV.999's Eidolon 2 - 「每使【隐藏分】提高 120 点…获得 1 个额外回合」 pays one per milestone, and a
     * single move can cross two. Note: The schedule to restore is the snapshot taken at the FIRST grant
     * ({@link #extraTurnOriginalTime}) - it is the value the normal turn has to come back to after all of them.
     *
     * <p>Note: Grants to DIFFERENT units in one firing still collapse into this one slot (the later replaces the
     * earlier). That is a separate gap with no shipped reader today; it is registered in GAPS rather than guessed at.
     */
    private int extraTurnsOwed;

    /**
     * A unit that will act BEFORE the heap is consulted.
     *
     * <p>Why a separate slot rather than a heap entry: the heap is a schedule, and a unit with no action value cannot have one. This is
     * "who acts next regardless of the clock", which is what an inserted action is, and it is what `move()` hands out first.
     *
     * <p>Note: A second inserted action for the SAME unit is another turn owed rather than a duplicate; see
     * {@link #insertedTurnsOwed}. A second unit while one is waiting is still refused - the same one-slot limitation
     * the extra-turn slot documents above.
     */
    private Signal insertedSignal;

    /**
     * How many inserted actions {@link #insertedSignal}'s unit still owes.
     *
     * <p>Reader: 1415 Cyrene's ultimate gives 德谬歌 an extra turn, and the same ultimate can raise 【故事】 to 3, whose
     * clause gives her another. They are two grants to the same unit and both are owed; 1502's Aha extra turn is the
     * other reader. The first pending turn is the one {@link #insertedSignal} names; the counter keeps the rest without
     * changing the waiting-unit check.
     */
    private int insertedTurnsOwed;

    /**
     * Schedules an inserted action: the unit acts at the next {@link #move()}, and the clock does NOT move for it.
     *
     * <p>A second call for the same unit is another extra turn owed, not a duplicate; a different unit while one is
     * already waiting is still refused.
     *
     * @return whether it was accepted; a dead unit, or a different unit that is already waiting, is refused
     */
    public boolean insertAction(CanHit actor) {
        if (actor == null || actor.isDeath()) {
            return false;
        }
        if (insertedSignal != null) {
            if (insertedSignal.getCanHit() != actor) {
                return false;
            }
            insertedTurnsOwed++;
            return true;
        }
        insertedSignal = Signal.inserted(actor);
        insertedTurnsOwed = 1;
        return true;
    }

    /**
     * Whether an inserted action is waiting: the game's TurnInsertAction, i.e. a FREE turn - 「不消耗回合数」.
     * Battle.stepForward asks this beside hasPendingExtraTurn() so an inserted turn is announced and treated as an
     * extra one; otherwise nothing could tell it apart, and the unit's timed effects would be counted down by a turn
     * that costs nothing.
     *
     * @return {@code true} = a unit is waiting to act on an inserted turn
     */
    public boolean hasPendingInsertedAction() {
        return insertedSignal != null;
    }

    /**
     * Whether this unit has a place in the action order (as opposed to acting through an inserted action).
     */
    public boolean isInActionOrder(CanHit actor) {
        if (actor == null) {
            return false;
        }
        for (Signal s : heap) {
            if (s.getCanHit() == actor) {
                return true;
            }
        }
        return false;
    }

    /**
     * When the extra turn was granted, that actor's original {@code nextActionTime}.
     *
     * <p>The extra turn is implemented by temporarily pinning their action time to {@code elapsed}
     * (see {@link #grantExtraTurn}); it MUST be handed back afterwards, otherwise one of their
     * normal turns gets eaten by this extra turn.
     * What is stored is the snapshot taken at grant time, so that if someone else pushes or pulls
     * their action bar during the extra turn it does not matter.
     */
    private double extraTurnOriginalTime;
    /**
     * The schedule to restore on the next {@link #move()} after the extra turn actor has acted.
     *
     * <p>Why not restore it right inside the extra turn: after restoring, the top of the heap is
     * them again, and the next {@code move()} would directly advance their normal turn - the
     * extra turn would have been given away for nothing. So it is deferred to the start of the
     * next {@code move()}.
     */
    private ExtraTurnRestore pendingRestore;

    /**
     * Empty initializer
     */
    public Queue() {
    }

    /**
     * Creates a queue with an initial set of combatants, already initialized
     * (i.e. the first-round 150 action value multiplier has already been applied, matching
     * how {@code Battle} uses it).
     *
     * @param initialCombatants the starting combatants; must not be empty
     */
    public Queue(List<CanHit> initialCombatants) {
        if (initialCombatants.isEmpty()) {
            throw new IllegalArgumentException("Initial combatants cannot be empty");
        }
        addCombatants(initialCombatants);
        initialize();
    }

    // --- Combatant management ------------------------------------------

    /**
     * Returns the combatant that will act next (without advancing time).
     * This is the combatant with the smallest {@code nextActionTime}.
     */
    public CanHit peekNext() {
        Signal s = heap.peek();
        return s != null ? s.getCanHit() : null;
    }

    /**
     * Returns the combatant whose turn it is right now - i.e. the top of
     * the heap with remaining time {@code <= 0}. Returns {@code null} if no one
     * is at their action point, or if the queue is empty.
     *
     * <p>Typically called after {@link #move()} to get the acting combatant:</p>
     * <pre>{@code
     * queue.move();
     * CanHit actor = queue.getNext();  // the combatant who acts now
     * }</pre>
     */
    public CanHit getNext() {
        Signal s = heap.peek();
        if (s == null) return null;
        return s.getNextActionTime() <= elapsed ? s.getCanHit() : null;
    }

    /**
     * Returns the remaining time until the next combatant acts.
     */
    public double timeUntilNext() {
        Signal s = heap.peek();
        return s != null ? Math.max(0, s.getNextActionTime() - elapsed) : 0;
    }

    /**
     * The absolute global time of one combatant's next action, for readers that need to SEE a delay.
     *
     * <p>Why a readout exists at all: the delay itself is a private heap key ({@code nextActionTime}), so a clause like
     * "each hit delays the target by 4%, at most 8 times per target per turn" could be written but never judged - the
     * only public facts were "was it in the bar" and "who acts next". Reading the key makes the accumulated delay an
     * observable consequence instead of an untestable promise.
     *
     * @param combatant the unit
     * @return its next action time, or {@link Double#NaN} when it is not in the action bar
     */
    public double nextActionTimeOf(CanHit combatant) {
        for (Signal s : heap) {
            if (s.getCanHit() == combatant) {
                return s.getNextActionTime();
            }
        }
        return Double.NaN;
    }

    /**
     * Returns the combatant at the given logical queue position.
     * Note: requires snapshotting the heap; use sparingly.
     *
     * @param index queue position (0 = next to act)
     * @return the combatant at that position
     */
    public CanHit getCombatant(int index) {
        return snapshot().get(index).getCanHit();
    }

    /**
     * Returns the number of combatants in the queue.
     */
    public int size() {
        return heap.size();
    }

    /**
     * Adds a single combatant, scheduled one full cycle from the current global time.
     * Duplicates are ignored.
     *
     * <p>Note: The first-round x 1.5 multiplier is NOT applied here (it only affects
     * {@link #initialize()}): units that join mid-battle (summons) are queued at their
     * normal cycle. If the "first round" should later cover mid-battle entries too, change this
     * and update {@code QueueRoundTest} accordingly.
     *
     * @param combatant the combatant to add; null is silently ignored
     */
    public void addCombatant(CanHit combatant) {
        if (combatant == null) {
            return;
        }
        for (Signal s : heap) {
            if (s.getCanHit() == combatant) {
                return;
            }
        }
        // A unit at zero speed has no action value at all (cycleTime = 10000 / speed), so there is nothing to schedule: it is
        // skipped rather than refused. The game states this for the two memosprites whose panel says so --
        // "小伊卡的速度保持为0…并且不会出现在行动序列上" (1409's 1140903; 1415's Demiurge (德谬歌) has the same panel row). Such a unit stays in the battle --
        // targetable, castable at, commandable -- and simply never takes a turn.
        // Note: Before this, {@link Signal}'s guard turned the whole battle into an exception the moment one was summoned, which made
        // every clause that needs such a memosprite on the field unjudgeable.
        if (combatant.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get() <= 0) {
            return;
        }
        Signal sig = new Signal(combatant);
        sig.markScheduled();                 // E4: tie-break sequence number for equal action values
        sig.markActed(elapsed);              // remaining = cycleTime()，next = elapsed + cycleTime()
        heap.offer(sig);
    }

    /**
     * Adds multiple combatants at once.
     */
    public void addCombatants(List<? extends CanHit> combatants) {
        for (CanHit c : combatants) {
            addCombatant(c);
        }
    }

    /**
     * Removes a combatant and its signal from the queue.
     *
     * @param combatant the combatant to remove
     * @return {@code true} if found and removed
     */
    public boolean removeCombatant(CanHit combatant) {
        if (combatant == null) {
            return false;
        }
        return heap.removeIf(s -> s.getCanHit() == combatant);
    }

    // --- Simulation ----------------------------------------------------

    /**
     * Resets the simulation: all combatants' action cycles start from time zero,
     * with the first round stretched to 150 action value.
     */
    public void initialize() {
        elapsed = 0;
        currentActor = null;
        List<Signal> snapshot = new ArrayList<>(heap);
        heap.clear();
        for (Signal s : snapshot) {
            s.refreshSpeed();
            // First round 150, every later round 100 to the first cycle is x 1.5
            //
            // E4: the scheduling sequence number is deliberately not re-drawn here. The number
            // was already issued by entry order when addCombatant() created the Signal, and what is
            // iterated here is the heap's internal array - its order is determined by the heap
            // structure, so people with different speeds sit in different positions anyway. If the
            // number were re-drawn here, "units with equal speed act in entry order" would no longer
            // hold. initialize()'s only job is to zero the clock and apply the first-round multiplier.
            s.markFirstRound();                  // also sets remaining to 1.5  x  cycleTime()
            s.setNextActionTime(s.getRemaining());
            heap.offer(s);
        }
    }

    /**
     * Which round it currently is: derived from accumulated action value, {@code first round = 1}.
     *
     * <p>The intervals are closed on the right:
     * <pre>
     *   round 1: elapsed ∈ [0, 150]
     *   round 2: elapsed ∈ (150, 250]
     *   round 3: elapsed ∈ (250, 350]   … 100 per round
     * </pre>
     * That is, "the instant a round ends (elapsed lands exactly on the round boundary) still counts
     * as that round" - because action value advances continuously, and {@code elapsed == 150} means
     * the first round has just finished and the next one has not begun.
     * The implementation uses {@code -EPS} to attribute boundary values to the previous round.
     *
     * <p>Good enough for demos/logging; the real round driving (win/loss determination, stage turn
     * limits) happens elsewhere.
     *
     * @return the round, starting from 1
     */
    public int getRound() {
        double firstRound = Constant.ROUND_ACTION_VALUE * Constant.FIRST_ROUND_MULTIPLIER;
        if (elapsed <= firstRound) {
            return 1;
        }
        return 2 + (int) ((elapsed - firstRound - EPSILON) / Constant.ROUND_ACTION_VALUE);
    }

    /**
     * Advances time to the next combatant's action.
     *
     * <p>No iteration over all combatants - only advances the global clock.
     * The combatant that acts will have {@code nextActionTime == elapsed}
     * after this call (i.e., zero remaining time).
     *
     * <p>{@code elapsed} only ever increases: even if some signal falls before the current
     * clock due to floating-point error (see the note in {@link #advanceActionByPercent}), the
     * clock never goes backwards.
     *
     * @return the amount of time that passed
     */
    public double move() {
        if (heap.isEmpty()) {
            // The single "nobody can act" exit. `peek()` further down therefore cannot be null: nothing
            // between here and there removes from the heap (`applyPendingRestore` only re-times a signal,
            // and the extra-turn branch returns). A guard was added there once, throwing
            // RuntimeException("Queue next shouldn't be null!"); it was unreachable, and an unreachable
            // guard cannot be tested -- so it is gone rather than kept as decoration.
            currentActor = null;
            return 0;
        }
        // An inserted action cuts in front of everything, and the clock does not move for it -- the same "the clock does not
        // move" the extra turn states, but WITHOUT needing a place in the heap, which is what a zero-speed unit cannot have.
        if (insertedSignal != null) {
            Signal inserted = insertedSignal;
            if (insertedTurnsOwed > 1) {
                insertedTurnsOwed--;
            } else {
                insertedSignal = null;
                insertedTurnsOwed = 0;
            }
            currentActor = inserted;
            return 0;
        }
        // First handle "the pending restore left over from the previous extra turn",
        // then do the normal advance.
        if (pendingRestore != null) {
            applyPendingRestore();
        }
        // The extra turn cuts the line. The clock does not move, so no action value is
        // consumed and the round does not change either.
        if (extraTurnActor != null) {
            return moveExtraTurn();
        }
        Signal next = heap.peek();
        double timePassed = Math.max(0, next.getNextActionTime() - elapsed);
        elapsed = Math.max(elapsed, next.getNextActionTime());   // the clock never goes backwards
        // Pfix E2: record this clock advance on everyone's "cycle progress" ledger, so that a
        // mid-flight speed change can be rescheduled by "how far along they already are"
        // (see Signal#refreshSpeed(double)).
        if (timePassed > 0) {
            for (Signal s : heap) {
                s.advanceProgress(timePassed);
            }
        }
        currentActor = next;
        return timePassed;
    }

    /**
     * Consumes one extra turn: makes {@link #extraTurnActor} act immediately, with the clock
     * not moving.
     *
     * <p><b>Why their {@code nextActionTime} must be temporarily pinned to {@code elapsed}</b>:
     * the downstream code ({@code Battle.afterMove()}) finishes up based on "{@code currentActor} is
     * the top of the heap" - it calls {@link #setTopZero()} to recompute the actor's cycle from
     * {@code elapsed}. So the line-cutting semantics of an "extra turn" MUST be expressed as "they
     * are now at the front of the queue", otherwise the top of the heap is still someone else and
     * the action bar gets scrambled.
     *
     * <p>Once pinned, it MUST NOT be handed back here (handing it back puts them on top of the
     * heap again, and the next {@code move()} would directly advance their normal turn); the restore
     * is deferred to {@link #applyPendingRestore()} at the start of the next {@code move()}.
     *
     * @return always {@code 0}: an extra turn does not advance the clock
     */
    private double moveExtraTurn() {
        CanHit actor = extraTurnActor;
        if (extraTurnsOwed > 1) {
            // One of them is being taken now and the actor stays pending for the rest: the next move() cuts in again.
            extraTurnsOwed--;
        } else {
            extraTurnActor = null;
            extraTurnsOwed = 0;
        }

        Signal signal = null;
        for (Signal s : heap) {
            if (s.getCanHit() == actor) {
                signal = s;
                break;
            }
        }
        if (signal == null) {
            // They died / were removed from the queue after receiving the extra turn - this extra turn
            // is void, fall back to a normal advance.
            currentActor = null;
            return move();
        }

        // Temporarily pin to elapsed so the downstream code (Battle.afterMove to setTopZero) can
        // finish up normally on the basis that "they are at the front of the queue".
        // Note: The signal stays in the heap (only the key is changed + the heap is rebuilt): if it
        // were taken out, setTopZero()'s heap.remove(acting) would fail and the actor would be
        // silently dropped.
        // Note: Their original schedule MUST NOT be handed back here: doing so would put them back
        // on top of the heap, the next move() would directly advance their normal turn, and the
        // extra turn would effectively not have happened. So it is recorded into pendingRestore and
        // left for the start of the next move() to handle.
        pendingRestore = new ExtraTurnRestore(actor, extraTurnOriginalTime);
        signal.setRemaining(elapsed, 0);
        rebuildHeap();

        currentActor = signal;
        return 0;
    }

    /**
     * The "pending schedule restore" left behind by consuming an extra turn.
     */
    private record ExtraTurnRestore(CanHit actor, double originalActionTime) {
    }

    /**
     * Restores the extra-turn actor's schedule to "the value it had when the extra turn was
     * granted".
     *
     * <p>This happens after "the extra turn has been acted out and their cycle has already been
     * rescheduled at normal speed by {@link #setTopZero()}", so this step simply erases that
     * freebie - their normal turn is still waiting for them at its original position.
     */
    private void applyPendingRestore() {
        ExtraTurnRestore restore = pendingRestore;
        pendingRestore = null;
        for (Signal s : heap) {
            if (s.getCanHit() == restore.actor()) {
                s.setRemaining(elapsed, Math.max(0, restore.originalActionTime() - elapsed));
                rebuildHeap();
                return;
            }
        }
        // They are no longer in the queue (dead / removed): there is nothing to restore.
    }

    /**
     * Whether an extra turn is going to be taken by the next {@link #move()}.
     *
     * <p>True only while one is <b>pending</b>, and that is the one moment at which the queue can still tell an extra
     * turn from an ordinary one: {@link #move()} hands the turn over and consumes the flag in the same step, so from
     * the turn's own first boundary onward nothing outside the queue knows. Reader: {@code Battle.stepForward}, which
     * announces {@code EXTRA_TURN_STARTED} off it, before the move - "at the start of this extra turn" has to be in
     * place before the unit acts.
     */
    public boolean hasPendingExtraTurn() {
        return extraTurnActor != null;
    }

    /**
     * Gives {@code actor} an extra turn: the next {@link #move()} is performed by them,
     * and it consumes no action value (the clock does not move to the round does not change either).
     *
     * <p>Semantic points:
     * <ul>
     *   <li>An extra turn is NOT "filling up their action bar". Filling the bar moves their
     *       normal turn earlier, whereas an extra turn is a freebie and their normal turn's
     *       schedule stays untouched - so here their action time is temporarily pinned to
     *       {@code elapsed} and restored after they act.</li>
     *   <li>Repeated grants to the SAME unit ACCUMULATE: each call owes one more extra turn, and they are taken
     *       back to back (reader: 1506's Eidolon 2, one per 120 hidden points). The schedule restored afterwards is
     *       still the one snapshotted at the first grant, so the normal turn survives all of them.</li>
     *   <li>Target already dead / not in the queue to returns {@code false}, no extra turn.</li>
     *   <li>Only one person can hold an extra turn at a time; granting it to someone else
     *       replaces the previous holder (registered gap: no shipped reader needs more than one holder yet).</li>
     * </ul>
     *
     * <p>Typical usage (on-kill talents, e.g. Seele): call it inside {@code afterMove()} -
     * that is, after {@code setTopZero()} - so that the stored "original schedule" is the one from
     * after they acted and got pushed back.
     *
     * @param actor the unit that receives the extra turn
     * @return {@code true} = the extra turn has been scheduled
     */
    public boolean grantExtraTurn(CanHit actor) {
        if (actor == null || actor.isDeath()) {
            return false;
        }
        Signal signal = null;
        for (Signal s : heap) {
            if (s.getCanHit() == actor) {
                signal = s;
                break;
            }
        }
        if (signal == null) {
            return false;                            // not in the queue (not yet entered / removed)
        }
        if (extraTurnActor == actor) {
            // Another extra turn for the one already pending, not a replacement: they still owe the first. The snapshot
            // stays the first one's - it is the schedule the normal turn returns to after all of them.
            extraTurnsOwed++;
            return true;
        }
        extraTurnActor = actor;
        extraTurnOriginalTime = signal.getNextActionTime();
        extraTurnsOwed = 1;
        return true;
    }

    /**
     * Resets the current actor's action cycle (see {@link #move()}): its next action is
     * one full cycle from now, and it is re-inserted into the heap.
     *
     * <p><b>Why use currentActor instead of the top of the heap</b>: the name and meaning of this
     * method is "the action is over, push the actor back to the end of the queue". The top of
     * the heap is merely "whoever is earliest right now", and the two stop being equivalent once
     * action-bar manipulation is involved - for example, after an advance pulls someone to
     * {@code elapsed}, the top of the heap becomes that person; resetting by heap top would leave
     * the actor's cycle un-reset (they would act twice in a row) while someone else got reset.
     *
     * <p>When {@code currentActor == null} (this method was called without calling {@link #move()}),
     * nothing is done: silently pushing the heap top back by one cycle amounts to "skipping someone's
     * turn", which is a worse way to fail.
     */
    public void setTopZero() {
        Signal acting = currentActor;
        if (acting == null) {
            return;                                  // nobody is acting to nothing to do (do NOT touch the heap top)
        }
        currentActor = null;
        if (!heap.remove(acting)) {
            return;                                  // they are no longer in the queue (died and were removed)
        }
        acting.refreshSpeed();
        acting.endFirstRound();                      // the first-round multiplier applies once only
        acting.markScheduled();                      // E4: re-schedule to new sequence number (queued after equals)
        acting.markActed(elapsed);                   // remaining = cycleTime(), next = elapsed + cycle
        heap.offer(acting);
    }

    public boolean resetSignal(Signal signal) {
        if (signal == null || !heap.contains(signal)) {
            return false;
        }
        heap.remove(signal);
        signal.refreshSpeed();
        signal.endFirstRound();
        signal.markScheduled();              // E4: re-schedule to new sequence number
        signal.markActed(elapsed);
        heap.offer(signal);
        return true;
    }

    /**
     * After a speed change, reschedules that unit's action time (Pfix E2): their action time is
     * rescaled in proportion to the "progress already accumulated".
     *
     * <p>The caller is {@code Battle.onSpeedChanged} (triggered by {@code CanHit}'s attribute-change
     * callback). If the target is not in the queue (dead / not yet entered) it returns {@code false}
     * rather than raising.
     *
     * @param target the unit whose speed changed
     * @return {@code true} = their action time was rescheduled
     */
    public boolean refreshSpeed(CanHit target) {
        if (target == null) {
            return false;
        }
        for (Signal signal : heap) {
            if (signal.getCanHit() == target) {
                signal.refreshSpeed(elapsed);
                rebuildHeap();                       // the key changed, the heap needs reordering
                return true;
            }
        }
        return false;
    }

    // --- Action manipulation -----------------------------

    /**
     * Delays the target combatant's next action by the given time value (delay/push-back).
     *
     * <p>Adds {@code delay} to the target's {@code nextActionTime}, pushing
     * their turn further into the future. If the target is currently at the
     * top of the heap and within the delay window, this effectively moves
     * the next turn to another combatant.
     *
     * <p>Cost: O(n log n) due to heap rebuild after key modification.
     *
     * @param target the combatant to delay
     * @param delay  amount of time to push back (must be &ge; 0)
     * @return {@code true} if the target was found and delayed
     */
    public boolean delayAction(CanHit target, double delay) {
        if (target == null || delay < 0) {
            return false;
        }
        for (Signal s : heap) {
            if (s.getCanHit() == target) {
                s.setNextActionTime(s.getNextActionTime() + delay);
                s.setRemaining(elapsed, s.getNextActionTime() - elapsed);
                rebuildHeap();
                return true;
            }
        }
        return false;
    }

    /**
     * Advances the target combatant's next action by the given time value (advance/pull-forward).
     *
     * <p>Subtracts {@code advance} from the target's {@code nextActionTime},
     * pulling their turn closer. The next action time is clamped so it never
     * goes before the current global {@link #elapsed} time (cannot act in the past).
     *
     * <p>A value larger than the remaining time results in an immediate action
     * ({@code nextActionTime == elapsed}), meaning the target will act next.
     *
     * <p>Cost: O(n log n) due to heap rebuild after key modification.
     *
     * @param target  the combatant to advance
     * @param advance amount of time to pull forward (must be &ge; 0)
     * @return {@code true} if the target was found and advanced
     */
    public boolean advanceAction(CanHit target, double advance) {
        if (target == null || advance < 0) {
            return false;
        }
        for (Signal s : heap) {
            if (s.getCanHit() == target) {
                s.setNextActionTime(Math.max(elapsed, s.getNextActionTime() - advance));
                // Same ledger sync as delayAction: the pull must survive a later speed change too.
                s.setRemaining(elapsed, s.getNextActionTime() - elapsed);
                rebuildHeap();
                return true;
            }
        }
        return false;
    }

    /**
     * Advances the target combatant's next action by a percentage of their
     * remaining time.
     *
     * <p>If {@code percent = 1.0} (100%), the target acts immediately.
     * If {@code percent = 0.5} (50%), half the remaining wait is skipped.
     *
     * <p>Note: <b>The clamp is mandatory</b>: {@code a - (a-e)-p >= e} holds mathematically, but binary64
     * does not guarantee it - being off by one ulp makes {@code nextActionTime} slightly less than
     * {@code elapsed}, so {@link #move()} would wind the global clock backwards and then
     * {@link #setTopZero()} would go and reset the unit that "fell into the past", causing the real
     * actor to act twice in a row. Hence max() is taken here just as in {@link #advanceAction}.
     *
     * @param target  the combatant to advance
     * @param percent fraction of remaining time to skip (0.0 ~ 1.0)
     * @return {@code true} if the target was found and advanced
     */
    public boolean advanceActionByPercent(CanHit target, double percent) {
        if (target == null || percent < 0 || percent > 1) {
            return false;
        }
        for (Signal s : heap) {
            if (s.getCanHit() == target) {
                double remaining = Math.max(0, s.getNextActionTime() - elapsed);
                double advance = remaining * percent;
                s.setNextActionTime(Math.max(elapsed, s.getNextActionTime() - advance));
                rebuildHeap();
                return true;
            }
        }
        return false;
    }

    // --- Derived display values ----------------------------------------

    /**
     * Computes the remaining time until the given signal's next action.
     */
    public double getTimeRemaining(Signal s) {
        return Math.max(0, s.getNextActionTime() - elapsed);
    }

    /**
     * Computes the accumulated action length for the given signal.
     */
    public double getActionLength(Signal s) {
        double remaining = getTimeRemaining(s);
        return Math.max(0, ACTION_THRESHOLD - remaining * s.getSpeed());
    }

    /**
     * Returns a time-ordered snapshot of all signals for display or iteration.
     *
     * <p>The ordering rule is exactly the same as {@link Signal#compareTo}: first compare
     * {@code nextActionTime}, and on a tie compare the scheduling sequence number (Pfix E4). That
     * way the order of {@code snapshot()} is the actual acting order, and "what is displayed differs
     * from who actually acts" cannot happen.
     *
     * <p>Why reuse {@link Signal#compareTo} directly instead of writing a second comparison rule:
     * two rules would drift apart sooner or later, and that is exactly where E4's "display order !=
     * acting order" came from.
     *
     * <p>O(n log n), for debugging; what is returned is a copy, so modifying it does not affect the
     * action bar.
     */
    public List<Signal> snapshot() {
        List<Signal> list = new ArrayList<>(heap);
        list.sort(Signal::compareTo);
        return list;
    }

    // --- Internal ------------------------------------------------------

    /**
     * Rebuilds the heap after in-place key modifications. O(n log n).
     */
    private void rebuildHeap() {
        List<Signal> snapshot = new ArrayList<>(heap);
        heap.clear();
        heap.addAll(snapshot);
    }
}
