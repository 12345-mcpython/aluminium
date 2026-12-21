package com.laosun.aluminium.op;

/**
 * What {@link WaiveSkillCostOp} parsed out of its effect.
 *
 * @param skillId the data slot whose skill-point cost is waived
 * @param nextUse whether only the next cast is waived
 */
public record WaiveSkillCostArgs(Integer skillId, boolean nextUse) implements OpArgs {
}
