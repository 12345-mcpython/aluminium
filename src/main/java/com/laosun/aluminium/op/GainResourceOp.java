package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code GAIN_RESOURCE}: credit a counter, clamped by its cap and overflow rules, and announce the move.
 *
 * <p>The unit measured is the one that <b>receives</b>, not the rule's owner: an effect may grant to somebody else, and
 * measuring the owner read 0 on both sides for a teammate's counter.
 */
public final class GainResourceOp implements OpHandler<ResourceMoveArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.GAIN_RESOURCE;
    }

    @Override
    public ResourceMoveArgs parse(EffectSpec effect) {
        return new ResourceMoveArgs(
                effect.getResource() == null ? "" : effect.getResource().trim(),
                effect,
                Boolean.TRUE.equals(effect.getSpendAll()),
                Boolean.TRUE.equals(effect.getOverflowOnly()),
                Boolean.TRUE.equals(effect.getToMax()),
                effect.getMaxPerRound(),
                effect.getAmountFromPrevious(),
                effect.getAmountFromEvent(),
                effect.getAmountFromResource(),
                effect.getAmountFromAttr(),
                effect.getAmountPercent(),
                effect.getAmountPercentFromResource(),
                effect.getAmountCap());
    }

    @Override
    public void validate(ResourceMoveArgs args, EffectSpec effect, TriggerSpec rule) {
        TriggerValidator.requireResourceMovement(effect, op().name(), rule);
    }

    @Override
    public void apply(OpContext ctx, ResourceMoveArgs args) {
        CanHit mover = ctx.target();
        String movedId = args.resource();
        int before = TriggerInterpreter.resourceAmount(ctx.battle(), mover, movedId);
        int requested = TriggerInterpreter.gainResource(args, args.magnitude(), ctx.firing(),
                ctx.previousCredited(), mover);
        int delta = TriggerInterpreter.resourceAmount(ctx.battle(), mover, movedId) - before;
        TriggerInterpreter.fireResourceChanged(ctx.battle(), ctx.firing(), mover, movedId, delta,
                Math.max(0, requested - Math.max(0, delta)));
    }
}
