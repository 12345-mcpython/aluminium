package com.laosun.aluminium.test.data;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A path a source file names has to exist.
 *
 * <p><b>What this catches.</b> A javadoc, a comment or an error message that tells the reader to open a file which is
 * not there: the hand-written resource table is named under the wrong directory, the registry an error message points
 * at lives somewhere else, a replay or a scenario a commit dropped is still cited as the evidence for a measurement.
 * The reader follows the pointer, finds nothing, and cannot tell a stale pointer from a typo.
 *
 * <p><b>What is checked.</b> Only a token that names one of this project's own directories - {@code data/},
 * {@code game/}, {@code scenarios/} or {@code src/} - is checked, and only against the three roots a real file can sit
 * under: the repository, {@code src/main/resources} and {@code src/test/resources}. A bare file name is skipped,
 * because the engine reads several of those off the classpath and a comment may name a file of the game's own data.
 * A token carrying an ellipsis is skipped as well: it stands for a family of files, not for one.
 */
public class SourcePathReferencesExistTest {

    private static final Path REPO = Path.of("");
    private static final Path MAIN_RESOURCES = Path.of("src", "main", "resources");
    private static final Path TEST_RESOURCES = Path.of("src", "test", "resources");

    private static final List<String> TREES =
            List.of("src/main/java", "src/test/java", "src/demo", "src/tools");

    /** Measured: 320 / 990 / 1 / 11 files. Below a floor the scan has stopped seeing that tree. */
    private static final Map<String, Integer> FEWEST_FILES = new LinkedHashMap<>();

    static {
        FEWEST_FILES.put("src/main/java", 300);
        FEWEST_FILES.put("src/test/java", 950);
        FEWEST_FILES.put("src/demo", 1);
        FEWEST_FILES.put("src/tools", 10);
    }

    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_./-]+\\.(?:json|txt|md)");
    private static final List<String> OWNED_PREFIXES = List.of("data/", "game/", "scenarios/", "src/");

    /**
     * The tokens that are known and either legitimate or not yet fixed, each with its reason in the comment above it.
     */
    private static final Set<String> KNOWN = new LinkedHashSet<>(List.of(
            // The hand-written battle counter table sits under game/, which the class's own load() javadoc states;
            // two files still spell it under data/.
            "data/battle_resources.json",
            // The error for an undeclared named predicate names game/, but the registry is read from data/.
            "game/predicates.json",
            // Two files cite the replay that was dropped with the captured set; the trimmed capture of the same
            // fight is still under src/test/resources/captures.
            "scenarios/veritas-085418.replay.json",
            // The comparator's usage example names a scenario the same commit dropped.
            "scenarios/1002-skill.json",
            // Deliberate: the replay guard proves that a plan whose capture is missing is refused, so it names one.
            "scenarios/does-not-exist.json"));

    @Test
    public void everyPathASourceNamesExists() throws IOException {
        List<String> offenses = new ArrayList<>();
        Set<String> seenKnown = new LinkedHashSet<>();
        int files = 0;
        int tokens = 0;
        for (String tree : TREES) {
            try (Stream<Path> paths = Files.walk(Path.of(tree))) {
                for (Path file : paths.filter(SourcePathReferencesExistTest::isJava).sorted().toList()) {
                    files++;
                    tokens += scan(file, offenses, seenKnown);
                }
            }
        }
        System.out.println("[source-paths] files=" + files + " tokens=" + tokens + " known=" + seenKnown.size()
                + " new=" + offenses.size());
        Assertions.assertTrue(offenses.isEmpty(),
                "a source file names a path that does not exist: " + offenses);
        Assertions.assertEquals(KNOWN, seenKnown, "a KNOWN entry no longer matches an offense - delete it");
    }

    @Test
    public void theScanSeesEveryTreeItNames() throws IOException {
        for (String tree : TREES) {
            Integer floor = FEWEST_FILES.get(tree);
            Assertions.assertNotNull(floor,
                    "every tree in TREES needs a measured floor in FEWEST_FILES: " + tree);
            long seen;
            try (Stream<Path> paths = Files.walk(Path.of(tree))) {
                seen = paths.filter(SourcePathReferencesExistTest::isJava).count();
            }
            Assertions.assertTrue(seen >= floor,
                    "precondition: the scan must see the java files of " + tree + " (read " + seen + ")");
        }
    }

    private static boolean isJava(Path path) {
        return path.getFileName().toString().endsWith(".java");
    }

    private static int scan(Path file, List<String> offenses, Set<String> seenKnown) throws IOException {
        int tokens = 0;
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            int number = 0;
            while ((line = reader.readLine()) != null) {
                number++;
                Matcher matcher = TOKEN.matcher(line);
                while (matcher.find()) {
                    String token = matcher.group();
                    while (token.startsWith("/")) {
                        token = token.substring(1);
                    }
                    if (!owns(token) || token.contains("...")) {
                        continue;
                    }
                    tokens++;
                    if (exists(token)) {
                        continue;
                    }
                    if (KNOWN.contains(token)) {
                        seenKnown.add(token);
                    } else {
                        offenses.add(token + " <- " + file.toString().replace('\\', '/') + ":" + number);
                    }
                }
            }
        }
        return tokens;
    }

    private static boolean owns(String token) {
        for (String prefix : OWNED_PREFIXES) {
            if (token.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean exists(String token) {
        return Files.exists(REPO.resolve(token))
                || Files.exists(MAIN_RESOURCES.resolve(token))
                || Files.exists(TEST_RESOURCES.resolve(token));
    }
}
