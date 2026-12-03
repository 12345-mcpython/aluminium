package com.laosun.aluminium.test.content.characters.silverwolf;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1006 Silver Wolf, from her own file: the Ultimate's defence shred, measured as a fraction of the enemy's own defence.
 */
public class SilverWolfTest {
    private static final int SILVER_WOLF = 1006;
    private static final int LEVEL = 80;

    /**
     * Note: Exactly 45% of the enemy's own defence, and nothing at all until the Ultimate is cast.
     */
    @Test
    public void theUltimateShredsFortyFivePercentOfTheDefence() {
        Character silverWolf = CharacterFactory.create(SILVER_WOLF, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(silverWolf), List.of(enemy), fixed());
        battle.startBattle();
        double before = enemy.getAttribute(AttributeType.DEFENCE).get();
        Assertions.assertTrue(before > 0, "the fixture must have defence to shred: " + before);

        // A control: firing an unrelated event must not shred anything.
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, silverWolf, enemy, 0, 0));
        Assertions.assertEquals(0.0, (before - enemy.getAttribute(AttributeType.DEFENCE).get()) / before, 1e-9,
                "an unrelated event must not shred defence");

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, silverWolf, enemy, 0, 0));
        double after = enemy.getAttribute(AttributeType.DEFENCE).get();

        Assertions.assertEquals(0.45, (before - after) / before, 1e-6,
                "「使指定敌方单体防御力降低45.00%」 (lowers a designated single enemy's DEF by 45.00%) of its own defence: " + before + " -> " + after);
    }

    /**
     * 战技: 「添加 1 个场上我方目标持有属性的弱点，且该弱点对应属性的抗性降低 20%…若添加的是敌方目标原有属性的弱点，则不会触发
     * 对应属性的抗性降低效果」.
     *
     * <p>Measured as the settled hit, and the two arms differ in exactly one thing: whether the victim was ALREADY weak to
     * the party's element. Both arms take the Skill's own 10% all-type reduction, so the inserted arm settles
     * {@code (1 + 0.10 + 0.20) / (1 + 0.10)} of the already-weak arm's hit - the 20 points the insertion adds, nothing
     * else. An ice hit reads its own constant and stays put.
     */
    @Test
    public void theInsertedWeaknessLowersThatElementsResistance() {
        double quantumInserted = settledAfterSkill(DamageElement.QUANTUM, false);
        double quantumAlreadyWeak = settledAfterSkill(DamageElement.QUANTUM, true);
        Assertions.assertEquals(1.3 / 1.1, quantumInserted / quantumAlreadyWeak, 1e-9,
                "the insertion adds its own 20 points on top of the Skill's 10% all-type reduction: " + quantumInserted
                        + " vs " + quantumAlreadyWeak);

        double iceInserted = settledAfterSkill(DamageElement.ICE, false);
        double iceAlreadyWeak = settledAfterSkill(DamageElement.ICE, true);
        Assertions.assertEquals(1.0, iceInserted / iceAlreadyWeak, 1e-9,
                "「该弱点对应属性」 - only the element that was inserted moves; ice reads another constant");
    }

    /**
     * One Skill cast at a victim that is either already weak to the party's element or not, then one settled instance of
     * {@code element}. A fresh dummy and battle per arm, so nothing but the arm's premise differs.
     */
    private static double settledAfterSkill(DamageElement element, boolean alreadyWeak) {
        Character silverWolf = CharacterFactory.create(SILVER_WOLF, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        // alwaysRoll(0.0): every stated base chance lands (the Skill's 10% reduction carries one).
        Battle battle = new Battle(List.of(silverWolf), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        if (alreadyWeak) {
            enemy.addWeakness(DamageElement.QUANTUM);
        }
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.SKILL_CAST, silverWolf, enemy, 0, 0));
        battle.processRequests();
        Assertions.assertTrue(enemy.isWeakTo(DamageElement.QUANTUM),
                "precondition: party_first is Silver Wolf's own Quantum, so the victim ends the cast weak to it - inserted in"
                        + " one arm, already there in the other");
        return battle.applyDamage(enemy, new com.laosun.aluminium.damage.Damage(
                silverWolf, enemy, element, com.laosun.aluminium.enums.DamageType.NORMAL, 1000));
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}
