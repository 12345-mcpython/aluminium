package com.laosun.aluminium.test.content.characters.blackswan;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/** Black Swan's pre-enhancement Eidolon 6: each Arcana application may add one layer, once for that application. */
public class BlackSwanE6ArcanaEchoTest {
    private static final int BLACK_SWAN = 1307;
    private static final int LEVEL = 80;
    private static final String ARCA = "char:1307/arcana";

    @Test
    public void successfulRollAddsExactlyOneExtraLayerAndTheEchoDoesNotRollAgain() {
        Scene s = scene(6, 0.0);
        Assertions.assertEquals(2, s.applyOneArcana(),
                "one real application + the E6 echo's extra layer; the extra layer's own STACK_GAINED is guarded");
        Assertions.assertEquals(2, s.enemy.getBuffManager().stacksOf(ARCA),
                "no runaway recursion: two layers remain, not a stack-filling cascade");
    }

    @Test
    public void failedRollAndEidolonFiveLeaveTheApplicationAtOneLayer() {
        Assertions.assertEquals(1, scene(6, 0.51).applyOneArcana(),
                "a roll above the fixed 50% chance adds nothing");
        Assertions.assertEquals(1, scene(5, 0.0).applyOneArcana(),
                "Eidolon 5 has only the teammate-trigger clause, not this extra-layer clause");
    }

    @Test
    public void eachSeparateApplicationRollsAgain() {
        Scene s = scene(6, 0.0);
        for (int i = 0; i < 3; i++) {
            s.applyOneArcana();
        }
        Assertions.assertEquals(6, s.enemy.getBuffManager().stacksOf(ARCA),
                "three separate applications each add their own real layer plus one echo: 3 x (1 + 1) = 6; "
                        + "the guard is removed after each echo and does not swallow later gains");
    }

    @Test
    public void theRollIsAFixedChanceIgnoringEffectResistance() {
        Scene s = scene(6, 0.0);
        s.enemy.setAttribute(com.laosun.aluminium.enums.AttributeType.EFFECT_RESISTANCE,
                new com.laosun.aluminium.model.DoubleValue(10.0));
        Assertions.assertEquals(2, s.applyOneArcana(),
                "the extra layer is a fixed-chance rule roll, not a base-chance debuff application through RES");
    }

    private static Scene scene(int eidolon, double roll) {
        Character swan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        swan.setEidolonRank(eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(swan), List.of(enemy), new Random() {
            @Override
            public double nextDouble() {
                return roll;
            }
        });
        battle.processRequests();
        enemy.getBuffManager().removeState(ARCA);
        return new Scene(swan, enemy, battle);
    }

    private record Scene(Character swan, Enemy enemy, Battle battle) {
        int applyOneArcana() {
            enemy.getBuffManager().addBuff(new StackBuff(ARCA, 99, true, 50));
            battle.fireStackGained(enemy, ARCA);
            return enemy.getBuffManager().stacksOf(ARCA);
        }
    }
}
