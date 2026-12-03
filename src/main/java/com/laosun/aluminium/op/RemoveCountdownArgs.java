package com.laosun.aluminium.op;

/**
 * What {@link RemoveCountdownOp} parsed out of its effect.
 *
 * @param name the countdown's log name (the same string {@code START_COUNTDOWN} placed it under)
 */
public record RemoveCountdownArgs(String name) implements OpArgs {
}
