package com.laosun.aluminium.op;

import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code BREAK_DAMAGE}: settles a weakness-break-formula hit whose amount is a share of a standard 30-point break
 * (the unit {@code BreakDamageCalculator.build} documents). Unlike {@code DAMAGE}, its base is not an ATK share and
 * it uses the rule owner's level, Break Effect and Break DMG boost.
 *
 * <p>Reader: 1303 Ruan Mei's Talent ("120% of her Ice Break DMG") and 【残梅绽】 ("50% ...").
 */
public final class BreakDamageOp implements OpHandler<MagnitudeArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.BREAK_DAMAGE;
    }

    @Override
    public MagnitudeArgs parse(EffectSpec effect) {
        return new MagnitudeArgs(effect);
    }

    @Override
    public void validate(MagnitudeArgs args, EffectSpec effect, TriggerSpec rule) {
        TriggerValidator.requirePercent(effect, op().name(), rule);
        TriggerValidator.requireNoStackArguments(effect, op().name(), rule);
        if (effect.getElement() == null || effect.getElement().isBlank()
                || DamageElement.fromString(effect.getElement()) == null) {
            throw new IllegalArgumentException(
                    "Op BREAK_DAMAGE needs a damage \"element\" (source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, MagnitudeArgs args) {
        TriggerInterpreter.breakDamage(ctx, args);
    }
}
