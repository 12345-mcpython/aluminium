package com.laosun.aluminium.test.compare;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laosun.compare.BattleReplay;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The whole-battle replay on the committed fixture: <b>what it claims</b>, and what it refuses.
 *
 * <p>The plan states the <b>party</b> (from the account export) and the capture; the cast table, the enemy panels and the
 * window's prefix are derived from the payload ({@code --derive}). So these cases judge the two ends of that: the whole
 * fight is driven and every comparable base agrees, and a plan whose input is not there is refused instead of replayed.
 *
 * <p>It is the same plan {@code gateReplay} runs, so the gate and this class cannot drift apart.
 */
public class BattleReplayTest {

    private static final String PLAN = "scenarios/replay-20261111_175421_840.replay.json";

    /**
     * Every captured cast is driven, and {@code --strict} is green: the exit code is the verdict, not the printout.
     */
    @Test
    public void theCommittedPlanDrivesTheWholeFight() {
        Run run = runStrict(PLAN);
        Assertions.assertEquals(0, run.exit,
                "--strict must be green on the committed plan; output was:\n" + run.out);
        Assertions.assertTrue(run.out.contains("casts: 46 in the capture ; driven: 46 ; not drivable: 0"),
                "every captured cast is drivable; output was:\n" + run.out);
        Assertions.assertTrue(run.out.contains("bases: 46 agree, 0 differ, 0 not comparable"),
                "and every comparable base agrees; output was:\n" + run.out);
        Assertions.assertTrue(run.out.lines().noneMatch(line -> line.contains("DIFFERS")),
                "no cast may differ; output was:\n" + run.out);
    }

    /**
     * The window's prefix is <b>derived</b> and printed as such - a reader must be able to tell a declared number from one
     * the engine reproduced, and a rule-delivered row is compared on its absolute base rather than skipped.
     */
    @Test
    public void theDerivedPrefixIsReportedAndNothingIsLeftUncompared() {
        Run run = runStrict(PLAN);
        String out = run.out;
        Assertions.assertTrue(out.contains("seeded: {internal:1409/ika_healing_total="),
                "1409's counter is derived from the capture's own arithmetic and printed; output was:\n" + out);
        Assertions.assertTrue(out.contains("base-ok/rule-absolute"),
                "a rule-delivered row is compared on the absolute base it states; output was:\n" + out);
        Assertions.assertFalse(out.contains("base-n/a"),
                "and nothing is left un-compared in this fight; output was:\n" + out);
        Assertions.assertTrue(out.contains("prelude:"),
                "1415's enhanced basic needs the ultimate that installs it, and the plan states it as a prelude; output "
                        + "was:\n" + out);
    }

    /**
     * A plan whose capture is not in the tree is <b>refused</b>: a replay that quietly drove nothing would look exactly
     * like a pass.
     */
    @Test
    public void aPlanWithoutItsCaptureIsRefused() throws Exception {
        JsonObject plan = JsonParser.parseString(Files.readString(Path.of(PLAN), StandardCharsets.UTF_8))
                .getAsJsonObject();
        plan.addProperty("capture", "scenarios/does-not-exist.json");
        Path temp = Files.createTempFile("replay-missing-capture-", ".json");
        try {
            Files.writeString(temp, plan.toString(), StandardCharsets.UTF_8);
            Run run = run(temp.toString());
            Assertions.assertEquals(2, run.exit,
                    "a missing capture must exit 2 rather than report success; output was:\n" + run.out);
            Assertions.assertTrue(run.out.contains("cannot read"),
                    "and it must say what it could not read; output was:\n" + run.out);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** What one run printed, and its exit code. */
    private record Run(int exit, String out) {
    }

    /**
     * Runs the tool with {@code --derive --strict}, {@code System.out} captured the way the other diagnostics' judges do.
     */
    private static Run runStrict(String plan) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int exit;
        try (PrintStream capture = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            exit = BattleReplay.run("replay", plan, "--derive", "--strict");
        } finally {
            System.setOut(original);
        }
        return new Run(exit, buffer.toString(StandardCharsets.UTF_8));
    }

    /** The same without {@code --strict}: the exit code then only reports "could not run". */
    private static Run run(String plan) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int exit;
        try (PrintStream capture = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            exit = BattleReplay.run("replay", plan, "--derive");
        } finally {
            System.setOut(original);
        }
        return new Run(exit, buffer.toString(StandardCharsets.UTF_8));
    }
}
