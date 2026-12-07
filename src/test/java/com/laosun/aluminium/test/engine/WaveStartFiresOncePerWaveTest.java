package com.laosun.aluminium.test.engine;


import com.laosun.aluminium.battle.WaveManager;
import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.StageBean;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * One wave is one {@code WAVE_START}: the opening wave of a stage must not be announced twice.
 *
 * <p><b>Why this is worth a judge.</b> {@code Battle.startBattle()} ends by firing {@code WAVE_START}, because a
 * hand-built battle (no {@link WaveManager}) has an opening field that no later call will ever announce. But
 * {@code WaveManager.nextWave()} announces every wave it enters, the opening one included, so a stage battle
 * got two: one from {@code startBattle()} and one from the {@code nextWave()} that actually spawned wave 1.
 * Every "at the start of each wave" rule then fired twice for the first wave (measured on the shipped data:
 * cone 23054's flat energy, cone 23011's heal, 1309's energy).
 *
 * <p><b>How the count is taken.</b> A rule on one ally's table adds a flat amount of energy per firing, and the
 * energy delta is the number of firings. That reads the real wiring (the shipped tables are not involved), and
 * it cannot be satisfied by a rule that fires and does nothing.
 */
public class WaveStartFiresOncePerWaveTest {

    private static final int OWNER = 1001;
    private static final int LEVEL = 80;
    /** A single-wave stage, so entering its only wave is the whole story. */
    private static final int SINGLE_WAVE_STAGE = 103201;
    /** A multi-wave stage, so a later wave can be counted on its own. */
    private static final int MULTI_WAVE_STAGE = 310030;
    /** What one firing adds; small enough that no energy cap is ever reached. */
    private static final double PER_FIRING = 5.0;

    /**
     * The production shape ({@code StageFactory.load}): a wave manager, then {@code startBattle()}, then the
     * {@code nextWave()} that enters wave 1. That opening wave is announced exactly once.
     */
    @Test
    public void theOpeningWaveOfAStageIsAnnouncedOnce() {
        Fixture f = new Fixture(SINGLE_WAVE_STAGE);
        double before = f.owner.getCurrentEnergy();

        f.battle.startBattle();
        Assertions.assertTrue(f.battle.getWaveManager().nextWave(), "the stage has a wave 1 to enter");
        f.battle.processRequests();

        Assertions.assertEquals(PER_FIRING, f.owner.getCurrentEnergy() - before, 1e-9,
                "wave 1 is one wave: startBattle() must not announce a wave the wave manager is about to enter");
    }

    /**
     * A later wave is unchanged: it is still announced exactly once, by {@code nextWave()} alone.
     */
    @Test
    public void aLaterWaveIsAnnouncedOnce() {
        Fixture f = new Fixture(MULTI_WAVE_STAGE);
        f.battle.startBattle();
        Assertions.assertTrue(f.battle.getWaveManager().nextWave(), "wave 1 is entered");
        f.battle.processRequests();
        Assumptions.assumeTrue(f.battle.getWaveManager().hasNextWave(), "the stage has a second wave");

        double before = f.owner.getCurrentEnergy();
        Assertions.assertTrue(f.battle.getWaveManager().nextWave(), "wave 2 is entered");
        f.battle.processRequests();

        Assertions.assertEquals(PER_FIRING, f.owner.getCurrentEnergy() - before, 1e-9,
                "wave 2 is announced once, by the nextWave() that entered it");
    }

    /**
     * The reason the line in {@code startBattle()} exists at all: a battle with no wave manager has an opening
     * field that nothing else will ever announce, so it must still hear one {@code WAVE_START}.
     */
    @Test
    public void aBattleWithoutAWaveManagerStillAnnouncesItsOpeningWave() {
        Character owner = owner();
        Battle battle = new Battle(List.of(owner), List.of(BattleFixture.monster()), BattleFixture.seeded());
        Assertions.assertNull(battle.getWaveManager(), "precondition: a hand-built battle has no wave manager");
        double before = owner.getCurrentEnergy();

        battle.startBattle();

        Assertions.assertEquals(PER_FIRING, owner.getCurrentEnergy() - before, 1e-9,
                "with no wave manager the opening field is wave 1, and startBattle() announces it");
    }

    /**
     * The other half of the guard: a wave manager that has no wave left to enter announces nothing, so the opening
     * announcement is still {@code startBattle()}'s. Without this case the condition could be narrowed to
     * "no wave manager at all" and the suite would stay green.
     */
    @Test
    public void aWaveManagerWithNoWaveToEnterLeavesTheAnnouncementToStartBattle() {
        Character owner = owner();
        Battle battle = new Battle(List.of(owner), new ArrayList<>(), BattleFixture.seeded());
        new WaveManager(battle, new StageBean("Mainline", 1, 29, List.of()));
        Assertions.assertFalse(battle.getWaveManager().hasPendingWaves(),
                "precondition: this stage has no wave to enter");
        double before = owner.getCurrentEnergy();

        battle.startBattle();

        Assertions.assertEquals(PER_FIRING, owner.getCurrentEnergy() - before, 1e-9,
                "nothing else will announce a wave, so startBattle() must");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private static final class Fixture {
        private final Character owner = owner();
        private final Battle battle;

        private Fixture(int stageId) {
            StageBean stage = Constant.stages().get(stageId);
            Assumptions.assumeFalse(Constant.stages().isEmpty(),
                    "missing stage.json (generator output), skipping the stage-related assertions");
            Assertions.assertNotNull(stage, "stage.json should contain " + stageId);
            battle = new Battle(List.of(owner), new ArrayList<>(), BattleFixture.seeded());
            new WaveManager(battle, stage);
        }
    }

    private static Character owner() {
        Character owner = CharacterFactory.create(OWNER, LEVEL);
        owner.setTriggerTable(new TriggerTable(OWNER, List.of(waveStartCounter())));
        return owner;
    }

    /**
     * One rule: every {@code WAVE_START} that reaches this owner's table adds a flat, uncapped amount of energy.
     */
    private static TriggerSpec waveStartCounter() {
        EffectSpec effect = TriggerSpecs.gainEnergy(PER_FIRING);
        return TriggerSpecs.rule(TriggerEvent.WAVE_START.value(), null, effect);
    }
}
