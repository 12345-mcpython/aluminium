package com.laosun.aluminium.test.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * No content file may quietly become mostly prose.
 *
 * <p><b>What this pins.</b> The rule files carry their reasoning beside the rules: {@code _note} on a rule,
 * {@code _gaps} on a character, a citation in {@code source}. That prose is worth keeping - it is where the "why"
 * lives - but a file that is mostly prose is a file whose rules can no longer be read at a glance, and the share only
 * ever grows: nobody notices prose being added, everybody notices it being removed. This is the ratchet that makes
 * the growth visible.
 *
 * <p><b>What counts as prose.</b> Every JSON string sitting anywhere under {@code _note}, {@code _gaps} or
 * {@code _literal_reason}, counted in UTF-8 bytes, over the file's own byte length. Two facts about that key set
 * change the number, so they are stated here rather than left to be rediscovered:
 *
 * <ul>
 *   <li>{@code _gaps} is a LIST - 97 of them, one per character file - so counting only the string values directly
 *       under the key misses the gap records entirely. Measured on 2026-12-10: that mistake undercounts the content
 *       directories by 206,867 bytes and reports 46.4% where the true share is 50.7%.</li>
 *   <li>{@code _literal_reason} matches nothing today - 0 occurrences across 381 files. It stays in the set so the
 *       definition does not silently narrow if the key comes back.</li>
 * </ul>
 *
 * <p><b>What does not count.</b> {@code source} - the citation - is not prose here, because the plan's numbers were
 * measured without it. Counting it is a different decision with a very different answer: measured, it moves the
 * content share to 63.6% and puts 91 files over the per-file limit instead of 5.
 *
 * <p><b>Three layers.</b> No file may cross 70% prose unless it is named in {@link #KNOWN}; the scan must actually
 * see the files; and the content directories as a whole must stay under 55%, because a per-file limit alone lets a
 * corpus of 69% files through untouched.
 *
 * <p><b>And one self-check.</b> The three layers above all read a number this class computes, so a measurement
 * that quietly returns zero would turn every one of them green - the file-count and byte floors catch a scan that
 * sees nothing, not a measure that measures nothing. The fourth case pins the measure itself against a literal, which
 * is why it can be strict without ever constraining the content.
 *
 * <p><b>Why the whole-corpus layer is scoped to {@code game/}.</b> {@code data/} is 18.1 MB of reference tables with
 * almost no prose in them; folding it in would drown the ratio and make the layer meaningless.
 *
 * <p><b>Why a stale {@link #KNOWN} entry does not fail.</b> That set is a list of files a human decided may stay
 * prose-heavy, so an entry whose file dropped below the limit is progress - and a guard that turns progress red is
 * the trap {@code ContentProvenanceTest} used to have. Stale entries are named in the failure message of the other
 * direction instead, so a new offender shows both facts at once.
 */
public class ProseShareRatchetTest {

    private static final Path RESOURCES = Path.of("src", "main", "resources");

    /** The content directories, as the relative path prefix every file under them starts with. */
    private static final String CONTENT = "game/";

    /**
     * The keys whose every nested string counts as prose. {@code _literal_reason} matches nothing today; see the
     * class comment.
     */
    private static final Set<String> PROSE_KEYS = Set.of("_note", "_gaps", "_literal_reason");

    /** A file above this share of prose must be named in {@link #KNOWN}. */
    private static final double FILE_LIMIT = 0.70;

    /** The content directories as a whole must stay at or under this share of prose. */
    private static final double CONTENT_LIMIT = 0.55;

    /** Measured: 381 files. Below this the scan has stopped seeing the tree. */
    private static final int FEWEST_FILES = 350;

    /** Measured: 4,874,483 bytes under {@code game/}. Below this the corpus layer is reading the wrong tree. */
    private static final long FEWEST_CONTENT_BYTES = 4_000_000L;

    /**
     * The files allowed to be more than 70% prose, with the share each one measured on 2026-12-10:
     * {@code data/skill_effects_rules.json} 90.1%, {@code game/characters/1002.json} 72.0%,
     * {@code game/light_cones/20015.json} 70.9%, {@code game/light_cones/20009.json} 70.5%,
     * {@code game/characters/1206.json} 70.4%.
     *
     * <p>None of them is a defect: the first is a 546-byte table that is almost entirely commentary, and the other
     * four are characters and cones whose rules are short enough that the reasoning beside them outweighs them.
     * The point of naming them is that a sixth file has to be argued for, not slipped in.
     */
    private static final Set<String> KNOWN = Set.of(
            "data/skill_effects_rules.json",
            "game/characters/1002.json",
            "game/characters/1206.json",
            "game/light_cones/20009.json",
            "game/light_cones/20015.json");

    @Test
    public void noFileBecomesMostlyProseUnlessItIsNamed() throws IOException {
        Set<String> over = new TreeSet<>();
        for (Row row : scan()) {
            if (row.share() > FILE_LIMIT) {
                over.add(row.path());
            }
        }
        List<String> offenders = new ArrayList<>();
        for (String path : over) {
            if (!KNOWN.contains(path)) {
                offenders.add(path);
            }
        }
        if (offenders.isEmpty()) {
            return;
        }
        List<String> stale = new ArrayList<>();
        for (String path : KNOWN) {
            if (!over.contains(path)) {
                stale.add(path);
            }
        }
        StringBuilder message = new StringBuilder("these files are more than ")
                .append(Math.round(FILE_LIMIT * 100)).append("% prose and are not named in KNOWN:\n");
        for (String path : offenders) {
            message.append("  ").append(path).append('\n');
        }
        if (!stale.isEmpty()) {
            message.append("  (also stale in KNOWN, delete: ").append(String.join(", ", stale)).append(")\n");
        }
        message.append("Either trim the prose or name the file in KNOWN with the reason it has to stay.");
        Assertions.fail(message.toString());
    }

    @Test
    public void theScanSeesEveryResourceFile() throws IOException {
        List<Row> rows = scan();
        Assertions.assertTrue(rows.size() >= FEWEST_FILES,
                "precondition: the scan must see the resource JSON files (read " + rows.size() + ")");
    }

    @Test
    public void theContentDirectoriesStayUnderFiftyFivePercentProse() throws IOException {
        long total = 0;
        long prose = 0;
        for (Row row : scan()) {
            if (row.path().startsWith(CONTENT)) {
                total += row.size();
                prose += row.prose();
            }
        }
        Assertions.assertTrue(total >= FEWEST_CONTENT_BYTES,
                "precondition: the scan must see the content files (read " + total + " bytes)");
        double share = (double) prose / total;
        Assertions.assertTrue(share <= CONTENT_LIMIT,
                "the content directories are " + Math.round(share * 1000) / 10.0 + "% prose (" + prose + " of "
                        + total + " bytes), over the " + Math.round(CONTENT_LIMIT * 100) + "% line");
    }

    @Test
    public void theMeasureCountsEveryStringUnderAProseKeyAndNothingElse() {
        String json = """
                {"_note": "ab", "rules": [{"_gaps": [{"why": "cde"}, "fg"], "amount": 1,
                 "text": "ignored"}], "source": "not counted"}
                """;
        Assertions.assertEquals(7, proseBytes(JsonParser.parseString(json)),
                "prose is every string under a prose key at any depth: _note \"ab\" (2) + _gaps[0].why \"cde\" (3)"
                        + " + _gaps[1] \"fg\" (2); \"text\" and \"source\" sit under no prose key");
    }

    /**
     * One scanned file.
     *
     * @param path  its path relative to the resources root, with {@code /} separators
     * @param size  the file's own byte length
     * @param prose how many of those bytes are prose
     */
    private record Row(String path, long size, long prose) {
        double share() {
            return size == 0 ? 0.0 : (double) prose / size;
        }
    }

    /**
     * Every JSON file under the resources root, with its size and its prose bytes.
     *
     * @return the rows, in whatever order the walk produced
     * @throws IOException when a file cannot be read
     */
    private static List<Row> scan() throws IOException {
        List<Row> rows = new ArrayList<>();
        try (Stream<Path> files = Files.walk(RESOURCES)) {
            for (Path file : files.filter(each -> each.toString().endsWith(".json")).toList()) {
                byte[] raw = Files.readAllBytes(file);
                JsonElement parsed = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8));
                String path = RESOURCES.relativize(file).toString().replace('\\', '/');
                rows.add(new Row(path, raw.length, proseBytes(parsed)));
            }
        }
        return rows;
    }

    /**
     * The prose bytes in a tree: under a prose key every string counts, everywhere else only prose keys count.
     *
     * @param element the parsed JSON to walk
     * @return how many UTF-8 bytes of prose it holds
     */
    private static long proseBytes(JsonElement element) {
        long total = 0;
        if (element.isJsonObject()) {
            for (var entry : element.getAsJsonObject().entrySet()) {
                total += PROSE_KEYS.contains(entry.getKey())
                        ? stringBytes(entry.getValue())
                        : proseBytes(entry.getValue());
            }
        } else if (element.isJsonArray()) {
            for (JsonElement each : element.getAsJsonArray()) {
                total += proseBytes(each);
            }
        }
        return total;
    }

    /**
     * Every string in a subtree, at any depth - a {@code _gaps} list holds its records' text in fields that are
     * not themselves prose keys.
     *
     * @param element the parsed JSON to walk
     * @return how many UTF-8 bytes of string it holds
     */
    private static long stringBytes(JsonElement element) {
        long total = 0;
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            total += element.getAsString().getBytes(StandardCharsets.UTF_8).length;
        } else if (element.isJsonObject()) {
            for (var entry : element.getAsJsonObject().entrySet()) {
                total += stringBytes(entry.getValue());
            }
        } else if (element.isJsonArray()) {
            for (JsonElement each : element.getAsJsonArray()) {
                total += stringBytes(each);
            }
        }
        return total;
    }
}
