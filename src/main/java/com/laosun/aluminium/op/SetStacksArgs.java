package com.laosun.aluminium.op;

import com.laosun.aluminium.trigger.Magnitude;

/**
 * What {@link SetStacksOp} parsed out of its effect.
 *
 * @param buffName  the counter to set
 * @param magnitude how many layers it should end up with
 */
public record SetStacksArgs(String buffName, Magnitude magnitude) implements OpArgs {
}
