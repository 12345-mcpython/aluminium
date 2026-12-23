package com.laosun.aluminium.test.data;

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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * An Eidolon rule's numbers must be the numbers its own character data states.
 *
 * <p><b>Why this guard exists.</b> Measured on 2026-10-31: three Eidolons written that day carried a number that appears
 * nowhere in the character data - 1006 rank 1 pays 7 energy per debuff (written 1), rank 6 raises damage 20% per debuff
 * (written 1%), and 1304 rank 6 gives 50% per shielded ally (written 0.5%). Each came from reading the prose instead of
 * the param column, and none failed a test: the tests had been written against the same wrong number.
 *
 * <p>The rule is narrow on purpose: a rule whose source names 星魂 may only use numbers that appear in that character's
 * own data (Eidolon params, or any skill row).
 */
public class EidolonNumbersComeFromTheDataTest {

    private static final Set<String> NUMERIC_FIELDS = Set.of(
            "percent", "amount", "turns", "times", "effect_percent", "effect_amount", "effect_turns");

    /**
     * Numbers that are known NOT to come from this character's param columns, kept visible instead of silently allowed.
     *
     * <p>Empty from 2026-10-31 until 2026-12-03: the one entry it held (1403's rank 6, the hand-computed 1.4922 / 1.3122)
     * now derives its number from the Talent row through a `value` provider.
     *
     * <p>1505's Eidolon 6 is the one reviewed case: 「每持有 100 点【好活当赏】额外增笑 2.00%」 states a STEP (100 points)
     * that no param column carries, while the two magnitudes do come from the column (param = [0.15, 1, 0.02, 120, 4]).
     * The step is what the sentence says; deriving it from the data would mean inventing a second number.
     */
    private static final Set<String> KNOWN_FROZEN_DERIVATIONS = Set.of(
            "1505 eidolon6_amp_base_and_per_hundred 100.0",
            "1505 eidolon6_amp_follows_the_banger 100.0",
            // 1306's current (enhanced) Eidolon 1 reads 15% SPEED from the Advanced ability's Skill02 branches. The
            // extracted eidolons.json still carries the superseded rank text and only param [0.4]; the corpus's
            // enhanced text and the shipped Advanced ability both state 15%, so this is the reviewed missing-param case.
            "1306 eidolon1_speed_at_battle_start 0.15",
            "1306 eidolon1_speed_on_skill 0.15",
            // 1307's current (enhanced) Eidolon 2 replaces the old kill-spread with 30 Arcana on entry. The guard's pool
            // reads eidolons.json / skills.json only; the 30 lives in enhanced_ranks.json rank 2 param [1, 30], which is
            // the data the enhanced text is written from.
            "1307 eidolon2_enters_with_thirty_arcana 30.0",
            "1307 eidolon2_newcomer_enters_with_thirty_arcana 30.0",
            // 1515's file also voices the other half of the Zoned-in-on-Zero chain: after ASTRA's Ultimate the link
            // finishes by consuming ELLEN's 【狂宴时刻】 and giving Ellen 6 咬合力 - a number from 1514's Eidolon 6
            // param [1, 2, 6, 0.2], so it is not in 1515's own pool. The counterpart rule in 1514 reads its own data.
            "1515 feast_after_astra_zero_link 6.0");
    private static final double EPS = 1e-9;

    @Test
    public void everyEidolonNumberExistsInThatCharactersData() throws Exception {
        JsonObject eidolons = read(Path.of("src/main/resources/data/eidolons.json"));
        JsonObject skills = read(Path.of("src/main/resources/data/skills.json"));
        List<String> violations = new ArrayList<>();
        int rulesSeen = 0;

        List<Path> files;
        try (var paths = Files.list(Path.of("src/main/resources/game/characters"))) {
            files = paths.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            String cid = file.getFileName().toString().replace(".json", "");
            JsonObject character;
            try {
                character = read(file);
            } catch (RuntimeException notAnObject) {
                continue;
            }
            JsonElement rules = character.get("rules");
            if (rules == null || !rules.isJsonArray()) {
                continue;
            }
            Set<Double> pool = pool(eidolons.get(cid), skills.get(cid));
            collectMemoSpriteRows(cid, skills, pool);
            for (JsonElement element : rules.getAsJsonArray()) {
                JsonObject rule = element.getAsJsonObject();
                String source = rule.has("source") && rule.get("source").isJsonPrimitive()
                        ? rule.get("source").getAsString()
                        : "";
                if (!source.contains("星魂")) {
                    continue;
                }
                rulesSeen++;
                if (!rule.has("do") || !rule.get("do").isJsonArray()) {
                    continue;
                }
                for (JsonElement effect : rule.getAsJsonArray("do")) {
                    for (double number : numbersOf(effect.getAsJsonObject())) {
                        String key = cid + " " + (rule.has("id") ? rule.get("id").getAsString() : "?") + " " + number;
                        if (!inPool(number, pool) && !KNOWN_FROZEN_DERIVATIONS.contains(key)) {
                            violations.add(cid + " " + (rule.has("id") ? rule.get("id").getAsString() : "?") + ": " + number
                                    + " is in no param column of this character");
                        }
                    }
                }
            }
        }
        System.out.println("[eidolon-numbers] rules=" + rulesSeen + " violations=" + violations.size());
        Assertions.assertTrue(rulesSeen > 50, "precondition: the scan must see the Eidolon rules");
        Assertions.assertTrue(violations.isEmpty(),
                "an Eidolon states its own numbers - read the param column, not the prose; " + violations.size()
                        + " case(s): " + String.join(" | ", violations));
    }

    private static JsonObject read(Path path) throws Exception {
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /**
     * The same rows for the character's <b>memosprite</b>, when it has one: 「忆灵天赋的速度提高效果」 states its number in
     * the 忆灵's own skill row (1402's 63.8 lives in 1140203's parameter list), not in the summoner's.
     *
     * <p>Why the pool has to include them: this guard asks "does the number come from the data"; the sentence's subject is
     * the memosprite's effect, so the memosprite's row IS that datum. Keeping the check narrow to the character's own
     * columns would force a wrong reading of the sentence rather than catch a wrong number.
     */
    private static void collectMemoSpriteRows(String cid, JsonObject skills, Set<Double> pool) throws Exception {
        Path spec = Path.of("src/main/resources/game/memosprites", cid + ".json");
        if (!Files.exists(spec) || skills == null) {
            return;
        }
        JsonElement servantId = read(spec).get("servant_id");
        if (servantId == null || !servantId.isJsonPrimitive()) {
            return;
        }
        JsonElement rows = skills.get(servantId.getAsString());
        if (rows == null || !rows.isJsonObject()) {
            return;
        }
        for (var slot : rows.getAsJsonObject().entrySet()) {
            if (!slot.getValue().isJsonObject()) {
                continue;
            }
            JsonElement list = slot.getValue().getAsJsonObject().get("param_list");
            if (list != null && list.isJsonArray()) {
                collect(list.getAsJsonArray(), pool);
            }
        }
    }

    private static Set<Double> pool(JsonElement eidolons, JsonElement skills) {
        Set<Double> pool = new LinkedHashSet<>();
        if (eidolons != null && eidolons.isJsonObject()) {
            for (var entry : eidolons.getAsJsonObject().entrySet()) {
                if (!entry.getValue().isJsonObject()) {
                    continue;
                }
                JsonElement param = entry.getValue().getAsJsonObject().get("param");
                if (param != null && param.isJsonArray()) {
                    collect(param.getAsJsonArray(), pool);
                }
            }
        }
        if (skills != null && skills.isJsonObject()) {
            for (var entry : skills.getAsJsonObject().entrySet()) {
                if (!entry.getValue().isJsonObject()) {
                    continue;
                }
                JsonElement list = entry.getValue().getAsJsonObject().get("param_list");
                if (list != null && list.isJsonArray()) {
                    collect(list.getAsJsonArray(), pool);
                }
            }
        }
        return pool;
    }

    private static void collect(JsonArray array, Set<Double> out) {
        for (JsonElement element : array) {
            if (element.isJsonArray()) {
                collect(element.getAsJsonArray(), out);
            } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
                out.add(element.getAsDouble());
            } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                for (String piece : element.getAsString().trim().split(" ")) {
                    try {
                        out.add(Double.parseDouble(piece));
                    } catch (NumberFormatException ignored) {
                        // A non-numeric cell states no number.
                    }
                }
            }
        }
    }

    private static List<Double> numbersOf(JsonObject effect) {
        List<Double> numbers = new ArrayList<>();
        for (String field : NUMERIC_FIELDS) {
            JsonElement value = effect.get(field);
            if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                numbers.add(value.getAsDouble());
            }
        }
        numbers.addAll(constsIn(effect.get("value")));
        return numbers;
    }

    private static List<Double> constsIn(JsonElement node) {
        List<Double> out = new ArrayList<>();
        if (node == null || node.isJsonNull()) {
            return out;
        }
        if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) {
                out.addAll(constsIn(child));
            }
            return out;
        }
        if (!node.isJsonObject()) {
            return out;
        }
        JsonObject object = node.getAsJsonObject();
        if (object.has("type") && "const".equals(object.get("type").getAsString())
                && object.has("value") && object.get("value").isJsonPrimitive()) {
            out.add(object.get("value").getAsDouble());
        }
        for (var entry : object.entrySet()) {
            out.addAll(constsIn(entry.getValue()));
        }
        return out;
    }

    /**
     * Whether the data states this number, allowing for the two conventions content uses on purpose:
     *
     * <ul>
     *   <li><b>sign</b> - "受到的伤害降低 20%" is written {@code percent: -0.2} while the param says {@code 0.2};</li>
     *   <li><b>plus or minus one</b> - "终结技额外增加 1 次" states {@code param + 1} (1107 rank 6: param 2, three
     *       charges), and "上限降低至 6 层" states the param itself.</li>
     * </ul>
     *
     * <p>Everything else must be a number the character's own data contains - that is what catches a prose-derived
     * magnitude (0.5% written for a param of 0.5, or 1 energy written for a param of 7).
     */
    private static boolean inPool(double number, Set<Double> pool) {
        double magnitude = Math.abs(number);
        for (double candidate : pool) {
            double stated = Math.abs(candidate);
            if (Math.abs(stated - magnitude) < EPS
                    || Math.abs(stated + 1 - magnitude) < EPS
                    || Math.abs(stated - 1 - magnitude) < EPS) {
                return true;
            }
        }
        return false;
    }
}
