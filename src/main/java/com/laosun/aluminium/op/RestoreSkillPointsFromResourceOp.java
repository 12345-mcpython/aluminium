package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.state.Resource;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code RESTORE_SKILL_POINTS_FROM_RESOURCE}: fill the party's skill-point pool from a resource, consuming only the
 * amount actually restored. Nothing happens when the pool is already full or the resource is empty.
 */
public final class RestoreSkillPointsFromResourceOp implements OpHandler<OpArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.RESTORE_SKILL_POINTS_FROM_RESOURCE;
    }

    @Override
    public OpArgs parse(EffectSpec effect) {
        return OpArgs.NONE;
    }

    @Override
    public void validate(OpArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireResource(effect, op, rule);
        TriggerValidator.requireNoDuration(effect, op, rule);
        if (effect.getAmount() != null || effect.getPercent() != null || effect.getValue() != null
                || effect.getAmountFromResource() != null || effect.getAmountFromEvent() != null
                || effect.getAmountFromPrevious() != null || effect.getSpendAll() != null) {
            throw new IllegalArgumentException("Op " + op + " takes its amount from the named resource and the "
                    + "skill-point pool, so it states no separate amount (source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, OpArgs args) {
        CanHit holder = ctx.target();
        String id = ctx.effect().getResource().trim();
        Resource resource = TriggerInterpreter.resourceFor(ctx.battle(), holder, id, op().name());
        int missing = ctx.battle().getSkillPointMax() - ctx.battle().getSkillPoints();
        if (missing <= 0) {
            return;
        }
        int consumed = resource.spend(missing);
        if (consumed <= 0) {
            return;
        }
        TriggerInterpreter.fireResourceChanged(ctx.battle(), ctx.firing(), holder, id, -consumed);
        ctx.battle().gainSkillPoint(consumed);
    }
}
