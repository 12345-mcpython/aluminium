package com.laosun.aluminium.op;

/**
 * What {@link DelegateDamageOp} parsed out of its effect.
 *
 * @param skill the slot whose cast this rule hands to somebody else
 */
public record DelegateDamageArgs(String skill) implements OpArgs {
}
