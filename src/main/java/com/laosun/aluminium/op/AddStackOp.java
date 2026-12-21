package com.laosun.aluminium.op;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerLifetimes;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code ADD_STACK}: add layers to a named counter.
 *
 * <p>A counter is a named stack buff, so it needs a name and a lifetime; {@code unbounded_stacks} and a ceiling are
 * refused together, because the document either gives one or it does not. {@code SET_STACKS} is the "make it exactly
 * N" twin.
 */
public final class AddStackOp implements OpHandler<AddStackArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.ADD_STACK;
    }

    @Override
    public AddStackArgs parse(EffectSpec effect) {
        boolean permanent = TriggerLifetimes.unticked(effect);
        return new AddStackArgs(
                effect.getBuff(),
                Boolean.TRUE.equals(effect.getUnboundedStacks()),
                effect.getMaxStacks(),
                permanent ? Integer.valueOf(TriggerEffects.UNBOUNDED_DURATION_PLACEHOLDER) : effect.getTurns(),
                permanent,
                effect.getOverflowTo(),
                effect.getOverflowMax(),
                effect.getCountsAs() == null ? null : java.util.List.copyOf(effect.getCountsAs()),
                effect.getCountsAsRequires(),
                effect.getRepeatUntilFail(),
                effect);
    }

    @Override
    public void validate(AddStackArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        if (Boolean.TRUE.equals(effect.getUnboundedStacks()) && effect.getMaxStacks() != null) {
            throw new IllegalArgumentException(
                    "Op " + op + " states BOTH \"unbounded_stacks\" and \"max_stacks\": the document either gives a "
                            + "ceiling or it does not (source: " + rule.getSource() + ")");
        }
        TriggerValidator.requireBuff(effect, op, rule);
        TriggerValidator.requireDuration(effect, op, rule);
        Double factor = effect.getRepeatUntilFail();
        if (factor != null) {
            if (!(factor > 0 && factor < 1)) {
                throw new IllegalArgumentException(
                        "Op " + op + " states \"repeat_until_fail\": " + factor
                                + ", but the chance factor must lie strictly between 0 and 1 (source: "
                                + rule.getSource() + ")");
            }
            if (effect.getBaseChance() == null && effect.getBaseChanceFromSkillParam() == null) {
                throw new IllegalArgumentException(
                        "Op " + op + " states \"repeat_until_fail\" without a \"base_chance\" (or "
                                + "\"base_chance_from_skill_param\"): there is no chance to decay (source: "
                                + rule.getSource() + ")");
            }
        }
    }

    @Override
    public void apply(OpContext ctx, AddStackArgs args) {
        TriggerEffects.addStack(ctx, args);
    }
}
