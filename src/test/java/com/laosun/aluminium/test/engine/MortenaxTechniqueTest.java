package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.buff.TauntBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's 秘技: 「进入战斗后，使敌方全体陷入嘲讽状态，持续 1 回合，并使自身受到的伤害降低 90%，持续 2 回合」.
 *
 * <p>Taunt is a state on the ENEMY (read by the targeting policy), and the reduction is a damage-taken modifier - so the check
 * is two consequences: every enemy carries the taunt, and the same instance settles at a tenth on him.
 */
public class MortenaxTechniqueTest {
    private static final int MORTENAX = 1507;
    private static final int LEVEL = 80;

    /**
     * The random source always rolls 0.0: the taunt goes through the debuff RESIST pipeline with a 100% BASE chance, and
     * the monster's own effect RES puts the effective chance below a seeded 0.73 roll (measured: the taunt was simply
     * resisted). Both damage arms still crit identically, so the ratio is unaffected.
     */
    @Test
    public void theTechniqueTauntsEveryoneAndSoftensHim() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        List<Enemy> foes = List.of(BattleFixture.monster(), BattleFixture.monster());
        Battle battle = new Battle(List.of(mortenax), foes, BattleFixture.alwaysRoll(0.0));
        battle.markTechniqueUsed(mortenax);
        battle.startBattle();
        battle.processRequests();

        for (Enemy foe : foes) {
            Assertions.assertEquals(1, foe.getBuffManager().allBuffsOf(TauntBuff.class).size(),
                    "「使敌方全体陷入嘲讽状态，持续 1 回合」");
        }

        double softened = taken(1_000, true);
        double plain = taken(1_000, false);
        Assertions.assertEquals(0.1, softened / plain, 1e-9,
                "「自身受到的伤害降低 90%」 - the same instance settles at a tenth (" + softened + " vs " + plain + ")");
    }

    /** The settled amount of one instance aimed at him, in a fresh battle with or without the technique declared. */
    private static double taken(double base, boolean technique) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy foe = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(foe), BattleFixture.alwaysRoll(0.0));
        if (technique) {
            battle.markTechniqueUsed(mortenax);
        }
        battle.startBattle();
        battle.processRequests();
        return battle.applyDamage(mortenax, new Damage(foe, mortenax, DamageElement.FIRE, DamageType.NORMAL, base));
    }
}
