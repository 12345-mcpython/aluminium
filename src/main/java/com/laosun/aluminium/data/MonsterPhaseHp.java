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
 * <p>The game's {@code CharacterPhaseConfig.PhaseMaxHPRatio} says how many "bars" each phase has; a
 * phase without the field is 1. The engine has no phase state machine, so the enemy's max HP is the
 * sum of all phase bars (each phase's own HP is its ratio times the same base). The list is kept
 * intact for a later phase-transition model.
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
     * The factor from the per-phase HP bars to the whole enemy max HP: the sum of the ratios.
     *
     * @param monsterId the MonsterConfig id
     * @return the total max-HP multiplier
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
