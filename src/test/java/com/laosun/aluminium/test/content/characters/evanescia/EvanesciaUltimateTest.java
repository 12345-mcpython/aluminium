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
 * 绯英 120% 攻击力的物理属性伤害」.
 *
 * <p>The row's own shape is AoE, so before the second part existed the cast settled ONE instance per enemy and the five random
 * hits were simply absent (measured: three instances against three enemies). The judge counts the settlements and reads their
 * bases: three area instances at 160% and five random ones at 120% - i.e. 3/4 of the area base.
 */
public class EvanesciaUltimateTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;

    @Test
    public void theUltimateSettlesAnAreaHitAndFiveRandomOnes() {
        List<double[]> settled = ultimateOn(3);
        Assertions.assertEquals(8, settled.size(),
                "一条全体 + 五条随机: three enemies take the area hit, and five more instances land one by one");

        long area = settled.stream().filter(one -> one[0] > largest(settled) * 0.9).count();
        long random = settled.size() - area;
        Assertions.assertEquals(3, area, "the area part reaches every enemy once");
        Assertions.assertEquals(5, random, "「随后造成 5 次伤害」");
        for (double[] one : settled) {
            Assertions.assertEquals(DamageElement.PHYSICAL.ordinal(), (int) one[1], "物理属性伤害, both parts");
        }

        double areaBase = largest(settled);
        for (double[] one : settled) {
            double expected = one[0] > areaBase * 0.9 ? areaBase : areaBase * 0.75;
            Assertions.assertEquals(expected, one[0], 1e-6,
                    "the five random instances are 120% of her ATK where the area part is 160% - 3/4 of it");
        }
    }

    @Test
    public void theRandomPartRedrawsAgainstASingleEnemyToo() {
        Assertions.assertEquals(6, ultimateOn(1).size(),
                "one enemy still takes the area hit plus all five random instances");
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
