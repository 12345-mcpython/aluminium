package com.laosun.aluminium.op;

/**
 * Arguments of {@link ExtendBreakOp}.
 *
 * @param turns how many broken turns to add (positive); the state is the enemy's own weakness-break countdown
 */
public record ExtendBreakArgs(int turns) implements OpArgs {
}
