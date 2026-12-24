package com.laosun.aluminium.data;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.laosun.aluminium.model.EnemyKit;
import com.laosun.aluminium.model.EnemySkillData;

import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Loads hand-authored enemy action kits from {@code resources/game/enemy_kits.json}.
 *
 * <p>This is deliberately separate from the generated {@code data/enemy_skills.json}. That table
 * predates the monster skill export and its five entries carry guessed multipliers. A kit is
 * checked-in content and every move in it names a real {@code MonsterSkillConfig} row.
 *
 * <p>The whole file is loaded once. An unknown monster is the ordinary case and answers
 * {@link EnemyKit#EMPTY}; a broken file fails loudly instead of silently producing a monster that
 * stands still.
 */
public final class EnemyKits {

    private static final Gson GSON = new Gson();
    private static final String PATH = "/game/enemy_kits.json";
    private static final Type FILE_TYPE = new TypeToken<File>() {
    }.getType();

    private static Map<Integer, EnemyKit> cached;

    private EnemyKits() {
    }

    /**
     * @param monsterId a {@code monster_config.json} instance id
     * @return its kit, or {@link EnemyKit#EMPTY} when there is no hand-authored kit
     */
    public static EnemyKit of(int monsterId) {
        return monsters().getOrDefault(monsterId, EnemyKit.EMPTY);
    }

    /** @return every loaded kit keyed by monster instance id */
    public static Map<Integer, EnemyKit> monsters() {
        if (cached == null) {
            cached = load();
        }
        return cached;
    }

    /** Drops the load-once cache. Intended for content validation tests. */
    public static void clearCache() {
        cached = null;
    }

    private static Map<Integer, EnemyKit> load() {
        try (var stream = EnemyKits.class.getResourceAsStream(PATH)) {
            if (stream == null) {
                throw new IllegalStateException("Missing enemy content: " + PATH);
            }
            File file;
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                file = GSON.fromJson(reader, FILE_TYPE);
            }
            if (file == null || file.monsters() == null) {
                throw new IllegalStateException(PATH + " needs a monsters object");
            }
            for (Map.Entry<Integer, EnemyKit> entry : file.monsters().entrySet()) {
                validate(entry.getKey(), entry.getValue());
            }
            return Map.copyOf(file.monsters());
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to read " + PATH, e);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Invalid " + PATH + ": " + e.getMessage(), e);
        }
    }

    private static void validate(int monsterId, EnemyKit kit) {
        if (kit == null || kit.moves().isEmpty()) {
            throw new IllegalArgumentException("monster " + monsterId + " has no moves");
        }
        Set<Integer> ids = new HashSet<>();
        for (EnemySkillData move : kit.moves()) {
            if (move == null || move.id() <= 0) {
                throw new IllegalArgumentException("monster " + monsterId + " has an invalid move");
            }
            if (!ids.add(move.id())) {
                throw new IllegalArgumentException("monster " + monsterId + " repeats move " + move.id());
            }
            if (move.multiplier() <= 0 || move.hits() <= 0) {
                throw new IllegalArgumentException("monster " + monsterId + " move " + move.id()
                        + " needs a positive multiplier and hit count");
            }
        }
        if (kit.rotation().isEmpty()) {
            throw new IllegalArgumentException("monster " + monsterId + " has no rotation");
        }
        if (!ids.containsAll(kit.rotation())) {
            throw new IllegalArgumentException("monster " + monsterId + " rotates through unknown moves");
        }
    }

    /**
     * The file shape. The top-level object is ignored by Gson once its named field is bound.
     */
    private record File(Map<Integer, EnemyKit> monsters) {
    }
}
