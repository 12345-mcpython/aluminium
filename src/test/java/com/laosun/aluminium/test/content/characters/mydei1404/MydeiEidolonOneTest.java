package com.laosun.aluminium.test.content.characters.mydei1404;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.skill.DefaultSkill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 1404 Mydei, Eidolon 1: 「【弑神登神】对主目标造成的伤害倍率提高30%，且变成对敌方全体造成等同于主目标伤害倍率的虚数属性伤害。」
 *
 * <p>The cast is the real slot-11 row installed into SKILL by the charge/ultimate flow: {@code CAST_SETUP} hands its
 * Blast swing over and the rule delivers one ordinary Imaginary instance to every enemy at 130% of the row's main share.
 */
public class MydeiEidolonOneTest {

    private static final int MYDEI = 1404;
    private static final int LEVEL = 80;

    @Test
    public void hisFirstEidolonMakesGodslayerHitEveryEnemyForThirtyPercentMore() {
        Scene e0 = castAtSecondOfFour(0);
        Scene e1 = castAtSecondOfFour(1);
        e0.print("E0");
        e1.print("E1");

        Assertions.assertEquals(3, e0.hits().size(),
                "E0 control: the original Blast row reaches its main target and the two neighbours only");
        Assertions.assertEquals(4, e1.hits().size(),
                "E1: Godslayer now reaches all four enemies");
        double e0Center = e0.baseOn(1);
        double e1Share = e1.baseOn(1);
        Assertions.assertTrue(e0Center > 0, "precondition: the control cast really dealt damage");
        Assertions.assertEquals(e0Center * 1.3, e1Share, 1e-6,
                "the main target's damage multiplier is raised by 30%");
        for (int i = 0; i < 4; i++) {
            Assertions.assertEquals(e1Share, e1.baseOn(i), 1e-6,
                    "E1 makes enemy " + i + " take the same main-target share");
            Assertions.assertEquals(e1.lossOn(i), e1.lossOn(1), 1e-6,
                    "and the settled HP loss is the same for every enemy");
        }
        Assertions.assertTrue(e1.lossOn(1) > e0.lossOn(1),
                "the settled damage on the aimed enemy is also larger, not only the raw base");
    }

    /** Casts the real slot-11 row, installed into SKILL, aimed at the second of four enemies. */
    private static Scene castAtSecondOfFour(int eidolon) {
        Character him = CharacterFactory.create(MYDEI, LEVEL, false, null, null, eidolon);
        List<Enemy> enemies = List.of(BattleFixture.monster(), BattleFixture.monster(),
                BattleFixture.monster(), BattleFixture.monster());
        Battle battle = BattleFixture.started(List.of(him), enemies, BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        int level = him.getSkills().get(SkillType.SKILL).getLevel();
        him.getSkills().put(SkillType.SKILL, new DefaultSkill(MYDEI, 11, level));

        Map<Integer, Damage> byEnemy = new LinkedHashMap<>();
        Map<Integer, Double> loss = new LinkedHashMap<>();
        List<Damage> all = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() != him || damage.getType() != DamageType.NORMAL || hpLoss <= 0) {
                return;
            }
            int index = enemies.indexOf(damage.getDefender());
            all.add(damage);
            byEnemy.put(index, damage);
            loss.merge(index, hpLoss, Double::sum);
        });
        SkillExecutor.execute(battle, him.getSkills().get(SkillType.SKILL), him, List.of(enemies.get(1)));
        battle.processRequests();
        return new Scene(all, byEnemy, loss);
    }

    private record Scene(List<Damage> hits, Map<Integer, Damage> byEnemy, Map<Integer, Double> loss) {
        double baseOn(int enemy) {
            Damage damage = byEnemy.get(enemy);
            return damage == null ? 0 : damage.getSkillBaseValue();
        }

        double lossOn(int enemy) {
            return loss.getOrDefault(enemy, 0.0);
        }

        void print(String label) {
            StringBuilder text = new StringBuilder("[mydei-E1] " + label + " hits=" + hits.size());
            for (int i = 0; i < 4; i++) {
                text.append(" ; enemy").append(i).append(" base=").append(baseOn(i))
                        .append(" loss=").append(lossOn(i));
            }
            System.out.println(text);
        }
    }
}
