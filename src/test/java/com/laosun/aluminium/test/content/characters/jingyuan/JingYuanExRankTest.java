package com.laosun.aluminium.test.content.characters.jingyuan;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1204 景元 奇缘星魂「万钧入盏，风静灯明」: cap 10→30, full hits act immediately,
 * and the enhancement raises damage plus the Skill/Ultimate extra hits.
 */
public class JingYuanExRankTest {
    private static final int JING_YUAN = 1204;
    private static final int LEVEL = 80;
    private static final String SEGMENTS = "internal:1204/attack_segments";
    private static final String ENHANCE = "char:1204/ex_enhance";

    @Test
    public void theExRankIsOptionalAndIndependentOfOrdinaryEidolons() {
        Character plain = CharacterFactory.create(JING_YUAN, LEVEL);
        Character withEx = CharacterFactory.create(JING_YUAN, LEVEL, true, null, null, 0, true);

        Assertions.assertFalse(plain.isExRank(), "plain assembly does not equip the EX rank");
        Assertions.assertTrue(withEx.isExRank(), "the EX rank is equipped independently at zero Eidolons");
        Assertions.assertEquals(0, plain.getEidolonRank());
        Assertions.assertEquals(0, withEx.getEidolonRank());
        Assertions.assertTrue(withEx.getTriggerTable().rulesFor(com.laosun.aluminium.enums.TriggerEvent.STACK_GAINED)
                        .stream().anyMatch(rule -> rule.id().equals("ex_full_lord_acts_immediately")),
                "the EX mechanics are merged into the equipped assembly");
        Assertions.assertFalse(plain.getTriggerTable().rulesFor(com.laosun.aluminium.enums.TriggerEvent.STACK_GAINED)
                        .stream().anyMatch(rule -> rule.id().startsWith("ex_")),
                "and they are absent from the unequipped assembly");
    }

    @Test
    public void theCeilingRisesToThirtyAndTheLordActsImmediatelyAtTheCap() {
        Board board = new Board(true);
        Summon lord = board.lord;
        Assertions.assertEquals(0, board.jingYuan.getBuffManager().stacksOf(SEGMENTS),
                "the character herself does not carry the lord's counter");
        Assertions.assertEquals(3, lord.getBuffManager().stacksOf(SEGMENTS));

        board.skill();
        Assertions.assertEquals(11, lord.getBuffManager().stacksOf(SEGMENTS),
                "one Skill grants the base 2 plus the enhanced extra 6 at opening 3 = 11 (past the old cap 10)");
        board.skill();
        Assertions.assertEquals(19, lord.getBuffManager().stacksOf(SEGMENTS));
        board.skill();
        Assertions.assertEquals(27, lord.getBuffManager().stacksOf(SEGMENTS));
        Assertions.assertNull(board.battle.getExtraTurnActor(), "27 has not reached the raised cap yet");
        board.skill();
        Assertions.assertEquals(30, lord.getBuffManager().stacksOf(SEGMENTS), "the raised cap is 30");
        Assertions.assertSame(lord, board.battle.getExtraTurnActor(),
                "the lord immediately gains an extra turn when its hits reach the cap");
    }

    @Test
    public void theEnhancementRaisesJingYuansDamageAndAddsUltimateHits() {
        Board board = new Board(true);
        Assertions.assertTrue(board.jingYuan.getBuffManager().hasState(ENHANCE),
                "battle start grants the enhancement");
        Assertions.assertEquals(2.4, board.jingYuan.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "EX param #2 = 2.4 is the authored all-damage boost");

        board.ultimate();
        Assertions.assertEquals(18, board.lord.getBuffManager().stacksOf(SEGMENTS),
                "opening 3 + base ultimate 3 + EX ultimate 12 = 18");
    }

    @Test
    public void withoutTheExRankTheOldTenHitCapRemains() {
        Board board = new Board(false);
        for (int i = 0; i < 4; i++) {
            board.skill();
        }
        Assertions.assertEquals(10, board.lord.getBuffManager().stacksOf(SEGMENTS),
                "the unequipped kit still caps attack segments at ten");
        Assertions.assertNull(board.battle.getExtraTurnActor(), "and no EX immediate action fires");
        Assertions.assertFalse(board.jingYuan.getBuffManager().hasState(ENHANCE));
    }

    private static final class Board {
        final Character jingYuan;
        final Enemy enemy = BattleFixture.dummy();
        final Battle battle;
        final Summon lord;

        Board(boolean exRank) {
            jingYuan = CharacterFactory.create(JING_YUAN, LEVEL, true, null, null, 0, exRank);
            battle = new Battle(new ArrayList<>(List.of(jingYuan)), new ArrayList<>(List.of(enemy)),
                    BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
            lord = battle.summonsOf(jingYuan).stream().filter(s -> s.getName().equals("神君")).findFirst().orElseThrow();
        }

        void skill() {
            battle.castImmediate(jingYuan.getSkills().get(SkillType.SKILL), jingYuan, List.of(enemy));
            battle.processRequests();
        }

        void ultimate() {
            battle.castImmediate(jingYuan.getSkills().get(SkillType.ULTRA), jingYuan, List.of(enemy));
            battle.processRequests();
        }
    }
}
