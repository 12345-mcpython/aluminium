package com.laosun.aluminium.trigger;

import com.laosun.aluminium.op.TriggerOperator;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code TRIGGER.md} §5.1's fenced op list and {@link TriggerOperator#wiredNames()} must name the same ops - both
 * directions.
 *
 * <p><b>Why this guard exists.</b> §5.1 is the one place a rule author looks up which ops the engine can perform, and
 * it had drifted by nine names: nothing read the block, so an op could be wired, used by content, and missing from the
 * table. The sibling {@link TriggerEventTableDriftTest} and {@link TriggerVocabularyDriftTest} guard §4 and §3.5 the
 * same way; this is the third copy of a closed set, and a copy drifts for the same reason.
 *
 * <p>⚠ Both directions are asserted. The doc-only half is the dangerous one: a rule written from such a name is
 * refused at load time, i.e. the doc advertises something the engine cannot do. The code-only half is invisible to
 * the author reading the closed set, which is exactly how the nine were lost.
 *
 * <p>⚠ {@code REDUCE_TOUGHNESS} is declared but not wired, so it belongs to {@code plannedNames()}; it must not appear
 * in the block. The bidirectional check enforces that without naming it here, so this guard holds no second list.
 */
public class TriggerOpTableDriftTest {

    private static final Path TRIGGER_MD = Path.of("TRIGGER.md");

    /**
     * The heading that owns the op block. Found by text, never by line number - the file moves.
     */
    private static final String HEADING = "### 5.1";

    /**
     * The body of the fenced block that follows the §5.1 heading: everything after the opening fence line up to the
     * next fence line.
     *
     * <p>Asserts that the heading and both fences exist, so a renamed section or a lost fence fails loudly here
     * instead of letting the cases below compare two empty sets.
     */
    private static String fencedBlock() throws Exception {
        String md = Files.readString(TRIGGER_MD);
        int heading = md.indexOf(HEADING);
        Assertions.assertTrue(heading > 0,
                "TRIGGER.md no longer has a §5.1 heading; this guard cannot find the op block");

        int open = md.indexOf("\n```", heading);
        Assertions.assertTrue(open > heading,
                "§5.1 no longer opens a fenced block; this guard has nothing to compare");
        int bodyStart = md.indexOf('\n', open + 1) + 1;
        Assertions.assertTrue(bodyStart > open,
                "§5.1's opening fence is not terminated by a newline; this guard cannot read the block");

        int close = md.indexOf("\n```", bodyStart);
        Assertions.assertTrue(close > bodyStart,
                "§5.1's fenced block is never closed; this guard cannot read the block");
        return md.substring(bodyStart, close);
    }

    /**
     * The op names the block lists: whitespace-separated tokens with empty tokens dropped. The block lays four per
     * line today; this does not rely on that, so reformatting it is not a failure.
     */
    private static Set<String> documentedOps() throws Exception {
        Set<String> out = new TreeSet<>();
        for (String token : fencedBlock().trim().split("\\s+")) {
            if (!token.isEmpty()) {
                out.add(token);
            }
        }
        return out;
    }

    @Test
    public void theDocumentedOpsAreExactlyTheWiredOnes() throws Exception {
        Set<String> documented = documentedOps();
        Set<String> wired = new TreeSet<>(TriggerOperator.wiredNames());

        Set<String> onlyInCode = new TreeSet<>(wired);
        onlyInCode.removeAll(documented);
        Set<String> onlyInDoc = new TreeSet<>(documented);
        onlyInDoc.removeAll(wired);

        Assertions.assertTrue(onlyInCode.isEmpty(),
                "these ops are wired but §5.1 does not list them, so nobody reading the closed set can find them: "
                        + onlyInCode);
        Assertions.assertTrue(onlyInDoc.isEmpty(),
                "§5.1 lists these but TriggerOperator does not declare them as wired, so a rule written from the doc "
                        + "is refused at load time: " + onlyInDoc);
    }

    /**
     * The probe the case above rests on: the section is found, both fences are there, the parse is non-empty and not
     * short. Without it a renamed heading turns the comparison into "two empty sets are equal" - green, and silent.
     */
    @Test
    public void theGuardSeesTheTable() throws Exception {
        String block = fencedBlock();
        Set<String> documented = documentedOps();

        Assertions.assertFalse(documented.isEmpty(),
                "parsed no op names between the §5.1 fences; this guard would be vacuous: " + block);
        Assertions.assertTrue(documented.size() >= 40,
                "parsed only " + documented.size() + " op names from §5.1: " + documented);
        Assertions.assertEquals(TriggerOperator.wiredNames().size(), documented.size(),
                "§5.1 parses to " + documented.size() + " distinct names while " + TriggerOperator.wiredNames().size()
                        + " are wired - an op is missing from the table, or one is listed twice: " + documented);
    }

    /**
     * The heading's own count (「共 N 个」) is the number a reader trusts before scrolling - and it is the half a set
     * comparison cannot see. On 2026-10-25 §4 drifted by one while its heading still said 39; the sibling
     * {@link TriggerEventTableDriftTest#theHeadingCountIsTheEnumSize()} closes that half for §4, and this is the same
     * layer for §5.1.
     *
     * <p>⚠ Matched on the heading line <b>only</b>, from the §5.1 heading to that line's end: §5.1's prose after the
     * fenced block mentions counts of its own, and scanning the whole section could read one of those instead.
     */
    @Test
    public void theHeadingCountIsTheOpCount() throws Exception {
        String md = Files.readString(TRIGGER_MD);
        int heading = md.indexOf(HEADING);
        Assertions.assertTrue(heading > 0,
                "TRIGGER.md no longer has a §5.1 heading; this guard cannot read its count");

        int lineEnd = md.indexOf('\n', heading);
        String headingLine = lineEnd > heading ? md.substring(heading, lineEnd) : md.substring(heading);

        Matcher count = Pattern.compile("共\\s*(\\d+)\\s*个").matcher(headingLine);
        Assertions.assertTrue(count.find(),
                "§5.1's heading no longer states 「共 N 个」; this guard cannot read it: " + headingLine);
        Assertions.assertEquals(TriggerOperator.wiredNames().size(), Integer.parseInt(count.group(1)),
                "§5.1's heading count must be the number of wired TriggerOperator names");
    }
}
