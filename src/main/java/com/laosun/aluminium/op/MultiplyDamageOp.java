package com.laosun.aluminium.op;

import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code MULTIPLY_DAMAGE}: scales the damage instance's own multiplier (the game's {@code BaseDamageMultiRatio} factor)
 * by {@code 1 + percent} - or, for a short sentence, the value of a {@code value} provider as the delta.
 *
 * <p>Different from {@code BOOST_DAMAGE}: that adds into the additive DMG-boost bucket, so "double this hit" written
 * as {@code BOOST_DAMAGE percent: 1.0} actually lands less than double once the bucket is non-zero. Reader: 1008
 * Arlan's Eidolon 6 「对相邻目标的伤害倍率提高到与主目标相同」: the neighbour's 160% share is scaled by
 * {@code 320/160 - 1 = 1.0}, i.e. to the centre's 320%.
 */
public final class MultiplyDamageOp implements OpHandler<MagnitudeArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.MULTIPLY_DAMAGE;
    }

    @Override
    public MagnitudeArgs parse(EffectSpec effect) {
        return new MagnitudeArgs(effect);
    }

    @Override
    public void validate(MagnitudeArgs args, EffectSpec effect, TriggerSpec rule) {
        TriggerValidator.requireEvent(rule, op().name(), TriggerEvent.DEALING_DAMAGE);
        TriggerValidator.requirePercent(effect, op().name(), rule);
    }

    @Override
    public void apply(OpContext ctx, MagnitudeArgs args) {
        TriggerInterpreter.multiplyDamage(ctx, args);
    }
}
