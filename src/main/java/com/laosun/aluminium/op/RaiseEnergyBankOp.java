package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerMagnitudes;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code RAISE_ENERGY_BANK}: set how much energy may overflow into the bank.
 *
 * <p>About the <b>energy bar</b>, not a resource - resource overflow is {@code RAISE_RESOURCE_CAP}, and the two must
 * not share a spelling, so naming a {@code resource} here is refused. The number is the ALLOWANCE itself, not a delta:
 * both sentences state the total, and a derived delta (200 − 120 = 80) is a number no param column carries.
 */
public final class RaiseEnergyBankOp implements OpHandler<RaiseEnergyBankArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.RAISE_ENERGY_BANK;
    }

    @Override
    public RaiseEnergyBankArgs parse(EffectSpec effect) {
        return new RaiseEnergyBankArgs(effect);
    }

    @Override
    public void validate(RaiseEnergyBankArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireAmount(effect, op, rule);
        if (effect.getAmount() != null && effect.getAmount() < 0) {
            throw new IllegalArgumentException(
                    "Op " + op + " sets the energy bank allowance, so its amount cannot be negative; got "
                            + effect.getAmount() + " (source: " + rule.getSource() + ")");
        }
        TriggerValidator.requireNoDuration(effect, op, rule);
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        if (effect.getResource() != null) {
            throw new IllegalArgumentException(
                    "Op " + op + " sets the ENERGY bar's overflow allowance, so it takes no \"resource\" - "
                            + "resource overflow is RAISE_RESOURCE_CAP (source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, RaiseEnergyBankArgs args) {
        CanHit holder = ctx.requireTarget("target");
        holder.setEnergyBankCap(args.magnitude().getValue() != null
                ? TriggerMagnitudes.valueOf(args.magnitude(), ctx.firing())
                : args.magnitude().getAmount());
    }
}
