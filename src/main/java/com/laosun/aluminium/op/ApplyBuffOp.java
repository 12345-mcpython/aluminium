package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerLifetimes;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;

/**
 * {@code APPLY_BUFF}: put a unit into a <b>named state</b>.
 *
 * <p>What the state <i>does</i> is separate effects conditioned on {@code has_state}, which keeps "what the state is"
 * apart from "what it changes"; a plain stat buff is {@code MODIFY_ATTR}. A state may be <b>rolled</b> like a DOT or a
 * control ({@code base_chance}), and unstated means applied directly.
 *
 * <p>Everything that describes the state is parsed once, in {@link ApplyBuffArgs}; the two lifetime anchors
 * ({@code until} / {@code ticks_on}) are still read from the effect, because that cluster has its own reader and has not
 * been parsed yet.
 */
public final class ApplyBuffOp implements OpHandler<ApplyBuffArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.APPLY_BUFF;
    }

    @Override
    public ApplyBuffArgs parse(EffectSpec effect) {
        boolean permanent = TriggerLifetimes.unticked(effect);
        // ⚠ `Integer.valueOf(...)` on the placeholder, not a bare `int`: a `?:` that mixes the primitive placeholder with
        // the boxed `getTurns()` is evaluated as `int` and UNBOXES the null - the same trap that broke RESIST_DEBUFF,
        // and this time the case is a rule that states no duration at all, whose refusal is the validator's job.
        Integer turns = permanent
                ? Integer.valueOf(TriggerEffects.UNBOUNDED_DURATION_PLACEHOLDER)
                : effect.getTurns();
        return new ApplyBuffArgs(
                effect.getBuff(),
                effect.getRandomOf() == null ? null : java.util.List.copyOf(effect.getRandomOf()),
                Boolean.TRUE.equals(effect.getStackable()),
                Boolean.TRUE.equals(effect.getDefersDeath()),
                Boolean.TRUE.equals(effect.getSuspendsTurns()),
                turns,
                permanent,
                effect.getMaxStacks(),
                effect.getBlocks(),
                effect.getCountsAs() == null ? null : java.util.List.copyOf(effect.getCountsAs()),
                effect.getCountsAsRequires(),
                effect);
    }

    @Override
    public void validate(ApplyBuffArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireBuff(effect, op, rule);
        TriggerValidator.requireDuration(effect, op, rule);
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        TriggerValidator.requireTickOwner(effect, op, rule);
        // Note: the ceiling is 3, not 1. The documents state base chances above 100% ("120% 的基础概率" - 1406's Skill),
        // and the number is a real input (not a certainty): `DebuffService.tryApply` feeds it through
        // `Battle.hitChance` (effect hit rate / effect RES) and only then clamps the result to 1, so 1.2 vs 1.0 matters
        // exactly against a resisted target. Rejecting it forced content to write 1.0 and lose the overage.
        // 3 is only a typo ceiling ("12" for "0.12" would otherwise read as an always-hit rule).
        if (effect.getBaseChance() != null && (effect.getBaseChance() <= 0 || effect.getBaseChance() > 3)) {
            throw new IllegalArgumentException(
                    "Op " + op + " has \"base_chance\": " + effect.getBaseChance() + ", but a base chance is in "
                            + "(0, 3]: 0.8 = \"an 80% base chance\", 1.2 = \"a 120% base chance\" (the roll still "
                            + "goes through effect hit rate / effect RES, then clamps to 1) (source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, ApplyBuffArgs args) {
        TriggerEffects.applyState(ctx, args);
    }
}
