package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerLifetimes;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.enums.DamageElement;

/**
 * {@code MODIFY_DAMAGE_TAKEN}: the damage-taken zone - vulnerability when positive, reduction when negative.
 *
 * <p>Neither direction is an attribute, which is why {@code MODIFY_ATTR} cannot express it. A one-shot effect on the
 * instance being settled ({@code instance}) needs no lifetime; every persistent zone still requires one.
 */
public final class ModifyDamageTakenOp implements OpHandler<ModifyDamageTakenArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.MODIFY_DAMAGE_TAKEN;
    }

    @Override
    public ModifyDamageTakenArgs parse(EffectSpec effect) {
        boolean permanent = TriggerLifetimes.unticked(effect);
        // ⚠ `Integer.valueOf` on the placeholder: a `?:` mixing the primitive with the boxed `getTurns()` would unbox a
        // null and NPE before this op's own validator could refuse a missing duration.
        Integer turns = permanent
                ? Integer.valueOf(TriggerEffects.UNBOUNDED_DURATION_PLACEHOLDER)
                : effect.getTurns();
        return new ModifyDamageTakenArgs(
                effect,
                Boolean.TRUE.equals(effect.getInstance()),
                turns,
                permanent,
                effect.getDamageType(),
                effect.getScopeElement(),
                Boolean.TRUE.equals(effect.getFromSelf()),
                effect.getMaxStacks(),
                effect.getPerStack(),
                effect.getPerStackCap(),
                effect.getBuff(),
                Boolean.TRUE.equals(effect.getPerStackLive()),
                effect.getWhileState(),
                effect.getWhileStacks(),
                effect.getWhileStacksMin(),
                effect.getWhileHolderState(),
                Boolean.TRUE.equals(effect.getCoexist()));
    }

    @Override
    public void validate(ModifyDamageTakenArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        requireScopeElement(effect, op, rule);
        TriggerValidator.requireBaseChance(effect, op, rule);
        TriggerValidator.requirePercent(effect, op, rule);
        TriggerValidator.requireNonZeroPercent(effect, op, rule);
        if (!Boolean.TRUE.equals(effect.getInstance())) {
            TriggerValidator.requireDuration(effect, op, rule);
        }
        TriggerValidator.requireNoStackArguments(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, ModifyDamageTakenArgs args) {
        TriggerInterpreter.modifyDamageTaken(ctx, args);
    }

    /**
     * Validates the optional {@code scope_element} of a damage-taken zone: an optional argument, but a CLOSED-SET one.
     *
     * <p>⚠ Optional, so an absent one passes. But a misspelling must not: {@link DamageElement#fromString} answers {@code null}
     * for "Unknown" and for typos alike, and {@code parseScopeElement} turns that null into "no scope", i.e. a zone that applies to
     * EVERY element -- a wrong number with no symptom, which is the hole the closed-set checks in this class exist to close.
     *
     * @param effect the effect
     * @param op     the op, for the message
     * @param spec   the rule, for the message
     */
    private static void requireScopeElement(EffectSpec effect, String op, TriggerSpec spec) {
        String raw = effect.getScopeElement();
        if (raw == null || raw.isBlank()) {
            return;
        }
        if (DamageElement.fromString(raw.trim()) == null) {
            throw new IllegalArgumentException(
                    "Op " + op + " names scope_element '" + raw + "', which is not a DamageElement spelling "
                            + "(e.g. Fire / Ice / Wind / Thunder / Physical / Quantum / Imaginary); an unknown element would "
                            + "widen the zone to every element instead of narrowing it (source: " + spec.getSource() + ")");
        }
    }
}
