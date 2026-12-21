package com.laosun.aluminium.op;

import com.laosun.aluminium.trigger.Magnitude;

/**
 * What {@link BoostToughnessOp} parsed out of its effect.
 *
 * @param magnitude   the multiplier on the toughness reduction this instance will cause
 * @param turns       the buff's lifetime
 * @param perStack    the counter whose layers multiply the share, or {@code null}
 * @param perStackCap the ceiling on those layers
 * @param buffName    the optional shared identity: a second boost with the same name refreshes the first instead of
 *                    adding to it; an unnamed boost keeps the additive behaviour of distinct sources
 */
public record BoostToughnessArgs(Magnitude magnitude, Integer turns, String perStack, Integer perStackCap,
                                 String buffName)
        implements OpArgs {
}
