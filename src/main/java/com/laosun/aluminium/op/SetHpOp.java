package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code SET_HP}: set current HP to an absolute value.
 *
 * <p>Reader: 1205 Blade (刃)'s Ultimate 「将刃的当前生命值转化为生命上限的 50%」. Neither {@code HEAL} nor
 * {@code CONSUME_HP} can say it: the target value is fixed (a heal of the difference would be raised by the target's
 * healing bonuses and would announce {@code HEALED}, and a consume of the difference would be announcable as a cost
 * in either direction). This op writes the bar directly.
 *
 * <p>A decrease is reported by {@link com.laosun.aluminium.engine.Battle#setHp(CanHit, double)} as
 * {@code HP_CONSUMED}, the engine's event for a self-inflicted HP loss that is not a damage instance; the Talent's
 * charge, the Ultimate's tally and Eidolon 4 all read HP-loss events, so they see the Ultimate's conversion. An
 * increase is silent: setting HP upward is not a heal, so healing-taken bonuses and "after being healed" riders must
 * not fire.
 */
public final class SetHpOp implements OpHandler<MagnitudeArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.SET_HP;
    }

    @Override
    public MagnitudeArgs parse(EffectSpec effect) {
        return new MagnitudeArgs(effect);
    }

    @Override
    public void validate(MagnitudeArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireAmountOrScale(effect, op, rule, TriggerValidator.SCALES, "Max HP");
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        TriggerValidator.requireNoDuration(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, MagnitudeArgs args) {
        for (CanHit target : ctx.targets()) {
            ctx.battle().setHp(target, TriggerInterpreter.grantAmount(args.magnitude(), target, ctx.firing()));
        }
    }
}
