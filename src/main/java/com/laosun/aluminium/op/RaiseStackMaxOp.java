package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerMagnitudes;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code RAISE_STACK_MAX}: raise the ceiling of every attached mark of a named stack counter to the stated
 * absolute target.
 *
 * <p>Reader: Jing Yuan's 奇缘星魂 increases Lightning-Lord's hits-per-action ceiling by 20. Unlike
 * {@code MODIFY_RULE effect_max_stacks}, this acts on the live counter, so the four existing
 * {@code ADD_STACK attack_segments} rules do not all have to be amended before the counter exists.
 * Once raised, later additions keep the higher ceiling (see {@code TriggerEffects.addStack}). The stated value is
 * the ceiling to reach, not an increment, so content spells the final ceiling (base plus any EX parameter) rather
 * than depending on the first adding rule to declare a deliberately smaller temporary cap.
 */
public final class RaiseStackMaxOp implements OpHandler<RaiseStackMaxArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.RAISE_STACK_MAX;
    }

    @Override
    public RaiseStackMaxArgs parse(EffectSpec effect) {
        return new RaiseStackMaxArgs(effect.getBuff() == null ? "" : effect.getBuff().trim(), effect);
    }

    @Override
    public void validate(RaiseStackMaxArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireBuff(effect, op, rule);
        TriggerValidator.requirePositiveAmount(effect, op, rule);
        TriggerValidator.requireNoDuration(effect, op, rule);
        TriggerValidator.requireNoStackArguments(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, RaiseStackMaxArgs args) {
        int ceiling = (int) Math.round(TriggerMagnitudes.valueOf(args.magnitude(), ctx.firing()));
        for (CanHit target : ctx.targets()) {
            target.getBuffManager().raiseStackMax(args.buff(), ceiling);
        }
    }
}
