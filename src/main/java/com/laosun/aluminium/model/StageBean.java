package com.laosun.aluminium.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;
import java.util.Map;

/**
 * Stage data ({@code stage.json}, P-4): {@code stage_id to stage}.
 *
 * <pre>{@code
 * "103201": {
 *     "type": "Mainline",
 *     "hard_level_group": 1,
 *     "level": 29,
 *     "monster": [ { "Monster0": 1022020, "Monster1": 1023010, "Monster2": 1022020 } ]
 * }
 * }</pre>
 *
 * <p><b>How to read it</b>:
 * <ul>
 *   <li>Each entry of {@link #monster()} is one wave (the elements of the {@code List} = waves), so
 *       {@code monster().size()} is the number of waves;</li>
 *   <li>each wave is {@code {"Monster0": id, "Monster1": id, …}} - caught with a {@code Map}
 *       (the key names {@code MonsterN} are just positional indices and carry no semantics);
 *       <b>the order must be {@code Monster0, Monster1, …}</b>, so after deserialisation you have to take the
 *       insertion order of the {@link java.util.LinkedHashMap}, it must not be used as an unordered
 *       collection;</li>
 *   <li>a monster's level is decided by {@link #level()} + {@link #hardLevelGroup()}, and the two are fed
 *       together into {@code EnemyFactory.create(id, level, hardLevelGroup)}.</li>
 * </ul>
 *
 * <p>Note: The same monster may appear several times in one wave ({@code Monster0} and {@code Monster2} with the same
 * id) - those are several independent instances, not the same one.
 *
 * <p>Note: {@code hardLevelGroup} must carry {@code @SerializedName("hard_level_group")}:
 * the JSON key is underscore style while Java is camel case, and Gson does not convert automatically. Without it
 * you silently get 0, and it only shows up when {@code EnemyFactory} reports
 * "No hard level group 0 at level …".
 */
public record StageBean(
        String type,
        @SerializedName("hard_level_group") int hardLevelGroup,
        int level,
        List<Map<String, Integer>> monster,
        @SerializedName("elite_groups") List<Integer> eliteGroups) {

    /** Keeps the four-argument shape the tests and callers already use. */
    public StageBean(String type, int hardLevelGroup, int level, List<Map<String, Integer>> monster) {
        this(type, hardLevelGroup, level, monster, List.of());
    }

    /** Normalises the two list fields. */
    public StageBean {
        monster = monster == null ? List.of() : monster;
        eliteGroups = eliteGroups == null ? List.of() : List.copyOf(eliteGroups);
    }

    /**
     * The elite group id of one wave, when the game data named one.
     *
     * @param index the wave index (starting from 0)
     * @return the elite group id, or {@code null} when the wave has none (or the data is absent)
     */
    public Integer eliteGroupId(int index) {
        if (index < 0 || index >= eliteGroups.size()) {
            return null;
        }
        Integer id = eliteGroups.get(index);
        return id == null || id == 0 ? null : id;
    }

    /**
     * The number of waves (the element count of {@code monster}). Zero when the data is missing.
     */
    public int waveCount() {
        return monster == null ? 0 : monster.size();
    }

    /**
     * The list of monster ids in wave {@code index}, in the order {@code Monster0, Monster1, …}.
     *
     * @param index the wave index (starting from 0)
     * @return the monster ids of that wave; out of range or missing data returns an empty list
     */
    public List<Integer> monsterIds(int index) {
        if (monster == null || index < 0 || index >= monster.size()) {
            return List.of();
        }
        Map<String, Integer> wave = monster.get(index);
        return wave == null ? List.of() : List.copyOf(wave.values());
    }
}
