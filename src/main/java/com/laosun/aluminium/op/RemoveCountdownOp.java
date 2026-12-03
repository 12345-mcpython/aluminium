package com.laosun.aluminium.op;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code REMOVE_COUNTDOWN}: take a named countdown off the action bar.
 *
 * <p>The other half of {@code START_COUNTDOWN}. A zone whose clock is a countdown unit ("倒计时回合开始时结界解除") also has an
 * early exit ("若受到致命攻击时…会解除结界"), and without this op the clock would keep its place on the bar after the zone
 * it timed is gone - a unit that acts once more to remove states already removed.
 *
 * <p>A name that matches nothing is <b>not</b> an error, for the same reason {@code REMOVE_STACK} is not: the early exit
 * can fire on paths where the clock already ran out.
 */
public final class RemoveCountdownOp implements OpHandler<RemoveCountdownArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.REMOVE_COUNTDOWN;
    }

    @Override
    public RemoveCountdownArgs parse(EffectSpec effect) {
        return new RemoveCountdownArgs(effect.getBuff() == null ? "" : effect.getBuff().trim());
    }

    @Override
    public void validate(RemoveCountdownArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        if (args.name().isBlank()) {
            throw new IllegalArgumentException(
                    "Op " + op + " needs the countdown's \"buff\" name: several clocks can be on the bar at once, so "
                            + "\"remove the countdown\" is ambiguous without it (source: " + rule.getSource() + ")");
        }
        TriggerValidator.rejectCountdownExtras(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, RemoveCountdownArgs args) {
        ctx.battle().removeCountdown(ctx.firing().owner(), args.name());
    }
}
