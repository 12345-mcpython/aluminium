package com.laosun.aluminium.op;

/**
 * What {@link ResetRuleChanceOp} parsed out of its effect.
 *
 * @param rule the id of the rule whose decaying probability is reset
 */
public record ResetRuleChanceArgs(String rule) implements OpArgs {
}
