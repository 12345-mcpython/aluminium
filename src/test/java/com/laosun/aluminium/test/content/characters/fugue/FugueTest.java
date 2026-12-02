package com.laosun.aluminium.test.content.characters.fugue;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1225 Fugue, from her own file: the Foxian Prayer mark and the four things it drives.
 */
public class FugueTest {
    private static final int FUGUE = 1225;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * Note: The Skill marks the ally, puts [炽灼] on HER, and hands the ally 30% Break Effect -- a share, so it is compared with her own base.
     */
    @Test
    public void theSkillMarksTheAllyAndHandsOverBreakEffect() {
        Character fugue = CharacterFactory.create(FUGUE, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(fugue, ally), List.of(enemy), fixed());
        battle.startBattle();
        double before = ally.getAttribute(AttributeType.BREAKING_EFFECT).get();

        battle.castImmediate(fugue.getSkills().get(SkillType.SKILL), fugue, List.of(ally));

        Assertions.assertTrue(ally.getBuffManager().hasState("char:1225/fox_prayer"),
                "「使指定我方单体获得【char:1225/fox_prayer】」 (grants a designated single ally [char:1225/fox_prayer])");
        Assertions.assertTrue(fugue.getBuffManager().hasState("char:1225/scorching"),
                "「并使自身进入【char:1225/scorching】状态」 (and puts herself into the Torrid Scorch state) -- on HERSELF");
        Assertions.assertEquals(0.3, ally.getAttribute(AttributeType.BREAKING_EFFECT).get() - before, 1e-6,
                "「持有【char:1225/fox_prayer】的我方目标，击破特攻提高30%」 (an ally holding [char:1225/fox_prayer] gets 30% more Break Effect)");
    }

    /**
     * Note: The reaction: the mark is on the ATTACKER, and the shredded enemy is the one attacked.
     */
    @Test
    public void theDefenceShredNeedsAMarkedAttacker() {
        double unmarked = defenceLoss(false);
        double marked = defenceLoss(true);

        Assertions.assertEquals(0.0, unmarked, 1e-9,
                "「持有【char:1225/fox_prayer】的我方目标每次施放攻击时」 (every time an ally holding [char:1225/fox_prayer] casts an attack) -- unmarked, nothing");
        Assertions.assertEquals(0.18, marked, 1e-6,
                "「使受到攻击的敌方目标防御力降低18%」 (lowers the attacked enemy target's DEF by 18%) of the enemy's own defence");
    }

    /**
     * Note: The technique advances her by 40%: round 216's recipe says the remaining wait becomes 0.6 of what it was.
     */
    @Test
    public void theTechniqueLeavesSixtyPercentOfTheWait() {
        Character fugue = CharacterFactory.create(FUGUE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(fugue), List.of(enemy), fixed());
        battle.markTechniqueUsed(fugue);
        battle.startBattle();
        double after = remaining(battle, fugue);
        // The battle start already applied the advance; re-derive what it was by inverting the documented fraction.
        Assertions.assertTrue(after >= 0, "the queue must hold her: " + after);

        Character plain = CharacterFactory.create(FUGUE, LEVEL);
        Enemy plainEnemy = BattleFixture.monster();
        Battle plainBattle = new Battle(List.of(plain), List.of(plainEnemy), fixed());
        plainBattle.startBattle();
        double untouched = remaining(plainBattle, plain);

        Assertions.assertEquals(0.6, after / untouched, 0.02,
                "「进入战斗后忘归人行动提前40%」 (after entering battle, Fugue (忘归人) advances her action by 40%): " + untouched + " -> " + after);
    }

    /**
     * The enemy's defence drop after one attack by an ally, marked or not.
     */
    private static double defenceLoss(boolean mark) {
        Character fugue = CharacterFactory.create(FUGUE, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(fugue, ally), List.of(enemy), fixed());
        battle.startBattle();
        double before = enemy.getAttribute(AttributeType.DEFENCE).get();
        if (mark) {
            battle.castImmediate(fugue.getSkills().get(SkillType.SKILL), fugue, List.of(ally));
            before = enemy.getAttribute(AttributeType.DEFENCE).get();
        }
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        double after = enemy.getAttribute(AttributeType.DEFENCE).get();
        return (before - after) / before;
    }

    /**
     * The unit's remaining wait, read off the queue's public snapshot (round 216's recipe).
     */
    private static double remaining(Battle battle, Character unit) {
        for (Signal signal : battle.queue().snapshot()) {
            if (signal.getCanHit() == unit) {
                return battle.queue().getTimeRemaining(signal);
            }
        }
        throw new IllegalStateException("the unit is not in the action queue");
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}
