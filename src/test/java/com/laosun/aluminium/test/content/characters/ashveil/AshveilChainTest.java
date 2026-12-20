package com.laosun.aluminium.test.content.characters.ashveil;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1504 不死途: the Bait mark, its hand-over on death, and the enhanced Talent follow-up funded by Gluttony.
 *
 * <p>「使指定敌方单体成为【饲饵】…【饲饵】状态仅对最新被施加的目标生效」「场上不存在【饲饵】时…使当前场上生命值
 * 最低的敌方单体目标成为【饲饵】」「每消耗4层【婪酣】可额外造成1次…200%…的雷属性伤害…本次追加攻击过程中对目标
 * 造成致命攻击时，会继续对新的【饲饵】造成伤害，直至婪酣小于4层…所有敌方目标都受到致命攻击后…立即结束」。
 * The enemies here have tiny life bars, no defence and no toughness, so the normal ultimate and enhanced Talent hits
 * are reliably lethal and the order of targets is the assertion.
 */
public class AshveilChainTest {
    private static final int ASHVEIL = 1504;
    private static final int LEVEL = 80;
    private static final String GLUTTONY = "char:1504/gluttony";
    private static final String BAIT = "char:1504/bait";
    private static final String REMOVED = "internal:1504/ult_removed";

    @Test
    public void onlyTheChosenEnemyIsBait() {
        Fixture f = new Fixture(0, 0, 50_000, 50_000, 50_000);
        f.castSkillOn(f.enemies.get(1));
        Assertions.assertTrue(f.enemies.get(1).getBuffManager().hasState(BAIT), "the chosen target is the Bait");
        Assertions.assertFalse(f.enemies.get(0).getBuffManager().hasState(BAIT),
                "the all-enemy vulnerability aura must not leak the Bait identity to another enemy");
        Assertions.assertFalse(f.enemies.get(2).getBuffManager().hasState(BAIT),
                "only the newest chosen target is the Bait");
    }

    @Test
    public void ultimateMarksBeforeDamageAndFollowsTheBait() {
        Fixture f = new Fixture(0, 0, 1, 50_000, 30_000);
        f.castUltimateOn(f.enemies.get(0));

        Assertions.assertTrue(f.enemies.get(0).isDeath(), "precondition: the aimed enemy dies to the Ultimate's own hit");
        Assertions.assertFalse(f.enemies.get(0).getBuffManager().hasState(BAIT),
                "the fallen target no longer carries the Bait mark");
        Assertions.assertTrue(f.enemies.get(2).getBuffManager().hasState(BAIT),
                "the mark moves to the lowest-HP living enemy (30k), not to the first roster enemy (50k)");
        Assertions.assertFalse(f.enemies.get(1).getBuffManager().hasState(BAIT),
                "another higher-HP survivor is not the new Bait");
        Assertions.assertEquals(List.of(0, 2), f.hitTargets(),
                "the Ultimate hit the aimed enemy, then the enhanced Talent was aimed at the living Bait");
        Assertions.assertEquals(DamageType.NORMAL, f.hits.get(0).getType(), "the Ultimate row itself hit first");
    }

    @Test
    public void lethalFollowUpHitsEveryNewBaitUntilTheEnemySideIsGone() {
        Fixture f = new Fixture(0, 8, 1, 1, 1, 1, 1);
        f.castUltimateOn(f.enemies.get(0));

        Assertions.assertEquals(List.of(0, 1, 2, 3, 4), f.hitTargets(),
                "Ultimate kills #0, enhanced Talent base kills #1, then each extra hit kills the next new Bait");
        Assertions.assertTrue(f.enemies.stream().allMatch(Enemy::isDeath), "all five enemies received lethal hits");
        Assertions.assertEquals(3, f.extraHits().size(),
                "8 seeded + 1 from the base hit's kill + 2 from the Ultimate's trace = 11; the three kills during the "
                        + "extra hits add one each, so 11 -> 8 -> 5 -> 2 pays for three extra hits (not just two)");
        Assertions.assertEquals(2, f.layers(),
                "every delivered extra hit spends 4 Gluttony; each kill during the follow-up grants 1");
        Assertions.assertEquals(12, f.removedLayers(),
                "the record counts only the 4 layers removed by each of the three hits that were truly delivered");
        Assertions.assertEquals(0, f.ashveil.getResources().value("char:1504/charge") - 3,
                "the Ultimate still refills 3 Charge; the enhanced follow-up itself spends no Charge");
    }

    @Test
    public void extraHitsStopWhenTheEnemyIsNotKilledAndFewerThanFourLayersRemain() {
        Fixture f = new Fixture(0, 8, 1, 1, 500_000);
        f.castUltimateOn(f.enemies.get(0));

        Assertions.assertEquals(List.of(0, 1, 2, 2), f.hitTargets(),
                "after two lethal hits the remaining durable Bait takes the base hit and two extra hits");
        Assertions.assertEquals(2, f.extraHits().size(),
                "11 before the extras (8 seeded +1 base kill +2 Ultimate trace): two payments of 4 leave 3, "
                        + "then the third hit cannot be paid");
        Assertions.assertEquals(3, f.layers(), "the durable target grants no kill layer: 11 - 4 - 4 leaves 3");
        Assertions.assertFalse(f.enemies.get(2).isDeath(), "precondition: the last target survives");
        Assertions.assertTrue(f.enemies.get(2).getBuffManager().hasState(BAIT), "the surviving target remains the Bait");
    }

    @Test
    public void eidolonTwoRefundsThirtyFivePercentOfOnlyTheLayersActuallySpent() {
        Fixture three = new Fixture(2, 8, 1, 1, 1);
        three.castUltimateOn(three.enemies.get(0));
        Assertions.assertTrue(three.enemies.stream().allMatch(Enemy::isDeath), "precondition: all three die");
        Assertions.assertEquals(1, three.extraHits().size(), "only one extra hit is actually delivered");
        Assertions.assertEquals(4, three.removedLayers(), "only that hit's four layers were removed");
        Assertions.assertEquals(9, three.layers(),
                "8 + 1 base kill + 2 Ultimate trace = 11; spend 4 leaves 7; the extra kill adds 1 to 8; "
                        + "E2 refunds floor(4 x 35%) = 1 because the other groups were never spent");

        Fixture two = new Fixture(2, 8, 1, 1);
        two.castUltimateOn(two.enemies.get(0));
        Assertions.assertTrue(two.enemies.stream().allMatch(Enemy::isDeath), "precondition: both die");
        Assertions.assertEquals(0, two.extraHits().size(), "no enemy remains for an extra hit");
        Assertions.assertEquals(11, two.layers(),
                "no extra hit was delivered, so no group is spent and no refund is paid: 8 + 1 + 2 = 11");
        Assertions.assertEquals(0, two.removedLayers(), "the ledger is reset and records no payment when nothing hits");
    }

    @Test
    public void whenTheUltimateKillsTheOnlyEnemyTheFollowUpDoesNotRun() {
        Fixture f = new Fixture(0, 8, 1);
        f.castUltimateOn(f.enemies.get(0));
        Assertions.assertTrue(f.enemies.get(0).isDeath(), "precondition: the Ultimate kills the only enemy");
        Assertions.assertEquals(1, f.hits.size(), "only the Ultimate's own hit settled; no follow-up or extra hit ran");
        Assertions.assertEquals(10, f.layers(), "8 seeded + the Ultimate's trace 2; no follow-up kill or extra spend");
        Assertions.assertEquals(3, f.ashveil.getResources().value("char:1504/charge"), "the Ultimate still grants 3 Charge");
        Assertions.assertEquals(0, f.removedLayers(), "the stack-cost ledger stayed empty");
    }

    private static final class Fixture {
        final Character ashveil;
        final Battle battle;
        final List<Enemy> enemies;
        final List<Damage> hits = new ArrayList<>();

        Fixture(int eidolon, int seededLayers, double... health) {
            ashveil = CharacterFactory.create(ASHVEIL, LEVEL, true, null, null, eidolon);
            enemies = new ArrayList<>();
            for (int i = 0; i < health.length; i++) {
                enemies.add(Enemy.fromAttributes("Target-" + i, health[i], 0, 100, 100));
            }
            battle = BattleFixture.started(List.of(ashveil), enemies, BattleFixture.alwaysRoll(0.999));
            battle.processRequests();
            for (int i = 0; i < seededLayers; i++) {
                ashveil.getBuffManager().addBuff(new StackBuff(GLUTTONY, 99, true, eidolon >= 2 ? 18 : 12));
            }
            battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
                if (damage.getAttacker() == ashveil && damage.getType() != DamageType.BREAK) {
                    hits.add(damage);
                }
            });
        }

        void castUltimateOn(Enemy enemy) {
            battle.castImmediate(ashveil.getSkills().get(SkillType.ULTRA), ashveil, List.of(enemy));
            battle.processRequests();
        }

        void castSkillOn(Enemy enemy) {
            battle.castImmediate(ashveil.getSkills().get(SkillType.SKILL), ashveil, List.of(enemy));
            battle.processRequests();
        }

        int layers() {
            return ashveil.getBuffManager().stacksOf(GLUTTONY);
        }

        int removedLayers() {
            return ashveil.getResources().value(REMOVED);
        }

        List<Integer> hitTargets() {
            return hits.stream().map(hit -> enemies.indexOf(hit.getDefender())).toList();
        }

        List<Damage> extraHits() {
            return hits.stream().filter(hit -> hit.getType() == DamageType.ADDITIONAL).toList();
        }
    }
}
