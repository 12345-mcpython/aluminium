package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.enums.TriggerEvent;

/**
 * {@code BOOST_DAMAGE}: raise the instance being settled, when the rule fires on {@code DEALING_DAMAGE}.
 *
 * <p>No duration, no target and no buff: the instance is the state, so nothing persists and nothing can leak into the
 * next hit. Being tied to the instance is why the event is checked at load time.
 */
public final class BoostDamageOp implements OpHandler<MagnitudeArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.BOOST_DAMAGE;
    }

    @Override
    public MagnitudeArgs parse(EffectSpec effect) {
        return new MagnitudeArgs(effect);
    }

    @Override
    public void validate(MagnitudeArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requirePercent(effect, op, rule);
        TriggerValidator.requireNonZeroPercent(effect, op, rule);
        TriggerValidator.requireNoDuration(effect, op, rule);
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        TriggerValidator.requireEvent(rule, op, TriggerEvent.DEALING_DAMAGE);
    }

    @Override
    public void apply(OpContext ctx, MagnitudeArgs args) {
        TriggerInterpreter.boostDamage(ctx, args);
    }
}
