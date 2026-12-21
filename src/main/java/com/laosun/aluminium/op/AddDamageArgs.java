package com.laosun.aluminium.op;

import com.laosun.aluminium.model.NumberProvider;
import com.laosun.aluminium.trigger.Magnitude;

/**
 * What {@link AddDamageOp} parsed out of its effect.
 *
 * @param magnitude            how much is added
 * @param afterZones           whether the amount lands on the SETTLED instance (bypassing every zone) or on the base layer
 * @param damageType           the damage type it is scoped to, or {@code null} for every type
 * @param countedLaughs        the explicit Elation laugh count, or {@code null} to read the battle's own multiplier
 * @param countedLaughsAtLeast a FLOOR for the Elation laugh count, or {@code null}
 */
public record AddDamageArgs(Magnitude magnitude, boolean afterZones, String damageType, Double countedLaughs,
                            NumberProvider countedLaughsAtLeast)
        implements OpArgs {
}
