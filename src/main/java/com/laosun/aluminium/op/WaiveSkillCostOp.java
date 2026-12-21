package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code WAIVE_SKILL_COST}: a character's data slot costs no skill points for the rest of the battle.
 */
public final class WaiveSkillCostOp implements OpHandler<WaiveSkillCostArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.WAIVE_SKILL_COST;
    }

    @Override
    public WaiveSkillCostArgs parse(EffectSpec effect) {
        return new WaiveSkillCostArgs(effect.getSkillId(), Boolean.TRUE.equals(effect.getNextUse()));
    }

    @Override
    public void validate(WaiveSkillCostArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        if (args.skillId() == null || args.skillId() <= 0) {
            throw new IllegalArgumentException(
                    "Op " + op + " needs a positive \"skill_id\": the DATA slot of the skill, e.g. 9 for an Enhanced "
                            + "Skill rather than the SkillType (source: " + rule.getSource() + ")");
        }
        TriggerValidator.requireNoStackArguments(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, WaiveSkillCostArgs args) {
        CanHit owner = ctx.firing().owner();
        if (owner == null) {
            throw new IllegalStateException("Op " + op().name() + " needs a rule owner whose skill cost it can waive");
        }
        if (args.nextUse()) {
            owner.waiveNextSkillPointCost(args.skillId());
        } else {
            owner.waiveSkillPointCost(args.skillId());
        }
    }
}
