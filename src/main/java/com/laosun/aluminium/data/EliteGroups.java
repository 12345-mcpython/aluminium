package com.laosun.aluminium.data;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.laosun.aluminium.model.EliteGroup;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * The merged elite-group multiplier table ({@code EliteGroup} plus {@code InfiniteEliteGroup}).
 *
 * <p>A stage's {@code StageInfiniteMonsterGroup} names one elite group per wave. The two game tables
 * have disjoint ids, so the engine reads one table: {@code /data/elite_groups.json} maps the group id
 * to the five ratios. Missing groups fall back to {@link #NONE} (all 1).
 */
public final class EliteGroups {

    /** No elite multiplier. */
    public static final EliteGroup NONE = new EliteGroup(1, 1, 1, 1, 1);

    private static final Map<Integer, EliteGroup> LOADED = load();

    private EliteGroups() {
    }

    private static Map<Integer, EliteGroup> load() {
        Type type = new TypeToken<Map<Integer, EliteGroup>>() {
        }.getType();
        try (InputStream stream = EliteGroups.class.getResourceAsStream("/data/elite_groups.json")) {
            if (stream == null) {
                throw new IllegalStateException("Missing data file /data/elite_groups.json");
            }
            Map<Integer, EliteGroup> map = new Gson().fromJson(
                    new InputStreamReader(stream, StandardCharsets.UTF_8), type);
            if (map == null) {
                throw new IllegalStateException("\"/data/elite_groups.json\" data is null");
            }
            return Map.copyOf(map);
        } catch (java.io.IOException failed) {
            throw new IllegalStateException("could not read /data/elite_groups.json", failed);
        }
    }

    /**
     * @param id the elite group id
     * @return its multipliers, or {@link #NONE} when the table has no such id
     */
    public static EliteGroup of(int id) {
        return LOADED.getOrDefault(id, NONE);
    }

    /**
     * @param id the elite group id
     * @return whether the table has a row for it
     */
    public static boolean has(int id) {
        return LOADED.containsKey(id);
    }

    /**
     * @return the number of rows loaded
     */
    public static int size() {
        return LOADED.size();
    }
}
