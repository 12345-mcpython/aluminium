package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerLifetimes;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;

/**
 * {@code APPLY_DOT}: a damage-over-time state with its magnitude fixed once, at application.
 *
 * <p>The element is the engine's own spelling (Fire to burn), the magnitude is either flat or derived from the RULE
 * OWNER's attribute, and it is frozen into the buff when it lands - which is why {@code BOOST_DOT} exists separately.
 * A derived ceiling needs <b>both</b> halves, and {@code max_stacks} is allowed here where the general stack-family
 * refusal would reject it.
 *
 * <p>Everything the run-time half needs is in {@link ApplyDotArgs}: the element, the frozen magnitude, the lifetime,
 * the optional name and the layer ceiling.
 */
public final class ApplyDotOp implements OpHandler<ApplyDotArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.APPLY_DOT;
    }

    @Override
    public ApplyDotArgs parse(EffectSpec effect) {
        return new ApplyDotArgs(
                effect.getElement() == null ? "" : effect.getElement().trim(),
                effect,
                effect.getTurns(),
                effect.getBuff(),
                effect.getMaxStacks());
    }

    @Override
    public void validate(ApplyDotArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireElement(effect, op, rule, false);
        TriggerValidator.requireDotMagnitude(effect, op, rule);
        if (effect.getCapScale() != null || effect.getCapPercent() != null) {
            if (effect.getCapScale() == null || effect.getCapPercent() == null) {
                throw new IllegalArgumentException(
                        "Op " + op + " states a derived ceiling, which needs BOTH \"cap_scale\" (whose attribute) and "
                                + "\"cap_percent\" (that attribute's share) (source: " + rule.getSource() + ")");
            }
        }
        TriggerValidator.requirePositiveTurns(effect, op, rule);
        TriggerValidator.requireBaseChance(effect, op, rule);
        requireDotStackCap(effect, op, rule);
        if (Boolean.TRUE.equals(effect.getPermanent()) || TriggerLifetimes.eventBound(effect)) {
            throw new IllegalArgumentException(
                    "Op " + op + " states a number of turns and nothing else; \"permanent\" / \"until\" "
                            + "would be a damage-over-time that never ends (source: " + rule.getSource() + ")");
        }
        requireNoMalformedArguments(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, ApplyDotArgs args) {
        TriggerEffects.applyDot(ctx, args);
    }

    /**
     * "at most N stacks": the only stack-family field a DOT may state, and it must be a real ceiling.
     */
    private static void requireDotStackCap(EffectSpec effect, String op, TriggerSpec spec) {
        if (effect.stackCap() == null) {
            return;
        }
        if (effect.stackCap() <= 0) {
            throw new IllegalArgumentException(
                    "Op " + op + " states \"max_stacks\": " + effect.stackCap()
                            + ", but a layer ceiling is a positive count (say nothing for an uncapped DOT) (source: "
                            + spec.getSource() + ")");
        }
    }

    /**
     * Refuses the arguments {@code APPLY_DOT} has no use for ({@code attribute} / {@code buff} / {@code skill} /
     * {@code damage_param}).
     *
     * <p>Same reasoning as {@code requireNoTarget} / {@code requireNoStackArguments}: a field the interpreter never
     * reads is a rule that says one thing and does another.
     */
    private static void requireNoMalformedArguments(EffectSpec effect, String op, TriggerSpec spec) {
        // `buff` is allowed as the DOT's NAME: "make it enter the [游丝] state" names a state the element
        // alone cannot express. It is a name only -- the DOT's identity for merging stays its element.
        if (effect.getAttribute() != null || effect.getSkill() != null
                || effect.getDamageParam() != null) {
            throw new IllegalArgumentException(
                    "Op " + op + " takes an element, a magnitude and a duration; it has no \"attribute\" / "
                            + "\"buff\" / \"skill\" / \"damage_param\" (source: " + spec.getSource() + ")");
        }
    }
}
