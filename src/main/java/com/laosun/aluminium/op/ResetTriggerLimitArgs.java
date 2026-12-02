package com.laosun.aluminium.op;

/**
 * What {@link ResetTriggerLimitOp} parsed out of its effect.
 *
 * @param rule the id of the rule whose firing limit is cleared
 */
public record ResetTriggerLimitArgs(String rule) implements OpArgs {
}
