package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1505 绯英's Ultimate: 「对敌方全体造成等同于绯英 160% 攻击力的物理属性伤害，随后造成 5 次伤害，每次伤害对敌方随机单体造成等同于
 * 绯英 120% 攻击力的物理属性伤害」 - with 行迹 瞰众乐 raising those 5 by 1 / 2 / 4 depending on how many enemies are alive.
 *
 * <p>The row's own shape is AoE, so before the second part existed the cast settled ONE instance per enemy and the random
 * hits were simply absent (measured: three instances against three enemies). The judge counts the settlements and reads
 * their bases: one area instance per enemy at 160%, and the bounce part's instances at 120% - 3/4 of the area base.
 */
public class EvanesciaUltimateTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;

    /**
     * With three enemies alive the trace's first tier holds: the row's five bounces become six.
     */
    @Test
    public void theUltimateSettlesAnAreaHitAndTheBounces() {
        List<double[]> settled = ultimateOn(3);
        Assertions.assertEquals(9, settled.size(), "three area instances plus 5 + 1 bounces (the ≥3 tier)");

        double areaBase = largest(settled);
        long area = settled.stream().filter(one -> one[0] > areaBase * 0.9).count();
        Assertions.assertEquals(3, area, "the area part reaches every enemy once");
        Assertions.assertEquals(6, settled.size() - area, "「随后造成 5 次伤害」 + the trace's +1");
        for (double[] one : settled) {
            Assertions.assertEquals(DamageElement.PHYSICAL.ordinal(), (int) one[1], "物理属性伤害, both parts");
            double expected = one[0] > areaBase * 0.9 ? areaBase : areaBase * 0.75;
            Assertions.assertEquals(expected, one[0], 1e-6,
                    "the bounce instances are 120% of her ATK where the area part is 160% - 3/4 of it");
        }
    }

    /**
     * 行迹 瞰众乐: 「当场上敌方目标数量等于 3 或以上 / 2 / 1 时，终结技的弹射次数增加 1 / 2 / 4 次」.
     *
     * <p>The window is judged at CAST time, so the count is what the battlefield holds when the Ultimate goes off - the
     * expectation is the area part (one per enemy) plus 5 + the tier's bonus.
     */
    @Test
    public void theKanzhongleTraceRaisesTheBounceCountByEnemyCount() {
        Assertions.assertEquals(9, ultimateOn(3).size(), "three enemies: 3 area + (5 + 1) bounces");
        Assertions.assertEquals(9, ultimateOn(2).size(), "two enemies: 2 area + (5 + 2) bounces");
        Assertions.assertEquals(10, ultimateOn(1).size(), "one enemy: 1 area + (5 + 4) bounces - the redraw lands on it");
    }

    /** Every settled instance's {base, element ordinal} after one Ultimate cast against that many enemies. */
    private static List<double[]> ultimateOn(int enemies) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        List<Enemy> foes = new ArrayList<>();
        for (int i = 0; i < enemies; i++) {
            foes.add(BattleFixture.monster());
        }
        Battle battle = new Battle(List.of(evanescia), foes, BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        battle.processRequests();
        List<double[]> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hp, shield, died) -> settled.add(new double[]{
                damage.getSkillBaseValue(), damage.getElement() == null ? -1 : damage.getElement().ordinal()}));
        battle.castImmediate(evanescia.getSkills().get(SkillType.ULTRA), evanescia, List.of(foes.getFirst()));
        battle.processRequests();
        return settled;
    }

    private static double largest(List<double[]> settled) {
        return settled.stream().mapToDouble(one -> one[0]).max().orElseThrow();
    }
}
