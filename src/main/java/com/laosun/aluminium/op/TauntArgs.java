package com.laosun.aluminium.op;

/**
 * What {@link TauntOp} parsed out of its effect.
 *
 * @param turns    how long the taunt lasts, in the holder's turns
 * @param buffName the name the marker answers to ({@code REMOVE_STATE} can take it off by this name), or
 *                 {@code null} when the rule does not name it
 */
public record TauntArgs(Integer turns, String buffName) implements OpArgs {
}
