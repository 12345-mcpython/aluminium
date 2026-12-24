package com.laosun.aluminium.test.data;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.data.EndgameModes;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The endgame catalog: the four modes exist with every node's stage present in the stage table, and
 * Starward is a freely selectable second variant of the entries that carry one.
 */
public class EndgameModesTest {

    private static void assumeStageData() {
        Assumptions.assumeFalse(Constant.stages().isEmpty(),
                "missing stage.json (generator output), skipping the endgame stage assertions");
    }

    @Test
    public void theFourModesArePresentAndEveryNodeIsAKnownStage() {
        assumeStageData();
        List<EndgameModes.Mode> modes = EndgameModes.modes();
        Assertions.assertEquals(
                List.of("memory", "fiction", "apocalyptic", "arbitration"),
                modes.stream().map(EndgameModes.Mode::id).toList(),
                "the catalog carries the four endgame modes in order");
        Assertions.assertEquals(
                List.of("混沌回忆", "虚构叙事", "末日幻影", "异相仲裁"),
                modes.stream().map(EndgameModes.Mode::name).toList(),
                "their names are the game's own");

        for (EndgameModes.Mode mode : modes) {
            Assertions.assertFalse(mode.seasons().isEmpty(), mode.id() + " has seasons");
            for (EndgameModes.Season season : mode.seasons()) {
                Assertions.assertFalse(season.entries().isEmpty(),
                        mode.id() + " season " + season.id() + " has entries");
                for (EndgameModes.Entry entry : season.entries()) {
                    Assertions.assertFalse(entry.nodes().isEmpty(),
                            mode.id() + " entry " + entry.id() + " has nodes");
                    Assertions.assertFalse(entry.name().isBlank(),
                            mode.id() + " entry " + entry.id() + " has a name");
                    for (int stage : entry.nodes()) {
                        Assertions.assertTrue(Constant.stages().containsKey(stage),
                                mode.id() + " entry " + entry.id() + " names stage " + stage);
                        Assertions.assertTrue(EndgameModes.hasStage(stage),
                                "the catalog's own set accepts stage " + stage);
                    }
                    if (entry.starward() != null) {
                        for (int stage : entry.starward().nodes()) {
                            Assertions.assertTrue(Constant.stages().containsKey(stage),
                                    mode.id() + " entry " + entry.id() + " starward names stage " + stage);
                        }
                    }
                }
            }
        }
    }

    @Test
    public void starwardCanBeEnteredAndLeftAgainWithoutAnyClear() {
        assumeStageData();
        for (String modeId : List.of("memory", "fiction", "apocalyptic")) {
            EndgameModes.Mode mode = EndgameModes.mode(modeId);
            Assertions.assertTrue(mode.starward(), modeId + " offers Starward mode");
            EndgameModes.Entry withStarward = null;
            int seasonId = -1;
            for (EndgameModes.Season season : mode.seasons()) {
                for (EndgameModes.Entry entry : season.entries()) {
                    if (entry.hasStarward()) {
                        withStarward = entry;
                        seasonId = season.id();
                    }
                }
            }
            Assertions.assertNotNull(withStarward, modeId + " has at least one Starward entry");
            EndgameModes.Entry entry = withStarward;
            int season = seasonId;
            int normal = entry.nodes().get(0);
            int starward = entry.nodes(true).get(0);
            Assertions.assertNotEquals(normal, starward, modeId + ": Starward is a different stage");
            Assertions.assertEquals(normal,
                    EndgameModes.stageId(modeId, season, entry.id(), false, 0),
                    "leaving Starward for normal must resolve a different stage, not be refused");
            Assertions.assertEquals(starward,
                    EndgameModes.stageId(modeId, season, entry.id(), true, 0));
            Assertions.assertEquals(normal,
                    EndgameModes.stageId(modeId, season, entry.id(), false, 0),
                    "the two variants can be switched back and forth");
        }
    }

    @Test
    public void anEntryWithoutStarwardRefusesItAndArbitrationHasNone() {
        EndgameModes.Mode arbitration = EndgameModes.mode("arbitration");
        Assertions.assertFalse(arbitration.starward(), "Anomaly Arbitration has no Starward mode");
        for (EndgameModes.Season season : arbitration.seasons()) {
            for (EndgameModes.Entry entry : season.entries()) {
                Assertions.assertFalse(entry.hasStarward(),
                        "arbitration entry " + entry.id() + " must not claim a Starward variant");
            }
        }
        EndgameModes.Mode fiction = EndgameModes.mode("fiction");
        Assertions.assertTrue(fiction.starward());
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> fiction.seasons().get(0).entries().get(0).nodes(true),
                "asking an entry with no Starward variant for one is refused, not silently mapped");
    }

    @Test
    public void arbitrationIncludesTheDesperateKingStage() {
        EndgameModes.Mode arbitration = EndgameModes.mode("arbitration");
        EndgameModes.Season last = arbitration.seasons().get(arbitration.seasons().size() - 1);
        Assertions.assertTrue(last.entries().stream().anyMatch(e -> e.name().contains("绝境")),
                "the king's Desperate difficulty is selectable");
        Assertions.assertTrue(last.entries().stream().anyMatch(e -> e.name().contains("将杀王棋")),
                "the king's normal difficulty is selectable too");
        Assertions.assertEquals(5, last.entries().size(),
                "three knights, the king, and the king's Desperate stage");
    }
}
