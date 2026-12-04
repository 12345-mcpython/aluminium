package com.laosun.aluminium.test.content.characters.trailblazer;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 8007 / 8008 (Remembrance Trailblazer), Eidolon 1: 「持有【迷迷的声援】的我方目标暴击率提高 10%。当我方目标持有【迷迷的声援】时，
 * 【迷迷的声援】的效果对该目标的忆灵/忆师也生效，该效果不可叠加。」
 *
 * <p>The modifier carries a live gate, so it only exists while the CARRIER really holds the support: the control is the same
 * cast one rank lower, where the clause is absent.
 *
 * <p><b>What the second half needed.</b> The support's EFFECT is the state plus the +10% CRIT, so "it also applies to that
 * target's memosprite / memosprite-master" means all of it reaches both. Measured before this round: the memosprite got the
 * state (and therefore the 28% rider) but NOT the +10% CRIT, and the master got nothing at all - the engine had no selector
 * that could name "the unit that summoned the chosen one".
 */
public class MemoryTrailblazerSupportTest {
    private static final int LEVEL = 80;
    private static final int ALLY = 1002;
    /** An ally that owns a memosprite, so both halves of the sentence exist at once. */
    private static final int MEMOSPRITE_OWNER = 1402;

    @Test
    public void theSupportedAllyCritsMoreAtTheFirstEidolon() {
        for (int cid : new int[]{8007, 8008}) {
            Assertions.assertEquals(0.0, critGain(cid, 0), 1e-9,
                    "cid " + cid + ": control, the clause is Eidolon 1");
            Assertions.assertEquals(0.1, critGain(cid, 1), 1e-9,
                    "cid " + cid + ": 「持有迷迷的声援的我方目标暴击率提高10%」");
        }
    }

    /**
     * 星魂 1, second half: 「该效果对该目标的忆灵/忆师也生效」 - the support the Skill hands to an ally also lands on that
     * ally's memosprite, so the memosprite's own damage pays the 28% rider.
     */
    @Test
    public void theSupportAlsoReachesTheAllysMemosprite() {
        for (int cid : new int[]{8007, 8008}) {
            Assertions.assertEquals(0.0, memRider(cid, 0), 1e-9, "cid " + cid + ": control, the clause is Eidolon 1");
            Assertions.assertEquals(0.28, memRider(cid, 1), 1e-9, "cid " + cid + ": the memosprite pays the 28% rider");
        }
    }

    /**
     * The half the state alone did not carry: the sentence says the support's EFFECT reaches the memosprite, and the effect is
     * the state plus the +10% CRIT. Measured before this round: {@code memCritGain=0.0}.
     */
    @Test
    public void theMemospriteCritsMoreToo() {
        for (int cid : new int[]{8007, 8008}) {
            MemospriteArm control = memospriteArm(cid, 0);
            MemospriteArm eidolon1 = memospriteArm(cid, 1);
            Assertions.assertFalse(control.holds(), "cid " + cid + ": control, the clause is Eidolon 1");
            Assertions.assertEquals(0.0, control.critGain(), 1e-9, "cid " + cid + ": control");
            Assertions.assertTrue(eidolon1.holds(), "cid " + cid + ": the memosprite holds 【迷迷的声援】");
            Assertions.assertEquals(0.1, eidolon1.critGain(), 1e-9,
                    "cid " + cid + ": 「【迷迷的声援】的效果对该目标的忆灵也生效」");
        }
    }

    /**
     * 「忆师」: the Skill aimed AT the memosprite itself, so "that target's master" is the character who summoned it. This is
     * the arm that needed the engine's {@code target_master} selector.
     */
    @Test
    public void theSupportAlsoReachesTheAllysMaster() {
        for (int cid : new int[]{8007, 8008}) {
            MemospriteArm control = masterArm(cid, 0);
            MemospriteArm eidolon1 = masterArm(cid, 1);
            Assertions.assertFalse(control.holds(), "cid " + cid + ": control, the clause is Eidolon 1");
            Assertions.assertEquals(0.0, control.critGain(), 1e-9, "cid " + cid + ": control");
            Assertions.assertTrue(eidolon1.holds(), "cid " + cid + ": the master holds 【迷迷的声援】 too");
            Assertions.assertEquals(0.1, eidolon1.critGain(), 1e-9,
                    "cid " + cid + ": 「【迷迷的声援】的效果对该目标的忆师也生效」");
        }
    }

    /**
     * 「该效果不可叠加」: a second cast on the same ally must not pay a second +10%, on either the ally or its memosprite.
     */
    @Test
    public void theSupportDoesNotStack() {
        for (int cid : new int[]{8007, 8008}) {
            Field f = fieldWithMemosprite(cid, 1);
            Assertions.assertTrue(castOn(f, f.aglaea()), "precondition: the first Skill lands on the ally");
            f.battle().processRequests();
            double allyAfterFirst = f.aglaea().getAttribute(AttributeType.CRIT_CHANCE).get();
            double memAfterFirst = f.mem().getAttribute(AttributeType.CRIT_CHANCE).get();
            Assertions.assertTrue(castOn(f, f.aglaea()), "precondition: the second Skill lands on the same ally");
            f.battle().processRequests();
            Assertions.assertEquals(0.0, f.aglaea().getAttribute(AttributeType.CRIT_CHANCE).get() - allyAfterFirst, 1e-9,
                    "cid " + cid + ": 「该效果不可叠加」 - the ally keeps one +10%");
            Assertions.assertEquals(0.0, f.mem().getAttribute(AttributeType.CRIT_CHANCE).get() - memAfterFirst, 1e-9,
                    "cid " + cid + ": 「该效果不可叠加」 - the memosprite keeps one +10%");
        }
    }

    /**
     * The live gate must ask the unit the modifier SITS ON. It used to ask the rule owner (the Trailblazer, who never holds
     * the support), so the +10% was swept off at the carrier's very next turn boundary while the carrier still held the state -
     * measured: {@code afterAllyTurnBoundary aglaeaCritGain=0.0 aglaeaHolds=true}.
     */
    @Test
    public void theBoostLivesAsLongAsTheSupportDoes() {
        for (int cid : new int[]{8007, 8008}) {
            Field f = fieldWithMemosprite(cid, 1);
            double allyBefore = f.aglaea().getAttribute(AttributeType.CRIT_CHANCE).get();
            double memBefore = f.mem().getAttribute(AttributeType.CRIT_CHANCE).get();
            Assertions.assertTrue(castOn(f, f.aglaea()), "precondition: the Skill lands on the ally");
            f.battle().processRequests();
            // The gate is asked at the carrier's turn boundary; the support is still on, so the boost must survive it.
            f.aglaea().getBuffManager().beforeMove();
            f.mem().getBuffManager().beforeMove();
            Assertions.assertTrue(f.aglaea().getBuffManager().hasState("char:" + cid + "/mimi_support"),
                    "precondition: the ally still holds 【迷迷的声援】");
            Assertions.assertTrue(f.mem().getBuffManager().hasState("char:" + cid + "/mimi_support"),
                    "precondition: the memosprite still holds 【迷迷的声援】");
            Assertions.assertEquals(0.1, f.aglaea().getAttribute(AttributeType.CRIT_CHANCE).get() - allyBefore, 1e-9,
                    "cid " + cid + ": the ally's +10% outlives the turn boundary");
            Assertions.assertEquals(0.1, f.mem().getAttribute(AttributeType.CRIT_CHANCE).get() - memBefore, 1e-9,
                    "cid " + cid + ": the memosprite's +10% outlives the turn boundary");
        }
    }

    /** What one arm measured: does the unit hold the support, and how much CRIT did it gain. */
    private record MemospriteArm(boolean holds, double critGain) {
    }

    /** A battlefield with the Trailblazer, an ally, and that ally's memosprite already on the field. */
    private record Field(Battle battle, Character trailblazer, Character aglaea, Summon mem,
                         com.laosun.aluminium.entity.Enemy enemy) {
    }

    private static Field fieldWithMemosprite(int cid, int eidolon) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Character aglaea = CharacterFactory.create(MEMOSPRITE_OWNER, LEVEL);
        com.laosun.aluminium.entity.Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(trailblazer, aglaea),
                List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(aglaea.getSkills().get(SkillType.SKILL), aglaea,
                List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Summon mem = battle.memospriteOf(aglaea);
        Assertions.assertNotNull(mem, "precondition: the ally's memosprite is on the field");
        return new Field(battle, trailblazer, aglaea, mem, enemy);
    }

    private static boolean castOn(Field f, com.laosun.aluminium.entity.CanHit target) {
        return f.battle().castImmediate(f.trailblazer().getSkills().get(SkillType.SKILL),
                f.trailblazer(), List.of(target));
    }

    /** The Skill on the ally: what the ally's MEMOSPRITE receives. */
    private static MemospriteArm memospriteArm(int cid, int eidolon) {
        Field f = fieldWithMemosprite(cid, eidolon);
        double before = f.mem().getAttribute(AttributeType.CRIT_CHANCE).get();
        Assertions.assertTrue(castOn(f, f.aglaea()), "precondition: the Skill lands on the ally");
        f.battle().processRequests();
        return new MemospriteArm(f.mem().getBuffManager().hasState("char:" + cid + "/mimi_support"),
                f.mem().getAttribute(AttributeType.CRIT_CHANCE).get() - before);
    }

    /** The Skill on the MEMOSPRITE: what its master receives. */
    private static MemospriteArm masterArm(int cid, int eidolon) {
        Field f = fieldWithMemosprite(cid, eidolon);
        double before = f.aglaea().getAttribute(AttributeType.CRIT_CHANCE).get();
        Assertions.assertTrue(castOn(f, f.mem()), "precondition: the Skill lands on the memosprite itself");
        f.battle().processRequests();
        Assertions.assertTrue(f.mem().getBuffManager().hasState("char:" + cid + "/mimi_support"),
                "precondition: the memosprite holds 【迷迷的声援】");
        return new MemospriteArm(f.aglaea().getBuffManager().hasState("char:" + cid + "/mimi_support"),
                f.aglaea().getAttribute(AttributeType.CRIT_CHANCE).get() - before);
    }

    /** Damage the ally's memosprite pays on a 100-point hit, minus the hit itself. */
    private static double memRider(int cid, int eidolon) {
        Field f = fieldWithMemosprite(cid, eidolon);
        com.laosun.aluminium.entity.Enemy enemy = f.enemy();
        Assertions.assertTrue(castOn(f, f.aglaea()), "precondition: the Skill lands on the ally");
        f.battle().processRequests();
        double before = enemy.getCurrentHp();
        double settled = f.battle().applyDamage(enemy, new com.laosun.aluminium.damage.Damage(f.mem(), enemy,
                com.laosun.aluminium.enums.DamageElement.ICE, com.laosun.aluminium.enums.DamageType.NORMAL, 100));
        f.battle().processRequests();
        return (before - enemy.getCurrentHp() - settled) / settled;
    }

    private static double critGain(int cid, int eidolon) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = new Battle(List.of(trailblazer, ally),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        double before = ally.getAttribute(AttributeType.CRIT_CHANCE).get();
        // The Event was fired through the request path in the first version, but a Summon-category row carries no
        // ally target, so the cast delivered the support to nobody. Fire the same event with the ally as its target.
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.SKILL_CAST, trailblazer, ally, 0, 0));
        battle.processRequests();
        Assertions.assertTrue(ally.getBuffManager().hasState("char:" + cid + "/mimi_support"),
                "precondition: the ally holds 【迷迷的声援】");
        return ally.getAttribute(AttributeType.CRIT_CHANCE).get() - before;
    }
}
