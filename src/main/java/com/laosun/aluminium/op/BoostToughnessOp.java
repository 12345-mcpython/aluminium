package com.laosun.aluminium.op;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code BOOST_TOUGHNESS}: raise the toughness reduction this instance will cause.
 *
 * <p>A multiplier on the reduction, read at one place ({@code SkillExecutor.applyStanceDamage}) rather than inside
 * {@code Battle.reduceToughness}, which enemy skills and the demo also call. A {@code scale} is <b>refused</b>: the
 * magnitude is read as a plain {@code percent} when the buff is built, so a scale would load and do nothing.
 */
public final class BoostToughnessOp implements OpHandler<BoostToughnessArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.BOOST_TOUGHNESS;
    }

    @Override
    public BoostToughnessArgs parse(EffectSpec effect) {
        return new BoostToughnessArgs(effect, effect.getTurns(), effect.getPerStack(), effect.getPerStackCap(),
                effect.getBuff());
    }

    @Override
    public void validate(BoostToughnessArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        if (effect.getScale() != null && !effect.getScale().isBlank()) {
            throw new IllegalArgumentException(
                    "Op " + op + " states \"scale\", which this op does NOT read yet (it takes a plain \"percent\"); "
                            + "stating it would silently do nothing (source: " + rule.getSource() + ")");
        }
        TriggerValidator.requirePercent(effect, op, rule);
        TriggerValidator.requireNonZeroPercent(effect, op, rule);
        TriggerValidator.requireDuration(effect, op, rule);
        TriggerValidator.requireNoStackArguments(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, BoostToughnessArgs args) {
        TriggerEffects.boostToughness(ctx, args);
    }
}
