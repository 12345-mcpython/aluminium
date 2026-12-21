package com.laosun.aluminium.op;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code INSERT_ACTION}: a unit outside the action order acts <b>now</b>.
 *
 * <p>Not {@code EXTRA_TURN}: that one cuts into a queue the unit is already in, and a memosprite at Speed 0 is not in
 * it at all (the game pins it there with a speed override). Registered here so the op has one dispatch path; it has no
 * load-time checks today (it falls through to {@code TriggerValidator}'s default arm). A second action for the same
 * unit queues another turn; a different unit while one is waiting is refused by the queue and reported here.
 */
public final class InsertActionOp implements OpHandler<OpArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.INSERT_ACTION;
    }

    @Override
    public OpArgs parse(EffectSpec effect) {
        return OpArgs.NONE;
    }

    @Override
    public void validate(OpArgs args, EffectSpec effect, TriggerSpec rule) {
        // This op has no arm of its own in TriggerValidator, so this was the default check it used to get there.
        TriggerValidator.requireNoStackArguments(effect, op().name(), rule);
    }

    @Override
    public void apply(OpContext ctx, OpArgs args) {
        var acting = ctx.requireTarget("target");
        if (!ctx.battle().insertAction(acting)) {
            throw new IllegalStateException("INSERT_ACTION makes " + acting.getName()
                    + " act now, but it is dead or another unit is already waiting to act");
        }
    }
}
