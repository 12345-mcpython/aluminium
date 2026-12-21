package com.laosun.aluminium.op;

import com.laosun.aluminium.trigger.Magnitude;

/**
 * What {@link ReduceToughnessOp} parsed out of its effect.
 *
 * @param element        the element whose weakness gates the reduction ({@code "attacker"} = the event actor's own),
 *                       or {@code null} when the sentence names none
 * @param ignoreWeakness whether the points come off even when the target is not weak to that element
 * @param magnitude      the effect's own number (the points), read at fire time
 */
public record ReduceToughnessArgs(String element, boolean ignoreWeakness, Magnitude magnitude) implements OpArgs {
}
