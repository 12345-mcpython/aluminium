package com.laosun.aluminium.op;

/**
 * What {@link TauntOp} parsed out of its effect.
 *
 * @param turns how long the taunt lasts, in the holder's turns
 */
public record TauntArgs(Integer turns) implements OpArgs {
}
