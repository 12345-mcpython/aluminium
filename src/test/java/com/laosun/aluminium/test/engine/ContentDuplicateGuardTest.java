package com.laosun.aluminium.test.engine;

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
import java.util.*;
import java.util.stream.Stream;

/**
 * Within ONE content file, two rules may not be the same sentence written twice.
 *
 * <p>Note: Why: round 1 added `aura_party_damage_up` to 1415.json, whose file ALREADY had `talent_party_damage` with the same event,
 * the same (empty) conditions and the same effect; it cost rounds 2-4 to find, only because a mutation refused to move.
 *
 * <p>Note: And why it prints: round 4's version passed while that duplicate existed. A guard must show its own work -- how many files
 * and rules it saw, and a couple of the signatures it built -- so "it did not fire" can be told apart from "it saw nothing".
 */
public class ContentDuplicateGuardTest {
    private static final Path ROOT = Path.of("src", "main", "resources", "game").toAbsolutePath();
    private static final List<String> DIRS = List.of("characters", "light_cones", "relic_sets", "memosprites");
    /**
     * `op` plus every operand that names WHAT is affected -- the parts that make two effects the same effect.
     */
    private static final List<String> OPERANDS =
            List.of("attribute", "buff", "resource", "rule", "state", "scale", "target", "permanent", "turns",
                    "percent", "ratio", "value", "amount", "crit_rate", "crit_damage", "per_stack", "max_stacks",
                    // A MODIFY_RULE amendment names WHICH number it changes: two rules that amend the same rule's
                    // duration and its percent are two sentences, and a signature that ignored the field called them twins
                    // (measured: 1108's Eidolon 6 and its 圈套 trace).
                    "effect_turns", "effect_percent", "effect_percent_scale", "effect_max_stacks", "cooldown_delta",
                    // `element` names WHAT is affected as much as `buff` does: a Fire damage-over-time and an Ice one are different effects, and
                    // 1415's ocean ode writes one tick rule per element (TICK_DOT has no wildcard spelling) -- without this the guard read those 14 rules as duplicates.
                    "element",
                    // `skill` and `skill_id` are the same kind of operand for a slot-naming effect: 「拥有强化普攻**和**强化欢愉技」
                    // (1506 Silver Wolf LV.999) is two REPLACE_SKILL rules that differ ONLY in which slot they swap and which row
                    // they swap it for -- measured: without these the guard called them "one sentence written twice", while a
                    // rule that names a different slot is not the same sentence by construction.
                    "skill", "skill_id",
                    // Toughness: 「让这一发削 N 点、且无视弱点」 is a DIFFERENT sentence from the same damage without it --
                    // measured on 1214, whose Eidolon-2 follow-up is otherwise identical to the plain one.
                    "stance", "ignoreWeakness",
                    // Per-ally state scaling changes WHAT the damage counts: 1415's base zone rider and its Eidolon-2 layer
                    // share every other operand, and only these fields keep the two sentences apart.
                    "percent_per_ally_state", "ally_state_cap", "ally_state", "ally_states");

    @Test
    public void noFileStatesTheSameRuleTwice() throws IOException {
        System.out.println("[dup] root=" + ROOT + " exists=" + Files.isDirectory(ROOT));
        List<String> duplicates = new ArrayList<>();
        int files = 0;
        int rules = 0;
        List<String> samples = new ArrayList<>();
        for (String dir : DIRS) {
            Path start = ROOT.resolve(dir);
            if (!Files.isDirectory(start)) {
                System.out.println("[dup] " + dir + ": not a directory");
                continue;
            }
            try (Stream<Path> paths = Files.walk(start)) {
                for (Path path : paths.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                    if (path.getFileName().toString().startsWith("_")) {
                        continue;
                    }
                    files++;
                    List<String[]> entries = new ArrayList<>();
                    collect(JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)), "", entries);
                    Map<String, String> seen = new LinkedHashMap<>();
                    Map<String, String> ids = new LinkedHashMap<>();
                    for (String[] entry : entries) {
                        rules++;
                        JsonObject rule = JsonParser.parseString(entry[1]).getAsJsonObject();
                        String signature = entry[0] + " :: " + signatureOf(rule);
                        if (samples.size() < 3) {
                            samples.add(path.getFileName() + " " + signature);
                        }
                        String previous = seen.put(signature, String.valueOf(rule.get("id")));
                        if (previous != null) {
                            duplicates.add(path + " [" + signature + "] ids " + previous + " / " + rule.get("id"));
                        }
                        // Note: The sibling fault: the same id twice in one file is a copy-paste that survived, and it makes
                        // every later reference to that id ambiguous.
                        JsonElement id = rule.get("id");
                        if (id != null && !id.isJsonNull()) {
                            // Note: Scoped by the rank/piece key: per-rank content reuses the rule id across ranks on purpose
                            // (each rank states its own numbers), so only a repeat INSIDE one scope is the copy-paste fault.
                            String earlier = ids.put(entry[0] + "\0" + id.getAsString(), entry[0]);
                            if (earlier != null) {
                                duplicates.add(path + " reuses id \"" + id.getAsString() + "\" twice inside scope \""
                                        + entry[0] + "\"");
                            }
                        }
                    }
                }
            }
        }
        System.out.println("[dup] files=" + files + " rules=" + rules);
        for (String sample : samples) {
            System.out.println("[dup] sample: " + sample);
        }
        Assertions.assertTrue(files > 20 && rules > 100,
                "precondition: the walk must see the content (files=" + files + " rules=" + rules + ")");
        Assertions.assertTrue(duplicates.isEmpty(),
                "one sentence written twice (the round-71 mistake), " + duplicates.size() + " case(s): " + duplicates);
    }

    /**
     * Each rule of a file as {scope, json}; the scope is the rank/piece key it lives under, "" for a bare list.
     */
    private static void collect(JsonElement element, String scope, List<String[]> out) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonArray()) {
            // Note: NOT the index: appending "#0", "#1", ... made every rule's scope unique, so no duplicate could ever collide
            // and the guard passed with a byte-identical copy in the file. Position is not meaning.
            for (JsonElement child : element.getAsJsonArray()) {
                collect(child, scope, out);
            }
            return;
        }
        if (!element.isJsonObject()) {
            return;
        }
        JsonObject object = element.getAsJsonObject();
        if (object.has("on") && object.has("do")) {
            out.add(new String[]{scope, object.toString()});
            return;
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            if (!"resources".equals(entry.getKey())) {
                collect(entry.getValue(), scope + "/" + entry.getKey(), out);
            }
        }
    }

    private static String signatureOf(JsonObject rule) {
        StringBuilder out = new StringBuilder(String.valueOf(rule.get("on")));
        JsonElement when = rule.get("when");
        if (when != null && when.isJsonArray()) {
            JsonArray array = when.getAsJsonArray();
            List<String> conditions = new ArrayList<>();
            for (JsonElement condition : array) {
                // `when` holds both DSL strings and predicate objects; render the object form as its own JSON so two
                // rules that differ only in the structured half are not called identical.
                conditions.add(condition.isJsonPrimitive() ? condition.getAsString() : condition.toString());
            }
            Collections.sort(conditions);
            // An EMPTY `when` is the same statement as no `when` at all: appending "when=[]" let a copy-paste through -
            // 1504's Eidolon 1 was written twice, once with `"when": []` and once without the field, and this guard read
            // two different signatures. Measured: two vulnerability layers on the enemy and 1.48 damage where 1.24 was
            // expected.
            if (!conditions.isEmpty()) {
                out.append(" when=").append(conditions);
            }
        }
        // The structured conditions are part of the signature too: a rule's `when_predicates` is the same statement as
        // `when` in the new spelling, and a signature that ignored it would call two rules identical the moment one of
        // them was migrated - weakening the guard exactly when the data changes shape.
        JsonElement predicates = rule.get("when_predicates");
        if (predicates != null && predicates.isJsonArray()) {
            List<String> rendered = new ArrayList<>();
            for (JsonElement predicate : predicates.getAsJsonArray()) {
                rendered.add(predicate.toString());
            }
            Collections.sort(rendered);
            out.append(" predicates=").append(rendered);
        }
        JsonElement effects = rule.get("do");
        if (effects != null && effects.isJsonArray()) {
            for (JsonElement effect : effects.getAsJsonArray()) {
                JsonObject spec = effect.getAsJsonObject();
                out.append(" | ").append(spec.get("op"));
                for (String operand : OPERANDS) {
                    if (spec.has(operand)) {
                        out.append(' ').append(operand).append('=').append(spec.get(operand));
                    }
                }
            }
        }
        return out.toString();
    }
}

