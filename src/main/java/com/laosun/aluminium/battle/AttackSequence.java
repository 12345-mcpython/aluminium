package com.laosun.aluminium.battle;

/**
 * The monotonically increasing per-attack window used by {@code once_per_attack}.
 *
 * <p><b>Why this is separate.</b> It is a boundary a rule-level {@code once_per_attack} compares
 * against, not a property of any one attack; keeping the counter beside the attack code made it look
 * like per-hit state. It advances at two moments: when a cast opens (before {@code CAST_SETUP}, so a
 * pre-cast HP payment belongs to the new action) and after an attack (before its after-attack events,
 * so those belong to a fresh window). Only equality against the current value is meaningful.
 */
public final class AttackSequence {

    private int value;

    /**
     * Advances to the next attack window.
     *
     * @return the new sequence number
     */
    public int next() {
        return ++value;
    }

    /**
     * @return the current sequence number
     */
    public int value() {
        return value;
    }
}
