package com.laosun.aluminium.op;

/**
 * What {@link SpendStepsOp} parsed out of its effect.
 *
 * @param steps the written {@code "<counter>:<step>"} - which counter is consumed and how wide one milestone is
 */
public record SpendStepsArgs(String steps) implements OpArgs {
}
