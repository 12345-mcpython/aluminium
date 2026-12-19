package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerMagnitudes;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.enums.TriggerEvent;

/**
 * {@code ADD_DAMAGE}: an extra instance added on top of one already settled.
 *
 * <p>With {@code after_zones} it adds an absolute amount to the settled instance (no crit, no boost, no defence, no
 * resistance zone); without it the amount is part of the base. A COUNT is not an amount: {@code times} counts
 * instances, and this op adds one amount - a {@code times} here would be read by nobody.
 */
public final class AddDamageOp implements OpHandler<AddDamageArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.ADD_DAMAGE;
    }

    @Override
    public AddDamageArgs parse(EffectSpec effect) {
        return new AddDamageArgs(effect, Boolean.TRUE.equals(effect.getAfterZones()),
                effect.getDamageType(), effect.getCountedLaughs(), effect.getCountedLaughsAtLeast());
    }

    @Override
    public void validate(AddDamageArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireEvent(rule, op, TriggerEvent.DEALING_DAMAGE);
        TriggerMagnitudes.scaleAttribute(effect, op, rule);
        TriggerValidator.requirePercent(effect, op, rule);
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        if (effect.getTimes() != null || effect.getTimesFrom() != null) {
            throw new IllegalArgumentException(
                    "Op " + op + " adds one amount to the damage being settled; it has no \"times\" / \"times_from\" -- those "
                            + "count instances, and a count is not an amount (source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, AddDamageArgs args) {
        TriggerEffects.addDamageFlat(ctx, args);
    }
}
