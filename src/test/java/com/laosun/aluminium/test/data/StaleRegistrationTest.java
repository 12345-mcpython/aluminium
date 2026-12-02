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
import java.util.LinkedHashSet;
import java.util.List;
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
    private static final Path OPERATORS = Path.of("src", "main", "java", "com", "laosun", "aluminium",
            "trigger", "TriggerOperator.java");

    /** 「没有 `OP`」 / 「缺 `OP`」 …: the missing word must be adjacent to the token, which is what keeps this precise. */
    private static final Pattern CLAIM = Pattern.compile(
            "(?<!有)(没有|缺少|缺|未接线|未支持|不支持|无法|无)\\s*`([A-Z][A-Z0-9_]{2,40})`");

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
        for (String line : Files.readAllLines(OPERATORS, StandardCharsets.UTF_8)) {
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
