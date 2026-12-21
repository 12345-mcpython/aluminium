package com.laosun.aluminium.op;

import com.laosun.aluminium.trigger.Magnitude;

/**
 * What {@link RaiseSkillHitsOp} parsed out of its effect.
 *
 * @param slot       the DATA slot whose hit count changes (not a {@code SkillType} letter - the executor knows the number)
 * @param magnitude  how many segments to add; negative takes them back
 * @param minEnemies the enemy-count window's lower bound, or {@code null} for "any battlefield" (1505's 瞰众乐 tiers)
 * @param maxEnemies the window's upper bound, or {@code null}
 */
public record RaiseSkillHitsArgs(int slot, Magnitude magnitude, Integer minEnemies, Integer maxEnemies)
        implements OpArgs {
}
