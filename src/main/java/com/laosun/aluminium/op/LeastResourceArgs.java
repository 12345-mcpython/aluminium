package com.laosun.aluminium.op;

import java.util.List;

/**
 * Arguments of {@link SpendLeastResourceOp}.
 *
 * @param resources candidate resource ids
 * @param amount    how many points to spend, one per step from the least-positive option
 */
public record LeastResourceArgs(List<String> resources, int amount) implements OpArgs {
}
