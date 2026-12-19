package com.laosun.aluminium.battle;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.enums.Camp;

import java.util.ArrayList;
import java.util.List;

/**
 * Camp queries: who is on which side, who can be targeted, and the seeded random opponent.
 *
 * <p><b>Why this is separate.</b> These answers all read the two camp rosters but do not change
 * them; keeping them beside the roster fields made every query look like roster management. The
 * targeting rule - dead units are never selectable - lives here once.
 */
public final class Battlefield {

    private final Battle battle;

    /**
     * @param battle the battle whose camps are queried
     */
    public Battlefield(Battle battle) {
        this.battle = battle;
    }

    /**
     * @param self the querier
     * @return the opposing camp
     */
    public List<? extends CanHit> opponents(CanHit self) {
        if (self == null || self.getCamp() == null) {
            return List.of();
        }
        return self.getCamp() == Camp.PLAYER ? battle.enemies() : battle.allies();
    }

    /**
     * @param self the querier
     * @return its own camp
     */
    public List<? extends CanHit> side(CanHit self) {
        if (self == null || self.getCamp() == null) {
            return List.of();
        }
        return self.getCamp() == Camp.PLAYER ? battle.allies() : battle.enemies();
    }

    /**
     * @return the enemy camp's living units, in roster order
     */
    public List<CanHit> targetableEnemies() {
        return targetable(battle.enemies());
    }

    /**
     * The opposing camp's alive, targetable units. The mirror of {@link #targetableEnemies()} for units whose camp is
     * not always the enemy camp: the Out-of-Bounds rule (「我方与敌方无法主动选中界外单位」, 1415 skill 3) applies to both
     * sides' active target selection, so the enemy selecting among our units must skip an untargetable player-side unit
     * exactly as our attacks skip an untargetable enemy.
     */
    public List<CanHit> targetableOpponents(CanHit self) {
        return targetable(opponents(self));
    }

    /**
     * This unit's own camp's alive, targetable units. Used by the selection of a friendly target (healing, buffs) and by
     * effects that explicitly ask for an on-side candidate.
     */
    public List<CanHit> targetableSide(CanHit self) {
        return targetable(side(self));
    }

    private static List<CanHit> targetable(List<? extends CanHit> units) {
        List<CanHit> targets = new ArrayList<>();
        for (CanHit unit : units) {
            if (unit != null && !unit.isDeath() && !unit.isUntargetable()) {
                targets.add(unit);
            }
        }
        return targets;
    }

    /**
     * @return the enemy camp's monsters, including dead ones
     */
    public List<Enemy> enemyUnits() {
        List<Enemy> monsters = new ArrayList<>();
        for (CanHit unit : battle.enemies()) {
            if (unit instanceof Enemy enemy) {
                monsters.add(enemy);
            }
        }
        return monsters;
    }

    /**
     * @param owner the querier
     * @return one living opponent, or {@code null}
     */
    public CanHit randomOpponent(CanHit owner) {
        List<CanHit> candidates = new ArrayList<>();
        for (CanHit unit : opponents(owner)) {
            if (unit != null && !unit.isDeath()) {
                candidates.add(unit);
            }
        }
        return candidates.isEmpty() ? null : candidates.get(battle.getRng().nextInt(candidates.size()));
    }
}
