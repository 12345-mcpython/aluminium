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
        Assertions.assertEquals(java.util.List.of(1.0, 1.0, 2.222222),
                MonsterPhaseHp.ratios(503501202));
        Assertions.assertEquals(4.222222, MonsterPhaseHp.totalHpMultiplier(503501202), 1e-12);

        Enemy enemy = EnemyFactory.create(503501202, 120, 3, EliteGroups.of(169));
        Assertions.assertEquals(563_353_035.8385472, enemy.getMaxHp(), 1e-3,
                "16,740 x 1938.7634 x 0.513889 x 8 x (1 + 1 + 2.222222)");
    }

    @Test
    public void stageLoadUsesTheWaveEliteGroupAndPhaseBars() {
        Battle hard = StageFactory.load(30512022, StageFactory.realTeam(), new Random(1));
        Assertions.assertEquals(563_353_035.8385472, hard.enemyUnits().get(0).getMaxHp(), 1e-3,
                "the hard king stage's wave carries elite group 169");

        Battle normal = StageFactory.load(30512021, StageFactory.realTeam(), new Random(1));
        Assertions.assertEquals(109_149_652.94566225, normal.enemyUnits().get(0).getMaxHp(), 1e-3,
                "the normal king's wave carries InfiniteEliteGroup 369 (HPRatio 6.2)");
    }
}
