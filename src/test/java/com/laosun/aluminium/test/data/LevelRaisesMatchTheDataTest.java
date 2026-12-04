package com.laosun.aluminium.test.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Every {@code RAISE_SKILL_LEVEL} in a character file must match a {@code skill_add_level} row of that Eidolon - and the
 * row must belong to the right unit: the character's own slot ({@code cid*100 + slot}), or, for {@code memosprite: true},
 * the memosprite's row ({@code 1 + cid + two-digit slot}). A MEMOSPRITE row must never be mapped onto an owner slot.
 *
 * <p>What it caught, and why the baseline is ZERO: the first run found 29 mismatches across the corpus. Most were the
 * SAME defect - a memosprite row ({@code 18xxx} / {@code 11xxx} / {@code 14xxx} ...) mapped onto an owner slot, which
 * silently hands out a level of the wrong skill (8007's Eidolon 3 gave a free Ultimate level out of Mem's skill row
 * {@code 1800703}). All of them are fixed now; a non-zero count means a NEW mismatch was introduced, and the failure
 * message names it.
 */
public class LevelRaisesMatchTheDataTest {

    /** The engine's slot for each SkillType ({@code Constant.SKILL_SLOT}). */
    private static final Map<String, Integer> SLOTS = Map.of(
            "COMMON", 1, "SKILL", 2, "ULTRA", 3, "TALENT", 4, "MAZE", 6, "TECHNIQUE", 7,
            "ENHANCED_BASIC", 8, "ELATION_SKILL", 20, "ELATION_EXTRA", 21);

    /** How many mismatches the corpus carries today; may only go down. */
    private static final int BASELINE = 0;

    @Test
    public void everyRaiseMatchesTheDataRowOfThatEidolon() {
        Map<Integer, Map<Integer, Integer>> addLevels = addLevelsByRank();
        List<String> problems = new ArrayList<>();
        for (Path file : characterFiles()) {
            int cid = Integer.parseInt(file.getFileName().toString().replace(".json", ""));
            JsonObject root;
            try {
                root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception broken) {
                problems.add(cid + ": unreadable " + broken.getMessage());
                continue;
            }
            JsonArray rules = root.has("rules") ? root.getAsJsonArray("rules") : new JsonArray();
            for (JsonElement element : rules) {
                JsonObject rule = element.getAsJsonObject();
                String id = rule.has("id") ? rule.get("id").getAsString() : "";
                if (!id.startsWith("eidolon") || !id.endsWith("_levels")) {
                    continue;
                }
                int eidolon = rule.has("min_eidolon") ? rule.get("min_eidolon").getAsInt() : 0;
                Map<Integer, Integer> rows = addLevels.getOrDefault(cid * 100 + eidolon, Map.of());
                JsonArray effects = rule.has("do") ? rule.getAsJsonArray("do") : new JsonArray();
                for (JsonElement effectElement : effects) {
                    JsonObject effect = effectElement.getAsJsonObject();
                    if (!"RAISE_SKILL_LEVEL".equals(effect.has("op") ? effect.get("op").getAsString() : "")) {
                        continue;
                    }
                    int stated = effect.has("amount") ? effect.get("amount").getAsInt() : 0;
                    if (effect.has("memosprite") && effect.get("memosprite").getAsBoolean()) {
                        // The memosprite rows are NOT `1 + owner + slot`: the 8007/8008 pair shares one Mem, so both
                        // files raise 18007xx. Match by suffix among rows outside the owner-prefix instead.
                        int skillId = effect.has("skill_id") ? effect.get("skill_id").getAsInt() : 0;
                        boolean matched = rows.entrySet().stream().anyMatch(row ->
                                row.getKey() % 100 == skillId && row.getKey() / 100 != cid && row.getValue() == stated);
                        if (!matched) {
                            problems.add(cid + " " + id + " raises memosprite skill " + skillId + " by " + stated
                                    + " but no memosprite row says so (rows: " + rows.keySet() + ")");
                        }
                        continue;
                    }
                    List<String> named = new ArrayList<>();
                    if (effect.has("skills")) {
                        for (JsonElement skillName : effect.getAsJsonArray("skills")) {
                            named.add(skillName.getAsString());
                        }
                    } else {
                        named.add(effect.has("skill") ? effect.get("skill").getAsString() : "");
                    }
                    for (String skill : named) {
                        Integer slot = SLOTS.get(skill);
                        if (slot == null) {
                            problems.add(cid + " " + id + ": unknown skill \"" + skill + "\"");
                            continue;
                        }
                        int row = cid * 100 + slot;
                        Integer amount = rows.get(row);
                        if (amount == null) {
                            problems.add(cid + " " + id + " raises " + skill + " but the data has no " + row
                                    + " in skill_add_level (rows: " + rows.keySet() + ")");
                        } else if (amount != stated) {
                            problems.add(cid + " " + id + " raises " + skill + " by " + stated
                                    + " but the data says " + amount);
                        }
                    }
                }
            }
        }
        Assertions.assertTrue(problems.size() <= BASELINE,
                "level raises that do not match the data (" + problems.size() + ", baseline " + BASELINE
                        + ") - a NEW one was introduced:\n  " + String.join("\n  ", problems));
        System.out.println("[level-raises] mismatches=" + problems.size() + " baseline=" + BASELINE);
        for (String problem : problems) {
            System.out.println("[level-raises] " + problem);
        }
    }

    /** rank id -> (skill row id -> amount), out of {@code eidolons.json}'s {@code skill_add_level}. */
    private static Map<Integer, Map<Integer, Integer>> addLevelsByRank() {
        Map<Integer, Map<Integer, Integer>> out = new HashMap<>();
        JsonObject all = read("/data/eidolons.json").getAsJsonObject();
        for (String cid : all.keySet()) {
            JsonObject ranks = all.getAsJsonObject(cid);
            for (String rankKey : ranks.keySet()) {
                JsonObject rank = ranks.getAsJsonObject(rankKey);
                int rankId = rank.has("rank_id") ? rank.get("rank_id").getAsInt() : 0;
                Map<Integer, Integer> rows = new HashMap<>();
                if (rank.has("skill_add_level")) {
                    JsonObject add = rank.getAsJsonObject("skill_add_level");
                    for (String row : add.keySet()) {
                        rows.put(Integer.parseInt(row), add.get(row).getAsInt());
                    }
                }
                out.put(rankId, rows);
            }
        }
        return out;
    }

    private static List<Path> characterFiles() {
        try {
            Path dir = Path.of("src", "main", "resources", "game", "characters");
            try (var stream = Files.list(dir)) {
                return stream.filter(path -> path.toString().endsWith(".json")).toList();
            }
        } catch (Exception unreadable) {
            throw new AssertionError("cannot list the character files", unreadable);
        }
    }

    private static JsonElement read(String resource) {
        try (InputStream in = LevelRaisesMatchTheDataTest.class.getResourceAsStream(resource)) {
            Assertions.assertNotNull(in, "missing resource " + resource);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception broken) {
            throw new AssertionError("cannot read " + resource, broken);
        }
    }
}
