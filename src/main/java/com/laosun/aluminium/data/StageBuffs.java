package com.laosun.aluminium.data;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerTable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stage effect rules, written in the same trigger DSL as characters and stored under
 * {@code /game/mode_buffs/<key>.json} (a bare array of rules).
 *
 * <p>The catalog names a stage's effects by these keys, never by the game's MazeBuff number. A key is attached
 * to the stage battle's own rule table when the battle is assembled, so one stage effect is heard once per
 * event, regardless of how many characters are in the party.
 */
public final class StageBuffs {

    private static final Gson GSON = new Gson();
    private static final Type SPEC_LIST = new TypeToken<List<TriggerSpec>>() {
    }.getType();
    private static final Map<String, TriggerTable> CACHE = new ConcurrentHashMap<>();
    private static final String DIRECTORY = "/game/mode_buffs/";

    private StageBuffs() {
    }

    private static String resource(String key) {
        if (key == null || !key.matches("[a-z0-9_-]+")) {
            throw new IllegalArgumentException("invalid stage effect key: " + key);
        }
        return DIRECTORY + key + ".json";
    }

    /**
     * Whether the project has a rule file for this effect key.
     *
     * @param key the semantic effect key from the endgame catalog
     * @return {@code true} when a rule file exists
     */
    public static boolean exists(String key) {
        return StageBuffs.class.getResource(resource(key)) != null;
    }

    /**
     * Loads (once) the rule table of a stage effect.
     *
     * @param key the semantic effect key from the endgame catalog
     * @return the table; empty when the project has no rule file for this key
     */
    public static TriggerTable of(String key) {
        String path = resource(key);
        if (StageBuffs.class.getResource(path) == null) {
            return TriggerTable.EMPTY;
        }
        return CACHE.computeIfAbsent(key, k -> {
            try (InputStream stream = StageBuffs.class.getResourceAsStream(path)) {
                List<TriggerSpec> specs = GSON.fromJson(
                        new InputStreamReader(stream, StandardCharsets.UTF_8), SPEC_LIST);
                if (specs == null) {
                    throw new IllegalStateException(path + " is empty; write [] or rule objects");
                }
                return new TriggerTable(specs);
            } catch (java.io.IOException failed) {
                throw new IllegalStateException("could not read " + path, failed);
            }
        });
    }

}
