package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 110's eidolon 2: "after casting the ultimate, ATK is increased by #1%, lasting 2 turns".
 *
 * <p>ATTACK is a FLAT attribute, so the share scales `baseValue()`, read after the battle starts (rounds 125 and 133).
 */
public class NumbyEidolonTest {
    private static final int WEARER = 1107;
    private static final int LEVEL = 80;

    @Test
    public void theSecondEidolonRaisesAttackAfterTheUltimate() {
        Character unit = CharacterFactory.create(WEARER, LEVEL);
        unit.setEidolonRank(2);   // 星魂 gated: the rule carries min_eidolon
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(unit), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        battle.setCurrentMove(new Signal(unit));
        battle.beforeMove();
        double before = unit.getAttribute(AttributeType.ATTACK).get();
        unit.getAttribute(AttributeType.ATTACK).baseValue();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, unit, enemy, 0, 0));
        double gain = unit.getAttribute(AttributeType.ATTACK).get() - before;
        double base = unit.getAttribute(AttributeType.ATTACK).baseValue();
        Assertions.assertEquals(0.3, gain / base, 1e-6,
                "share of the post-trigger base: base=" + base + " gain=" + gain);
    }
}