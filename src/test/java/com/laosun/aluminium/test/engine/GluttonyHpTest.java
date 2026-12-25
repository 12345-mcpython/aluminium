package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.data.EliteGroups;
import com.laosun.aluminium.data.GluttonyRules;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.entity.GluttonyHp;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.StageFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 贪饕侵蚀's extra life and grey-bar accounting on the real damage path.
 *
 * <p>The four level rows are pinned to the game tables; hand-built small monsters then make the
 * arithmetic readable. The boss row is its own Unique modifier (phase 2 only), so it has its own
 * case rather than borrowing a StageInvasion level.
 */
public class GluttonyHpTest {

    private static final double EPS = 1e-9;
    private static final int UNIQUE_BOSS = 503501202;

    @Test
    public void invasionLevelsAndStageBindingsMatchTheSourceTables() {
        Assertions.assertEquals(4, GluttonyRules.levelCount());
        Assertions.assertEquals(33, GluttonyRules.stageCount());
        assertParams(1, 0.4, 0.2, 1, 1, 0.4);
        assertParams(2, 0.4, 0.4, 1, 1, 0.72);
        assertParams(3, 0.6, 0.8, 1, 3, 1.44);
        assertParams(4, 0.77, 1.2, 1, 3, 1.8);

        GluttonyRules.Stage stage = GluttonyRules.stage(30510011);
        Assertions.assertEquals(3, stage.level(), "this stage is invasion id 3");
        Assertions.assertEquals(Set.of(5014020, 5013040), stage.monsters(),
                "the binding keeps the source's two marked monster ids");
        Assertions.assertNull(GluttonyRules.stage(1), "a non-invaded stage has no binding");
        Assertions.assertThrows(IllegalArgumentException.class, () -> GluttonyRules.params(5));

        GluttonyRules.Unique unique = GluttonyRules.unique(UNIQUE_BOSS);
        Assertions.assertEquals(2, unique.phase());
        assertParams(unique.params(), 0.77, 1, 1, 3, 1);
        Assertions.assertNull(GluttonyRules.unique(100201), "other monsters must not inherit the boss rule");
    }

    @Test
    public void levelOneSingleBarConvertsDamageAndReleasesAtKillThreshold() {
        Enemy enemy = enemyWith(List.of(100.0));
        enemy.installGluttony(GluttonyRules.params(1), 0);
        GluttonyHp gluttony = enemy.getGluttony();
        Character hero = hero();
        Battle battle = BattleFixture.started(List.of(hero), List.of(enemy));
        battle.processRequests();

        // Before the first mortal hit only the ordinary damage is taken; there is no grey loss yet.
        Assertions.assertEquals(10.0, battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 10), EPS);
        Assertions.assertEquals(90.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.0, gluttony.getDirtyRatio(), EPS);
        Assertions.assertFalse(gluttony.isFirstTriggered());

        // The first lethal hit survives at one, rescales the ceiling to 20% (single-bar row) and fills.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 1_000);
        Assertions.assertFalse(enemy.isDeath());
        Assertions.assertTrue(gluttony.isFirstTriggered());
        Assertions.assertTrue(gluttony.isActive(), "progress is still below 40%, the lock is live");
        Assertions.assertEquals(0.0, gluttony.getDirtyRatio(), EPS, "the mortal hit itself adds nothing");
        Assertions.assertEquals(20.0, enemy.getMaxHp(), EPS);
        Assertions.assertEquals(20.0, enemy.getCurrentHp(), EPS);

        // Four ordinary damage turns into four more grey loss: 4 main + 4 converted = 8 HP, progress +0.2.
        Assertions.assertEquals(8.0, battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 4), EPS,
                "the reported HP loss includes both parts of the converted hit");
        Assertions.assertEquals(12.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.2, gluttony.getDirtyRatio(), EPS);
        Assertions.assertTrue(gluttony.isActive());

        // A second mortal hit before the threshold is stopped again, full heals, and keeps progress.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 1_000);
        Assertions.assertFalse(enemy.isDeath());
        Assertions.assertEquals(20.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.2, gluttony.getDirtyRatio(), EPS, "stopped mortal hits do not charge progress");

        // Progress now reaches exactly 0.4: the top-level listener releases the lock immediately.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 4);
        Assertions.assertEquals(12.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.4, gluttony.getDirtyRatio(), EPS);
        Assertions.assertTrue(gluttony.isDisabled());
        Assertions.assertFalse(gluttony.isActive());

        // With the lock released, the next lethal hit is ordinary death.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 1_000);
        Assertions.assertTrue(enemy.isDeath());
        Assertions.assertEquals(0.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.4, gluttony.getDirtyRatio(), EPS);
    }

    @Test
    public void elationDamageUsesItsOwnHigherConversionRatio() {
        Enemy enemy = enemyWith(List.of(100.0));
        enemy.installGluttony(GluttonyRules.params(3), 0);
        GluttonyHp gluttony = enemy.getGluttony();
        Character hero = hero();
        Battle battle = BattleFixture.started(List.of(hero), List.of(enemy));
        battle.processRequests();

        // Level 3 single-bar: cap = 80 original HP.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 1_000);
        Assertions.assertEquals(80.0, enemy.getMaxHp(), EPS);
        Assertions.assertEquals(80.0, enemy.getCurrentHp(), EPS);

        // Elation 4 is converted by 3: 4 main + 12 grey = 16 lost; progress is 12 / 80.
        Assertions.assertEquals(16.0, elationHit(battle, hero, enemy, 4), EPS);
        Assertions.assertEquals(64.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.15, gluttony.getDirtyRatio(), EPS);

        // The same-sized ordinary hit converts by 1: 8 main + 8 grey = 16 lost; progress gains only 8 / 80.
        Assertions.assertEquals(16.0, battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 8), EPS);
        Assertions.assertEquals(48.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.25, gluttony.getDirtyRatio(), EPS);
        Assertions.assertFalse(gluttony.isDisabled(), "the level 3 kill threshold is 60%, not reached yet");
    }

    @Test
    public void everyInvasionLevelUsesItsOwnSingleAndMultiBarFirstRefillRatio() {
        for (int level = 1; level <= 4; level++) {
            GluttonyRules.Params params = GluttonyRules.params(level);

            Enemy single = enemyWith(List.of(100.0));
            single.installGluttony(params, 0);
            Character singleHero = hero();
            Battle singleBattle = BattleFixture.started(List.of(singleHero), List.of(single));
            singleBattle.processRequests();
            singleBattle.applyTrueDamage(singleHero, single, DamageElement.ICE, 1_000);
            Assertions.assertEquals(100.0 * params.maxHpRatio(), single.getMaxHp(), 1e-9,
                    "level " + level + " single-bar first refill");
            Assertions.assertEquals(single.getMaxHp(), single.getCurrentHp(), 1e-9);

            Enemy multi = enemyWith(List.of(100.0, 100.0));
            multi.installGluttony(params, 0);
            Character multiHero = hero();
            Battle multiBattle = BattleFixture.started(List.of(multiHero), List.of(multi));
            multiBattle.processRequests();
            multiBattle.applyTrueDamage(multiHero, multi, DamageElement.ICE, 1_000);
            Assertions.assertEquals(1, multi.getHpBarIndex(), "level " + level + " opens the last bar normally");
            multiBattle.applyTrueDamage(multiHero, multi, DamageElement.ICE, 1_000);
            Assertions.assertEquals(100.0 * params.multiBarMaxHpRatio(), multi.getMaxHp(), 1e-9,
                    "level " + level + " multi-bar first refill");
            Assertions.assertEquals(multi.getMaxHp(), multi.getCurrentHp(), 1e-9);
        }
    }

    @Test
    public void multiBarMonstersAreArmedOnlyOnTheLastBarAndUseTheMultiBarCeiling() {
        Enemy enemy = enemyWith(List.of(100.0, 100.0));
        enemy.installGluttony(GluttonyRules.params(3), 0);
        GluttonyHp gluttony = enemy.getGluttony();
        Character hero = hero();
        Battle battle = BattleFixture.started(List.of(hero), List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(0, enemy.getHpBarIndex());
        Assertions.assertFalse(gluttony.isActive());

        // Phase 1 is outside the rule: the ordinary HP-bar hand-off opens phase 2 untouched.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 1_000);
        Assertions.assertEquals(1, enemy.getHpBarIndex());
        Assertions.assertEquals(100.0, enemy.getCurrentHp(), EPS);
        Assertions.assertFalse(gluttony.isFirstTriggered());
        Assertions.assertEquals(0.0, gluttony.getDirtyRatio(), EPS);
        Assertions.assertTrue(gluttony.isActive(), "the second and last bar is where the rule arms");

        // The last bar is the 144% multi-bar ceiling, not the single-bar 80% one.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 1_000);
        Assertions.assertFalse(enemy.isDeath());
        Assertions.assertTrue(gluttony.isFirstTriggered());
        Assertions.assertEquals(144.0, enemy.getMaxHp(), EPS);
        Assertions.assertEquals(144.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(1, enemy.getHpBarIndex());
    }

    @Test
    public void bossUniqueRunsOnlyOnPhaseTwoAndSwitchesElationToTripleConversion() {
        Enemy enemy = enemyWith(List.of(1_000.0, 1_000.0, 2_350.0));
        GluttonyRules.Unique unique = GluttonyRules.unique(UNIQUE_BOSS);
        enemy.installGluttony(unique.params(), unique.phase());
        GluttonyHp gluttony = enemy.getGluttony();
        Character hero = hero();
        Battle battle = BattleFixture.started(List.of(hero), List.of(enemy));
        battle.processRequests();

        // Phase 1: no Unique state at all. The emptied bar opens phase 2 at its ordinary ceiling.
        Assertions.assertEquals(0, enemy.getHpBarIndex());
        Assertions.assertFalse(gluttony.isActive());
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 1_000);
        Assertions.assertEquals(1, enemy.getHpBarIndex());
        Assertions.assertEquals(1_000.0, enemy.getCurrentHp(), EPS);
        Assertions.assertFalse(gluttony.isFirstTriggered());
        Assertions.assertEquals(0.0, gluttony.getDirtyRatio(), EPS);
        Assertions.assertTrue(gluttony.isActive());

        // Before the first mortal hit there is ordinary damage but no conversion or progress.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 100);
        Assertions.assertEquals(900.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.0, gluttony.getDirtyRatio(), EPS);

        // First mortal hit: P2/P5 are 1, so the ceiling stays 1000 and the bar refills.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 1_000);
        Assertions.assertTrue(gluttony.isFirstTriggered());
        Assertions.assertEquals(1_000.0, enemy.getMaxHp(), EPS,
                "the Unique's overridden max-HP ratios are 1, unlike the base row");
        Assertions.assertEquals(1_000.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.0, gluttony.getDirtyRatio(), EPS);

        // Ordinary 200: 200 main + 200 grey -> HP 600, progress 0.2.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 200);
        Assertions.assertEquals(600.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.2, gluttony.getDirtyRatio(), EPS);

        // Elation 200: the full 600 converted would exceed the bar, so it caps at 450; the locked hit is
        // stopped and heals to full while retaining the 0.65 progress.
        Assertions.assertEquals(0.0, elationHit(battle, hero, enemy, 200), EPS,
                "a rescued hit leaves no net HP loss to report");
        Assertions.assertEquals(1_000.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.65, gluttony.getDirtyRatio(), EPS);
        Assertions.assertTrue(gluttony.isActive());

        // More ordinary and Elation damage push progress past the Unique's 0.77 threshold.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 100);
        Assertions.assertEquals(800.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.75, gluttony.getDirtyRatio(), EPS);
        elationHit(battle, hero, enemy, 20);
        Assertions.assertEquals(720.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.81, gluttony.getDirtyRatio(), 1e-12);
        Assertions.assertTrue(gluttony.isDisabled());
        Assertions.assertFalse(gluttony.isActive());

        // The released lethal hit is no longer stopped; the ordinary multi-bar path opens phase 3.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 1_000);
        Assertions.assertFalse(enemy.isDeath());
        Assertions.assertEquals(2, enemy.getHpBarIndex());
        Assertions.assertEquals(2_350.0, enemy.getCurrentHp(), EPS);
        Assertions.assertFalse(gluttony.isEligible(), "Unique is written for phase 2, not phase 3");
        Assertions.assertFalse(gluttony.isActive());
        Assertions.assertEquals(0.81, gluttony.getDirtyRatio(), 1e-12);

        // And with the rule inert, a later hit on phase 3 takes only its ordinary damage.
        battle.applyTrueDamage(hero, enemy, DamageElement.ICE, 100);
        Assertions.assertEquals(2_250.0, enemy.getCurrentHp(), EPS);
        Assertions.assertEquals(0.81, gluttony.getDirtyRatio(), 1e-12);
    }

    @Test
    public void bossFactoryInstallsItsOwnRuleOnTheRealThreeBarBody() {
        Enemy boss = EnemyFactory.create(UNIQUE_BOSS, 120, 3, EliteGroups.of(169));
        GluttonyRules.Unique unique = GluttonyRules.unique(UNIQUE_BOSS);
        Assertions.assertTrue(boss.hasGluttony(), "the real boss carries its own 贪饕, independent of StageInvasion");
        Assertions.assertEquals(3, boss.getHpBarCount());
        Assertions.assertEquals(unique.params(), boss.getGluttony().getParams());
        Assertions.assertEquals(2, boss.getGluttony().getActivePhase());
        Assertions.assertFalse(boss.getGluttony().isActive(), "its first bar is phase 1, before Unique runs");

        Enemy ordinary = EnemyFactory.create(5013040, 120, 3, EliteGroups.of(169));
        Assertions.assertFalse(ordinary.hasGluttony(), "ordinary monsters get no boss rule");
    }

    @Test
    public void loadedStagesArmOnlyTheirListedMonstersAtTheStagesOwnLevel() {
        Assumptions.assumeTrue(StageFactory.hasStage(30509012), "stage.json is generator output");
        for (int[] row : new int[][]{{30509012, 2}, {30510011, 3}, {30511012, 4}}) {
            Battle battle = StageFactory.load(row[0], StageFactory.realTeam(), new Random(1));
            List<Enemy> armed = battle.enemyUnits().stream().filter(Enemy::hasGluttony).toList();
            Assertions.assertAll("stage " + row[0],
                    () -> Assertions.assertEquals(1, armed.size(),
                            "only the monster on MonsterInvasionList is armed; the same wave has an unmarked ally"),
                    () -> Assertions.assertEquals(GluttonyRules.params(row[1]), armed.getFirst().getGluttony().getParams(),
                            "the stage's InvasionID selects the level row"),
                    () -> Assertions.assertEquals(0, armed.getFirst().getGluttony().getActivePhase(),
                            "a StageInvasion rule applies on the monster's last bar"));
        }

        // Some entries in MonsterInvasionList name monsters that the stage's script can call in; the
        // ordinary static monster of this stage is not on that list and must not fall back to "all".
        Battle unrelated = StageFactory.load(420503, StageFactory.realTeam(), new Random(1));
        Assertions.assertTrue(unrelated.enemyUnits().stream().noneMatch(Enemy::hasGluttony),
                "no overlap between the list and the static wave means no listed monster was spawned");
    }

    private static void assertParams(int level, double killThreshold, double maxHpRatio,
                                     double normalConvert, double elationConvert, double multiBarMaxHpRatio) {
        assertParams(GluttonyRules.params(level), killThreshold, maxHpRatio, normalConvert, elationConvert,
                multiBarMaxHpRatio);
    }

    private static void assertParams(GluttonyRules.Params actual, double killThreshold, double maxHpRatio,
                                     double normalConvert, double elationConvert, double multiBarMaxHpRatio) {
        Assertions.assertAll("gluttony row " + actual,
                () -> Assertions.assertEquals(killThreshold, actual.killThreshold()),
                () -> Assertions.assertEquals(maxHpRatio, actual.maxHpRatio()),
                () -> Assertions.assertEquals(normalConvert, actual.normalConvertRatio()),
                () -> Assertions.assertEquals(elationConvert, actual.elationConvertRatio()),
                () -> Assertions.assertEquals(multiBarMaxHpRatio, actual.multiBarMaxHpRatio()));
    }

    private static Enemy enemyWith(List<Double> bars) {
        Enemy enemy = Enemy.fromAttributes("gluttony-target", 100, 0, 100, 100);
        enemy.installHpBars(bars);
        return enemy;
    }

    private static Character hero() {
        return Character.fromAttributes("hero", 100_000, 100, 100, 100);
    }

    /**
     * A true-damage Elation hit: the category is what identifies 欢愉伤害 here, while true damage keeps
     * the number exactly what the test states. The ordinary {@code Battle.applyTrueDamage} path is
     * deliberately plain, so this one builds its instance the same way with the Elation category.
     */
    private static double elationHit(Battle battle, Character source, Enemy target, double base) {
        Damage damage = new Damage(source, target, DamageElement.WIND, DamageType.TRUE, base,
                SkillCategory.ELATION_DAMAGE).trueDamage().notCountsAsAttack();
        return battle.applyDamage(target, damage);
    }
}
