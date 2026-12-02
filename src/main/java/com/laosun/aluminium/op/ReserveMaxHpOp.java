package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.Magnitude;
import com.laosun.aluminium.trigger.TriggerMagnitudes;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.entity.CanHit;

/**
 * {@code RESERVE_MAX_HP}: occupy part of the target's maximum HP, so the ceiling falls and any current HP the new ceiling
 * no longer covers is lost at once (「欢愉负债会占据生命上限，占据部分若包含当前生命值，则该部分当前生命值立即流失。」).
 *
 * <p>The amount is read the way every other number is: a provider ({@code value}), a derived product
 * ({@code scale} × {@code percent}), a flat {@code amount}, or a share of the target's own maximum HP, with the stated
 * ceiling ({@code cap_scale} + {@code cap_percent}) applied last. The reader lives here rather than in the caller because
 * this op is the only writer of a reservation.
 */
public final class ReserveMaxHpOp implements OpHandler<MagnitudeArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.RESERVE_MAX_HP;
    }

    @Override
    public MagnitudeArgs parse(EffectSpec effect) {
        return new MagnitudeArgs(effect);
    }

    @Override
    public void validate(MagnitudeArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        Magnitude magnitude = args.magnitude();
        boolean stated = magnitude.getValue() != null
                || magnitude.getAmount() != null
                || magnitude.getScale() != null && !magnitude.getScale().isBlank()
                || TriggerMagnitudes.statesShare(magnitude);
        if (!stated) {
            throw new IllegalArgumentException(
                    "Op " + op + " occupies part of the target's max HP, so it needs a number of HP: \"amount\" (points),"
                            + " \"percent\" (a share of the target's max HP), or \"scale\" + \"percent\" (a product)"
                            + " (source: " + rule.getSource() + ")");
        }
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        TriggerValidator.requireNoDuration(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, MagnitudeArgs args) {
        Magnitude magnitude = args.magnitude();
        for (CanHit target : ctx.targets()) {
            if (target == null || target.isDeath()) {
                continue;
            }
            target.reserveMaxHp(amountFor(target, magnitude, ctx.firing()));
        }
    }

    /**
     * The HP this application occupies, in the target's own units.
     *
     * @param target    the unit whose ceiling is being occupied
     * @param magnitude the effect's number
     * @param ctx       the firing context
     * @return the absolute number of HP points, never negative
     */
    private static double amountFor(CanHit target, Magnitude magnitude, TriggerTable.TriggerContext ctx) {
        double amount;
        if (magnitude.getValue() != null) {
            amount = TriggerMagnitudes.valueOf(magnitude, ctx);
        } else if (magnitude.getScale() != null && !magnitude.getScale().isBlank()) {
            // 「等同于损失的生命值 25%」: a product of the stated quantity and the share.
            amount = TriggerMagnitudes.derivedMagnitude(magnitude, ctx);
        } else if (magnitude.getAmount() != null) {
            amount = magnitude.getAmount();
        } else {
            // A bare share is a fraction of THIS target's ceiling ("occupy 10% of its max HP").
            amount = target.getMaxHp() * TriggerMagnitudes.shareOf(magnitude, ctx);
        }
        amount = TriggerMagnitudes.applyDerivedCeiling(magnitude, ctx, amount);
        return Math.max(0, amount);
    }
}
