package com.laosun.aluminium.op;

/**
 * What {@link RaiseElationGiftTurnsOp} parsed out of its effect.
 *
 * @param turns how many turns to add to this unit's 【好活当赏】 (positive)
 */
public record RaiseElationGiftTurnsArgs(int turns) implements OpArgs {
}
