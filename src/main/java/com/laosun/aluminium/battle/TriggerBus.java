package com.laosun.aluminium.battle;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.Camp;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.trigger.CastFacts;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;

import java.util.List;

/**
 * The trigger-table bus: who is asked about an event, in which order, and with what firing state.
 *
 * <p><b>Why this is separate.</b> The battle owns the characters and the events; this object owns the
 * <b>delivery</b>: our characters first, then the warehouse listeners, then held rules on a wave, all
 * inside one {@link TriggerFiring} so nesting and the "total damage of this firing" have one owner.
 */
public final class TriggerBus {

    private final Battle battle;
    private final TriggerFacts facts;
    private final WarehouseListeners warehouse = new WarehouseListeners();
    private final DeferredTriggers deferred = new DeferredTriggers();
    private final TriggerFiring firing = new TriggerFiring();
    /**
     * Tables owned by the stage rather than by a unit: each is asked once per event, with the first living ally
     * as the rule owner ("self"). Stage rules are written as team-wide clauses (actor is_ally, all_allies, ...),
     * so one owner-less table must not be asked once per character or a round-start damage would land four times.
     */
    private final java.util.List<TriggerTable> stageTables = new java.util.ArrayList<>();

    /**
     * @param battle the battle whose characters are asked
     * @param facts  the last-firing facts read by the condition DSL
     */
    public TriggerBus(Battle battle, TriggerFacts facts) {
        this.battle = battle;
        this.facts = facts;
    }

    /**
     * @param listener  the unit
     * @param warehouse the table to ask
     */
    public void registerWarehouseListener(Character listener, TriggerTable warehouse) {
        this.warehouse.register(listener, warehouse);
    }

    /**
     * @param listener the unit
     */
    public void registerWarehouseListener(Character listener) {
        warehouse.register(listener);
    }

    /**
     * Registers a battle-wide rule table (a stage effect). It is asked once per event, after the party and the
     * warehouse listeners, with the first living ally as the owner.
     *
     * @param table the stage rules; {@code null} or empty is ignored
     */
    public void registerStageTable(TriggerTable table) {
        if (table != null && !table.isEmpty()) {
            stageTables.add(table);
        }
    }

    /**
     * Holds a rule until a wave brings enemies in.
     *
     * @param rule    the rule
     * @param context its firing context
     */
    public void deferUntilWave(TriggerTable.CompiledRule rule, TriggerTable.TriggerContext context) {
        deferred.hold(rule, context);
    }

    /**
     * Fires one event to every table that should hear it.
     *
     * @param event            the event
     * @param actor            who caused it
     * @param target           its subject
     * @param hitCount         how many targets were hit
     * @param amount           its magnitude
     * @param damage           the settled instance, or {@code null}
     * @param fromCast         the cast category, or {@code null}
     * @param skillId          the skill row id, or {@code 0}
     * @param weakHitCount     how many hit targets shared the weakness
     * @param attackHitTargets the targets the attack hit
     * @return how many rules fired
     */
    public int fire(TriggerEvent event, CanHit actor, CanHit target, int hitCount, double amount,
                    Damage damage, SkillCategory fromCast, int skillId, int weakHitCount,
                    List<CanHit> attackHitTargets) {
        firing.begin(event);
        try {
            int fired = 0;
            CastFacts castFacts = new CastFacts(skillId, weakHitCount, attackHitTargets);
            for (Character ally : battle.characters()) {
                if (ally == null) {
                    continue;
                }
                if (ally.isDeath()) {
                    // DEATH is addressed to the unit that just fell; every other event skips the dead.
                    if (event != TriggerEvent.DEATH || ally != target) {
                        continue;
                    }
                }
                TriggerTable table = ally.getTriggerTable();
                if (table == null || table.isEmpty()) {
                    continue;
                }
                fired += TriggerInterpreter.fire(battle, table, event,
                        new TriggerTable.TriggerContext(ally, actor, target, hitCount, amount, damage, battle,
                                fromCast).withCastFacts(castFacts));
            }
            // Enemy-owned tables see the same event stream. In particular a DEATH event must
            // still reach the owner that just fell: its rule is a deathrattle, not a living-unit
            // reaction. Monster actions use the table's owner for every "self"/"all_allies" read.
            for (Enemy enemy : battle.enemyUnits()) {
                if (enemy == null) {
                    continue;
                }
                if (enemy.isDeath() && (event != TriggerEvent.DEATH || enemy != target)) {
                    continue;
                }
                TriggerTable table = enemy.getTriggerTable();
                if (table == null || table.isEmpty()) {
                    continue;
                }
                fired += TriggerInterpreter.fire(battle, table, event,
                        new TriggerTable.TriggerContext(enemy, actor, target, hitCount, amount, damage, battle,
                                fromCast).withCastFacts(castFacts));
            }
            // Warehouse listeners are asked separately: they are owned but not deployed, so they must not be
            // in `characters` (that list feeds the action queue).
            for (java.util.Map.Entry<Character, TriggerTable> entry : warehouse.entries()) {
                Character listener = entry.getKey();
                if (listener == null || listener.isDeath()) {
                    continue;
                }
                TriggerTable table = entry.getValue();
                if (table == null || table.isEmpty()) {
                    continue;
                }
                fired += TriggerInterpreter.fire(battle, table, event,
                        new TriggerTable.TriggerContext(listener, actor, target, hitCount, amount, damage, battle,
                                fromCast).withCastFacts(castFacts));
            }
            if (!stageTables.isEmpty()) {
                Character stageOwner = firstLivingCharacter();
                if (stageOwner != null) {
                    for (TriggerTable table : stageTables) {
                        fired += TriggerInterpreter.fire(battle, table, event,
                                new TriggerTable.TriggerContext(stageOwner, actor, target, hitCount, amount, damage,
                                        battle, fromCast).withCastFacts(castFacts));
                    }
                }
            }
            if (event == TriggerEvent.WAVE_START && !deferred.isEmpty()) {
                for (DeferredTriggers.Held trigger : deferred.release()) {
                    TriggerInterpreter.apply(battle, trigger.rule(), trigger.context());
                    fired++;
                }
            }
            return fired;
        } finally {
            firing.end();
        }
    }

    /**
     * @param payload the cast firing data
     * @return how many rules fired
     */
    public int fire(TriggerPayload.Cast payload) {
        return fire(payload.event(), payload.actor(), payload.target(), payload.hitCount(), payload.amount(),
                null, payload.fromCast(), payload.skillId(), payload.weakHitCount(), payload.attackHitTargets());
    }

    /** The rule owner of a stage table: the first living character, or {@code null} when nobody is left. */
    private Character firstLivingCharacter() {
        for (Character ally : battle.characters()) {
            if (ally != null && !ally.isDeath()) {
                return ally;
            }
        }
        return null;
    }

    /**
     * @param payload the damage firing data
     * @return how many rules fired
     */
    public int fire(TriggerPayload.DamagePayload payload) {
        return fire(payload.event(), payload.actor(), payload.target(), 0, payload.amount(),
                payload.damage(), payload.fromCast(), payload.skillId(), 0, payload.attackHitTargets());
    }

    /**
     * @param payload the subject firing data
     * @return how many rules fired
     */
    public int fire(TriggerPayload.Subject payload) {
        return fire(payload.event(), payload.actor(), payload.target(), 0, payload.amount(),
                null, payload.fromCast(), 0, 0, List.of());
    }

    /**
     * @param payload the ally-subject firing data
     * @return how many rules fired, or {@code 0} for a non-ally subject
     */
    public int fireForAlly(TriggerPayload.AllySubject payload) {
        if (payload.target() == null || payload.target().getCamp() != Camp.PLAYER) {
            return 0;
        }
        return fire(payload.event(), payload.actor(), payload.target(), 0, payload.amount(),
                null, null, 0, 0, List.of());
    }

    /**
     * Announces a heal with the cast category that produced it. A heal on a non-ally target is not announced, as
     * before; the category rides only when the healing came from a cast.
     */
    public int fireHealed(CanHit healer, CanHit target, double healed, SkillCategory fromCast) {
        if (target == null || target.getCamp() != Camp.PLAYER) {
            return 0;
        }
        return fire(TriggerEvent.HEALED, healer, target, 0, healed, null, fromCast, 0, 0, List.of());
    }

    /**
     * @param payload the plain firing data
     * @return how many rules fired
     */
    public int fire(TriggerPayload.Simple payload) {
        return fire(payload.event(), payload.actor(), payload.target(), payload.hitCount(), payload.amount(),
                null, null, 0, 0, List.of());
    }

    /**
     * @param payload the state-ended firing data
     * @return how many rules fired
     */
    public int fire(TriggerPayload.StateEnded payload) {
        String previous = facts.stateEndedName();
        facts.stateEndedName(payload.stateName());
        try {
            return fire(payload.event(), payload.actor(), payload.target(), 0, payload.amount(),
                    null, null, 0, 0, List.of());
        } finally {
            facts.stateEndedName(previous);
        }
    }

    /**
     * @param payload the stack-gained firing data
     * @return how many rules fired
     */
    public int fire(TriggerPayload.StackGained payload) {
        String previous = facts.stackGainedName();
        facts.stackGainedName(payload.stackName());
        try {
            return fire(payload.event(), payload.actor(), payload.target(), 0, payload.amount(),
                    null, null, 0, 0, List.of());
        } finally {
            facts.stackGainedName(previous);
        }
    }

    /**
     * @param payload the resource-changed firing data
     * @return how many rules fired
     */
    public int fire(TriggerPayload.ResourceChanged payload) {
        String previous = facts.changedResource();
        double previousOverflow = facts.changedResourceOverflow();
        facts.changedResource(payload.resource());
        facts.changedResourceOverflow(payload.overflow());
        try {
            return fire(payload.event(), payload.actor(), payload.target(), 0, payload.amount(),
                    null, null, 0, 0, List.of());
        } finally {
            facts.changedResource(previous);
            facts.changedResourceOverflow(previousOverflow);
        }
    }

    /**
     * @param amount the damage settled by this instance
     */
    public void addSettledDamage(double amount) {
        firing.addSettledDamage(amount);
    }

    /**
     * @return the damage settled by the outermost firing
     */
    public double settledDamage() {
        return firing.settledDamage();
    }
}
