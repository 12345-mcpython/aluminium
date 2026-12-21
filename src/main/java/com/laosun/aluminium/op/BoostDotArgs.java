package com.laosun.aluminium.op;

import com.laosun.aluminium.trigger.Magnitude;

/**
 * What {@link BoostDotOp} parsed out of its effect.
 *
 * @param magnitude the multiplier on the DoTs already on the target, as a share (0.4 = +40%)
 * @param element   the element whose DoTs are boosted, or {@code null} for all of them
 */
public record BoostDotArgs(Magnitude magnitude, String element) implements OpArgs {
}
