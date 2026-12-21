package com.laosun.aluminium.op;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code REDUCE_TOUGHNESS}: a fixed number of toughness points off the target, with no damage instance behind it.
 *
 * <p>The number is stated the way every other magnitude is ({@code value} or the legacy {@code amount} / {@code scale}
 * family), so a clause may read a skill row or a live quantity - 「等同于其韧性上限 25%」 is a {@code value} provider
 * over the new {@code toughness} reader. The points themselves are settled by {@code Battle.reduceToughness}.
 */
public final class ReduceToughnessOp implements OpHandler<ReduceToughnessArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.REDUCE_TOUGHNESS;
    }

    @Override
    public ReduceToughnessArgs parse(EffectSpec effect) {
        return new ReduceToughnessArgs(
                effect.getElement() == null || effect.getElement().isBlank() ? null : effect.getElement().trim(),
                Boolean.TRUE.equals(effect.getIgnoreWeakness()),
                effect);
    }

    @Override
    public void validate(ReduceToughnessArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        if (effect.getValue() == null && effect.getAmount() == null && effect.getScale() == null) {
            throw new IllegalArgumentException("Op " + op + " needs a number of points: \"value\" or the legacy "
                    + "\"amount\" / \"scale\" + \"percent\" (source: " + rule.getSource() + ")");
        }
        TriggerValidator.requireNoStackArguments(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, ReduceToughnessArgs args) {
        TriggerEffects.reduceToughness(ctx, args);
    }
}
