package com.laosun.aluminium.test.data;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.data.EndgameModes;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.utils.StageFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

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

    @Test
    public void entriesCarryTheirBuffTextAndRoundLimit() {
        assumeStageData();
        EndgameModes.Mode memory = EndgameModes.mode("memory");
        EndgameModes.Season lastSeason = memory.seasons().get(memory.seasons().size() - 1);
        EndgameModes.Entry entry = lastSeason.entries().get(lastSeason.entries().size() - 1);
        Assertions.assertEquals(30, entry.rounds(), "Memory of Chaos states a 30-round limit here");
        Assertions.assertEquals(45, entry.rounds(true), "its Starward variant states 45 rounds");
        Assertions.assertFalse(entry.effects().isEmpty(), "the entry names the stage effect it runs with");
        EndgameModes.EffectText buff = EndgameModes.effect(entry.effects().get(0));
        Assertions.assertEquals("记忆紊流", buff.name());
        Assertions.assertFalse(buff.desc().isBlank(), "the buff text is filled from the game's own table");
        Assertions.assertTrue(buff.desc().contains("记忆紊流"));
        Assertions.assertFalse(buff.desc().contains("#1[i]"), "the parameters are filled into the text");

        int normalStage = entry.nodes().get(0);
        int starwardStage = entry.nodes(true).get(0);
        Assertions.assertEquals(30, EndgameModes.roundsOf(normalStage));
        Assertions.assertEquals(45, EndgameModes.roundsOf(starwardStage));

        EndgameModes.Mode fiction = EndgameModes.mode("fiction");
        EndgameModes.Entry fictionLast = fiction.seasons().get(fiction.seasons().size() - 1)
                .entries().get(3);
        Assertions.assertNull(fictionLast.rounds(), "Pure Fiction's table states no round limit");
        Assertions.assertFalse(fictionLast.effects().isEmpty());
    }

    @Test
    public void aCatalogStageBattleCarriesItsRoundLimitAndLosesOnceItPasses() {
        assumeStageData();
        int stageId = 30128121;
        Battle battle = StageFactory.load(stageId, StageFactory.realTeam(), new Random(3));
        Assertions.assertEquals(30, battle.getRoundLimit(),
                "the stage factory applies the catalog's round limit");
        Assertions.assertThrows(IllegalArgumentException.class, () -> battle.setRoundLimit(0));

        battle.setRoundLimit(1);
        int guard = 0;
        while (battle.getRound() <= 1 && guard++ < 50) {
            battle.stepForward();
            battle.queue().setTopZero();
        }
        Assertions.assertTrue(battle.getRound() > 1, "the action bar advanced past round 1");
        Assertions.assertEquals(Battle.Status.LOSE, battle.checkResult(),
                "a new round after the limit is a loss");
    }
}
