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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The Trailblazer's same-kit pairs carry the SAME rules, with mirrored ids: 8001/8002 (Physical), 8003/8004
 * (Preservation), 8007/8008 (Remembrance) and 8009/8010 (Elation).
 *
 * <p>What it caught: 8008 was missing four rules that 8007 had - 【迷迷的声援】's 28% true-damage rider and the three
 * 「献予「创世」之诗」 clauses - so the male Remembrance Trailblazer silently had no rider at all. A pair that is supposed
 * to differ (8005/8006: the Harmony and Destruction paths) is deliberately NOT in this list.
 *
 * <p>Three layers, because "the same rules" has three readings and each failed differently: the same rule IDS (what
 * the first version pinned), the same rule BODIES modulo the pair's own cids with the prose fields dropped, and the
 * same file ORDER. Order is its own layer because rules on one event settle in file order, so a pair that lists the
 * same rules in a different order is not the same kit. The order layer is what caught 8008 stating its true-damage
 * rider AFTER the Eidolon 4 rider that its own note calls the SECOND true damage on the same chain.
 */
public class TrailblazerPairParityTest {

    /** The pairs whose two files are one kit. */
    private static final List<int[]> PAIRS = List.of(
            new int[]{8001, 8002},
            new int[]{8003, 8004},
            new int[]{8007, 8008},
            new int[]{8009, 8010});

    /**
     * The fields that are prose ABOUT a rule rather than the rule itself. They quote the document and the cid, so
     * two files of one kit are expected to word them differently; comparing them would make this guard red on
     * text that is not behaviour.
     */
    private static final Set<String> PROSE = Set.of("_note", "_gaps", "source", "_literal_reason", "_why");

    /** The fewest rules either side of a pair states today is 11; a floor below that still catches a scanner that reads nothing. */
    private static final int FEWEST_RULES = 10;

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

    /**
     * The same rules, in the same file order. Rules on one event settle in file order, so a pair that lists them
     * differently can behave differently even when every body is identical.
     */
    @Test
    public void eachPairStatesItsRulesInTheSameOrder() {
        for (int[] pair : PAIRS) {
            List<String> left = idsInFileOrder(pair[0]);
            List<String> right = idsInFileOrder(pair[1]);
            Assertions.assertEquals(left, right,
                    pair[0] + " and " + pair[1] + " state the same rules in a different file order; rules on one "
                            + "event settle in file order, so the two kits are not the same kit");
        }
    }

    /**
     * The same rule bodies, with the pair's own cids normalised away and the prose fields dropped.
     */
    @Test
    public void eachPairCarriesTheSameRuleBodies() {
        for (int[] pair : PAIRS) {
            Map<String, String> left = bodies(pair[0], pair);
            Map<String, String> right = bodies(pair[1], pair);
            Assertions.assertEquals(left.keySet(), right.keySet(),
                    pair[0] + " and " + pair[1] + " do not state the same rule ids");
            for (String id : left.keySet()) {
                Assertions.assertEquals(left.get(id), right.get(id),
                        "rule \"" + id + "\" differs between " + pair[0] + " and " + pair[1]
                                + " (cids normalised, prose fields dropped)");
            }
        }
    }

    /**
     * The floor that keeps the three layers above from comparing nothing: a scanner that reads the wrong file, or
     * an array that no longer parses as rules, would otherwise make every parity assertion vacuously true.
     */
    @Test
    public void everySideOfEveryPairStatesRules() {
        for (int[] pair : PAIRS) {
            for (int cid : pair) {
                List<String> ids = idsInFileOrder(cid);
                Assertions.assertTrue(ids.size() >= FEWEST_RULES,
                        cid + " states " + ids.size() + " rules, fewer than the floor of " + FEWEST_RULES
                                + "; the parity layers above would be comparing almost nothing");
            }
        }
    }

    private static Set<String> ids(int cid) {
        return new TreeSet<>(idsInFileOrder(cid));
    }

    private static List<String> idsInFileOrder(int cid) {
        List<String> ids = new ArrayList<>();
        for (JsonElement rule : rulesOf(read(cid))) {
            ids.add(rule.getAsJsonObject().get("id").getAsString());
        }
        return ids;
    }

    private static Map<String, String> bodies(int cid, int[] pair) {
        Map<String, String> bodies = new TreeMap<>();
        for (JsonElement rule : rulesOf(read(cid))) {
            JsonObject object = rule.getAsJsonObject();
            StringBuilder canonical = new StringBuilder();
            canonical(object, pair[0], pair[1], canonical);
            bodies.put(object.get("id").getAsString(), canonical.toString());
        }
        return bodies;
    }

    /**
     * A canonical rendering of one rule: object keys sorted so the comparison does not depend on how the file
     * happens to order them, the prose fields left out, and the pair's two cids replaced by one token so a rule
     * that names its own character (a state id such as {@code char:8007/...}) compares equal across the pair.
     */
    private static void canonical(JsonElement element, int left, int right, StringBuilder out) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            List<String> keys = new ArrayList<>();
            for (String key : object.keySet()) {
                if (!PROSE.contains(key)) {
                    keys.add(key);
                }
            }
            Collections.sort(keys);
            out.append("{");
            for (int index = 0; index < keys.size(); index++) {
                if (index > 0) {
                    out.append(",");
                }
                out.append(keys.get(index)).append(":");
                canonical(object.get(keys.get(index)), left, right, out);
            }
            out.append("}");
        } else if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            out.append("[");
            for (int index = 0; index < array.size(); index++) {
                if (index > 0) {
                    out.append(",");
                }
                canonical(array.get(index), left, right, out);
            }
            out.append("]");
        } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            out.append("\"")
                    .append(element.getAsString()
                            .replace(String.valueOf(left), "<CID>")
                            .replace(String.valueOf(right), "<CID>"))
                    .append("\"");
        } else {
            out.append(element);
        }
    }

    private static JsonArray rulesOf(JsonObject root) {
        return root.has("rules") ? root.getAsJsonArray("rules") : new JsonArray();
    }

    private static JsonObject read(int cid) {
        try {
            String text = Files.readString(Path.of("src", "main", "resources", "game", "characters", cid + ".json"),
                    StandardCharsets.UTF_8);
            return JsonParser.parseString(text).getAsJsonObject();
        } catch (Exception unreadable) {
            throw new AssertionError("cannot read " + cid, unreadable);
        }
    }
}