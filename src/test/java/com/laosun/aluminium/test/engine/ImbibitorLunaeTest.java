package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.data.TriggerTables;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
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
 * 1213 Dan Heng - Imbibitor Lunae, from his own file.
 *
 * <p>His talent is the same stackable-modifier shape Argenti's file already ships, and the ultimate's [逆鳞] is an ADD_STACK resource.
 * Round 11's "ADD_STACK lands nothing" was a bad escape in the TEST (鱾 is 鱾, not 鳞, "that character is not this one"); rounds 12's hand-built table and file-loaded
 * comparison settled it.
 */
public class ImbibitorLunaeTest {
    private static final int DHIL = 1213;
    private static final int LEVEL = 80;
    private static final String OUTROAR = "char:1213/exultation";
    private static final String SQUAMA = "char:1213/reverse_scale";

    /**
     * Note: "施放每段攻击后获得1层[亢心]…可叠加6层": the count reaches the cap and stops there.
     */
    @Test
    public void hisTalentStacksPerHitUpToTheCap() {
        Character dhil = CharacterFactory.create(DHIL, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(dhil), List.of(enemy), fixed());
        battle.startBattle();
        double boostBefore = dhil.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        for (int i = 0; i < 6; i++) {
            battle.castImmediate(dhil.getSkills().get(SkillType.COMMON), dhil, List.of(enemy));
        }
        Assertions.assertEquals(6, dhil.getBuffManager().stacksOf(OUTROAR),
                "\"gains 1 stack of Righteous Heart (【char:1213/exultation】) after each attack segment ... this effect can stack 6 times\" (「施放每段攻击后获得1层【char:1213/exultation】…该效果可以叠加6层」)");
        Assertions.assertTrue(dhil.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get() > boostBefore,
                "「使自身造成的伤害提高10.00%」 (raises its own DMG dealt by 10.00%) per stack");

        battle.castImmediate(dhil.getSkills().get(SkillType.COMMON), dhil, List.of(enemy));
        Assertions.assertEquals(6, dhil.getBuffManager().stacksOf(OUTROAR),
                "the seventh hit must not push past the cap");
    }


    private static Random fixed() {
        return BattleFixture.alwaysRoll(1.0);
    }
}