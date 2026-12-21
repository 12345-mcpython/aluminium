package com.laosun.aluminium.test.content.characters.blackswan;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * Black Swan's enhanced (强化后) extra-layer clauses:
 *
 * <ul>
 *   <li>Ultimate: 「每陷入1层【奥迹】时，有50%的固定概率使本次叠加层数额外提高1层」 — only while 【揭露】 is on the target.</li>
 *   <li>Eidolon 6: 「每当黑天鹅使敌方目标陷入1层【奥迹】时，使本次叠加层数额外提高1层」 — deterministic, replacing the old 50% roll.</li>
 * </ul>
 *
 * <p>Both listen to {@code STACK_GAINED} and guard their own extra layer from re-entering; when both are
 * present they each add one (base 1 + chance 0/1 + E6 1), as the raw AddDOT template does.
 */
public class BlackSwanE6ArcanaEchoTest {
    private static final int BLACK_SWAN = 1307;
    private static final int LEVEL = 80;
    private static final String ARCA = "char:1307/arcana";
    private static final String EPI = "char:1307/epiphany";

    @Test
    public void eidolonSixAddsExactlyOneExtraLayerAndTheEchoDoesNotRollAgain() {
        Scene s = scene(6, 0.0, false);
        Assertions.assertEquals(2, s.applyOneArcana(),
                "E6: one real application + its deterministic extra layer = 2");
        Assertions.assertEquals(2, s.enemy.getBuffManager().stacksOf(ARCA),
                "the extra layer's own STACK_GAINED is guarded: no runaway cascade");
    }

    @Test
    public void eidolonFiveHasNoDeterministicExtraLayer() {
        Assertions.assertEquals(1, scene(5, 0.0, false).applyOneArcana(),
                "E5 has no E6 extra-layer rule");
    }

    @Test
    public void everySeparateApplicationAddsItsOwnExtraLayer() {
        Scene s = scene(6, 0.0, false);
        for (int i = 0; i < 3; i++) {
            s.applyOneArcana();
        }
        Assertions.assertEquals(6, s.enemy.getBuffManager().stacksOf(ARCA),
                "three separate applications: each gets its own +1 (the guard is removed after each echo)");
    }

    @Test
    public void epiphanyAloneGivesAFiftyPercentFixedChanceOfOneExtraLayer() {
        Assertions.assertEquals(2, scene(0, 0.0, true).applyOneArcana(),
                "E0 + Epiphany + roll 0: one base layer + one chance extra = 2");
        Assertions.assertEquals(1, scene(0, 0.9, true).applyOneArcana(),
                "E0 + Epiphany + roll 0.9: the 50% fixed chance fails, only the base layer");
        Assertions.assertEquals(1, scene(0, 0.0, false).applyOneArcana(),
                "E0 without Epiphany: no chance extra even on a roll of 0");
    }

    @Test
    public void eidolonSixAndEpiphanyEachAddTheirOwnExtraLayer() {
        Assertions.assertEquals(3, scene(6, 0.0, true).applyOneArcana(),
                "E6 + Epiphany + successful roll: 1 base + 1 chance + 1 E6 = 3");
        Assertions.assertEquals(2, scene(6, 0.9, true).applyOneArcana(),
                "E6 + Epiphany + failed roll: 1 base + 1 E6 = 2");
    }

    @Test
    public void theFiftyPercentChanceIgnoresEffectResistance() {
        Scene s = scene(0, 0.0, true);
        s.enemy.setAttribute(com.laosun.aluminium.enums.AttributeType.EFFECT_RESISTANCE,
                new com.laosun.aluminium.model.DoubleValue(10.0));
        Assertions.assertEquals(2, s.applyOneArcana(),
                "the 50% is a fixed-chance rule roll, and the seeded base layer carries no base-chance check");
    }

    private static Scene scene(int eidolon, double roll, boolean epiphany) {
        Character swan = CharacterFactory.create(BLACK_SWAN, LEVEL);
        swan.setEidolonRank(eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.battle(List.of(swan), List.of(enemy), new Random() {
            @Override
            public double nextDouble() {
                return roll;
            }
        });
        if (epiphany) {
            enemy.getBuffManager().addBuff(new StateBuff(EPI, 2));
        }
        return new Scene(enemy, battle);
    }

    private record Scene(Enemy enemy, Battle battle) {
        int applyOneArcana() {
            enemy.getBuffManager().addBuff(new StackBuff(ARCA, 99, true, 500));
            battle.fireStackGained(enemy, ARCA);
            return enemy.getBuffManager().stacksOf(ARCA);
        }
    }
}
