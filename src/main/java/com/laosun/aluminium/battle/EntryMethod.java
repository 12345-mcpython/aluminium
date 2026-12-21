package com.laosun.aluminium.battle;

/**
 * How the teammate who actually opened a battle entered it.
 *
 * <p>A technique is not the only way to start a fight: a map basic attack does it too. The two are
 * stated separately, by {@code Battle.declareEntrant} or, for a basic attack, by the hit declaration
 * {@code Battle.declareMapAttack} itself. Both are overworld facts the engine cannot observe; once
 * declared, the in-battle consequences read the same entry.
 */
public enum EntryMethod {
    /** The entrant cast their own technique from the overworld. */
    TECHNIQUE,
    /** The entrant hit an enemy with their map basic attack. */
    MAP_ATTACK
}
