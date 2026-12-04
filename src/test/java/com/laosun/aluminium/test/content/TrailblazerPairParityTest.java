package com.laosun.aluminium.test.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The Trailblazer's same-kit pairs carry the SAME rules, with mirrored ids: 8001/8002 (Physical), 8003/8004
 * (Preservation), 8007/8008 (Remembrance) and 8009/8010 (Elation).
 *
 * <p>What it caught: 8008 was missing four rules that 8007 had - 【迷迷的声援】's 28% true-damage rider and the three
 * 「献予「创世」之诗」 clauses - so the male Remembrance Trailblazer silently had no rider at all. A pair that is supposed
 * to differ (8005/8006: the Harmony and Destruction paths) is deliberately NOT in this list.
 */
public class TrailblazerPairParityTest {

    /** The pairs whose two files are one kit. */
    private static final List<int[]> PAIRS = List.of(
            new int[]{8001, 8002},
            new int[]{8003, 8004},
            new int[]{8007, 8008},
            new int[]{8009, 8010});

    @Test
    public void eachPairCarriesTheSameRuleIds() {
        for (int[] pair : PAIRS) {
            Set<String> left = ids(pair[0]);
            Set<String> right = ids(pair[1]);
            Set<String> onlyLeft = new TreeSet<>(left);
            onlyLeft.removeAll(right);
            Set<String> onlyRight = new TreeSet<>(right);
            onlyRight.removeAll(left);
            Assertions.assertAll(pair[0] + "/" + pair[1],
                    () -> Assertions.assertTrue(onlyLeft.isEmpty(),
                            pair[0] + " has rules " + pair[1] + " lacks: " + onlyLeft),
                    () -> Assertions.assertTrue(onlyRight.isEmpty(),
                            pair[1] + " has rules " + pair[0] + " lacks: " + onlyRight));
        }
    }

    private static Set<String> ids(int cid) {
        try {
            String text = Files.readString(Path.of("src", "main", "resources", "game", "characters", cid + ".json"),
                    StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            Set<String> ids = new TreeSet<>();
            JsonArray rules = root.has("rules") ? root.getAsJsonArray("rules") : new JsonArray();
            for (JsonElement rule : rules) {
                ids.add(rule.getAsJsonObject().get("id").getAsString());
            }
            return ids;
        } catch (Exception unreadable) {
            throw new AssertionError("cannot read " + cid, unreadable);
        }
    }
}
