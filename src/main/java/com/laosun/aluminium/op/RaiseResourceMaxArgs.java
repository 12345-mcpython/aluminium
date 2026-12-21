package com.laosun.aluminium.op;

import com.laosun.aluminium.trigger.Magnitude;

/**
 * What {@link RaiseResourceMaxOp} parsed out of its effect.
 *
 * @param resource  the resource whose <b>declaration</b> rises
 * @param magnitude how far it rises
 */
public record RaiseResourceMaxArgs(String resource, Magnitude magnitude) implements OpArgs {
}
