package com.laosun.aluminium.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * The hand-authored enemy action kit of one monster instance.
 *
 * <p>The generated monster tables give the stats and the skill rows, but the engine still has to
 * decide which row to use on a turn. A kit names the rows this monster can use and the order in
 * which the reference battle policy tries them. Every row is a real {@link EnemySkillData} entry,
 * so its damage is read from the same data as a character's or an old hand-written enemy's.
 *
 * @param moves                 the authored skill rows, in source order
 * @param rotation              skill ids in the order the reference policy cycles through them
 * @param modes                 optional counter-gated action sequences, tried in file order before the fallback
 * @param extraActionsPerTurn   extra actions the ordinary turn may append (the source's
 *                              {@code OneMorePerTurn} allowance); {@code 0} for none. Reset on every
 *                              ordinary turn, carried across the extra turns it pays for, and only spent
 *                              when the enemy really acted.
 */
public record EnemyKit(List<EnemySkillData> moves, List<Integer> rotation, List<EnemyKitMode> modes,
                       @SerializedName("extra_actions_per_turn") int extraActionsPerTurn) {

    /** The answer for a monster with no hand-authored kit. */
    public static final EnemyKit EMPTY = new EnemyKit(List.of(), List.of(), List.of(), 0);

    public EnemyKit {
        moves = moves == null ? List.of() : List.copyOf(moves);
        rotation = rotation == null ? List.of() : List.copyOf(rotation);
        modes = modes == null ? List.of() : List.copyOf(modes);
        if (extraActionsPerTurn < 0) {
            throw new IllegalArgumentException("extra_actions_per_turn must not be negative");
        }
    }

    public boolean isEmpty() {
        return moves.isEmpty();
    }
}
