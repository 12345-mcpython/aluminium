package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1412's eidolon 1: "a character holding [军功] ignores 16% of the target's defence when dealing damage".
 *
 * <p>The clause mirrors its own gate: same event, same target, same length. Two ways -- with the gating skill cast the
 * marked unit ignores the stated share, and without it nothing is stated.
 */
public class KephaleEidolonTest {
    private static final int OWNER = 1412;   // the marked ally is the Skill's target
    private static final int ALLY = 1210;
    private static final int LEVEL = 80;
    private static final double EPS = 1e-9;
    private static final int RANK = 1;

    @Test
    public void theMarkedUnitIgnoresItsShareOfDefence() {
        Assertions.assertEquals(0.16, marked(true), EPS, "a character holding [char:1412/merit] (Military Merit) ignores 16% of the target's defence when dealing damage");
        Assertions.assertEquals(0.0, marked(false), EPS, "without the gate nothing is stated");
    }

    /**
     * The candidate's DEFENCE_IGNORE with and without the gating cast.
     */
    private static double marked(boolean gated) {
        Character owner = CharacterFactory.create(OWNER, LEVEL, true, null, null, RANK);
        Character partner = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(owner, partner), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        Character candidate = false ? owner : partner;
        if (gated) {
            battle.castImmediate(owner.getSkills().get(SkillType.SKILL), owner, List.of(partner));
        }
        return candidate.getAttribute(AttributeType.DEFENCE_IGNORE).get()
                - candidate.getAttribute(AttributeType.DEFENCE_IGNORE).baseValue();
    }
}
