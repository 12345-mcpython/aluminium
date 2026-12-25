package com.laosun.aluminium.data;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Per-phase max-HP ratios of multi-phase monsters ({@code /data/monster_phase_hp.json}).
 *
 * <p>The game's {@code CharacterPhaseConfig.PhaseMaxHPRatio} says how big each of a monster's HP bars
 * is; a phase without the field is 1. Each bar's ceiling is its ratio times the same scaled base HP,
 * and {@link com.laosun.aluminium.entity.Enemy} drains them in order: a drained bar opens the next one
 * instead of killing the monster, and the damage does not carry over.
 */
public final class MonsterPhaseHp {

    private static final Map<Integer, List<Double>> LOADED = load();

    private MonsterPhaseHp() {
    }

    private static Map<Integer, List<Double>> load() {
        Type type = new TypeToken<Map<Integer, List<Double>>>() {
        }.getType();
        try (InputStream stream = MonsterPhaseHp.class.getResourceAsStream("/data/monster_phase_hp.json")) {
            if (stream == null) {
                throw new IllegalStateException("Missing data file /data/monster_phase_hp.json");
            }
            Map<Integer, List<Double>> map = new Gson().fromJson(
                    new InputStreamReader(stream, StandardCharsets.UTF_8), type);
            if (map == null) {
                throw new IllegalStateException("\"/data/monster_phase_hp.json\" data is null");
            }
            return Map.copyOf(map);
        } catch (java.io.IOException failed) {
            throw new IllegalStateException("could not read /data/monster_phase_hp.json", failed);
        }
    }

    /**
     * @param monsterId the MonsterConfig id
     * @return the phase ratios, or a single {@code [1]} when the monster has no phase data
     */
    public static List<Double> ratios(int monsterId) {
        return LOADED.getOrDefault(monsterId, List.of(1.0));
    }

    /**
     * The sum of every bar's ratio: the factor the whole HP pool of all bars comes to. This is a
     * reference figure and not the current max HP - the max HP is the current bar's ratio times the
     * scaled base HP.
     *
     * @param monsterId the MonsterConfig id
     * @return the total max-HP multiplier across all bars
     */
    public static double totalHpMultiplier(int monsterId) {
        double sum = 0;
        for (double ratio : ratios(monsterId)) {
            sum += ratio;
        }
        return sum;
    }

    /**
     * @return the number of monster ids carrying phase data
     */
    public static int size() {
        return LOADED.size();
    }
}
