package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerLifetimes;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.content.Constant;

/**
 * {@code APPLY_CONTROL}: a control state, resisted through the effect's own chance pipeline.
 *
 * <p>A named control, a duration, and optionally a {@code base_chance} that goes through Effect Hit Rate / Effect RES.
 * The effect may also carry the state's OWN per-turn damage ({@code element} + a magnitude), which lands with it.
 * {@code permanent} / {@code until} are refused: a control with no clock would never end.
 *
 * <p>Everything the run-time half needs is in {@link ApplyControlArgs}; the base chance and the per-turn damage are
 * still resolved at fire time, because both depend on the battle.
 */
public final class ApplyControlOp implements OpHandler<ApplyControlArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.APPLY_CONTROL;
    }

    @Override
    public ApplyControlArgs parse(EffectSpec effect) {
        return new ApplyControlArgs(
                effect.getControl() == null ? "" : effect.getControl().trim(),
                effect.getElement(),
                effect,
                effect.getTurns(),
                effect.getDelayPercent());
    }

    @Override
    public void validate(ApplyControlArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        requireControl(effect, op, rule);
        TriggerValidator.requirePositiveTurns(effect, op, rule);
        TriggerValidator.requireBaseChance(effect, op, rule);
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        if (Boolean.TRUE.equals(effect.getPermanent()) || TriggerLifetimes.eventBound(effect)) {
            throw new IllegalArgumentException(
                    "Op " + op + " states a number of turns and nothing else; \"permanent\" / \"until\" "
                            + "would be a control that never ends (source: " + rule.getSource() + ")");
        }
        requireStateDamage(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, ApplyControlArgs args) {
        TriggerEffects.applyControl(ctx, args);
    }

    /**
     * Validates the state an {@code APPLY_CONTROL} names, at load time, against the engine's closed table.
     *
     * <p>A control is a <b>known state</b>, not a free-form name: frozen is one thing (it blocks acting), and a rule
     * that misspelled it would attach nothing at all - the same silent-failure shape the target-selector and
     * condition-variable closed sets exist to close. The message lists the names so the author has the fix in hand.
     */
    private static void requireControl(EffectSpec effect, String op, TriggerSpec spec) {
        if (effect.getControl() == null || effect.getControl().isBlank()) {
            throw new IllegalArgumentException(
                    "Op " + op + " requires \"control\" (which state to apply; known: "
                            + String.join(" / ", Constant.CONTROL_STATES.keySet().stream().sorted().toList())
                            + ") (source: " + spec.getSource() + ")");
        }
        if (!Constant.CONTROL_STATES.containsKey(effect.getControl().trim())) {
            throw new IllegalArgumentException(
                    "Op " + op + " names the control state '" + effect.getControl() + "', which the engine does "
                            + "not know (known: "
                            + String.join(" / ", Constant.CONTROL_STATES.keySet().stream().sorted().toList())
                            + "); a misspelled state would attach nothing at all "
                            + "(source: " + spec.getSource() + ")");
        }
    }

    /**
     * Validates a state's own per-turn damage ({@code element} + a magnitude) or its absence, on
     * {@code APPLY_CONTROL}.
     *
     * <p>Two shapes are refused rather than resolved:
     * <ul>
     *   <li>a magnitude with <b>no element</b> - a number nothing can attach as damage (the author probably meant
     *       a bare {@code APPLY_DOT}, which is a different op);</li>
     *   <li>an element with <b>no magnitude</b> - a DOT that would settle 0 damage every turn, which reads as a
     *       working rule and does nothing.</li>
     * </ul>
     * Everything else ({@code attribute} / {@code buff}) is refused too: this op reads neither.
     */
    private static void requireStateDamage(EffectSpec effect, String op, TriggerSpec spec) {
        if (effect.getAttribute() != null || effect.getBuff() != null) {
            throw new IllegalArgumentException(
                    "Op " + op + " takes a control state, its turns, an optional base chance and an optional "
                            + "per-turn damage ({element} + amount/scale/percent); it has no \"attribute\" / "
                            + "\"buff\" (source: " + spec.getSource() + ")");
        }
        boolean anyMagnitude = effect.getAmount() != null || effect.getScale() != null
                || effect.getPercent() != null || effect.getValue() != null;
        if (effect.getElement() == null || effect.getElement().isBlank()) {
            if (anyMagnitude) {
                throw new IllegalArgumentException(
                        "Op " + op + " states a magnitude (amount/scale/percent) but no \"element\": there is "
                                + "nothing to attach that damage to. A state that deals no damage states neither; "
                                + "a damage-over-time with no control is a separate op, APPLY_DOT "
                                + "(source: " + spec.getSource() + ")");
            }
            return;
        }
        TriggerValidator.requireElement(effect, op, spec, false);
        TriggerValidator.requireDotMagnitude(effect, op, spec);
    }
}
