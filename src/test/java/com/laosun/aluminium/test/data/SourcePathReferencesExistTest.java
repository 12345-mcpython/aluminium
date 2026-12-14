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
 * The reader follows the pointer, finds nothing, and cannot tell a stale pointer from a typo. It also catches the
 * other half: a runtime constant that names a directory the engine loads from and that was never created.
 *
 * <p><b>What is checked.</b> Only a token that names one of this project's own directories - {@code data/},
 * {@code game/}, {@code scenarios/} or {@code src/} - is checked, and only against the three roots a real file can sit
 * under: the repository, {@code src/main/resources} and {@code src/test/resources}. A bare file name is skipped,
 * because the engine reads several of those off the classpath and a comment may name a file of the game's own data.
 * A token carrying an ellipsis is skipped as well: it stands for a family of files, not for one.
 *
 * <p><b>Two shapes are read.</b> A token that ends in {@code .json}, {@code .txt} or {@code .md} is read wherever it
 * stands, prose included. A whole string literal that is nothing but a path is read as well, and it needs no
 * extension: that is where the runtime constants live, and no comment can hide a directory the engine loads from.
 * That second shape is why a prose word such as {@code game/logic} is not an offense - it is not a quoted path.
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
    /** A whole string literal that is nothing but a path: the runtime constants, which prose cannot hide. */
    private static final Pattern LITERAL = Pattern.compile("\"([A-Za-z0-9_./-]+)\"");
    private static final List<String> OWNED_PREFIXES = List.of("data/", "game/", "scenarios/", "src/");

    /**
     * The tokens that are known and either legitimate or not yet fixed, each with its reason in the comment above it.
     */
    private static final Set<String> KNOWN = new LinkedHashSet<>(List.of(
            // Not yet fixed: the servant directory was never created. The loader cache is keyed by the owner alone,
            // so a servant lookup is answered by the memosprite directory whenever that lookup ran first - which is
            // why nothing is red today, and why the op would summon a memosprite rather than throw.
            "game/servants",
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
                String where = file.toString().replace('\\', '/') + ":" + number;
                Matcher matcher = TOKEN.matcher(line);
                while (matcher.find()) {
                    tokens += judge(matcher.group(), where, offenses, seenKnown);
                }
                Matcher literal = LITERAL.matcher(line);
                while (literal.find()) {
                    tokens += judge(literal.group(1), where, offenses, seenKnown);
                }
            }
        }
        return tokens;
    }

    /**
     * Judges one token and answers whether it counted.
     *
     * @param raw       the token as the pattern found it
     * @param where     the file and line it came from
     * @param offenses  collects a token that resolves to nothing and is not known
     * @param seenKnown collects a known token that still appears
     * @return 1 when the token was checked, 0 when it was skipped
     */
    private static int judge(String raw, String where, List<String> offenses, Set<String> seenKnown) {
        String token = raw;
        while (token.startsWith("/")) {
            token = token.substring(1);
        }
        if (!owns(token) || OWNED_PREFIXES.contains(token) || token.contains("...")) {
            return 0;
        }
        if (!exists(token)) {
            if (KNOWN.contains(token)) {
                seenKnown.add(token);
            } else {
                offenses.add(token + " <- " + where);
            }
        }
        return 1;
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
