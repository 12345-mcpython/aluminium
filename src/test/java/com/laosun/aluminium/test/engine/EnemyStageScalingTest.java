package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.data.EliteGroups;
import com.laosun.aluminium.data.MonsterPhaseHp;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.utils.StageFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Random;

/**
 * Stage enemy HP follows the complete game formula: instance ratio, level-group ratio, elite-group ratio
 * and every phase's HP bar. The last two were missing before the scaling fix.
 */
public class EnemyStageScalingTest {

    @Test
    public void theDesperateArbitrationBossCarriesEliteGroupEightAndAllPhaseBars() {
        Assertions.assertEquals(8.0, EliteGroups.of(169).healthRatio(), 1e-12);
        Assertions.assertEquals(java.util.List.of(1.0, 1.0, 2.35),
                MonsterPhaseHp.ratios(503501202));
        Assertions.assertEquals(4.35, MonsterPhaseHp.totalHpMultiplier(503501202), 1e-12);

        Enemy enemy = EnemyFactory.create(503501202, 120, 3, EliteGroups.of(169));
        Assertions.assertEquals(580_401_908.2600774 / 4.35, enemy.getMaxHp(), 1e-3,
                "the current bar is the first phase's own ceiling, not the sum of every bar");
        Assertions.assertEquals(3, enemy.getHpBarCount());
        Assertions.assertEquals(0, enemy.getHpBarIndex());
    }

    @Test
    public void stageLoadUsesTheWaveEliteGroupAndPhaseBars() {
        Battle hard = StageFactory.load(30512022, StageFactory.realTeam(), new Random(1));
        Assertions.assertEquals(580_401_908.2600774 / 4.35, hard.enemyUnits().get(0).getMaxHp(), 1e-3,
                "the hard king stage's wave carries elite group 169; its first bar is one phase's share");

        Battle normal = StageFactory.load(30512021, StageFactory.realTeam(), new Random(1));
        Assertions.assertEquals(112_452_872.04548472 / 4.35, normal.enemyUnits().get(0).getMaxHp(), 1e-3,
                "the normal king's wave carries InfiniteEliteGroup 369 (HPRatio 6.2); same per-bar split");
        Assertions.assertEquals(3, normal.enemyUnits().get(0).getHpBarCount());
    }
}
