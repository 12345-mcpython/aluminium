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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * A <b>star-soul (星魂) effect</b> written inside a rule that is not a star-soul rule.
 *
 * <p><b>The class this catches.</b> 1203's Eidolon 1 boost and Eidolon 4 weaken were written into the talent <em>and</em>
 * into the technique, and 1412's Eidolon 1 defence ignore was written into the Skill. Every one of those copies carried
 * the right number, so no number-reading judge could see them; the tell is structural - an effect gated by
 * {@code min_eidolon} / {@code max_eidolon} sitting inside a rule that states no star-soul gate of its own.
 *
 * <p><b>Why not the rule's name.</b> This case used to skip any rule whose id starts with {@code eidolon}, the same
 * name-shaped filter that hid ten level raises from {@code LevelRaisesMatchTheDataTest}. 1506's own
 * {@code p1506_e3_raises_skill_levels} is a star-soul rule spelled another way, so one gated effect of hers was
 * reported as a clause hiding in a plain rule - measured, not argued.
 *
 * <p><b>Why a baseline.</b> Seven rules legitimately carry such effects: a transformation that grows with Eidolons, a
 * resource clause that only exists at rank 1, and the zone-opening rules. The baseline records them by name and by how many
 * gated effects they carry, so a NEW one fails while the reviewed ones stay documented.
 *
 * <p><b>What it reads.</b> The three content directories under the game root. The list used to name {@code lightcones}
 * and {@code relics}, neither of which has ever existed, so for as long as this guard has been written it read the
 * character directory and nothing else - and because nothing asserted that the scan saw anything, a rename narrowed it
 * silently. {@link #theScanSeesEveryDirectoryItNames()} is what makes that fail now. Pointing the scan at the two real
 * directories changes nothing today: measured, no light cone and no relic set carries a star-soul effect inside a plain
 * rule.
 */
public class EidolonClauseInNonEidolonRuleGuardTest {

    private static final Path ROOT = Path.of("src/main/resources/game");
    private static final List<String> DIRS = List.of("characters", "light_cones", "relic_sets");

    /** Measured: 97 / 172 / 64. Below these the scan has stopped seeing a directory. */
    private static final Map<String, Integer> FEWEST = Map.of(
            "characters", 90,
            "light_cones", 160,
            "relic_sets", 55);

    /** Reviewed one by one on 2026-11-01; the reason for each is in this file's ACCEPTED comment. */
    private static final Map<String, Integer> BASELINE = Map.ofEntries(
            Map.entry("1203.json :: talent_zone_opens_at_two_stacks", 1),
            Map.entry("1408.json :: ult_transformation", 2),
            // 1505's Eidolon-2 half must read the amount the PRECEDING effect credited (`amountFromPrevious`), and a separate
            // rule has no such predecessor: the trace's own conversion and its Eidolon rider are one effect list by necessity.
            Map.entry("1505.json :: kai_bu_bai_half_of_a_fallen_gift", 1),
            // The same shape one clause over: 1505's 行迹 瞰众乐 third sentence turns half of a TEAMMATE's 【好活当赏】 into
            // her own, and Eidolon 2 adds another 50% of what that conversion credited (`amountFromPrevious`) - which a
            // separate rule cannot read, because it has no preceding effect. Reviewed 2026-12-19 with the rule itself.
            Map.entry("1505.json :: trace_kanzhongle_a_smaller_number_pays_her_half", 1),
            Map.entry("1505.json :: p1505_energy_sync", 1),
            Map.entry("1506.json :: p1506_ult_enters_godmode", 2),
            Map.entry("1506.json :: p1506_leaving_godmode_clears_hidden", 2),
            // 1213's Eidolon 1 pays a SECOND stack of 【亢心】 per attack segment. It belongs to the talent's own effect
            // list: the base stack is E0's sentence and the extra one is a `min_eidolon: 1` twin on the SAME event, so a
            // separate rule would be the same rule written twice (and `ContentDuplicateGuardTest` says so).
            Map.entry("1213.json :: talent_righteous_heart", 1),
            // 1406's Eidolon 6 refund reads `amountFromPrevious`: it must sit directly after the same rule's
            // SPEND_RESOURCE recorded_value, because a separate rule has no predecessor to read. Base rule is E0's
            // ultimate true damage; the refund is its `min_eidolon: 6` effect-level rider.
            Map.entry("1406.json :: ult_spends_recorded_value_for_true_damage", 1),
            // 1415's story-spend rule is the one place that knows a true-self Minuet is about to be cast. E1 must bracket
            // that exact cast with +12/-12 temporary bounces and pay its 6 Recollection inside it; E6 must count the
            // trigger after the story counter has been spent. A separate rule would either race the spend or fire for
            // every Minuet. The two rider sets themselves live in min_eidolon-gated rules.
            Map.entry("1415.json :: true_self_ode_spends_three_story", 4));

    @Test
    public void noStarSoulClauseHidesInAPlainRule() throws IOException {
        Map<String, Integer> found = new LinkedHashMap<>();
        for (String dir : DIRS) {
            for (Path path : filesIn(dir)) {
                List<JsonObject> rules = new ArrayList<>();
                collect(JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)), rules);
                for (JsonObject rule : rules) {
                    String id = rule.has("id") ? rule.get("id").getAsString() : "";
                    // A star-soul rule is one that STATES a star-soul gate, not one whose id happens to start with
                    // "eidolon": 1506's p1506_e3 / p1506_e5 raises are star-soul rules spelled another way.
                    if (rule.has("min_eidolon") || rule.has("max_eidolon")) {
                        continue;
                    }
                    int gated = 0;
                    JsonElement effects = rule.get("do");
                    if (effects != null && effects.isJsonArray()) {
                        for (JsonElement effect : effects.getAsJsonArray()) {
                            JsonObject spec = effect.getAsJsonObject();
                            if (spec.has("min_eidolon") || spec.has("max_eidolon")) {
                                gated++;
                            }
                        }
                    }
                    if (gated > 0) {
                        found.put(path.getFileName() + " :: " + id, gated);
                    }
                }
            }
        }
        List<String> unknown = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : found.entrySet()) {
            Integer expected = BASELINE.get(entry.getKey());
            if (expected == null) {
                unknown.add(entry.getKey() + " (" + entry.getValue() + " gated effect(s))");
            } else if (!expected.equals(entry.getValue())) {
                unknown.add(entry.getKey() + " (was " + expected + ", now " + entry.getValue() + ")");
            }
        }
        System.out.println("[eidolon-clause] rules=" + found.size() + " baseline=" + BASELINE.size()
                + " new=" + unknown.size());
        Assertions.assertTrue(unknown.isEmpty(),
                "a star-soul effect sits inside a rule that is not a star-soul rule - the clause was copied into the "
                        + "wrong rule (see 1203 and 1412, fixed 2026-11-01). New or changed: " + unknown
                        + ". If the rule legitimately grows with Eidolons, add it to BASELINE with a reason.");
    }

    @Test
    public void theScanSeesEveryDirectoryItNames() throws IOException {
        for (String dir : DIRS) {
            Assertions.assertTrue(Files.isDirectory(ROOT.resolve(dir)),
                    "this guard names " + dir + " but there is no such directory under " + ROOT
                            + " - a rename would silently narrow the scan instead of failing");
            int seen = filesIn(dir).size();
            Assertions.assertTrue(seen >= FEWEST.get(dir),
                    "precondition: the scan must see the files in " + dir + " (read " + seen + ")");
        }
    }

    /**
     * The JSON files of one named directory, or an empty list when it does not exist.
     *
     * @param dir the directory name under the game root
     * @return its JSON files, without the underscore-prefixed registries, sorted
     * @throws IOException when the directory cannot be walked
     */
    private static List<Path> filesIn(String dir) throws IOException {
        Path start = ROOT.resolve(dir);
        if (!Files.isDirectory(start)) {
            return new ArrayList<>();
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(start)) {
            paths.filter(p -> p.toString().endsWith(".json"))
                    .filter(p -> !p.getFileName().toString().startsWith("_"))
                    .sorted()
                    .forEach(files::add);
        }
        return files;
    }

    private static void collect(JsonElement element, List<JsonObject> out) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(child -> collect(child, out));
            return;
        }
        if (!element.isJsonObject()) {
            return;
        }
        JsonObject object = element.getAsJsonObject();
        if (object.has("on") && object.has("do")) {
            out.add(object);
            return;
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            if (!"resources".equals(entry.getKey())) {
                collect(entry.getValue(), out);
            }
        }
    }
}