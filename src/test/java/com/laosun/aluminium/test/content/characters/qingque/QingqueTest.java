package com.laosun.aluminium.test.content.characters.qingque;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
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
 * 1201 Qingque, from her own file: the tile COUNT (whose suits are flattened) and the Skill's self damage boost.
 */
public class QingqueTest {
    private static final int QINGQUE = 1201;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * Note: The count: one per TEAMMATE's turn start, two from the technique, and the document's cap of four enforced by exceeding it.
     */
    @Test
    public void theTileCountFollowsTheDocumentAndStopsAtFour() {
        Character qingque = CharacterFactory.create(QINGQUE, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(qingque, ally), List.of(enemy), fixed());

        Assertions.assertEquals(0, tilesOf(qingque), "the document states no initial value, so it starts at 0");
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.TURN_START, ally, enemy, 0, 0));
        Assertions.assertEquals(1, tilesOf(qingque), "「我方目标回合开始时…随机抽取1张」 (at the start of one of our targets' turns ... draws 1 tile at random)");
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.TURN_START, qingque, enemy, 0, 0));
        Assertions.assertEquals(1, tilesOf(qingque),
                "the gate is `actor is_other_ally`: her OWN turn start adds nothing (the document's wording is ambiguous and the rule says so)");

        for (int i = 0; i < 6; i++) {
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.TURN_START, ally, enemy, 0, 0));
        }
        Assertions.assertEquals(4, tilesOf(qingque),
                "「最多持有4张琼玉牌」 (holds at most 4 jade tiles) -- eight draws must still read four");
    }

    /**
     * Note: The technique's two tiles, only when the technique was declared.
     */
    @Test
    public void theTechniqueDrawsTwoTiles() {
        Character qingque = CharacterFactory.create(QINGQUE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(qingque), List.of(enemy), fixed());
        battle.markTechniqueUsed(qingque);

        battle.startBattle();

        Assertions.assertEquals(2, tilesOf(qingque), "「进入战斗时青雀会抽取2张琼玉牌」 (when entering battle, Qingque draws 2 jade tiles)");
    }

    /**
     * Note: The Skill's self damage boost, capped at the document's four stacks.
     */
    @Test
    public void theSkillRaisesHerOwnDamageUpToFourStacks() {
        Character qingque = CharacterFactory.create(QINGQUE, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(qingque, ally), List.of(enemy), fixed());
        double before = qingque.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        for (int i = 0; i < 5; i++) {
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, qingque, enemy, 0, 0));
        }

        Assertions.assertEquals((0.28 + 0.10) * 4,
                qingque.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get() - before, 1e-6,
                "28% base + 10% from the 听牌 trace = 38% per stack, stacking to at most 4 stacks");
    }

    /** 行迹 争番: one skill point back, once per battle; 抢杠: +10% SPD after the enhanced basic. */
    @Test
    public void tracesRefundSkillPointsAndSpeedUpAfterTheEnhancedBasic() {
        Character qingque = CharacterFactory.create(QINGQUE, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(qingque, ally), List.of(enemy), fixed());
        int before = battle.getSkillPoints();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, qingque, enemy, 0, 0));
        Assertions.assertEquals(before + 1, battle.getSkillPoints(), "争番: the first Skill restores 1 skill point");
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, qingque, enemy, 0, 0));
        Assertions.assertEquals(before + 1, battle.getSkillPoints(), "once per battle: the second Skill restores none");

        double speedBefore = qingque.getAttribute(AttributeType.SPEED).get();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.BASIC_ATTACK, qingque, enemy,
                1, 0.0, null, 8, 0, List.of(enemy)));
        Assertions.assertEquals(speedBefore * 0.10,
                qingque.getAttribute(AttributeType.SPEED).get() - speedBefore, 1e-6,
                "抢杠: after the enhanced Basic (skill 8) her SPD rises by 10% for 1 turn");
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.BASIC_ATTACK, qingque, enemy,
                1, 0.0, null, 1, 0, List.of(enemy)));
        Assertions.assertEquals(speedBefore * 0.10,
                qingque.getAttribute(AttributeType.SPEED).get() - speedBefore, 1e-6,
                "an ordinary basic (skill 1) does not add another speed boost");
    }

    /** 战技:「施放该战技后，本回合不会结束」 - a free turn is scheduled for her. */
    @Test
    public void theSkillSchedulesAFreeTurn() {
        Character qingque = CharacterFactory.create(QINGQUE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(qingque), List.of(enemy), fixed());
        Assertions.assertFalse(battle.queue().hasPendingExtraTurn(), "precondition: no free turn");
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, qingque, enemy, 0, 0));
        Assertions.assertTrue(battle.queue().hasPendingExtraTurn(),
                "施放战技后，本回合不会结束 = EXTRA_TURN for Qingque");
    }

    /**
     * The declared resource's value, read through the combatant's own manager.
     */
    private static int tilesOf(Character qingque) {
        return qingque.getResources().get("char:1201/jade_tile").getValue();
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}
