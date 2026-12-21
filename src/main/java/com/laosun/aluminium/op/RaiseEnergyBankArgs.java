package com.laosun.aluminium.op;

import com.laosun.aluminium.trigger.Magnitude;

/**
 * What {@link RaiseEnergyBankOp} parsed out of its effect.
 *
 * @param magnitude the total overflow allowance (the sentence states the total, not a delta)
 */
public record RaiseEnergyBankArgs(Magnitude magnitude) implements OpArgs {
}
