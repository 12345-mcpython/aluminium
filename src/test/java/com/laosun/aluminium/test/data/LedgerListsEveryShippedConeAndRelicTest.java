package com.laosun.aluminium.test.data;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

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
 * The ledger's light-cone and relic-set tables describe the same sets the shipped directories do.
 *
 * <p><b>Why this guard exists.</b> {@code LedgerListsEveryShippedCharacterTest} pins the CHARACTER table, and
 * {@code LedgerCountsMatchJsonTest} reads only rows whose id is four digits - so a light cone or a relic set could
 * ship with no row at all and nothing went red. Measured on 2026-12-04: the two tables hold 172 and 64 rows against
 * 173 and 65 files, and the one extra file on each side is {@code _unmodelled.json}, the empty registry of
 * deliberately-not-modelled items. So today both sides agree, and this guard is what keeps them agreeing.
 *
 * <p>The row-SET part is not the whole guard any more. A light-cone or relic file carries no {@code _status}, so its
 * ledger status word is the only place a machine can learn whether it claims to be complete; a row marked 完全实现 now
 * has to have a file without the open-clause marker {@code ⛔} (the same invariant the character table enforces through
 * {@code _status}). The remaining words and the basis column stay human conclusions.
 */
public class LedgerListsEveryShippedConeAndRelicTest {

    private static final Path LEDGER = Path.of("CONTENT-STATUS.md");
    private static final Pattern ROW = Pattern.compile("^\\|\\s*(\\d+)\\s*\\|");
    private static final Pattern HEADING = Pattern.compile("^##\\s+(.*)$");

    /** The empty registry of deliberately-not-modelled items: a file, but not a shipped cone or relic. */
    private static final String UNMODELLED = "_unmodelled";

    private static final String BLOCKER = "\u26D4";

    @Test
    public void everyLightConeFileHasALedgerRowAndEveryRowHasAFile() throws Exception {
        assertTableMatchesDirectory("\u5149\u9525", Path.of("src/main/resources/game/light_cones"), 170);
    }

    @Test
    public void everyRelicSetFileHasALedgerRowAndEveryRowHasAFile() throws Exception {
        assertTableMatchesDirectory("\u9057\u5668\u5957\u88c5", Path.of("src/main/resources/game/relic_sets"), 60);
    }

    @Test
    public void aFullyImplementedConeOrRelicCarriesNoOpenMarker() throws Exception {
        assertCompleteRowsCarryNoOpenMarker("\u5149\u9525", Path.of("src/main/resources/game/light_cones"), 150);
        assertCompleteRowsCarryNoOpenMarker("\u9057\u5668\u5957\u88c5", Path.of("src/main/resources/game/relic_sets"), 60);
    }

    private static void assertCompleteRowsCarryNoOpenMarker(String heading, Path directory, int fewest) throws Exception {
        List<String> offenders = new ArrayList<>();
        int complete = 0;
        boolean inSection = false;
        for (String line : Files.readAllLines(LEDGER, StandardCharsets.UTF_8)) {
            Matcher headingMatcher = HEADING.matcher(line);
            if (headingMatcher.find()) {
                inSection = headingMatcher.group(1).startsWith(heading);
                continue;
            }
            if (!inSection) {
                continue;
            }
            Matcher row = ROW.matcher(line);
            if (!row.find()) {
                continue;
            }
            String[] cells = line.split("\\|", -1);
            if (cells.length < 5 || !"完全实现".equals(cells[3].trim())) {
                continue;
            }
            complete++;
            String id = row.group(1);
            Path file = directory.resolve(id + ".json");
            if (Files.exists(file) && Files.readString(file, StandardCharsets.UTF_8).contains(BLOCKER)) {
                offenders.add(id);
            }
        }
        Assertions.assertTrue(complete >= fewest,
                "precondition: the guard must have read enough 完全实现 rows of the " + heading + " table (read " + complete + ")");
        Assertions.assertTrue(offenders.isEmpty(),
                "these " + heading + " rows say 完全实现 but their file still carries an open-clause marker (⛔): " + offenders);
    }

    private static void assertTableMatchesDirectory(String heading, Path directory, int fewest) throws Exception {
        Set<String> files = new LinkedHashSet<>();
        try (var stream = Files.list(directory)) {
            stream.map(p -> p.getFileName().toString())
                    .filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - ".json".length()))
                    .filter(name -> !UNMODELLED.equals(name))
                    .sorted()
                    .forEach(files::add);
        }
        Assertions.assertTrue(files.size() >= fewest,
                "precondition: the scan must see the files in " + directory + " (read " + files.size() + ")");

        Set<String> rows = new LinkedHashSet<>();
        boolean inSection = false;
        for (String line : Files.readAllLines(LEDGER, StandardCharsets.UTF_8)) {
            Matcher headingMatcher = HEADING.matcher(line);
            if (headingMatcher.find()) {
                inSection = headingMatcher.group(1).startsWith(heading);
                continue;
            }
            if (!inSection) {
                continue;
            }
            Matcher row = ROW.matcher(line);
            if (row.find()) {
                rows.add(row.group(1));
            }
        }
        Assertions.assertTrue(rows.size() >= fewest,
                "precondition: the guard must have read the rows of the " + heading + " table (read " + rows.size() + ")");

        List<String> filesWithoutRow = new ArrayList<>();
        for (String id : files) {
            if (!rows.contains(id)) {
                filesWithoutRow.add(id);
            }
        }
        List<String> rowsWithoutFile = new ArrayList<>();
        for (String id : rows) {
            if (!files.contains(id)) {
                rowsWithoutFile.add(id);
            }
        }
        Assertions.assertTrue(filesWithoutRow.isEmpty(),
                "every file in " + directory + " needs a row in CONTENT-STATUS.md; these do not: " + filesWithoutRow);
        Assertions.assertTrue(rowsWithoutFile.isEmpty(),
                "the " + heading + " table has rows with no file in " + directory + ": " + rowsWithoutFile);
    }
}