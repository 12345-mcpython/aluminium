package com.laosun.aluminium.op;

/**
 * What {@link AddElementalWeaknessOp} parsed out of its effect.
 *
 * @param element        the element name as written - a {@code DamageElement}, or one of the two named sources
 *                       ({@code party_first}, {@code random_absent}) that resolve to an element at fire time
 * @param turns          how long the weakness lasts, or {@code null} for the rest of the battle
 * @param resistanceDown the matching element's resistance reduction that rides the insertion, or {@code null} when the
 *                       sentence states none. Positive, in the attribute's own direction (0.2 = the victim's
 *                       resistance to that element is 20% lower)
 */
public record AddElementalWeaknessArgs(String element, Integer turns, Double resistanceDown) implements OpArgs {
}
