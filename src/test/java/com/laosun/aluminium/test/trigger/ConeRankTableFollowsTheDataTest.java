package com.laosun.aluminium.test.trigger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * A light cone's rank table has to follow the data: an effect that names a parameter of {@code weapons.json}'s
 * {@code weapon_skill_data} must carry that parameter's value for the rank it sits in.
 *
 * <p><b>What this catches.</b> A cone file holds one rule list per superimposition rank, and each rule repeats the same
 * shape with the rank's own number. The failure this guard exists for is a rank table that was filled in for one effect
 * and left at rank 1's value for another: the rule is present in all five ranks, the number is identical in all five,
 * and the cone reads rank 1's share at every rank.
 *
 * <p><b>Why nothing caught it before.</b> Three reasons, all measured. The same-effect guard keys its shapes by rule
 * id, and a cone repeats the same rule id in all five ranks, so a flat rank table collapses to one id and is
 * invisible. That guard also reads only two of the corpus's ops, so the {@code HEAL} / {@code DAMAGE} /
 * {@code CONSUME_HP} cases were outside its scope. And nearly every cone judge builds its wearer with
 * {@code Weapon.build(cone, level, false, 1)} - rank 1 - so ranks 2 to 5 had no judge at all.
 *
 * <p><b>How a shape is judged.</b> A family is one rule id plus one effect slot and one of {@code percent},
 * {@code base_chance} or {@code amount}, or one rule-level {@code chance}; it is collected across every rank the data
 * has a row for. When all ranks state the same value, that value is looked up in rank 1's {@code skill_value} at scale
 * 1, 1/100 and 100 - the data stores some parameters as a percentage and some as a fraction - and a match whose
 * last-rank value differs is an offense. A flat value that matches a parameter which is itself constant across all
 * ranks is accepted (23055's fixed 10 energy is a constant #2 and must not be misread as #5 at scale 100).
 */
public class ConeRankTableFollowsTheDataTest {

    private static final Path CONES = Path.of("src", "main", "resources", "game", "light_cones");
    private static final Path WEAPONS = Path.of("src", "main", "resources", "data", "weapons.json");
    private static final List<String> RANKS = List.of("1", "2", "3", "4", "5");
    private static final double[] SCALES = {1.0, 0.01, 100.0};
    private static final double EPS = 1e-9;

    /** Measured: 172 cone files. Below this the scan has stopped seeing the directory. */
    private static final int FEWEST_CONES = 165;

    /**
     * The families that are known and legitimate, by "cone :: rule id :: slot" - each with its reason in the comment
     * above it.
     */
    private static final Set<String> KNOWN = new LinkedHashSet<>(List.of(
            // 21037: the _expires rule rewrites the same modifier AFTER REMOVE_STACK, only so that per_stack reads 0
            // and the bonus returns to zero. Its percent multiplies zero stacks, so any rank's value reads the same -
            // the rule's own _note says so.
            "21037 :: cone21037_luck_expires :: 1"));

    @Test
    public void noConeLeavesARankValueAtRankOne() throws IOException {
        JsonObject weapons = read(WEAPONS).getAsJsonObject();
        List<String> offenses = new ArrayList<>();
        Set<String> seenKnown = new LinkedHashSet<>();
        int cones = 0;
        int families = 0;
        try (var files = Files.list(CONES)) {
            for (Path file : files.filter(ConeRankTableFollowsTheDataTest::isConeFile).sorted().toList()) {
                String id = file.getFileName().toString().replace(".json", "");
                JsonObject weapon = weapons.getAsJsonObject(id);
                if (weapon == null) {
                    continue;
                }
                Map<String, double[]> params = params(weapon);
                if (params.size() < RANKS.size() || !params.keySet().containsAll(RANKS)) {
                    continue;
                }
                JsonObject cone = read(file).getAsJsonObject();
                cones++;
                Map<String, Map<String, Double>> byFamily = new LinkedHashMap<>();
                for (String rank : RANKS) {
                    JsonElement rulesElement = cone.get(rank);
                    if (rulesElement == null || !rulesElement.isJsonArray()) {
                        continue;
                    }
                    for (JsonElement ruleElement : rulesElement.getAsJsonArray()) {
                        if (!ruleElement.isJsonObject()) {
                            continue;
                        }
                        JsonObject rule = ruleElement.getAsJsonObject();
                        if (rule.get("id") == null) {
                            continue;
                        }
                        String ruleId = rule.get("id").getAsString();
                        JsonElement ruleChance = rule.get("chance");
                        if (ruleChance != null && !ruleChance.isJsonNull()) {
                            byFamily.computeIfAbsent(ruleId + " :: rule :: chance", k -> new LinkedHashMap<>())
                                    .put(rank, ruleChance.getAsDouble());
                        }
                        JsonElement doElement = rule.get("do");
                        if (doElement == null || !doElement.isJsonArray()) {
                            continue;
                        }
                        JsonArray effects = doElement.getAsJsonArray();
                        for (int slot = 0; slot < effects.size(); slot++) {
                            JsonElement effectElement = effects.get(slot);
                            if (!effectElement.isJsonObject()) {
                                continue;
                            }
                            JsonObject effect = effectElement.getAsJsonObject();
                            JsonElement percent = effect.get("percent");
                            if (percent != null && !percent.isJsonNull()) {
                                byFamily.computeIfAbsent(ruleId + " :: " + slot, k -> new LinkedHashMap<>())
                                        .put(rank, percent.getAsDouble());
                            }
                            JsonElement baseChance = effect.get("base_chance");
                            if (baseChance != null && !baseChance.isJsonNull()) {
                                byFamily.computeIfAbsent(ruleId + " :: " + slot + " :: base_chance",
                                                k -> new LinkedHashMap<>())
                                        .put(rank, baseChance.getAsDouble());
                            }
                            JsonElement amount = effect.get("amount");
                            if (amount != null && !amount.isJsonNull()) {
                                byFamily.computeIfAbsent(ruleId + " :: " + slot + " :: amount",
                                                k -> new LinkedHashMap<>())
                                        .put(rank, amount.getAsDouble());
                            }
                        }
                    }
                }
                double[] first = params.get(RANKS.get(0));
                double[] last = params.get(RANKS.get(RANKS.size() - 1));
                boolean[] constant = new boolean[first.length];
                for (int i = 0; i < constant.length; i++) {
                    constant[i] = true;
                    for (double[] row : params.values()) {
                        if (row.length <= i || Math.abs(row[i] - first[i]) > EPS) {
                            constant[i] = false;
                            break;
                        }
                    }
                }
                for (Map.Entry<String, Map<String, Double>> family : byFamily.entrySet()) {
                    Map<String, Double> byRank = family.getValue();
                    if (byRank.size() < RANKS.size()) {
                        continue;
                    }
                    families++;
                    Set<Double> distinct = new LinkedHashSet<>(byRank.values());
                    if (distinct.size() != 1) {
                        continue;
                    }
                    double flat = distinct.iterator().next();
                    boolean constantMatch = false;
                    for (int i = 0; i < first.length && !constantMatch; i++) {
                        if (!constant[i]) {
                            continue;
                        }
                        for (double candidate : SCALES) {
                            if (Math.abs(first[i] * candidate - flat) < EPS) {
                                constantMatch = true;
                                break;
                            }
                        }
                    }
                    if (constantMatch) {
                        continue;
                    }
                    for (int i = 0; i < Math.min(first.length, last.length); i++) {
                        double scale = 0;
                        for (double candidate : SCALES) {
                            if (Math.abs(first[i] * candidate - flat) < EPS) {
                                scale = candidate;
                                break;
                            }
                        }
                        if (scale == 0 || Math.abs(last[i] * scale - flat) < EPS) {
                            continue;
                        }
                        String name = id + " :: " + family.getKey();
                        if (KNOWN.contains(name)) {
                            seenKnown.add(name);
                        } else {
                            offenses.add(name + " stays at " + flat + " in every rank, but parameter #" + (i + 1)
                                    + " reads " + first[i] + " at rank " + RANKS.get(0) + " and " + last[i]
                                    + " at rank " + RANKS.get(RANKS.size() - 1));
                        }
                        break;
                    }
                }
            }
        }
        System.out.println("[cone-ranks] cones=" + cones + " families=" + families + " known=" + seenKnown.size()
                + " new=" + offenses.size());
        Assertions.assertTrue(offenses.isEmpty(),
                "a cone's rank table is stuck at rank 1's value while the data varies: " + offenses);
        Assertions.assertEquals(KNOWN, seenKnown, "a KNOWN entry no longer matches an offense - delete it");
    }

    /**
     * Every light cone file states all five ranks (or one flat {@code rules} array that applies to every rank).
     *
     * <p>This is the other half of the flat-value scan above: a file that stopped after the "1" row was skipped there
     * because every family had fewer than five rank entries, and the loader's lowest-row fallback then silently read
     * rank 1 at every superimposition.
     */
    @Test
    public void everyConeFileCarriesAllFiveRanks() throws IOException {
        List<String> offenses = new ArrayList<>();
        int cones = 0;
        try (var files = Files.list(CONES)) {
            for (Path file : files.filter(ConeRankTableFollowsTheDataTest::isConeFile).sorted().toList()) {
                JsonObject cone = read(file).getAsJsonObject();
                cones++;
                JsonElement flat = cone.get("rules");
                if (flat != null && flat.isJsonArray() && !flat.getAsJsonArray().isEmpty()) {
                    continue;
                }
                for (String rank : RANKS) {
                    JsonElement rows = cone.get(rank);
                    if (rows == null || !rows.isJsonArray() || rows.getAsJsonArray().isEmpty()) {
                        offenses.add(file.getFileName().toString() + " has no rules at rank " + rank);
                    }
                }
            }
        }
        Assertions.assertTrue(cones >= FEWEST_CONES,
                "the scan must see the cone files (read " + cones + ")");
        System.out.println("[cone-ranks] complete rank tables checked=" + cones + " missing=" + offenses.size());
        Assertions.assertEquals(List.of(), offenses,
                "a cone that stops before rank 5 silently reads its lowest rank at every superimposition: " + offenses);
    }

    @Test
    public void theScanSeesTheConesItNames() throws IOException {
        try (var files = Files.list(CONES)) {
            long seen = files.filter(ConeRankTableFollowsTheDataTest::isConeFile).count();
            Assertions.assertTrue(seen >= FEWEST_CONES,
                    "precondition: the scan must see the cone files (read " + seen + ")");
        }
    }

    private static boolean isConeFile(Path path) {
        String name = path.getFileName().toString();
        if (!name.endsWith(".json")) {
            return false;
        }
        String stem = name.substring(0, name.length() - 5);
        if (stem.isEmpty()) {
            return false;
        }
        for (int i = 0; i < stem.length(); i++) {
            if (!Character.isDigit(stem.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, double[]> params(JsonObject weapon) {
        Map<String, double[]> rows = new TreeMap<>();
        JsonElement data = weapon.get("weapon_skill_data");
        if (data == null || !data.isJsonArray()) {
            return rows;
        }
        for (JsonElement row : data.getAsJsonArray()) {
            JsonObject object = row.getAsJsonObject();
            if (object.get("level") == null) {
                continue;
            }
            JsonElement valuesElement = object.get("skill_value");
            JsonArray values = valuesElement != null && valuesElement.isJsonArray()
                    ? valuesElement.getAsJsonArray() : new JsonArray();
            double[] parsed = new double[values.size()];
            for (int i = 0; i < parsed.length; i++) {
                parsed[i] = values.get(i).getAsDouble();
            }
            rows.put(object.get("level").getAsString(), parsed);
        }
        return rows;
    }

    private static JsonElement read(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader);
        }
    }
}
