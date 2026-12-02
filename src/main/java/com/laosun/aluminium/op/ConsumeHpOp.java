package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.enums.TriggerEvent;

/**
 * {@code CONSUME_HP}: pay HP as a cost, and announce it as its own event.
 *
 * <p>Distinct from taking damage: {@code HP_CONSUMED} is the event for "paid", and the amount travels in the
 * <b>amount</b> slot (it used to be passed as a hit count, so every {@code event_amount} condition on this event read
 * zero).
 */
public final class ConsumeHpOp implements OpHandler<MagnitudeArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.CONSUME_HP;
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
    }

    @Override
    public void apply(OpContext ctx, MagnitudeArgs args) {
        for (CanHit spender : ctx.targets()) {
            if (spender == null) {
                continue;
            }
            double spent = spender.consumeHp(TriggerInterpreter.grantAmount(args.magnitude(), spender, ctx.firing()));
            if (spent > 0) {
                ctx.battle().fire(TriggerPayload.Simple.of(TriggerEvent.HP_CONSUMED, spender, spender, 0, spent));
            }
        }
    }
}
