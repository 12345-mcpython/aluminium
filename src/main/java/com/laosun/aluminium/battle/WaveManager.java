package com.laosun.aluminium.battle;

import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.data.EliteGroups;
import com.laosun.aluminium.data.GluttonyRules;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EliteGroup;
import com.laosun.aluminium.model.StageBean;
import com.laosun.aluminium.trigger.TriggerPayload;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

/**
 * Stage wave management: spawns monsters in order, one entry of
 * {@link StageBean#monster()} (= one wave) at a time.
 *
 * <pre>{@code
 * WaveManager waves = new WaveManager(battle, Constant.stages().get(103201));
 * battle.startBattle();          // the enemy team is empty here, but because there are
 *                                // "waves still to spawn" it is not judged a win
 * waves.nextWave();              // enter wave 1
 * // …fight…
 * if (battle.isOver() && waves.hasNextWave()) {
 *     waves.nextWave();          // enter the next wave, the battle continues
 * }
 * }</pre>
 *
 * <p><b>How victory/defeat relates to waves</b> (the battle-status/wave seam, the easiest place to
 * trip over): {@code Battle.checkResult()} treats "one side is wiped out" as the battle
 * ending, whereas in wave mode "the enemy team is empty" only means this wave has not
 * spawned yet. So {@link Battle} asks this class
 * ({@link #hasPendingWaves()}): as long as waves remain, no victory is declared.
 *
 * <p>Note: The data has no "between-wave cleanup" config item. So this class likewise does
 * not presume to clear buffs / reset the action bar - on a wave change it does only one
 * thing: spawn the monsters. If between-wave config ever appears, the extension point is
 * inside {@link #nextWave()}.
 */
public class WaveManager {
    private final Battle battle;
    private final StageBean stage;
    private final GameData data;
    /** This stage's 贪饕侵蚀 binding, or {@code null} when the stage has none. */
    private final GluttonyRules.Stage invasion;
    /**
     * Which wave has been entered already (starting from 0). {@code -1} = not even one wave
     * has been entered.
     */
    @Getter
    private int waveIndex = -1;

    /**
     * Whether a wave has been prepared but not yet entered. A prepared wave's monsters exist as objects (so a
     * caller can name one as the target of an entrance declared before the battle starts), but they are not on
     * the field and have fired no event yet.
     */
    private boolean preparedWave;

    /** The monsters of the prepared wave, in spawn order; empty when nothing is prepared. */
    private final List<Enemy> preparedEnemies = new ArrayList<>();

    /**
     * @param battle the target battle (it registers itself with
     *               {@link Battle#setWaveManager}, so the victory judgement can query it)
     * @param stage  the stage data
     */
    public WaveManager(Battle battle, StageBean stage) {
        this(battle, stage, GameData.DEFAULT);
    }

    /**
     * @param battle the target battle (it registers itself with {@link Battle#setWaveManager})
     * @param stage  the stage data
     * @param data   the data pack the spawned monsters are read from
     */
    public WaveManager(Battle battle, StageBean stage, GameData data) {
        this(battle, stage, data, null);
    }

    /**
     * @param battle   the target battle
     * @param stage    the stage data
     * @param data     the data pack the spawned monsters are read from
     * @param invasion the stage's 贪饕 invasion, or {@code null} for an ordinary stage
     */
    public WaveManager(Battle battle, StageBean stage, GameData data, GluttonyRules.Stage invasion) {
        if (battle == null) {
            throw new IllegalArgumentException("battle must not be null");
        }
        if (stage == null) {
            throw new IllegalArgumentException("stage must not be null");
        }
        this.battle = battle;
        this.stage = stage;
        this.data = java.util.Objects.requireNonNull(data, "data");
        this.invasion = invasion;
        battle.setWaveManager(this);
    }

    /**
     * Enter the next wave: create this wave's monsters, add them to {@code battle.enemies},
     * and queue them for entry.
     *
     * <p>Entry goes through {@link Battle#addCombatant} ({@code processAddRequests} of
     * {@code processRequests()} pushes it into the action bar), so the monsters start running
     * from the current action value and do not go back to 0 to restart a round - which is
     * exactly how waves should behave.
     *
     * @return {@code true} = a wave was entered; {@code false} if there is no next wave
     */
    public boolean nextWave() {
        if (preparedWave) {
            return enterPreparedWave();
        }
        return prepareNextWave() && enterPreparedWave();
    }

    /**
     * Creates the monsters of the next wave without putting them on the field yet.
     *
     * <p>This exists for a battle whose entrance must be declared before {@code Battle.startBattle()}: a map
     * basic attack names one of the wave's monsters as its target, and that has to be the same object that
     * later enters. {@link #preparedEnemies()} hands those objects out; {@link #enterPreparedWave()} then
     * puts them in and announces the wave, in the same order {@link #nextWave()} always did.
     *
     * @return {@code true} when a wave was prepared; {@code false} when there is no next wave
     * @throws IllegalStateException when a wave is already prepared
     */
    public boolean prepareNextWave() {
        if (preparedWave) {
            throw new IllegalStateException("a wave is already prepared; enter it before preparing another");
        }
        if (!hasNextWave()) {
            return false;
        }
        waveIndex++;
        // Before the spawn, not at `beginWave()`: that runs AFTER it and would erase the wave that just arrived.
        battle.forgetWaveMonsters();
        preparedEnemies.clear();
        Integer eliteId = stage.eliteGroupId(waveIndex);
        EliteGroup elite = eliteId == null ? EliteGroups.NONE : EliteGroups.of(eliteId);
        for (int monsterId : stage.monsterIds(waveIndex)) {
            Enemy enemy = EnemyFactory.create(data, monsterId, stage.level(), stage.hardLevelGroup(), elite);
            if (invasion != null && invasion.taints(monsterId) && !enemy.hasGluttony()) {
                enemy.installGluttony(GluttonyRules.params(invasion.level()), 0);
            }
            preparedEnemies.add(enemy);
            // Visible to opening rules that pick an enemy, but not queued and not announced until it enters.
            battle.parkWaveEnemy(enemy);
        }
        preparedWave = true;
        return true;
    }

    /**
     * The monsters of a prepared wave, before they enter the field.
     *
     * @return a copy of the prepared monsters; empty when nothing is prepared
     */
    public List<Enemy> preparedEnemies() {
        return List.copyOf(preparedEnemies);
    }

    /**
     * Enters the prepared wave: puts its monsters on the field and in the action bar, begins the wave, fires
     * {@code WAVE_START} and judges the battle again.
     *
     * @return {@code true} when a prepared wave was entered; {@code false} when nothing was prepared
     */
    public boolean enterPreparedWave() {
        if (!preparedWave) {
            return false;
        }
        List<Enemy> entering = List.copyOf(preparedEnemies);
        preparedEnemies.clear();
        preparedWave = false;
        // The wave is on the field: tell the tables (cones 23011 / 23064 grant per-wave effects). Fired with no actor
        // and no subject, exactly like BATTLE_START -- a wave is a fact about the battle, not about one unit. Before
        // checkResult on purpose: the wave's own rules must see a battle that is still running.
        for (Enemy enemy : entering) {
            battle.noteWaveMonster(enemy);
            battle.admitWaveEnemy(enemy);                // queued entry + ENEMY_ENTERED; processRequests schedules it
        }
        battle.beginWave();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.WAVE_START));
        // A new wave came in to judge again (the checkResult before spawning may have
        // decided nothing)
        battle.checkResult();
        return true;
    }

    /**
     * Whether any wave is still un-entered.
     */
    public boolean hasNextWave() {
        return waveIndex + 1 < stage.waveCount();
    }

    /**
     * Whether any wave is still un-entered - this is what {@link Battle} asks when
     * judging victory/defeat.
     *
     * <p>The name stresses pending: {@link #hasNextWave()} means "can still enter the next
     * wave"; the semantics are the same, but this one is for the victory judgement, and it is
     * deliberately named separately so the two cannot be confused later.
     */
    public boolean hasPendingWaves() {
        return preparedWave || hasNextWave();
    }

    /**
     * Total number of waves.
     */
    public int getWaveCount() {
        return stage.waveCount();
    }

    /**
     * Whether every enemy of the current wave (that is, the last wave entered) has died.
     *
     * <p>Note: When not even one wave has been entered the enemy team is empty and this returns
     * {@code true} (the empty set is fully wiped out). Before using it as the "time to change
     * wave" test, first confirm {@link #getWaveIndex()} {@code >= 0}.
     *
     * @return whether every enemy of the current wave has died
     */
    public boolean isCurrentWaveCleared() {
        return battle.enemies().stream().allMatch(CanHit::isDeath);
    }

    /**
     * The current wave's units that are still alive - the enemy camp's, so a summon fighting
     * alongside the monsters counts as "not cleared" too.
     */
    public List<CanHit> aliveEnemies() {
        return battle.enemies().stream().filter(e -> !e.isDeath()).toList();
    }

}
