package com.laosun.aluminium.data;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

/**
 * Checked-in parameters of 贪饕侵蚀 (StageInvasion) and of 贪欢的神颅's own 贪饕.
 *
 * <p>The numbers come from the game's {@code StageMonsterInvasionParam} table (the five columns
 * {@code KillThresh}, {@code MaxHPRatio}, {@code NormalDamageConvertRatio}, {@code ElationDamageConvertRatio},
 * {@code MaxHPRatioForMultHP}). The stage-to-level binding and its monster list come from
 * {@code StageInvasionConfig}; the boss row is the runtime parameter set of the Unique modifier
 * ({@code 503501202} overrides only the two max-HP ratios of its base row with 1). The file is a
 * hand-authored snapshot because the generated {@code data/} directory is not checked in and its
 * {@code stage.json} does not carry either table.
 *
 * <p>Only levels 1–4 are modelled. Level 5's MazeBuff has no ability in the source data.
 */
public final class GluttonyRules {

    /** The five {@code StageMonsterInvasionParam} columns, in their game order. */
    public record Params(double killThreshold, double maxHpRatio, double normalConvertRatio,
                         double elationConvertRatio, double multiBarMaxHpRatio) {
        public Params {
            requirePositive("killThreshold", killThreshold);
            requirePositive("maxHpRatio", maxHpRatio);
            requirePositive("normalConvertRatio", normalConvertRatio);
            requirePositive("elationConvertRatio", elationConvertRatio);
            requirePositive("multiBarMaxHpRatio", multiBarMaxHpRatio);
            if (killThreshold > 1) {
                throw new IllegalArgumentException("killThreshold must be within (0, 1]: " + killThreshold);
            }
        }

        private static void requirePositive(String name, double value) {
            if (!(value > 0) || !Double.isFinite(value)) {
                throw new IllegalArgumentException(name + " must be positive and finite: " + value);
            }
        }
    }

    /** A stage's invasive level and the monster ids marked by its {@code MonsterInvasionList}. */
    public record Stage(int level, Set<Integer> monsters) {
        public Stage {
            monsters = Set.copyOf(monsters);
        }

        /** @param monsterId the spawned monster id @return whether it carries 贪饕 in this stage */
        public boolean taints(int monsterId) {
            return monsters.contains(monsterId);
        }
    }

    /** A monster's own modifier, with an exact 1-based monster phase in which it is armed. */
    public record Unique(int phase, Params params) {
    }

    private record File(Map<Integer, Params> levels, Map<Integer, Stage> stages, Map<Integer, Unique> unique) {
    }

    private static final Gson GSON = new Gson();
    private static final String PATH = "/game/stage_invasions.json";
    private static final Type FILE_TYPE = new TypeToken<File>() {
    }.getType();
    private static final File FILE = load();

    private GluttonyRules() {
    }

    private static File load() {
        try (var stream = GluttonyRules.class.getResourceAsStream(PATH)) {
            if (stream == null) {
                throw new IllegalStateException("Missing enemy content: " + PATH);
            }
            File file;
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                file = GSON.fromJson(reader, FILE_TYPE);
            }
            if (file == null || file.levels() == null || file.stages() == null || file.unique() == null) {
                throw new IllegalStateException(PATH + " needs levels, stages and unique objects");
            }
            for (Map.Entry<Integer, Stage> entry : file.stages().entrySet()) {
                Stage stage = entry.getValue();
                if (stage == null || !file.levels().containsKey(stage.level())) {
                    throw new IllegalArgumentException("stage " + entry.getKey() + " names an unknown invasion level");
                }
            }
            for (Map.Entry<Integer, Unique> entry : file.unique().entrySet()) {
                Unique unique = entry.getValue();
                if (unique == null || unique.phase() < 1) {
                    throw new IllegalArgumentException("monster " + entry.getKey() + " has an invalid gluttony phase");
                }
            }
            return new File(Map.copyOf(file.levels()), Map.copyOf(file.stages()), Map.copyOf(file.unique()));
        } catch (java.io.IOException failed) {
            throw new IllegalStateException("Failed to read " + PATH, failed);
        } catch (RuntimeException failed) {
            throw new IllegalStateException("Invalid " + PATH + ": " + failed.getMessage(), failed);
        }
    }

    /**
     * @param level invasion level, 1–4
     * @return that level's five parameters
     * @throws IllegalArgumentException when the level is not authored
     */
    public static Params params(int level) {
        Params params = FILE.levels().get(level);
        if (params == null) {
            throw new IllegalArgumentException("No 贪饕 parameters for invasion level " + level);
        }
        return params;
    }

    /**
     * @param stageId a {@code stage.json} id
     * @return the stage's stage-invasion rule, or {@code null} when it is not an invaded stage
     */
    public static Stage stage(int stageId) {
        return FILE.stages().get(stageId);
    }

    /**
     * @param monsterId a {@code monster_config.json} id
     * @return the monster's own gluttony rule, or {@code null} when it has none
     */
    public static Unique unique(int monsterId) {
        return FILE.unique().get(monsterId);
    }

    /** @return number of authored levels (4) */
    public static int levelCount() {
        return FILE.levels().size();
    }

    /** @return number of invaded stages */
    public static int stageCount() {
        return FILE.stages().size();
    }
}
