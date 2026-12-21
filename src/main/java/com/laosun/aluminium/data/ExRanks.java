package com.laosun.aluminium.data;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.laosun.aluminium.model.Translate;

import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * The generated 奇缘星魂 (EX rank) table, {@code data/ex_ranks.json}.
 *
 * <p>EX ranks are a separate progression axis from the six ordinary Eidolons and from
 * {@code enhanced_ranks.json} (the strengthened versions of ordinary Eidolons). Their
 * RankIDs collide numerically with ordinary E1 rows, so this table is the only place
 * that reads them and is keyed by character id, not by rank index.
 *
 * <p>The numeric parameters stay raw as the extraction emits them. Content rules cite
 * the row and read the needed value from it; nothing here interprets an effect.
 */
public final class ExRanks {

    private static final Gson GSON = new GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create();
    private static final Type TABLE = new TypeToken<Map<Integer, ExRank>>() {
    }.getType();

    private static final Map<Integer, ExRank> ALL = load();

    private ExRanks() {
    }

    /**
     * One character's EX rank row.
     *
     * @param rankId     the EX rank id (for example 120401), distinct from an ordinary E1 id
     * @param name       the localized name
     * @param desc       the localized description, placeholders unresolved
     * @param param      the raw parameter row, in the description's #N order
     * @param abilities  the ability resource names belonging to this EX rank
     * @param groupId    the grouping id the game uses for this EX rank
     * @param costItemId the item needed to activate it
     * @param costItemNum how many of that item are needed
     * @param icon       the icon path from the raw config
     */
    public record ExRank(int rankId, Translate name, Translate desc, List<Double> param,
                         List<String> abilities, Integer groupId, Integer costItemId,
                         Integer costItemNum, String icon) {
    }

    /**
     * @param cid character id
     * @return its EX rank, or {@code null} when the character has none
     */
    public static ExRank of(int cid) {
        return ALL.get(cid);
    }

    /**
     * @param cid character id
     * @return whether the character has an EX rank
     */
    public static boolean exists(int cid) {
        return ALL.containsKey(cid);
    }

    /**
     * @return every EX rank by character id, in generated file order
     */
    public static Map<Integer, ExRank> all() {
        return ALL;
    }

    private static Map<Integer, ExRank> load() {
        String path = "/data/ex_ranks.json";
        try (var stream = ExRanks.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("Missing generated EX-rank data: " + path);
            }
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                Map<Integer, ExRank> rows = GSON.fromJson(reader, TABLE);
                if (rows == null) {
                    throw new IllegalStateException("Generated EX-rank data is empty: " + path);
                }
                return Map.copyOf(rows);
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to read generated EX-rank data: " + path, e);
        }
    }
}
