package com.laosun.aluminium.model;

import com.google.gson.annotations.SerializedName;

import java.util.Map;

/**
 * One conditional sequence inside an authored enemy kit.
 *
 * <p>A monster's source AI can switch between distinct action loops when one of its own
 * counters reaches a value. A plain rotation cannot describe that: after the switch the
 * old sequence must stop being consulted, and its position must not carry into the new one.
 * A mode states the counters that must be at least the given values and the sequence to use
 * while it is selected. The first matching mode wins; {@link EnemyKit#rotation()} remains the
 * fallback when none does.
 *
 * @param id            nonblank identity; a change of id restarts the mode's sequence
 * @param whileAtLeast  owner resources that must meet their thresholds (empty = unconditional)
 * @param rotation      skill row ids in this mode's order
 */
public record EnemyKitMode(String id,
                           @SerializedName("while_at_least") Map<String, Integer> whileAtLeast,
                           java.util.List<Integer> rotation) {

    public EnemyKitMode {
        id = id == null || id.isBlank() ? null : id.trim();
        whileAtLeast = whileAtLeast == null ? Map.of() : Map.copyOf(whileAtLeast);
        rotation = rotation == null ? java.util.List.of() : java.util.List.copyOf(rotation);
    }
}
