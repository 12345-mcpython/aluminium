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
 * <p><b>Where the data comes from.</b> {@code /game/endgame_modes.json} is generated from the game's
 * {@code ChallengeMazeConfig} / {@code ChallengeStoryMazeConfig} / {@code ChallengeBossMazeConfig} /
 * {@code ChallengePeakConfig} families (and their {@code Tierce} tables for Starward mode). It is checked in
 * beside the other {@code game/} content because it is the catalog the screen and the engine must agree on;
 * the huge per-stage monster tables stay under the generated {@code data/} directory.
 *
 * <p><b>What one selection is.</b> A mode holds seasons; a season holds entries (one difficulty or floor);
 * an entry holds the stage ids of its nodes. An entry may additionally carry a Starward variant, which is
 * the same floor / difficulty replayed in Starward mode. The free switch between the two variants is a
 * caller-side choice: both directions are always available here, with no unlock state to satisfy.
 *
 * <p>Anomaly Arbitration has no Starward mode in the game. Its king level additionally offers the
 * "Desperate" stage, represented here as its own entry.
 */
public final class EndgameModes {

    /**
     * The display text of one MazeBuff the game's challenge tables attach to a stage.
     *
     * @param id   the MazeBuff id
     * @param name the Chinese name, or empty when the game's text table has no entry for it
     * @param desc its effect, with the buff's own parameters already filled in; empty when unknown
     */
    public record BuffText(int id, String name, String desc) {
    }

    /**
     * One selectable stage, with an optional Starward variant.
     *
     * @param id       the game's entry id (a ChallengeMazeConfig / ChallengeStoryMazeConfig / ChallengeBossMazeConfig /
     *                 ChallengePeakConfig id)
     * @param name     the Chinese display name from the TextMap
     * @param nodes    the stage ids of the normal nodes, in node order
     * @param starward the Starward variant, or {@code null} when this entry has none
     * @param rounds   the game's round limit for this entry, or {@code null} when the data states none
     * @param buffs    the MazeBuff ids the game attaches to this entry (for Anomaly Arbitration these are the
     *                 adjudication choices and tags)
     */
    public record Entry(int id, String name, List<Integer> nodes, Starward starward, Integer rounds,
                        List<Integer> buffs) {

        /** Copies the two lists so a caller cannot change the catalog. */
        public Entry {
            nodes = nodes == null ? List.of() : List.copyOf(nodes);
            buffs = buffs == null ? List.of() : List.copyOf(buffs);
        }

        /**
         * Whether this entry can be played in Starward mode.
         *
         * @return {@code true} when a Starward variant exists
         */
        public boolean hasStarward() {
            return starward != null;
        }

        /**
         * The stage ids of the variant being played.
         *
         * @param inStarward whether the Starward variant is chosen
         * @return the stage ids, never null
         * @throws IllegalArgumentException when Starward was asked for but this entry has no such variant
         */
        public List<Integer> nodes(boolean inStarward) {
            if (!inStarward) {
                return nodes == null ? List.of() : nodes;
            }
            if (starward == null) {
                throw new IllegalArgumentException("entry " + id + " has no Starward variant");
            }
            return starward.nodes();
        }

        /**
         * The round limit of the variant being played.
         *
         * @param inStarward whether the Starward variant is chosen
         * @return the limit, or {@code null} when the data states none
         */
        public Integer rounds(boolean inStarward) {
            return inStarward && starward != null ? starward.rounds() : rounds;
        }

        /**
         * The MazeBuff ids of the variant being played.
         *
         * @param inStarward whether the Starward variant is chosen
         * @return the buff ids, never null
         */
        public List<Integer> buffs(boolean inStarward) {
            return inStarward && starward != null ? starward.buffs() : buffs;
        }
    }

    /**
     * A Starward variant of one entry.
     *
     * @param name  its display name
     * @param nodes the stage ids of its nodes
     * @param rounds the round limit, or {@code null}
     * @param buffs the MazeBuff ids it shares with the normal entry
     */
    public record Starward(String name, List<Integer> nodes, Integer rounds, List<Integer> buffs) {

        /** Copies the two lists so a caller cannot change the catalog. */
        public Starward {
            nodes = nodes == null ? List.of() : List.copyOf(nodes);
            buffs = buffs == null ? List.of() : List.copyOf(buffs);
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
         * One entry by id.
         *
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
         * One season by id.
         *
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
    private record Catalog(List<Mode> modes, Map<String, BuffText> buffs) {
    }

    private static final List<Mode> MODES;
    private static final Map<String, Mode> BY_ID = new LinkedHashMap<>();
    private static final java.util.Set<Integer> STAGES = new java.util.HashSet<>();
    private static final Map<Integer, BuffText> BUFF_BY_ID = new LinkedHashMap<>();
    private static final Map<Integer, Integer> STAGE_ROUNDS = new java.util.HashMap<>();

    static {
        Catalog catalog = load();
        MODES = List.copyOf(catalog.modes());
        if (catalog.buffs() != null) {
            for (Map.Entry<String, BuffText> entry : catalog.buffs().entrySet()) {
                int id = Integer.parseInt(entry.getKey());
                BuffText text = entry.getValue();
                BUFF_BY_ID.put(id, new BuffText(id,
                        text == null || text.name() == null ? "" : text.name(),
                        text == null || text.desc() == null ? "" : text.desc()));
            }
        }
        for (Mode mode : MODES) {
            BY_ID.put(mode.id(), mode);
            for (Season season : mode.seasons()) {
                for (Entry entry : season.entries()) {
                    for (int stage : entry.nodes()) {
                        STAGES.add(stage);
                        if (entry.rounds() != null) {
                            STAGE_ROUNDS.put(stage, entry.rounds());
                        }
                    }
                    if (entry.starward() != null) {
                        for (int stage : entry.starward().nodes()) {
                            STAGES.add(stage);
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
     * Every endgame mode, in the catalog's order (Memory of Chaos, Pure Fiction, Apocalyptic Shadow,
     * Anomaly Arbitration).
     *
     * @return the modes
     */
    public static List<Mode> modes() {
        return MODES;
    }

    /**
     * One mode by its stable id.
     *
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
     * Resolves one selection to the stage id the engine's {@code StageFactory} loads.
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
     * Whether a stage id belongs to one of the endgame entries or Starward variants.
     *
     * @param stageId the stage id
     * @return {@code true} when this catalog names it
     */
    public static boolean hasStage(int stageId) {
        return STAGES.contains(stageId);
    }

    /**
     * Every stage id named by the catalog, for validation and tests.
     *
     * @return a fresh sorted list
     */
    public static List<Integer> stageIds() {
        List<Integer> ids = new ArrayList<>(STAGES);
        ids.sort(Integer::compareTo);
        return ids;
    }

    /**
     * The round limit the game's data states for one catalog stage.
     *
     * @param stageId a stage id named by the catalog
     * @return the limit, or {@code null} when the stage has none (or is not in the catalog)
     */
    public static Integer roundsOf(int stageId) {
        return STAGE_ROUNDS.get(stageId);
    }

    /**
     * The display text of one MazeBuff referenced by the catalog.
     *
     * @param buffId the MazeBuff id
     * @return its text
     * @throws IllegalArgumentException when the catalog carries no text for that id
     */
    public static BuffText buff(int buffId) {
        BuffText text = BUFF_BY_ID.get(buffId);
        if (text == null) {
            throw new IllegalArgumentException("unknown endgame buff: " + buffId);
        }
        return text;
    }

    /**
     * Resolves a list of MazeBuff ids to their text, skipping ids missing from the text table.
     *
     * @param buffIds the ids
     * @return the texts, in the same order
     */
    public static List<BuffText> buffs(List<Integer> buffIds) {
        List<BuffText> out = new ArrayList<>();
        if (buffIds != null) {
            for (int id : buffIds) {
                BuffText text = BUFF_BY_ID.get(id);
                if (text != null) {
                    out.add(text);
                }
            }
        }
        return List.copyOf(out);
    }
}
