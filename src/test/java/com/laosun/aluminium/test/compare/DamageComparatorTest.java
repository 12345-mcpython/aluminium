package com.laosun.aluminium.test.compare;


import com.laosun.compare.CaptureComparator;
import com.laosun.compare.DamageComparator;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The comparison tools themselves: a committed capture must reproduce, a wrong number must fail, and a misspelled zone must
 * be reported as an error rather than silently skipped.
 *
 * <p>Why the tools need a judge at all: they are what decides whether the engine reproduces the game, so a comparison that
 * quietly compared <b>nothing</b> (an empty {@code expect}, a typo in a zone name, a capture that throws) would look exactly
 * like a pass. The cases below are those ways.
 *
 * <p>The committed capture is the same file {@code gateCompare} drives, so this class and the gate cannot drift apart: the
 * gate runs the whole file, this class states the two outcomes (it reproduces / a tampered copy does not).
 */
public class DamageComparatorTest {

    /** The capture {@code gateCompare} drives, and the one these cases read. */
    private static final String CAPTURE = "scenarios/capture-20261111_175421_840.json";

    /**
     * Every hit of the committed capture reproduces, from the game's own numbers - the exit code is the verdict.
     */
    @Test
    public void theCommittedCaptureReproduces() {
        Assertions.assertEquals(0, CaptureComparator.run("compare-capture", CAPTURE),
                "every damage event of the committed capture must reproduce");
    }

    /**
     * ...and the same file with one settled number moved by a unit fails. Without this the green above would also pass if
     * the tool compared nothing at all.
     */
    @Test
    public void aTamperedCaptureFails(@TempDir Path dir) throws IOException {
        String capture = Files.readString(Path.of(CAPTURE), StandardCharsets.UTF_8);
        int at = capture.indexOf("\"damage\":");
        Assertions.assertTrue(at > 0, "the capture must state a damage per event");
        int end = capture.indexOf(',', at);
        double original = Double.parseDouble(capture.substring(at + 9, end).trim());
        String tampered = capture.substring(0, at) + "\"damage\": " + (original + 1.0) + capture.substring(end);
        Path file = dir.resolve("capture-tampered.json");
        Files.writeString(file, tampered, StandardCharsets.UTF_8);
        Assertions.assertEquals(1, CaptureComparator.run("compare-capture", file.toString()),
                "one settled number off by one must make the comparison fail");
    }

    /**
     * A scenario that states a wrong number must fail - otherwise a typo in {@code expect} reads as a pass.
     */
    @Test
    public void aWrongNumberFails(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("wrong.json");
        Files.writeString(file, scenarioWith("{\"final\": 1.0}"), StandardCharsets.UTF_8);
        Assertions.assertEquals(1, DamageComparator.run("compare", file.toString()),
                "a final that is not the engine's must be a mismatch");
    }

    /**
     * A zone the engine does not have must be an <b>error</b>, not "not compared": a misspelled zone would otherwise make
     * a scenario look complete while comparing one row fewer than the author thinks.
     */
    @Test
    public void aMisspelledZoneFails(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("typo.json");
        Files.writeString(file, scenarioWith("{\"BoostArea\": 1.224, \"FinalBoost\": 1.0}"), StandardCharsets.UTF_8);
        Assertions.assertEquals(1, DamageComparator.run("compare", file.toString()),
                "FinalBoost is not a zone; the run must report it instead of ignoring it");
    }

    /**
     * A scenario with no expectations at all is a <b>listing</b>, not a comparison - and it says so (exit 0).
     */
    @Test
    public void anEmptyExpectationListIsAListingNotAPass(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("empty.json");
        Files.writeString(file, scenarioWith("{}"), StandardCharsets.UTF_8);
        Assertions.assertEquals(0, DamageComparator.run("compare", file.toString()),
                "without expectations the tool prints the engine's numbers; that is not a failure");
    }

    /** The smallest scenario that runs: 1002's Skill at Lv10 against the fixture monster, not critting. */
    private static String scenarioWith(String expect) {
        return """
                {
                  "name": "test",
                  "attacker": { "cid": 1002, "level": 80, "eidolon": 0, "skill": "SKILL", "skillLevel": 10 },
                  "target": { "monsterId": 1002011, "level": 90 },
                  "crit": false,
                  "instance": 0,
                  "instances": 4,
                  "expect": %s
                }
                """.formatted(expect);
    }
}
