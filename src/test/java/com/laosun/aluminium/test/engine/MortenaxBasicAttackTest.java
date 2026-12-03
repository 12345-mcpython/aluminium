package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.buff.TauntBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's 普攻: 「并使目标陷入嘲讽状态，持续 1 回合」 - the taunt lands on the enemy the swing was aimed at, and the
 * damage itself comes from the skill's own row (50% of Max HP at the doc's quoted level), not from a rule.
 */
public class MortenaxBasicAttackTest {
    private static final int MORTENAX = 1507;
    private static final int ALLY = 1210;
    private static final int LEVEL = 80;

    @Test
    public void herBasicAttackTauntsItsTarget() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.BASIC_ATTACK, mortenax, enemy, 1, 0.0));
        battle.processRequests();

        Assertions.assertEquals(1, enemy.getBuffManager().allBuffsOf(TauntBuff.class).size(),
                "「并使目标陷入嘲讽状态，持续 1 回合」");
    }

    @Test
    public void anAlliesBasicAttackDoesNot() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax, ally), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.BASIC_ATTACK, ally, enemy, 1, 0.0));
        battle.processRequests();

        Assertions.assertEquals(0, enemy.getBuffManager().allBuffsOf(TauntBuff.class).size(),
                "control: the clause is hers, not the party's");
    }
}
