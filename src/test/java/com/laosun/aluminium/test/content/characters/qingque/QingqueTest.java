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

    private static final String WAN = "char:1201/jade_wan";
    private static final String TIAO = "char:1201/jade_tiao";
    private static final String TONG = "char:1201/jade_tong";

    /** Three suits are tracked separately and every draw keeps their sum equal to the declared total. */
    @Test
    public void suitsAreRandomAndTrackTheTileCount() {
        // The technique's two draws are random: over a handful of seeds the two tiles are not always the same suit.
        int different = 0;
        for (int seed = 0; seed < 20; seed++) {
            Character q = CharacterFactory.create(QINGQUE, LEVEL);
            Battle b = new Battle(List.of(q), List.of(BattleFixture.monster()), new Random(seed));
            b.markTechniqueUsed(q);
            b.startBattle();
            b.processRequests();
            int sum = suitSum(q);
            Assertions.assertEquals(2, sum, "technique draws two suit tiles");
            Assertions.assertEquals(sum, tilesOf(q), "the total resource is the sum of the three suits");
            if (Math.max(q.getResources().value(WAN), Math.max(q.getResources().value(TIAO),
                    q.getResources().value(TONG))) < 2) {
                different++;
            }
        }
        Assertions.assertTrue(different > 0, "the suit draw is actually random (some seeds give two different suits)");

        // Skill draw with one slot left: it adds exactly one suit tile, not two.
        Character qingque = CharacterFactory.create(QINGQUE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(qingque, CharacterFactory.create(ALLY, LEVEL)),
                List.of(enemy), BattleFixture.seeded());
        qingque.getResources().gain(WAN, 1);
        qingque.getResources().gain(TIAO, 1);
        qingque.getResources().gain(TONG, 1);
        qingque.getResources().gain("char:1201/jade_tile", 3);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST,
                qingque, enemy, 0, 0));
        Assertions.assertEquals(4, tilesOf(qingque), "skill draws up to 4");
        Assertions.assertEquals(4, suitSum(qingque), "suits stay in step with the count");
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST,
                qingque, enemy, 0, 0));
        Assertions.assertEquals(4, suitSum(qingque), "a full hand is not drawn into again");
    }

    /** The Ultimate replaces whatever hand she held with four tiles of ONE suit. */
    @Test
    public void ultFillsTheHandWithFourOfAKind() {
        Character qingque = CharacterFactory.create(QINGQUE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(qingque), List.of(enemy), fixed());
        qingque.getResources().gain(WAN, 1);
        qingque.getResources().gain(TIAO, 1);
        qingque.getResources().gain(TONG, 1);
        qingque.getResources().gain("char:1201/jade_tile", 3);
        battle.castImmediate(qingque.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA), qingque, List.of(enemy));
        battle.processRequests();
        int[] suits = {qingque.getResources().value(WAN), qingque.getResources().value(TIAO),
                qingque.getResources().value(TONG)};
        Assertions.assertEquals(4, suits[0] + suits[1] + suits[2], "total is 4");
        Assertions.assertEquals(4, Math.max(suits[0], Math.max(suits[1], suits[2])), "all four are one suit");
        Assertions.assertEquals(4, tilesOf(qingque), "and the total resource agrees");
    }

    /** A normal basic takes one tile from the least-positive suit (stable tie order), and only while she has tiles. */
    @Test
    public void basicUsesOneTileFromTheLeastPositiveSuit() {
        Character qingque = CharacterFactory.create(QINGQUE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(qingque), List.of(enemy), fixed());
        qingque.getResources().gain(WAN, 1);
        qingque.getResources().gain(TIAO, 2);
        qingque.getResources().gain(TONG, 1);
        qingque.getResources().gain("char:1201/jade_tile", 4);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.BASIC_ATTACK, qingque, enemy,
                1, 0.0, null, 1, 0, List.of(enemy)));
        Assertions.assertEquals(0, qingque.getResources().value(WAN), "tie of minimum 1 -> the stable first suit");
        Assertions.assertEquals(2, qingque.getResources().value(TIAO));
        Assertions.assertEquals(1, qingque.getResources().value(TONG));
        Assertions.assertEquals(3, tilesOf(qingque), "the total falls by one too");
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.BASIC_ATTACK, qingque, enemy,
                1, 0.0, null, 1, 0, List.of(enemy)));
        Assertions.assertEquals(0, qingque.getResources().value(TONG), "next the other one-tile suit");
        Assertions.assertEquals(2, qingque.getResources().value(TIAO), "the two-tile suit is not the minimum yet");
    }

    /** Four of one suit at her turn start -> consume all tiles, enter Hidden Hand, then exit after the enhanced basic. */
    @Test
    public void hiddenHandGrantsAttackEntersAndEndsAfterTheEnhancedBasic() {
        Character qingque = CharacterFactory.create(QINGQUE, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(qingque), List.of(enemy), fixed());
        qingque.getResources().gain(WAN, 4);
        qingque.getResources().gain("char:1201/jade_tile", 4);
        double baseAttack = qingque.getAttribute(AttributeType.ATTACK).baseValue();
        double attackBefore = qingque.getAttribute(AttributeType.ATTACK).get();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.TURN_START,
                qingque, qingque, 0, 0));
        Assertions.assertEquals(0, suitSum(qingque), "all jade tiles are spent");
        Assertions.assertEquals(0, tilesOf(qingque), "including the declared total");
        Assertions.assertTrue(qingque.getBuffManager().hasState("char:1201/hidden_hand"), "entered Hidden Hand");
        Assertions.assertEquals(8, qingque.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON).getSkillSlot(),
                "basic is replaced by 杠上开花！ (slot 8)");
        Assertions.assertEquals(baseAttack * 0.72,
                qingque.getAttribute(AttributeType.ATTACK).get() - attackBefore, 1e-6,
                "暗杠 raises ATK by 72%");
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.BASIC_ATTACK, qingque, enemy,
                1, 0.0, null, 8, 0, List.of(enemy)));
        Assertions.assertFalse(qingque.getBuffManager().hasState("char:1201/hidden_hand"),
                "Hidden Hand ends after 杠上开花！");
        Assertions.assertEquals(1, qingque.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON).getSkillSlot(),
                "and the ordinary basic is restored");
    }

    private static int suitSum(Character qingque) {
        return qingque.getResources().value(WAN) + qingque.getResources().value(TIAO)
                + qingque.getResources().value(TONG);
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
