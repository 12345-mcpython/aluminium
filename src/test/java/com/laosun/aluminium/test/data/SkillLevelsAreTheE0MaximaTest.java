package com.laosun.aluminium.test.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Every character states the row its numbers were quoted at, and it is the slot's <b>E0 maximum</b>.
 *
 * <p><b>Where this used to live.</b> As a {@code BATTLE_START} {@code RAISE_SKILL_LEVEL} rule named
 * {@code level_convention} in all 97 files (96 of them byte-identical: {@code SKILL/ULTRA/TALENT +9}, {@code COMMON +5}).
 * That made "the same fact" a battle event, left the base level at 1 until the fight started, and let the two halves of the
 * engine disagree - a rule reading {@code skill_level} saw 1 while the damage read 10. It is a fact about the data, so it now
 * lives beside {@code rules} as {@code skill_levels}.
 *
 * <p><b>Why the numbers are the E0 maximum and not the table's last row.</b> The data provides more rows than an E0 character
 * can reach - an Eidolon's {@code RAISE_SKILL_LEVEL} is what climbs into them. The document quotes the E0 maximum: COMMON 6,
 * SKILL / ULTRA / TALENT 10, the Elation skill and its enhanced form 10, a memosprite's skill and talent 6. 1506 is the one
 * character whose page quotes its 15-row tables instead, and it says so itself.
 */
public class SkillLevelsAreTheE0MaximaTest {

    private static final Path CHARACTERS = Path.of("src", "main", "resources", "game", "characters");
    private static final Path SKILLS = Path.of("src", "main", "resources", "data", "skills.json");
    private static final Path MEMOSPRITES = Path.of("src", "main", "resources", "game", "memosprites");

    /** The E0 maximum by data slot; a slot absent from a character's table is absent from its declaration too. */
    private static final Map<String, Integer> E0_MAX = Map.of(
            "1", 6,      // COMMON
            "2", 10,     // SKILL
            "3", 10,     // ULTRA
            "4", 10,     // TALENT
            "20", 10,    // ELATION_SKILL
            "21", 10);   // ELATION_EXTRA

    private static final Map<String, String> SLOT_NAME = Map.of(
            "1", "COMMON", "2", "SKILL", "3", "ULTRA", "4", "TALENT",
            "20", "ELATION_SKILL", "21", "ELATION_EXTRA");

    /**
     * 1506 (Silver Wolf LV.999) quotes its own 15-row tables: its page prints the Lv10 display row while the parameters go to
     * 15, so its declared levels are the table maxima rather than the E0 ones. Everything else in this file's rules is the
     * ordinary convention.
     */
    private static final Map<String, Map<String, Integer>> EXCEPTIONS = Map.of(
            "1506", Map.of("COMMON", 10, "SKILL", 15, "ULTRA", 15, "TALENT", 15,
                    "ELATION_SKILL", 15, "ELATION_EXTRA", 15));

    @Test
    public void everyFileStatesItsRowConventionAsE0Maxima() throws IOException {
        JsonObject skills = JsonParser.parseString(Files.readString(SKILLS, StandardCharsets.UTF_8)).getAsJsonObject();
        List<String> problems = new ArrayList<>();
        int checked = 0;

        for (Path file : jsonFiles()) {
            String cid = file.getFileName().toString().replace(".json", "");
            JsonObject character;
            try {
                character = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (RuntimeException notAnObject) {
                continue;
            }
            JsonElement declared = character.get("skill_levels");
            if (declared == null || !declared.isJsonObject()) {
                problems.add(cid + ": no \"skill_levels\" (the file's numbers state no row)");
                continue;
            }
            Map<String, Integer> actual = new TreeMap<>();
            for (var entry : declared.getAsJsonObject().entrySet()) {
                actual.put(entry.getKey(), entry.getValue().getAsInt());
            }

            JsonObject rows = skills.has(cid) ? skills.getAsJsonObject(cid) : new JsonObject();
            Map<String, Integer> expected = new TreeMap<>();
            Map<String, Integer> exception = EXCEPTIONS.get(cid);
            for (String slot : rows.keySet()) {
                if (!E0_MAX.containsKey(slot)) {
                    continue;
                }
                String slotName = SLOT_NAME.get(slot);
                int level = exception != null && exception.containsKey(slotName)
                        ? exception.get(slotName)
                        : E0_MAX.get(slot);
                expected.put(slotName, level);
                // The declared level must be expressible by the table: "a wrong number with nothing to report" is exactly
                // what a level past the last row would be, because every reader clamps.
                int rowCount = rows.getAsJsonObject(slot).getAsJsonArray("param_list").size();
                if (level > rowCount) {
                    problems.add(cid + ": " + slotName + " = " + level + " but its table has " + rowCount + " rows");
                }
            }
            if (!expected.isEmpty() && !expected.equals(actual)) {
                problems.add(cid + ": declares " + actual + ", expected " + expected);
            }
            checked++;
        }

        Assertions.assertTrue(checked >= 90, "the character corpus must have been read (found " + checked + " files)");
        Assertions.assertTrue(problems.isEmpty(),
                "every character states which row its numbers were quoted at, and it is the slot's E0 maximum "
                        + "(1506 is the documented exception):\n  " + String.join("\n  ", problems));
    }

    /**
     * A memosprite's rows are quoted at <b>6</b> as well - both its skill and its talent - and its own file states the level,
     * because the engine addresses a memosprite by {@code (servantId, slot)} rather than by its summoner's cid.
     *
     * <p>The same distinction as the characters': the table may have more rows than an E0 memosprite can reach, and those rows
     * are what an Eidolon is for.
     */
    @Test
    public void everyMemospriteStatesLevelSixForItsRows() throws IOException {
        JsonObject skillsJson = JsonParser.parseString(Files.readString(SKILLS, StandardCharsets.UTF_8)).getAsJsonObject();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        try (var stream = Files.list(MEMOSPRITES)) {
            for (Path file : stream.filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                JsonObject spec = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonElement skills = spec.get("skills");
                if (skills == null || !skills.isJsonArray()) {
                    continue;
                }
                for (JsonElement row : skills.getAsJsonArray()) {
                    if (!row.isJsonObject()) {
                        continue;
                    }
                    JsonObject entry = row.getAsJsonObject();
                    String slot = entry.has("slot") ? entry.get("slot").getAsString() : "?";
                    int level = entry.has("level") ? entry.get("level").getAsInt() : 0;
                    if (level != 6) {
                        problems.add(file.getFileName() + " slot " + slot + " declares level " + level + ", expected 6");
                    }
                    // The table must be able to express it: every reader clamps, so a level past the last row would silently
                    // answer a different row than the file quotes.
                    String servant = spec.has("servant_id") ? spec.get("servant_id").getAsString() : null;
                    JsonElement table = servant == null ? null : skillsJson.get(servant);
                    JsonElement rows = table == null || !table.isJsonObject() ? null : table.getAsJsonObject().get(slot);
                    int rowCount = rows == null || !rows.isJsonObject() || !rows.getAsJsonObject().has("param_list")
                            ? 0
                            : rows.getAsJsonObject().getAsJsonArray("param_list").size();
                    if (rowCount > 0 && level > rowCount) {
                        problems.add(file.getFileName() + " slot " + slot + " = " + level + " but its table has "
                                + rowCount + " rows");
                    }
                    checked++;
                }
            }
        }
        Assertions.assertTrue(checked > 0, "the memosprite corpus must have been read");
        Assertions.assertTrue(problems.isEmpty(),
                "a memosprite's skill AND talent rows are quoted at the E0 maximum, 6:\n  " + String.join("\n  ", problems));
    }

    private static List<Path> jsonFiles() throws IOException {
        try (var stream = Files.list(CHARACTERS)) {
            return stream.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
    }
}
