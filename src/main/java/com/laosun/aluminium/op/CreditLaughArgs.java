package com.laosun.aluminium.op;

/**
 * What {@link CreditLaughPointsOp} parsed out of its effect: 「固定计入 N 点笑点」.
 *
 * <p>Both numbers are the op's own - the count it credits and how many of the holder's turns it lasts - so the run-time half
 * reads them from here rather than from the {@code EffectSpec}, and the load-time half can refuse a count that is not one.
 *
 * @param count the laugh points credited, whatever the party pool holds
 * @param turns how many of the holder's turns the frozen count lasts
 */
public record CreditLaughArgs(int count, int turns) implements OpArgs {
}
