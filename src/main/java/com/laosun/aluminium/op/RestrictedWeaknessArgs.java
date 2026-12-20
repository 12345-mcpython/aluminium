package com.laosun.aluminium.op;

/**
 * Arguments of {@code IMPLANT_RESTRICTED_WEAKNESS}.
 *
 * @param resistanceDown positive resistance reduction used where the victim's base resistance was already zero
 */
public record RestrictedWeaknessArgs(double resistanceDown) implements OpArgs {
}
