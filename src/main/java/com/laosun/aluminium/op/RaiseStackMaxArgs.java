package com.laosun.aluminium.op;

import com.laosun.aluminium.trigger.Magnitude;

/**
 * What {@link RaiseStackMaxOp} parsed out of its effect.
 *
 * @param buff      the named stack counter whose ceiling rises
 * @param magnitude the absolute ceiling it should reach
 */
public record RaiseStackMaxArgs(String buff, Magnitude magnitude) implements OpArgs {
}
