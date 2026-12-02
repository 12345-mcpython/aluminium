package com.laosun.aluminium.test.battle;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 「阿哈时刻」 opens on <b>any</b> Elation-skill cast - an engine fact, not one character's rule.
 *
 * <p><b>Why this test exists.</b> The moment used to be opened by content: 1513's {@code elation_moment_start} and 1511's
 * {@code moment_starts_with_an_elation_skill}. The corpus has 13 files whose casts are {@code ElationDamage}, so a party without
 * those two had no moment at all, and every 「阿哈时刻期间」 clause (cone 20023's buffs, 1501's trace, 1511's damage total) read
 * false with no symptom. The character in this test is 1503, which never stated the rule and therefore never had a moment.
 */
public class ElationMomentIsSystemTest {

    private static final int LEVEL = 80;
    private static final String MOMENT = "elation:aha_instant";

    /** A character that states NO moment rule still opens it, because the engine does it on every Elation cast. */
    @Test
    public void anElationSkillOpensTheMomentEvenWhenTheFileNeverSaysSo() {
        Board board = new Board(1503);
        Assertions.assertFalse(board.caster.getBuffManager().hasState(MOMENT), "precondition: not open before the cast");

        board.castElationSkill();

        Assertions.assertTrue(board.caster.getBuffManager().hasState(MOMENT),
                "the moment is a system fact: 1503's file never states it");
    }

    /** A cast that is NOT an Elation skill opens nothing: the gate is the cast's own category. */
    @Test
    public void anOrdinaryCastOpensNothing() {
        Board board = new Board(1503);

        board.castCommon();

        Assertions.assertFalse(board.caster.getBuffManager().hasState(MOMENT), "a plain attack is not a moment");
    }

    /** Opening twice does not stack or extend: the engine leaves an open moment alone. */
    @Test
    public void aSecondElationCastLeavesTheOpenMomentAlone() {
        Board board = new Board(1503);
        board.castElationSkill();

        board.castElationSkill();

        Assertions.assertTrue(board.caster.getBuffManager().hasState(MOMENT), "still open");
    }

    // ==================================================================

    private static final class Board {
        private final Character caster;
        private final Battle battle;

        private Board(int cid) {
            caster = CharacterFactory.create(cid, LEVEL);
            List<Enemy> foes = new ArrayList<>();
            foes.add(BattleFixture.monster());
            battle = new Battle(new ArrayList<>(List.of(caster)), foes, BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
        }

        private void castElationSkill() {
            battle.castImmediate(caster.getSkills().get(SkillType.ELATION_SKILL), caster,
                    new ArrayList<>(battle.enemies()));
            battle.processRequests();
        }

        private void castCommon() {
            battle.castImmediate(caster.getSkills().get(SkillType.COMMON), caster,
                    List.of(battle.enemies().getFirst()));
            battle.processRequests();
        }
    }
}
