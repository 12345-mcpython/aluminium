package com.laosun.aluminium.test.data;

import com.google.gson.JsonArray;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A registration may not claim that an op does not exist while the engine has it.
 *
 * <p><b>Why this guard exists.</b> Twice in one week a {@code _note} said the engine could not express a sentence because
 * «there is no op for it» - 1008's 「引擎的 35 个 op 里没有"自损生命"这个动作」 and 1205's 「{@code blocks} 的
 * {@code energy_gain} 这个词没有读者」 - while the capability had been there for months ({@code CONSUME_HP}, and
 * {@code Battle.grantSkillEnergy}'s suppression check). Both times the stale sentence was read as a decision, so a clause that
 * was one field away from shipping stayed registered. A registration that is WRONG is worse than a missing feature: it makes the
 * next reader skip a road that exists.
 *
 * <p><b>What it checks, and what it deliberately does not.</b> Only OP NAMES ({@code UPPER_SNAKE} in backticks) in a "missing"
 * position, because an op's existence is a fact with one answer. Field and selector names are left alone on purpose: the corpus
 * legitimately writes 「这个 op 没有 {@code target}」 or 「这一发没有 {@code as_attack}」 about a sentence's DATA, and a rule that
 * flagged those would be wrong far more often than right (measured: 11 hits, 0 real - the prototype is in the history).
 *
 * <p>Sentences that RECORD a correction are skipped ({@code 作废 / 此前 / 已落地 …}): keeping the history of a wrong registration
 * is the point of these notes, and this guard is about the ones that were never corrected.
 */
public class StaleRegistrationTest {

    private static final Path GAME = Path.of("src", "main", "resources", "game");
    /** Found by NAME: the op vocabulary moved once (trigger -> op, 2026-12-02) and a fixed path goes stale silently. */
    private static Path operators() throws IOException {
        try (var stream = Files.walk(Path.of("src", "main", "java"))) {
            return stream.filter(path -> path.getFileName().toString().equals("TriggerOperator.java"))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("TriggerOperator.java is not under src/main/java"));
        }
    }

    /** 「没有 `OP`」 / 「缺 `OP`」 …: the missing word must be adjacent to the token, which is what keeps this precise. */
    private static final Pattern CLAIM = Pattern.compile(
            "(?<!有)(没有|缺少|缺|未接线|未支持|不支持|无法|无)\\s*`([A-Z][A-Z0-9_]{2,40})`");

    /** 「已落地 = `rule_id`」: the other direction - a LANDED claim has to name a rule that exists. */
    private static final Pattern LANDED = Pattern.compile(
            "`([a-z][a-z0-9]*(?:_[a-z0-9]+){2,6})`");

    /** The words a claim of "this shipped" uses. */
    private static final List<String> LANDED_WORDS = List.of("已落地", "已出货", "已写出", "已实现");

    /** A sentence that records a correction is history, not a live claim. */
    private static final List<String> HISTORY_MARKERS =
            List.of("作废", "此前", "曾经", "曾写", "旧登记", "已落地", "被证伪");

    @Test
    public void noRegistrationClaimsAnExistingOpIsMissing() throws IOException {
        Set<String> ops = declaredOps();
        Assertions.assertTrue(ops.size() > 50,
                "the op list must really have been read from TriggerOperator.java (found " + ops.size() + ")");

        List<String> stale = new ArrayList<>();
        for (Path file : jsonFiles()) {
            JsonElement root;
            try {
                root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            } catch (RuntimeException notJson) {
                continue;
            }
            collect(root, file.getFileName().toString(), ops, stale);
        }

        Assertions.assertTrue(stale.isEmpty(),
                "a _note or _gaps entry says an op is missing, but the engine has it - the registration is stale, and a stale "
                        + "registration stops the next reader from writing the clause:\n  "
                        + String.join("\n  ", stale));
    }

    /**
     * The other direction: 「已落地 = `rule_id`」 must name a rule that still exists (here or in another file).
     *
     * <p><b>Why it needs a wide vocabulary.</b> The first draft flagged 24 tokens and <b>all 24 were vocabulary</b> - field and
     * scale names such as {@code owner_max_hp}, {@code once_per_battle}, {@code add_to_shield} - because the token shape is the
     * same as a rule id's. Reading every declaration site (EffectSpec, Magnitude, SkillEffectSpec, SkillData, ResourceSpec) plus
     * every string literal in {@code trigger/} brought that to <b>2 hits, both real</b>: 8003/8004 claimed
     * 「星魂 1 的叠层已落地 = {@code eidolon1_four_stacks_at_battle_start}」 while the rule is called
     * {@code eidolon4_four_stacks_at_battle_start} and is 星魂 4. A claim that names the wrong id sends the next reader hunting for
     * a rule that was never there.
     */
    @Test
    public void everyLandedClaimNamesARuleThatExists() throws IOException {
        Set<String> vocabulary = vocabulary();
        Map<String, Set<String>> idsByFile = new HashMap<>();
        Map<String, List<String>> textsByFile = new HashMap<>();
        Set<String> everyId = new LinkedHashSet<>();
        for (Path file : jsonFiles()) {
            JsonElement root;
            try {
                root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            } catch (RuntimeException notJson) {
                continue;
            }
            String name = file.getFileName().toString();
            Set<String> ids = ruleIds(root);
            idsByFile.put(name, ids);
            everyId.addAll(ids);
            List<String> texts = new ArrayList<>();
            collectTexts(root, texts);
            textsByFile.put(name, texts);
        }

        List<String> stale = new ArrayList<>();
        for (var entry : idsByFile.entrySet()) {
            for (String text : textsByFile.getOrDefault(entry.getKey(), List.of())) {
                considerLanded(text, entry.getKey(), entry.getValue(), everyId, vocabulary, stale);
            }
        }

        Assertions.assertTrue(stale.isEmpty(),
                "a registration says a clause has LANDED and names a rule id that exists nowhere - the id is stale (renamed, "
                        + "removed, or never written):\n  " + String.join("\n  ", stale));
    }

    private static void considerLanded(String text, String where, Set<String> ownIds, Set<String> everyId,
                                       Set<String> vocabulary, List<String> stale) {
        for (String sentence : text.split("[。；\\n]")) {
            if (!LANDED_WORDS.stream().anyMatch(sentence::contains)) {
                continue;
            }
            Matcher matcher = LANDED.matcher(sentence);
            while (matcher.find()) {
                String token = matcher.group(1);
                if (vocabulary.contains(token) || ownIds.contains(token) || everyId.contains(token)) {
                    continue;
                }
                stale.add(where + " | " + token + " | " + sentence.strip());
            }
        }
    }

    /**
     * Every rule id in one file: the character shape keeps them under {@code rules}, while a light cone or relic set
     * stores one rule array per rank under a numeric key ({"1"}..{"5"} / {"4"}). Both shapes have to be read, or a
     * landed claim about a cone or relic rule looks like a reference to an id that exists nowhere.
     */
    private static Set<String> ruleIds(JsonElement root) {
        Set<String> ids = new LinkedHashSet<>();
        if (!root.isJsonObject()) {
            return ids;
        }
        JsonObject object = root.getAsJsonObject();
        JsonElement rules = object.get("rules");
        if (rules != null && rules.isJsonArray()) {
            addRuleIds(rules.getAsJsonArray(), ids);
        }
        for (var entry : object.entrySet()) {
            if (entry.getKey().matches("\\d+") && entry.getValue().isJsonArray()) {
                addRuleIds(entry.getValue().getAsJsonArray(), ids);
            }
        }
        return ids;
    }

    private static void addRuleIds(JsonArray rules, Set<String> ids) {
        for (JsonElement rule : rules) {
            if (rule.isJsonObject() && rule.getAsJsonObject().has("id")) {
                ids.add(rule.getAsJsonObject().get("id").getAsString());
            }
        }
    }

    private static void collectTexts(JsonElement node, List<String> texts) {
        if (node.isJsonObject()) {
            for (var entry : node.getAsJsonObject().entrySet()) {
                if (("_note".equals(entry.getKey()) || "note".equals(entry.getKey())) && entry.getValue().isJsonPrimitive()) {
                    texts.add(entry.getValue().getAsString());
                } else if ("_gaps".equals(entry.getKey()) && entry.getValue().isJsonArray()) {
                    for (JsonElement gap : entry.getValue().getAsJsonArray()) {
                        if (gap.isJsonPrimitive()) {
                            texts.add(gap.getAsString());
                        }
                    }
                } else {
                    collectTexts(entry.getValue(), texts);
                }
            }
        } else if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) {
                collectTexts(child, texts);
            }
        }
    }

    /**
     * Every name the loader knows, from the declarations themselves rather than from a hand-kept list: the serialized fields of the
     * beans, and every lower-case string literal in {@code trigger/} (selectors, scales, condition keywords).
     */
    private static Set<String> vocabulary() throws IOException {
        Set<String> words = new LinkedHashSet<>();
        // Found by NAME, not by path: the beans moved once already (2026-12-02, beans -> model), and a harvester that reads a
        // fixed path silently shrinks the vocabulary - which turns this guard into a false alarm (measured: two hits that were
        // really vocabulary, not stale ids).
        Set<String> wanted = Set.of("EffectSpec.java", "SkillEffectSpec.java", "SkillData.java",
                "ResourceSpec.java", "Magnitude.java");
        Path main = Path.of("src", "main", "java");
        try (var stream = Files.walk(main)) {
            for (Path file : stream.filter(path -> path.toString().endsWith(".java")).toList()) {
                if (!wanted.contains(file.getFileName().toString())) {
                    continue;
                }
                List<String> body = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int i = 0; i < body.size(); i++) {
                    Matcher field = FIELD.matcher(body.get(i));
                    if (!field.find()) {
                        continue;
                    }
                    Matcher serialized = SERIALIZED.matcher(i == 0 ? "" : body.get(i - 1));
                    words.add((serialized.find() ? serialized.group(1) : field.group(1)).toLowerCase());
                }
            }
        }
        Path trigger = Path.of("src", "main", "java", "com", "laosun", "aluminium", "trigger");
        try (var stream = Files.walk(trigger)) {
            for (Path file : stream.filter(path -> path.toString().endsWith(".java")).toList()) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    Matcher literal = LITERAL.matcher(line);
                    while (literal.find()) {
                        words.add(literal.group(1));
                    }
                }
            }
        }
        return words;
    }

    /** A bean's private field, and the {@code @SerializedName} above it when there is one. */
    private static final Pattern FIELD = Pattern.compile("^\\s*private\\s+[\\w<>\\[\\], .]+\\s+([a-zA-Z_][\\w]*)\\s*;");
    private static final Pattern SERIALIZED = Pattern.compile("SerializedName\\(\"([^\"]+)\"\\)");
    private static final Pattern LITERAL = Pattern.compile("\"([a-z][a-z0-9_]{2,40})\"");

    // ==================================================================

    private static void collect(JsonElement node, String where, Set<String> ops, List<String> stale) {
        if (node.isJsonObject()) {
            JsonObject object = node.getAsJsonObject();
            for (var entry : object.entrySet()) {
                String key = entry.getKey();
                JsonElement value = entry.getValue();
                if (("_note".equals(key) || "note".equals(key)) && value.isJsonPrimitive()) {
                    consider(value.getAsString(), where, ops, stale);
                } else if ("_gaps".equals(key) && value.isJsonArray()) {
                    for (JsonElement gap : value.getAsJsonArray()) {
                        if (gap.isJsonPrimitive()) {
                            consider(gap.getAsString(), where, ops, stale);
                        }
                    }
                } else {
                    collect(value, where, ops, stale);
                }
            }
        } else if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) {
                collect(child, where, ops, stale);
            }
        }
    }

    private static void consider(String text, String where, Set<String> ops, List<String> stale) {
        // Sentence by sentence: a note that records ONE correction must not license a stale claim in its next sentence.
        for (String sentence : text.split("[。；\\n]")) {
            if (HISTORY_MARKERS.stream().anyMatch(sentence::contains)) {
                continue;
            }
            Matcher matcher = CLAIM.matcher(sentence);
            while (matcher.find()) {
                if (!ops.contains(matcher.group(2))) {
                    continue;
                }
                int from = Math.max(0, matcher.start() - 30);
                int to = Math.min(sentence.length(), matcher.start() + 60);
                stale.add(where + " | " + matcher.group(2) + " | " + sentence.substring(from, to).strip());
            }
        }
    }

    private static Set<String> declaredOps() throws IOException {
        Set<String> ops = new LinkedHashSet<>();
        Pattern entry = Pattern.compile("^\\s*([A-Z][A-Z0-9_]+)\\((true|false)\\)");
        for (String line : Files.readAllLines(operators(), StandardCharsets.UTF_8)) {
            Matcher matcher = entry.matcher(line);
            if (matcher.find()) {
                ops.add(matcher.group(1));
            }
        }
        return ops;
    }

    private static List<Path> jsonFiles() throws IOException {
        try (var stream = Files.walk(GAME)) {
            return stream.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
    }
}
