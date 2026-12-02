package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 技能 阿哈正传 (槽 31): 「星神★阿哈与队友造成伤害时，对敌方目标额外造成等同于损失的生命值 25% 的【欢愉负债】效果，
 * 敌方目标阶段转换时会保留【欢愉负债】，最高不超过目标生命上限的 10%。」 — plus 星魂 6's floor: 「敌方目标始终拥有至少等同于该目标
 * 生命上限 20% 的【欢愉负债】」.
 *
 * <p><b>What the mechanic is.</b> 4.7's glossary: 「欢愉负债会占据生命上限，占据部分若包含当前生命值，则该部分当前生命值立即流失。」
 * It is not damage - it is ceiling. {@code RESERVE_MAX_HP} is the op; the numbers are {@code param = [0.25, 1, 0.1]}, where the
 * first is the share of the <b>HP really lost by that instance</b> and the third the per-application ceiling.
 *
 * <p><b>Why the share is read from {@code target_hp_lost}.</b> {@code DAMAGE_SETTLED}'s amount is the settled value (it
 * includes what a shield absorbed), and {@code hp_lost_this_action_percent} sums a whole action. Neither is 「这一发掉了多少血」,
 * which is the number the sentence names - so the engine keeps the per-instance loss and this file reads it.
 */
public class AhaDebtTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;

    /** 「等同于损失的生命值 25%」: 1000 HP lost ⇒ the ceiling drops 250. */
    @Test
    public void aQuarterOfTheLostHpIsReserved() {
        Run run = new Run(0);
        double ceiling = run.enemyMaxHp();

        run.hitEnemyFor(1000);

        Assertions.assertEquals(ceiling - 250, run.enemyMaxHp(), 1e-6,
                "25% of the 1000 HP that instance took: " + ceiling + " -> " + run.enemyMaxHp());
    }

    /** 「最高不超过目标生命上限的 10%」: a huge instance is capped, not proportional. */
    @Test
    public void oneApplicationIsCappedAtATenthOfTheCeiling() {
        Run run = new Run(0);
        double ceiling = run.enemyMaxHp();

        // 50% of the pool in one hit would be 25% x 50% = 12.5% of the ceiling, above the stated 10%.
        run.hitEnemyFor(ceiling * 0.5);

        Assertions.assertEquals(ceiling * 0.9, run.enemyMaxHp(), 1e-6,
                "the application is capped at 10% of the ceiling: " + ceiling + " -> " + run.enemyMaxHp());
    }

    /** 「损失的生命值」, not 「结算值」: a hit a shield swallows entirely reserves nothing. */
    @Test
    public void aFullyShieldedHitReservesNothing() {
        Run run = new Run(0);
        double ceiling = run.enemyMaxHp();
        run.shieldEnemy(5000);

        run.hitEnemyFor(1000);

        Assertions.assertEquals(ceiling, run.enemyMaxHp(), 1e-6,
                "nothing was lost, so nothing is occupied - the previous instance's number must not linger");
    }

    /** 星魂 6: 「始终拥有至少等同于该目标生命上限 20% 的【欢愉负债】」 - the floor is there before any damage. */
    @Test
    public void theSixthEidolonStartsWithAFifthOfTheCeilingOccupied() {
        Run run = new Run(6);

        Assertions.assertEquals(0.8 * run.originalCeiling(), run.enemyMaxHp(), 1e-6,
                "20% of the ceiling is occupied at the opening: " + run.originalCeiling() + " -> " + run.enemyMaxHp());
    }

    /** The other half of the same sentence: an ally's damage counts, not only Aha's own. */
    @Test
    public void anAllysDamageAlsoReserves() {
        Run run = new Run(0);
        double ceiling = run.enemyMaxHp();

        run.allyHitsEnemyFor(1000);

        Assertions.assertEquals(ceiling - 250, run.enemyMaxHp(), 1e-6,
                "「星神★阿哈**与队友**造成伤害时」: the ally's 1000 HP is worth the same 250");
    }

    // ==================================================================

    private static final class Run {
        private final Character aha;
        private final Character ally;
        private final Enemy enemy;
        private final Battle battle;
        private final double originalCeiling;

        private Run(int eidolonRank) {
            aha = CharacterFactory.create(AHA, LEVEL);
            aha.setEidolonRank(eidolonRank);
            ally = CharacterFactory.create(1001, LEVEL);
            enemy = BattleFixture.monster();
            battle = new Battle(new ArrayList<>(List.of(aha, ally)),
                    new ArrayList<>(List.of(enemy)), BattleFixture.seeded());
            originalCeiling = enemy.getMaxHp();
            battle.startBattle();
            battle.processRequests();
        }

        /** True damage: no zones, so the HP lost is exactly the number asked for (the enemy is far from dying). */
        private void hitEnemyFor(double amount) {
            battle.applyTrueDamage(aha, enemy, DamageElement.QUANTUM, amount);
            battle.processRequests();
        }

        private void allyHitsEnemyFor(double amount) {
            battle.applyTrueDamage(ally, enemy, DamageElement.ICE, amount);
            battle.processRequests();
        }

        private void shieldEnemy(double amount) {
            battle.grantShield(aha, enemy, amount);
            battle.processRequests();
        }

        private double enemyMaxHp() {
            return enemy.getMaxHp();
        }

        private double originalCeiling() {
            return originalCeiling;
        }
    }
}
