package com.laosun.aluminium.op;

import java.util.List;

/**
 * Arguments of {@link GainRandomResourceOp}.
 *
 * @param resources  candidate resource ids, chosen uniformly
 * @param amount     how many points to give (positive)
 * @param sameOption true: pick ONE option and give all points to it; false: roll afresh for every point
 */
public record RandomResourceArgs(List<String> resources, int amount, boolean sameOption) implements OpArgs {
}
