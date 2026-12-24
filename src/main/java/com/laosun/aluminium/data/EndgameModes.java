package com.laosun.aluminium.data;

import com.google.gson.Gson;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The four endgame modes and every stage they can send a party into: Memory of Chaos, Pure Fiction,
 * Apocalyptic Shadow and Anomaly Arbitration.
 *
 * <p><b>Where the data comes from.</b> {@code /game/endgame_modes.json} is generated from the game's challenge
 * tables. It is checked in beside the other {@code game/} content because it is the catalog the screen and the
 * engine must agree on; the huge per-stage monster tables stay under the generated {@code data/} directory.
 *
 * <p><b>Effects are project keys, not game ids.</b> An entry lists its stage effects as keys such as
 * {@code memory_turbulence_high_hp_attack_up}. A key names the rule file under {@code /game/mode_buffs/} when
 * the effect is modelled, and always names the display text in this catalog. Nothing in code branches on a
 * game's MazeBuff number.
 *
 * <p>Anomaly Arbitration has no Starward mode in the game. Its king level additionally offers the
 * "Desperate" stage, represented here as its own entry.
 */
public final class EndgameModes {

    /**
     * The display text of one stage effect, addressed by its project key.
     *
     * @param key      the project-internal effect key
     * @param name     the Chinese name, or empty when the game's text table has no entry for it
     * @param desc     its effect text, with parameters filled in; empty when unknown
     * @param modelled whether the project has a trigger-DSL rule file for this effect
     */
    public record EffectText(String key, String name, String desc, boolean modelled) {
    }

    /**
     * One selectable stage, with an optional Starward variant.
     *
     * @param id       the game's entry id
     * @param name     the Chinese display name from the TextMap
     * @param nodes    the stage ids of the normal nodes, in node order
     * @param starward the Starward variant, or {@code null} when this entry has none
     * @param rounds   the game's round limit for this entry, or {@code null} when the data states none
     * @param effects  the project-internal effect keys attached to this entry
     */
    public record Entry(int id, String name, List<Integer> nodes, Starward starward, Integer rounds,
                        List<String> effects) {
        /** Copies the lists so a caller cannot change the catalog. */
        public Entry {
            nodes = nodes == null ? List.of() : List.copyOf(nodes);
            effects = effects == null ? List.of() : List.copyOf(effects);
        }

        /** @return whether a Starward variant exists */
        public boolean hasStarward() {
            return starward != null;
        }

        /** @throws IllegalArgumentException when Starward was asked for but this entry has no such variant */
        public List<Integer> nodes(boolean inStarward) {
            if (!inStarward) {
                return nodes == null ? List.of() : nodes;
            }
            if (starward == null) {
                throw new IllegalArgumentException("entry " + id + " has no Starward variant");
            }
            return starward.nodes();
        }

        /** @return the round limit of the chosen variant, or {@code null} */
        public Integer rounds(boolean inStarward) {
            return inStarward && starward != null ? starward.rounds() : rounds;
        }

        /** @return the effect keys of the chosen variant, never null */
        public List<String> effects(boolean inStarward) {
            return inStarward && starward != null ? starward.effects() : effects;
        }
    }

    /**
     * A Starward variant of one entry.
     *
     * @param name    its display name
     * @param nodes   the stage ids of its nodes
     * @param rounds  the round limit, or {@code null}
     * @param effects the project-internal effect keys
     */
    public record Starward(String name, List<Integer> nodes, Integer rounds, List<String> effects) {
        /** Copies the lists so a caller cannot change the catalog. */
        public Starward {
            nodes = nodes == null ? List.of() : List.copyOf(nodes);
            effects = effects == null ? List.of() : List.copyOf(effects);
        }
    }

    /**
     * One season / period of a mode.
     *
     * @param id      the group / period id
     * @param entries the entries of this season, in file order
     */
    public record Season(int id, List<Entry> entries) {
        /**
         * @param entryId the entry id
         * @return the entry
         * @throws IllegalArgumentException when the season has no such entry
         */
        public Entry entry(int entryId) {
            if (entries != null) {
                for (Entry entry : entries) {
                    if (entry.id() == entryId) {
                        return entry;
                    }
                }
            }
            throw new IllegalArgumentException("season " + id + " has no entry " + entryId);
        }
    }

    /**
     * One endgame mode with its seasons.
     *
     * @param id       stable id: {@code memory}, {@code fiction}, {@code apocalyptic} or {@code arbitration}
     * @param name     the Chinese display name
     * @param english  the English display name
     * @param starward whether the mode offers the Starward variant at all
     * @param seasons  its seasons, in file order
     */
    public record Mode(String id, String name, String english, boolean starward, List<Season> seasons) {
        /**
         * @param seasonId the category id
         * @return the season
         * @throws IllegalArgumentException when the mode has no such season
         */
        public Season season(int seasonId) {
            if (seasons != null) {
                for (Season season : seasons) {
                    if (season.id() == seasonId) {
                        return season;
                    }
                }
            }
            throw new IllegalArgumentException("mode " + id + " has no season " + seasonId);
        }
    }

    /** The wrapper the JSON file uses. */
    private record Catalog(List<Mode> modes, Map<String, EffectText> effects) {
    }

    private static final List<Mode> MODES;
    private static final Map<String, Mode> BY_ID = new LinkedHashMap<>();
    private static final java.util.Set<Integer> STAGES = new java.util.HashSet<>();
    private static final Map<String, EffectText> EFFECT_BY_KEY = new LinkedHashMap<>();
    private static final Map<Integer, Integer> STAGE_ROUNDS = new java.util.HashMap<>();
    private static final Map<Integer, List<String>> STAGE_EFFECTS = new java.util.HashMap<>();

    static {
        Catalog catalog = load();
        MODES = List.copyOf(catalog.modes());
        if (catalog.effects() != null) {
            for (Map.Entry<String, EffectText> entry : catalog.effects().entrySet()) {
                EffectText text = entry.getValue();
                String key = entry.getKey();
                EFFECT_BY_KEY.put(key, new EffectText(key,
                        text == null || text.name() == null ? "" : text.name(),
                        text == null || text.desc() == null ? "" : text.desc(),
                        text != null && text.modelled()));
            }
        }
        for (Mode mode : MODES) {
            BY_ID.put(mode.id(), mode);
            for (Season season : mode.seasons()) {
                for (Entry entry : season.entries()) {
                    for (int stage : entry.nodes()) {
                        STAGES.add(stage);
                        STAGE_EFFECTS.put(stage, entry.effects());
                        if (entry.rounds() != null) {
                            STAGE_ROUNDS.put(stage, entry.rounds());
                        }
                    }
                    if (entry.starward() != null) {
                        for (int stage : entry.starward().nodes()) {
                            STAGES.add(stage);
                            STAGE_EFFECTS.put(stage, entry.starward().effects());
                            if (entry.starward().rounds() != null) {
                                STAGE_ROUNDS.put(stage, entry.starward().rounds());
                            }
                        }
                    }
                }
            }
        }
    }

    private EndgameModes() {
    }

    private static Catalog load() {
        String path = "/game/endgame_modes.json";
        InputStream stream = EndgameModes.class.getResourceAsStream(path);
        if (stream == null) {
            throw new IllegalStateException("missing " + path + " - it lists the endgame modes and their stages");
        }
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            Catalog parsed = new Gson().fromJson(reader, Catalog.class);
            if (parsed == null || parsed.modes() == null || parsed.modes().isEmpty()) {
                throw new IllegalStateException(path + " has no modes");
            }
            return parsed;
        } catch (java.io.IOException failed) {
            throw new IllegalStateException("could not read " + path, failed);
        }
    }

    /**
     * @return every endgame mode, in catalog order
     */
    public static List<Mode> modes() {
        return MODES;
    }

    /**
     * @param id {@code memory}, {@code fiction}, {@code apocalyptic} or {@code arbitration}
     * @return the mode
     * @throws IllegalArgumentException when no mode has that id
     */
    public static Mode mode(String id) {
        Mode mode = BY_ID.get(id);
        if (mode == null) {
            throw new IllegalArgumentException("unknown endgame mode: " + id);
        }
        return mode;
    }

    /**
     * Resolves one selection to the stage id {@code StageFactory} loads.
     *
     * @param modeId    the mode id
     * @param seasonId  the season / period id
     * @param entryId   the entry (difficulty / floor) id
     * @param starward  whether the Starward variant is chosen
     * @param nodeIndex zero-based node index
     * @return the stage id
     * @throws IllegalArgumentException when any part of the selection does not exist
     */
    public static int stageId(String modeId, int seasonId, int entryId, boolean starward, int nodeIndex) {
        List<Integer> nodes = mode(modeId).season(seasonId).entry(entryId).nodes(starward);
        if (nodeIndex < 0 || nodeIndex >= nodes.size()) {
            throw new IllegalArgumentException("selection has no node " + nodeIndex
                    + " (it has " + nodes.size() + ")");
        }
        return nodes.get(nodeIndex);
    }

    /**
     * @param stageId the stage id
     * @return whether this catalog names it
     */
    public static boolean hasStage(int stageId) {
        return STAGES.contains(stageId);
    }

    /**
     * @return a fresh sorted list of every stage id in the catalog
     */
    public static List<Integer> stageIds() {
        List<Integer> ids = new ArrayList<>(STAGES);
        ids.sort(Integer::compareTo);
        return ids;
    }

    /**
     * @param stageId a stage id named by the catalog
     * @return the round limit, or {@code null} when the stage has none (or is not in the catalog)
     */
    public static Integer roundsOf(int stageId) {
        return STAGE_ROUNDS.get(stageId);
    }

    /**
     * The project-internal effect keys attached to one stage.
     *
     * @param stageId a stage id named by the catalog
     * @return the keys, never null; empty when the stage has none
     */
    public static List<String> effectsOf(int stageId) {
        List<String> keys = STAGE_EFFECTS.get(stageId);
        return keys == null ? List.of() : keys;
    }

    /**
     * @param key the project-internal effect key
     * @return its text
     * @throws IllegalArgumentException when the catalog carries no text for that key
     */
    public static EffectText effect(String key) {
        EffectText text = EFFECT_BY_KEY.get(key);
        if (text == null) {
            throw new IllegalArgumentException("unknown endgame effect: " + key);
        }
        return text;
    }

    /**
     * Resolves a list of effect keys to their texts, skipping keys missing from the catalog.
     *
     * @param keys the keys
     * @return the texts, in the same order
     */
    public static List<EffectText> effects(List<String> keys) {
        List<EffectText> out = new ArrayList<>();
        if (keys != null) {
            for (String key : keys) {
                EffectText text = EFFECT_BY_KEY.get(key);
                if (text != null) {
                    out.add(text);
                }
            }
        }
        return List.copyOf(out);
    }
}
