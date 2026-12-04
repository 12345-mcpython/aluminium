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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Every judge a content file CITES must be findable: either the class/method exists, or the citation is a historical
 * name that some test still names, or - for a rule's own note - some test names that RULE.
 *
 * <p>Why the third form matters: many notes cite test classes that were merged into per-character suites long ago
 * ({@code DanHengSegmentsTest} and friends). The citation is then a dead name, but the claim behind it ("this rule has a
 * judge") is still checkable - the rule id itself appears in a test. A rule whose judge is nowhere to be found, on the
 * other hand, is a claim nobody can verify, and that is what this guard refuses.
 */
public class CitedJudgesExistTest {

    /** How many citations are stale today (the content keeps the historical names); may only go down. */
    private static final int BASELINE = 72;

    private static final Pattern CITED =
            Pattern.compile("\\b([A-Z][A-Za-z0-9]*Test)(?:[.#]([a-zA-Z_][A-Za-z0-9_]*))?");

    @Test
    public void everyCitedJudgeExists() {
        Map<String, String> sources = testSources();
        Map<String, List<String>> mentionsOf = new HashMap<>();
        sources.forEach((name, text) -> mentionsOf.put(name, List.of(text)));
        List<String> problems = new ArrayList<>();
        for (Path file : characterFiles()) {
            int cid = Integer.parseInt(file.getFileName().toString().replace(".json", ""));
            JsonObject root;
            try {
                root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception unreadable) {
                problems.add(cid + ": unreadable " + unreadable.getMessage());
                continue;
            }
            check(cid, null, root.get("_note"), sources, problems, "the file note");
            check(cid, null, root.get("_gaps"), sources, problems, "_gaps");
            JsonArray rules = root.has("rules") ? root.getAsJsonArray("rules") : new JsonArray();
            for (JsonElement element : rules) {
                JsonObject rule = element.getAsJsonObject();
                String id = rule.has("id") ? rule.get("id").getAsString() : "?";
                check(cid, id, rule.get("source"), sources, problems, "rule " + id + " source");
                check(cid, id, rule.get("_note"), sources, problems, "rule " + id + " note");
            }
        }
        System.out.println("[cited-judges] unverifiable=" + problems.size() + " baseline=" + BASELINE);
        for (String problem : problems) {
            System.out.println("[cited-judges] " + problem);
        }
        Assertions.assertTrue(problems.size() <= BASELINE,
                "content cites judges that cannot be verified (" + problems.size() + ", baseline " + BASELINE
                        + "):\n  " + String.join("\n  ", problems));
    }

    private static void check(int cid, String ruleId, JsonElement field, Map<String, String> sources,
                              List<String> problems, String where) {
        for (String text : texts(field)) {
            Matcher matcher = CITED.matcher(text);
            while (matcher.find()) {
                String className = matcher.group(1);
                String method = matcher.group(2);
                String source = sources.get(className);
                if (source != null) {
                    if (method != null && !source.contains("void " + method + "(")) {
                        problems.add(cid + " (" + where + ") cites " + className + "." + method + " (no such method)");
                    }
                    continue;
                }
                // A historical name: acceptable when a test still names it, or - for a rule note - when a test names
                // the RULE, which is the fact the citation is really about.
                boolean namedSomewhere = sources.values().stream().anyMatch(body -> body.contains(className));
                boolean ruleIsJudged = ruleId != null
                        && sources.values().stream().anyMatch(body -> body.contains(ruleId));
                if (!namedSomewhere && !ruleIsJudged) {
                    problems.add(cid + " (" + where + ") cites " + className
                            + ", which no test class names, and no test names the rule either");
                }
            }
        }
    }

    private static List<String> texts(JsonElement field) {
        List<String> texts = new ArrayList<>();
        if (field == null || field.isJsonNull()) {
            return texts;
        }
        if (field.isJsonArray()) {
            for (JsonElement element : field.getAsJsonArray()) {
                if (element.isJsonPrimitive()) {
                    texts.add(element.getAsString());
                }
            }
        } else if (field.isJsonPrimitive()) {
            texts.add(field.getAsString());
        }
        return texts;
    }

    private static Map<String, String> testSources() {
        Map<String, String> out = new HashMap<>();
        try (Stream<Path> files = Files.walk(Path.of("src", "test", "java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                out.put(file.getFileName().toString().replace(".java", ""), Files.readString(file, StandardCharsets.UTF_8));
            }
        } catch (Exception unreadable) {
            throw new AssertionError("cannot walk the test sources", unreadable);
        }
        return out;
    }

    private static List<Path> characterFiles() {
        try (Stream<Path> files = Files.list(Path.of("src", "main", "resources", "game", "characters"))) {
            return files.filter(path -> path.toString().endsWith(".json")).toList();
        } catch (Exception unreadable) {
            throw new AssertionError("cannot list the character files", unreadable);
        }
    }
}
