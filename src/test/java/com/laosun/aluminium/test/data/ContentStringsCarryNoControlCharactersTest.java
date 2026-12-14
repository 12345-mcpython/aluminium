package com.laosun.aluminium.test.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * No string in a content file may carry a control character other than a line break.
 *
 * <p><b>What this catches.</b> The notes in the content files name engine fields the way the rest of the corpus does,
 * with a backslash in front of the field name: {@code \target}, {@code \turns}, {@code \from_category}. Nineteen
 * files state those references as the control character that a backslash-plus-letter pair decodes to - {@code \a}
 * became U+0007, {@code \b} U+0008, {@code \t} U+0009, {@code \f} U+000C and {@code \r} U+000D - so the prose
 * reads a tab followed by {@code arget} where it means {@code \target}. The same note often keeps both spellings,
 * one literal and one decoded, which is what identifies the intended text.
 *
 * <p><b>Why nothing caught it before.</b> The prose ratchet measures how much of a file is prose and never looks at
 * what the prose contains. Nothing else reads the notes either: they are documentation, so no judge can fail on
 * them, and a control character inside a JSON string is legal JSON.
 */
public class ContentStringsCarryNoControlCharactersTest {

    private static final Path RESOURCES = Path.of("src", "main", "resources");

    /** Measured: 381 JSON files under the resources root. Below this the scan has stopped seeing the directory. */
    private static final int FEWEST_FILES = 370;

    /**
     * The files that still state a decoded backslash reference, by their path under the resources root. Each one is
     * a content fix, not a shape to keep.
     */
    private static final Set<String> KNOWN = new LinkedHashSet<>(List.of(
            "game/characters/1006.json",
            "game/characters/1110.json",
            "game/characters/1210.json",
            "game/characters/1218.json",
            "game/characters/1504.json",
            "game/light_cones/21017.json",
            "game/light_cones/21030.json",
            "game/light_cones/21053.json",
            "game/light_cones/22003.json",
            "game/light_cones/23016.json",
            "game/light_cones/23025.json",
            "game/light_cones/23036.json",
            "game/light_cones/23040.json",
            "game/light_cones/23059.json",
            "game/light_cones/24002.json",
            "game/light_cones/24004.json",
            "game/relic_sets/105.json",
            "game/relic_sets/113.json",
            "game/relic_sets/117.json"));

    @Test
    public void noContentStringCarriesAControlCharacter() throws IOException {
        List<String> offenses = new ArrayList<>();
        Set<String> seenKnown = new LinkedHashSet<>();
        int files = 0;
        int hits = 0;
        try (Stream<Path> paths = Files.walk(RESOURCES)) {
            for (Path file : paths.filter(ContentStringsCarryNoControlCharactersTest::isJson).sorted().toList()) {
                files++;
                String name = relative(file);
                List<String> found = new ArrayList<>();
                collect(read(file), "", found);
                if (found.isEmpty()) {
                    continue;
                }
                hits += found.size();
                if (KNOWN.contains(name)) {
                    seenKnown.add(name);
                } else {
                    offenses.add(name + ": " + String.join(", ", found.subList(0, Math.min(3, found.size())))
                            + (found.size() > 3 ? " and " + (found.size() - 3) + " more" : ""));
                }
            }
        }
        System.out.println("[control-chars] files=" + files + " hits=" + hits + " known=" + seenKnown.size()
                + " new=" + offenses.size());
        Assertions.assertTrue(offenses.isEmpty(),
                "a content string carries a control character (a backslash reference was decoded): " + offenses);
        Assertions.assertEquals(KNOWN, seenKnown, "a KNOWN entry no longer matches an offense - delete it");
    }

    @Test
    public void theScanSeesTheFilesItNames() throws IOException {
        try (Stream<Path> paths = Files.walk(RESOURCES)) {
            long seen = paths.filter(ContentStringsCarryNoControlCharactersTest::isJson).count();
            Assertions.assertTrue(seen >= FEWEST_FILES,
                    "precondition: the scan must see the JSON files (read " + seen + ")");
        }
    }

    private static boolean isJson(Path path) {
        return path.getFileName().toString().endsWith(".json");
    }

    private static String relative(Path file) {
        return RESOURCES.relativize(file).toString().replace('\\', '/');
    }

    private static void collect(JsonElement element, String path, List<String> found) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                collect(array.get(i), path + "[" + i + "]", found);
            }
            return;
        }
        if (element.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                collect(entry.getValue(), path + "/" + entry.getKey(), found);
            }
            return;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return;
        }
        String value = element.getAsString();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 && c != '\n') {
                found.add(path + " U+" + String.format("%04X", (int) c));
            }
        }
    }

    private static JsonElement read(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader);
        }
    }
}
