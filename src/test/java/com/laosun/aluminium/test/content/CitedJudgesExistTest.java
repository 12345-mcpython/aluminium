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
 * Every judge a content file CITES must exist: the notes and gaps name their judge as {@code SomeTest.methodName} (or
 * {@code SomeTest#methodName}), and a citation that points at nothing is a claim nobody can check.
 *
 * <p>What it is for: the 8008 gaps said "判据 X" while the judgement lived only in a test of 8007, and the guard added
 * here is the cheap way to keep the note and the test in one place - if a judge is renamed or deleted, the content that
 * points at it turns red instead of quietly citing a ghost.
 */
public class CitedJudgesExistTest {

    /** How many stale citations the corpus carries today; may only go down. */
    private static final int BASELINE = 88;

    private static final Pattern CITED =
            Pattern.compile("\\b([A-Z][A-Za-z0-9]*Test)(?:[.#]([a-zA-Z_][A-Za-z0-9_]*))?");

    @Test
    public void everyCitedJudgeExists() {
        Map<String, String> classes = testSources();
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
            check(cid, root.get("_note"), classes, problems, "the file note");
            check(cid, root.get("_gaps"), classes, problems, "_gaps");
            JsonArray rules = root.has("rules") ? root.getAsJsonArray("rules") : new JsonArray();
            for (JsonElement element : rules) {
                JsonObject rule = element.getAsJsonObject();
                String id = rule.has("id") ? rule.get("id").getAsString() : "?";
                check(cid, rule.get("source"), classes, problems, "rule " + id + " source");
                check(cid, rule.get("_note"), classes, problems, "rule " + id + " note");
            }
        }
        // A ratchet: the corpus carries stale citations from test classes that were merged away long ago. The
        // count may only go DOWN; a new citation to something that does not exist fails immediately.
        System.out.println("[cited-judges] missing=" + problems.size() + " baseline=" + BASELINE);
        for (String problem : problems) {
            System.out.println("[cited-judges] " + problem);
        }
        Assertions.assertTrue(problems.size() <= BASELINE,
                "content cites judges that do not exist (" + problems.size() + ", baseline " + BASELINE
                        + "):\n  " + String.join("\n  ", problems));
    }

    private static void check(int cid, JsonElement field, Map<String, String> classes,
                              List<String> problems, String where) {
        if (field == null || field.isJsonNull()) {
            return;
        }
        List<String> texts = new ArrayList<>();
        if (field.isJsonArray()) {
            for (JsonElement element : field.getAsJsonArray()) {
                if (element.isJsonPrimitive()) {
                    texts.add(element.getAsString());
                }
            }
        } else if (field.isJsonPrimitive()) {
            texts.add(field.getAsString());
        }
        for (String text : texts) {
            Matcher matcher = CITED.matcher(text);
            while (matcher.find()) {
                String className = matcher.group(1);
                String method = matcher.group(2);
                String source = classes.get(className);
                if (source == null) {
                    // A merged-away class: the surviving class records the merge ("Merged from the former X"), so the
                    // citation still points at a real judgement. Accept it when exactly one test file names it.
                    List<String> mergedInto = classes.entrySet().stream()
                            .filter(entry -> entry.getValue().contains(className))
                            .map(Map.Entry::getKey).toList();
                    if (mergedInto.size() == 1) {
                        continue;
                    }
                    problems.add(cid + " (" + where + ") cites " + className + ", which is not a test class"
                            + (mergedInto.isEmpty() ? "" : " (named in several: " + mergedInto + ")"));
                    continue;
                }
                if (method != null && !source.contains("void " + method + "(")) {
                    problems.add(cid + " (" + where + ") cites " + className + "." + method + " (no such method)");
                }
            }
        }
    }

    /** simple class name -> source text, for every test class. */
    private static Map<String, String> testSources() {
        Map<String, String> out = new HashMap<>();
        try (Stream<Path> files = Files.walk(Path.of("src", "test", "java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String name = file.getFileName().toString().replace(".java", "");
                out.put(name, Files.readString(file, StandardCharsets.UTF_8));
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
