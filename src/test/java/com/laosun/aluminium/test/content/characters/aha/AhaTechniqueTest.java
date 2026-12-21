package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 秘技 一场「欢愉」的预谋 (槽 7): 「…进入战斗后使阿哈立即获得 1 个固定计入 20 点笑点的额外回合，该回合不消耗笑点。」
 *
 * <p><b>What this judge covers.</b> The technique gate, the extra turn, and the frozen twenty-point laugh count.
 * Without the technique state neither the turn nor the count may appear.
 *
 * <p>It also does not cover the out-of-battle half (the field, 【视错】, enemies not noticing the party): that is the overworld,
 * the same boundary {@code Maze} effects live behind.
 */
public class AhaTechniqueTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;

    /** 「进入战斗后使阿哈立即获得 1 个额外回合」: the queue owes Aha one before anybody acts. */
    @Test
    public void theTechniqueOwesAhaAnExtraTurnAtBattleStart() {
        Board board = new Board();

        Assertions.assertSame(board.aha, board.battle.getExtraTurnActor(),
                "the extra turn is Aha's - 「使阿哈立即获得 1 个额外回合」");
    }

    /** 「固定计入 20 点笑点的额外回合」: the count is 20 whatever the party pool holds - here, nothing. */
    @Test
    public void theExtraTurnCountsATwentyPointPunchline() {
        Board board = new Board();

        Assertions.assertEquals(0.0, board.battle.partyResourceValue("elation:punchline"), 1e-9,
                "precondition: the party pool is empty, so 20 cannot be read off it");
        Assertions.assertEquals(20, board.battle.countedLaughPoints(),
                "「固定计入 20 点笑点」: the frozen count is the number the sentence states");
    }

    /** The control: without Aha's technique rule the queue owes nothing. Nothing else in this file grants one at start. */
    @Test
    public void theExtraTurnIsNotGrantedByAnyOtherClause() {
        Board board = new Board();

        // The control: the same Aha, with her technique switched off, gets nothing from the technique rule.
        Character withoutTechnique = CharacterFactory.create(AHA, LEVEL);
        Battle off = new Battle(List.of(withoutTechnique), List.of(BattleFixture.monster()), BattleFixture.seeded());
        off.startBattle();
        off.processRequests();
        Assertions.assertNull(off.getExtraTurnActor(), "no declared technique, no extra turn");
        Assertions.assertEquals(0, off.countedLaughPoints(), "and no frozen twenty-point punchline");

        // An unrelated character with every technique declared also grants none.
        Battle other = BattleFixture.started(new ArrayList<>(List.of(CharacterFactory.create(1001, LEVEL))),
                new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.seeded());
        other.processRequests();

        Assertions.assertNull(other.getExtraTurnActor(),
                "an unrelated character never grants one, so the pending turn above is this clause's");
        Assertions.assertSame(board.aha, board.battle.getExtraTurnActor(), "precondition: Aha's board does owe one");
    }

    // ==================================================================

    private static final class Board {
        private final Character aha;
        private final Battle battle;

        private Board() {
            aha = CharacterFactory.create(AHA, LEVEL);
            List<Enemy> foes = new ArrayList<>();
            foes.add(BattleFixture.monster());
            battle = new Battle(List.of(aha), foes, BattleFixture.seeded());
            battle.markTechniqueUsed(aha);
            battle.startBattle();
            battle.processRequests();
        }
    }
}
