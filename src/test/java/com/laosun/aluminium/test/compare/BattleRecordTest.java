package com.laosun.aluminium.test.compare;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laosun.compare.BattleRecord;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The complete record exported from a real capture: every non-stat packet is preserved and joins back to the damage
 * stream, including the seed and RNG trace when the recording provides them.
 */
public class BattleRecordTest {

    private static final String OLD = "scenarios/capture-20261111_175421_840.json";
    private static final String NEW = "scenarios/capture-20261221_190958_458.json";

    @Test
    public void bothCommittedRecordsValidateAndKeepTheirFullFlow() throws Exception {
        BattleRecord older = BattleRecord.read(Path.of(OLD));
        Assertions.assertEquals(java.util.List.of(), older.validate());
        Assertions.assertEquals(380, older.flow().size());
        Assertions.assertEquals(547, older.damages().size());
        Assertions.assertEquals(171, older.skillUses().size());
        Assertions.assertEquals(65, older.turns().size());
        Assertions.assertEquals(0, older.count("OnRngDraw"));

        BattleRecord newer = BattleRecord.read(Path.of(NEW));
        Assertions.assertEquals(java.util.List.of(), newer.validate());
        Assertions.assertEquals(6123, newer.flow().size());
        Assertions.assertEquals(660, newer.damages().size());
        Assertions.assertEquals(179, newer.skillUses().size());
        Assertions.assertEquals(60, newer.turns().size());
        Assertions.assertEquals(1, newer.count("OnBattleSeed"));
        Assertions.assertEquals(1091, newer.count("OnRngDraw"));
        Assertions.assertEquals(1052, newer.count("OnCritRoll"));
        Assertions.assertEquals(21, newer.count("OnRngDecision"));
    }

    @Test
    public void theTimelineJoinsDamageByTurnAndCastNotJustCastIndex() {
        Run run = run("battle-record", NEW, "--timeline", "--check");
        Assertions.assertEquals(0, run.exit, run.out);
        String out = run.out;
        Assertions.assertTrue(out.contains("validation: PASS"), out);
        Assertions.assertTrue(out.contains("PRE-BATTLE"), out);
        Assertions.assertTrue(out.contains("TURN 60"), out);
        Assertions.assertTrue(out.contains("damage "), out);
        Assertions.assertTrue(out.contains("END totalDamage="), out);
        Assertions.assertTrue(out.contains("skill uses 179 (14 pre-battle)"), out);
    }

    @Test
    public void anIncompleteRecordingIsRefusedInsteadOfReportedAsAFullBattle() throws Exception {
        JsonObject changed = JsonParser.parseString(Files.readString(Path.of(NEW), StandardCharsets.UTF_8))
                .getAsJsonObject();
        JsonObject manifest = changed.getAsJsonObject("source").getAsJsonObject("manifest");
        manifest.addProperty("complete", false);
        manifest.addProperty("dropped", 1);
        Path temp = Files.createTempFile("incomplete-battle-record-", ".json");
        try {
            Files.writeString(temp, changed.toString(), StandardCharsets.UTF_8);
            Run run = run("battle-record", temp.toString(), "--check");
            Assertions.assertEquals(1, run.exit, run.out);
            Assertions.assertTrue(run.out.contains("validation: FAIL"), run.out);
            Assertions.assertTrue(run.out.contains("source manifest is not complete"), run.out);
            Assertions.assertFalse(run.out.contains("validation: PASS"), run.out);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private record Run(int exit, String out) {
    }

    private static Run run(String... args) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int exit;
        try (PrintStream capture = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            exit = BattleRecord.run(args);
        } finally {
            System.setOut(original);
        }
        return new Run(exit, buffer.toString(StandardCharsets.UTF_8));
    }
}
