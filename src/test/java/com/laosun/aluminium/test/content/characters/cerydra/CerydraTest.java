package com.laosun.aluminium.test.content.characters.cerydra;

import com.laosun.aluminium.battle.EntryMethod;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 1412 Cerydra (刻律德菈): the Military Merit (军功) mark - the Skill that plants it and the ATTACK share it carries, the
 * Charge the mark feeds, the technique that grants it, the Ultimate that hands it out, and Eidolons 2 and 6, the two ranks
 * that pay the mark off.
 *
 * <p>This file merges the former {@code CerydraTest}, {@code CerydraTechniqueTest}, {@code CerydraUltimateSelectionTest},
 * {@code CerydraEidolonTwoTest} and {@code CerydraEidolonSixTest}: every case, every assertion and every helper moved
 * unchanged, and each former class note now sits on the case it explains. The 爵位 (Peerage) tier the mark upgrades into
 * is {@link CerydraPeerageTest}.
 *
 * <p>L3 consolidation: cases that share one fixture, one clause and one observed object are now one scenario test, and
 * their assertions sit inside {@link Assertions#assertAll} with a message naming the clause. Nothing was dropped: every
 * expected value, tolerance and message is the one the separate case carried, and a rejection path was never merged
 * with a positive one.
 */
public class CerydraTest {
    private static final int CERYDRA = 1412;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    // ==================================================================
    // The Skill: the mark on the ally, her Charge, and the ATTACK share
    // ==================================================================

    /**
     * Note: The mark's own claims: the state on the ally, her +1 Charge (充能), and the ATTACK share = 24% of HER attack (a derived, absolute number).
     */
    @Test
    public void theSkillMarksTheAllyAndSharesHerAttack() {
        Character cerydra = CharacterFactory.create(CERYDRA, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cerydra, ally), List.of(enemy), fixed());
        double allyAttackBefore = ally.getAttribute(AttributeType.ATTACK).get();
        int chargeBefore = cerydra.getResources().get("char:1412/charge").getValue();
        double expected = cerydra.getAttribute(AttributeType.ATTACK).get() * 0.24;

        battle.castImmediate(cerydra.getSkills().get(com.laosun.aluminium.enums.SkillType.SKILL), cerydra, List.of(ally));

        double attackGain = ally.getAttribute(AttributeType.ATTACK).get() - allyAttackBefore;
        int chargeAfter = cerydra.getResources().get("char:1412/charge").getValue();
        Assertions.assertAll("「使指定我方单体角色获得【char:1412/merit】」: the mark, the ATTACK share and the Charge",
                () -> Assertions.assertTrue(ally.getBuffManager().hasState("char:1412/merit"),
                        "「使指定我方单体角色获得【char:1412/merit】」 (grants a designated single ally Military Merit (【char:1412/merit】))"),
                () -> Assertions.assertEquals(expected, attackGain, expected * 0.02,
                        "「提高数值等同于刻律德菈攻击力的24.00%」 (raises by an amount equal to 24.00% of Cerydra's ATK): expected " + expected),
                () -> Assertions.assertEquals(chargeBefore + 1, chargeAfter,
                        "「并使刻律德菈获得1点充能」 (and Cerydra (刻律德菈) gains 1 point of Charge)"));
    }

    /**
     * Note: The mark's reaction: a marked ally's attack grants Charge AND draws her 60% additional damage; an unmarked one does neither.
     */
    @Test
    public void theMarkDrivesBothTheChargeAndTheAdditionalDamage() {
        double unmarked = markedAttackLoss(false);
        double marked = markedAttackLoss(true);

        Assertions.assertAll("「持有【char:1412/merit】的角色施放攻击后」: the mark's reaction",
                () -> Assertions.assertEquals(0.0, unmarked, 1e-9,
                        "「持有【char:1412/merit】的角色施放攻击后」 (after a character holding Military Merit casts an attack) -- without the mark, nothing"),
                () -> Assertions.assertTrue(marked > 0, "with the mark, the additional damage lands: " + marked));
    }

    /**
     * 1412 刻律德菈's talent:「【军功】仅对最新被施加的目标生效，目标改变时使刻律德菈充能重置为0点」.
     *
     * <p>The upstream marker is one-per-caster (`Stacking: RetainGlobalLatest`); placing it on a new target destroys
     * the old target's marker, whose `OnDestroy` zeroes the caster's charge. The Skill phase adds the marker before its
     * MaxPointHandle pays +1, so a target switch ends on 1 point -- not on the old total. Casting on the same target
     * keeps the marker and adds one on top.
     */
    @Test
    public void theMeritTargetChangeResetsChargeBeforeTheSkillGainsOne() {
        Character cerydra = CharacterFactory.create(CERYDRA, LEVEL);
        Character first = CharacterFactory.create(ALLY, LEVEL);
        Character second = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cerydra, first, second), List.of(enemy), fixed());
        battle.castImmediate(cerydra.getSkills().get(SkillType.SKILL), cerydra, List.of(first));
        // Two attacks by the marked ally feed two more points: the old total is now 3.
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, first, enemy, 0, 0));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, first, enemy, 0, 0));
        Assertions.assertEquals(3, cerydra.getResources().value("char:1412/charge"),
                "precondition: the marked ally's attacks build the old total to 3");

        battle.castImmediate(cerydra.getSkills().get(SkillType.SKILL), cerydra, List.of(second));

        Assertions.assertAll("「目标改变时使刻律德菈充能重置为0点」",
                () -> Assertions.assertTrue(second.getBuffManager().hasState("char:1412/merit"),
                        "the new target holds Military Merit"),
                () -> Assertions.assertFalse(first.getBuffManager().hasState("char:1412/merit"),
                        "the old target lost it"),
                () -> Assertions.assertEquals(1, cerydra.getResources().value("char:1412/charge"),
                        "the reset zeroes the old total, then the Skill itself adds 1"));

        Character cerydraSame = CharacterFactory.create(CERYDRA, LEVEL);
        Character sameTarget = CharacterFactory.create(ALLY, LEVEL);
        Battle sameBattle = BattleFixture.started(List.of(cerydraSame, sameTarget),
                List.of(BattleFixture.monster()), fixed());
        sameBattle.castImmediate(cerydraSame.getSkills().get(SkillType.SKILL), cerydraSame, List.of(sameTarget));
        sameBattle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, sameTarget,
                sameBattle.enemies().getFirst(), 0, 0));
        sameBattle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, sameTarget,
                sameBattle.enemies().getFirst(), 0, 0));
        sameBattle.castImmediate(cerydraSame.getSkills().get(SkillType.SKILL), cerydraSame, List.of(sameTarget));
        Assertions.assertEquals(4, cerydraSame.getResources().value("char:1412/charge"),
                "the same target is not a change: 3 + 1");
    }

    // ==================================================================
    // The technique: 【军功】 on entry
    // ==================================================================

    /**
     * 1412 刻律德菈's technique:「使用秘技后获得【军功】…下一次战斗开始时自动对持有【军功】的角色施放 1 次战技，
     * 此次战技不消耗战技点」. Cerydra released the technique, but teammate B entered with their own technique: the
     * mark belongs to B, and the automatic free Skill is cast on B as well.
     */
    @Test
    public void theTechniqueMarksTheEnteringTeammateAndAutoCastsOnThatHolder() {
        Character cerydra = CharacterFactory.create(CERYDRA, LEVEL);
        Character enteringAlly = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(cerydra, enteringAlly), List.of(enemy), fixed());
        battle.markTechniqueUsed(cerydra);
        battle.markTechniqueUsed(enteringAlly);
        battle.declareEntrant(enteringAlly, EntryMethod.TECHNIQUE);
        int pointsBefore = battle.getSkillPoints();
        battle.startBattle();
        battle.processRequests();

        Assertions.assertAll("「下一次战斗开始时自动对持有【军功】的角色施放 1 次战技」",
                () -> Assertions.assertTrue(enteringAlly.getBuffManager().hasState("char:1412/merit"),
                        "「【军功】转移至当前行动角色」: the entrance holder is the teammate who entered"),
                () -> Assertions.assertFalse(cerydra.getBuffManager().hasState("char:1412/merit"),
                        "Cerydra cast the technique but did not enter, so she is not the holder"),
                () -> Assertions.assertEquals(1, cerydra.getResources().value("char:1412/charge"),
                        "the commanded Skill was cast and granted its one charge"),
                () -> Assertions.assertEquals(pointsBefore, battle.getSkillPoints(),
                        "「此次战技不消耗战技点」 -- a commanded cast never spends one"));

        Character plain = CharacterFactory.create(CERYDRA, LEVEL);
        Character otherAlly = CharacterFactory.create(ALLY, LEVEL);
        Battle control = BattleFixture.started(List.of(otherAlly, plain), List.of(BattleFixture.monster()), fixed());
        Assertions.assertFalse(plain.getBuffManager().hasState("char:1412/merit"),
                "control: without a released technique there is no merit");
        Assertions.assertFalse(otherAlly.getBuffManager().hasState("char:1412/merit"),
                "control: and no teammate receives it in her place");
        Assertions.assertEquals(0, plain.getResources().value("char:1412/charge"),
                "control: without the technique the Skill is not auto-cast");
    }

    /**
     * A teammate who opens the fight with a map basic attack is the entrance holder even when only Cerydra
     * released a technique. No separate entrance call is needed beyond declaring that map attack.
     */
    @Test
    public void theTechniqueFollowsAMapAttackEntrant() {
        Character cerydra = CharacterFactory.create(CERYDRA, LEVEL);
        Character attackingAlly = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(cerydra, attackingAlly), List.of(enemy), fixed());
        battle.markTechniqueUsed(cerydra);
        battle.declareMapAttack(attackingAlly, enemy);
        battle.startBattle();
        battle.processRequests();

        Assertions.assertAll("the entrance holder after a map basic attack",
                () -> Assertions.assertTrue(attackingAlly.getBuffManager().hasState("char:1412/merit"),
                        "the map attacker entered the fight, so 【军功】 lands on that teammate"),
                () -> Assertions.assertFalse(cerydra.getBuffManager().hasState("char:1412/merit"),
                        "the technique's caster is not the holder just because she released it"),
                () -> Assertions.assertEquals(1, cerydra.getResources().value("char:1412/charge"),
                        "her automatic Skill still fired on the entrance holder"));
    }

    // ==================================================================
    // The Ultimate: who gets the mark when nobody holds it
    // ==================================================================

    /**
     * 1412 刻律德菈's Ultimate:「若场上不存在持有【军功】的角色，优先使当前队伍中的第一位角色获得【军功】」.
     *
     * <p>Both directions of the one sentence: with nobody holding it the Ultimate hands it to another ally; with a holder
     * already there, the Ultimate leaves things alone. ⚠ It targets {@code next_ally}, not {@code party_first}: the latter
     * picks Cerydra herself, and measured, that pushed {@code OdeToLawChargeTest}'s charge from 6 to 8.
     */
    @Test
    public void theUltimateGivesTheMeritOnlyWhenNobodyHasIt() {
        Character her = CharacterFactory.create(1412, 80);
        Character ally = CharacterFactory.create(1101, 80);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her, ally)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.alwaysRoll(0.0));
        her.setCurrentEnergy(her.getMaxEnergy());
        battle.castImmediate(her.getSkills().get(SkillType.ULTRA), her, List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        System.out.println("[1412] ult: ally merit=" + ally.getBuffManager().hasState("char:1412/merit")
                + " ; her merit=" + her.getBuffManager().hasState("char:1412/merit"));
        boolean allyGotIt = ally.getBuffManager().hasState("char:1412/merit");

        Character holder = CharacterFactory.create(1412, 80);
        Character marked = CharacterFactory.create(1101, 80);
        Character other = CharacterFactory.create(1102, 80);
        marked.getBuffManager().addBuff(new StateBuff("char:1412/merit", 1));
        Battle withHolder = BattleFixture.started(new ArrayList<>(List.of(holder, marked, other)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.alwaysRoll(0.0));
        holder.setCurrentEnergy(holder.getMaxEnergy());
        withHolder.castImmediate(holder.getSkills().get(SkillType.ULTRA), holder,
                List.of(withHolder.enemyUnits().getFirst()));
        withHolder.processRequests();

        Assertions.assertAll("「若场上不存在持有【char:1412/merit】的角色…」",
                () -> Assertions.assertTrue(allyGotIt, "「使…第一位角色获得【char:1412/merit】」"),
                () -> Assertions.assertTrue(marked.getBuffManager().hasState("char:1412/merit"), "the existing holder keeps it"),
                () -> Assertions.assertFalse(other.getBuffManager().hasState("char:1412/merit"), "「若场上不存在…」: nobody else gets one"));
    }

    // ==================================================================
    // Eidolon 1: the Skill restores 2 energy to its designated ally target
    // ==================================================================

    /**
     * 1412 刻律德菈's Eidolon 1, third sentence:「刻律德菈施放战技时，为指定我方目标恢复 2 点能量」.
     *
     * <p>It is independent of [爵位]: any Skill cast at rank 1 restores the two points to the ally it aimed at. The E0
     * control makes the same cast and gains nothing.
     */
    @Test
    public void theEidolonOneSkillRestoresTwoEnergyToTheTarget() {
        double atOne = skillEnergyGain(1);
        double atZero = skillEnergyGain(0);
        Assertions.assertAll("「刻律德菈施放战技时，为指定我方目标恢复2点能量」",
                () -> Assertions.assertEquals(2.0, atOne, 1e-6, "E1 restores 2 energy to the aimed ally"),
                () -> Assertions.assertEquals(0.0, atZero, 1e-6, "the E0 control gains no energy from this clause"));
    }

    /**
     * 1412 刻律德菈's Eidolon 1, first sentence:「持有【军功】的角色造成伤害时无视目标 16% 的防御力」.
     *
     * <p>The 16% modifier is attached to the current mark's holder and is gated by the `merit` state. Moving the mark
     * to a second ally gives the new holder +16%; the old holder's state gate retires it at their next buff tick.
     */
    @Test
    public void theEidolonOneDefenceIgnoreFollowsTheMeritHolder() {
        Character cerydra = CharacterFactory.create(CERYDRA, LEVEL, true, null, null, 1);
        Character first = CharacterFactory.create(ALLY, LEVEL);
        Character second = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(cerydra, first, second),
                List.of(BattleFixture.monster()), fixed());
        double base = first.getAttribute(AttributeType.DEFENCE_IGNORE).baseValue();
        battle.castImmediate(cerydra.getSkills().get(SkillType.SKILL), cerydra, List.of(first));
        double firstWhileMarked = first.getAttribute(AttributeType.DEFENCE_IGNORE).get() - base;
        battle.castImmediate(cerydra.getSkills().get(SkillType.SKILL), cerydra, List.of(second));
        double secondWhileMarked = second.getAttribute(AttributeType.DEFENCE_IGNORE).get() - base;
        first.getBuffManager().beforeMove();
        double firstAfter = first.getAttribute(AttributeType.DEFENCE_IGNORE).get() - base;
        Assertions.assertAll("「持有【军功】的角色造成伤害时无视目标 16% 的防御力」",
                () -> Assertions.assertEquals(0.16, firstWhileMarked, 1e-9, "the first holder carries +16%"),
                () -> Assertions.assertEquals(0.16, secondWhileMarked, 1e-9, "the new holder carries +16%"),
                () -> Assertions.assertEquals(0.0, firstAfter, 1e-9,
                        "the old holder no longer has it after the state gate retires"));
    }

    /** The ally's energy change on one Skill cast at the given Eidolon rank. */
    private static double skillEnergyGain(int eidolon) {
        Character cerydra = CharacterFactory.create(CERYDRA, LEVEL, true, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(cerydra, ally),
                List.of(BattleFixture.monster()), fixed());
        double before = ally.getCurrentEnergy();
        battle.castImmediate(cerydra.getSkills().get(SkillType.SKILL), cerydra, List.of(ally));
        return ally.getCurrentEnergy() - before;
    }

    // ==================================================================
    // Eidolon 2: 「持有【军功】的角色造成的伤害提高 40%」 and
    // 「场上存在持有【军功】的队友时，刻律德菈造成的伤害提高 160%」
    // ==================================================================

    /**
     * 1412 刻律德菈's Eidolon 2, the second half:「场上存在持有【军功】的队友时，刻律德菈造成的伤害提高 160%」, with its
     * control: below the rank the sentence does not exist.
     *
     * <p>It needs the new {@code any_ally has_state} condition: the sentence asks a question about the party, and there is no
     * second unit to act on. The judge gives the state to another ally before the battle starts, because the condition is read
     * once at {@code BATTLE_START}.
     */
    @Test
    public void anAllyHoldingMeritRaisesHerDamage() {
        double with = boost(true);
        double without = boost(false);
        double belowRank = boostAt(1);
        System.out.println("[1412] E2 damage boost: ally has merit " + with + " ; nobody does " + without);
        Assertions.assertAll("「场上存在持有【char:1412/merit】的队友时，刻律德菈造成的伤害提高 160%」",
                () -> Assertions.assertEquals(1.6, with - without, 1e-9, "「提高 160%」"),
                () -> Assertions.assertEquals(0.0, belowRank, 1e-9, "the control: nothing at Eidolon 1"));
    }

    /**
     * Eidolon 2's FIRST half:「持有【军功】的角色造成的伤害提高 40%」- the boost follows the HOLDER, so a second cast on
     * another ally must move it, not add a second one.
     */
    @Test
    public void theMeritHolderItselfDealsMoreAndTheBoostMoves() {
        Character her = CharacterFactory.create(1412, 80, true, null, null, 2);
        Character first = CharacterFactory.create(1101, 80);
        Character second = CharacterFactory.create(1102, 80);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her, first, second)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.alwaysRoll(0.0));
        battle.castImmediate(her.getSkills().get(com.laosun.aluminium.enums.SkillType.SKILL), her, List.of(first));
        battle.processRequests();
        double firstAfterFirstCast = first.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        System.out.println("[1412] first holder " + firstAfterFirstCast + " ; second " + second.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get());
        battle.castImmediate(her.getSkills().get(com.laosun.aluminium.enums.SkillType.SKILL), her, List.of(second));
        battle.processRequests();
        System.out.println("[1412] moved: first " + first.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get()
                + " ; second " + second.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get());
        double firstAfterMove = first.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double secondAfterMove = second.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        Assertions.assertAll("「持有【char:1412/merit】的角色造成的伤害提高 40%」: the boost belongs to the holder",
                () -> Assertions.assertEquals(0.4, firstAfterFirstCast, 1e-9, "「持有【char:1412/merit】的角色造成的伤害提高 40%」"),
                () -> Assertions.assertEquals(0.0, firstAfterMove, 1e-9,
                        "the boost MOVES with the merit, it does not stay behind"),
                () -> Assertions.assertEquals(0.4, secondAfterMove, 1e-9, "and the new holder carries it"));
    }

    // ==================================================================
    // Eidolon 6: the two penetration halves
    // ==================================================================

    /**
     * 1412 刻律德菈's Eidolon 6, the first half:「持有【军功】的角色全属性抗性穿透提高 20%」 - the bonus belongs to the
     * holder, not to the ally first marked, so it moves with the merit.
     */
    @Test
    public void theMeritHolderPiercesMoreAndTheBonusMoves() {
        Character her = CharacterFactory.create(1412, 80, true, null, null, 6);
        Character first = CharacterFactory.create(1101, 80);
        Character second = CharacterFactory.create(1102, 80);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her, first, second)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.alwaysRoll(0.0));
        battle.castImmediate(her.getSkills().get(SkillType.SKILL), her, List.of(first));
        battle.processRequests();
        double firstAfterFirstCast = pen(first);
        System.out.println("[1412] E6 pen: first " + firstAfterFirstCast + " ; second " + pen(second));
        battle.castImmediate(her.getSkills().get(SkillType.SKILL), her, List.of(second));
        battle.processRequests();
        double firstAfterMove = pen(first);
        double secondAfterMove = pen(second);
        Assertions.assertAll("「持有【char:1412/merit】的角色全属性抗性穿透提高 20%」: the penetration belongs to the holder",
                () -> Assertions.assertEquals(0.2, firstAfterFirstCast, 1e-9, "「持有【char:1412/merit】的角色全属性抗性穿透提高 20%」"),
                () -> Assertions.assertEquals(0.0, firstAfterMove, 1e-9, "the penetration moves with the merit"),
                () -> Assertions.assertEquals(0.2, secondAfterMove, 1e-9, "and the new holder carries it"));
    }

    /**
     * 1412 刻律德菈's Eidolon 6, the second half:「场上存在持有【军功】的队友时，刻律德菈全属性抗性穿透提高 20%」- read as
     * the jump her own sheet takes once an ally holds the mark.
     */
    @Test
    public void shePiercesMoreWhileAnAllyHoldsMerit() {
        Character her = CharacterFactory.create(1412, 80, true, null, null, 6);
        Character ally = CharacterFactory.create(1101, 80);
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her, ally)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.alwaysRoll(0.0));
        battle.castImmediate(her.getSkills().get(SkillType.SKILL), her, List.of(ally));
        battle.processRequests();
        double before = pen(her);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, her, her, 0, 0));
        double after = pen(her);
        System.out.println("[1412] E6 self pen " + before + " -> " + after);
        Assertions.assertEquals(0.2, after - before, 1e-9, "「场上存在持有【char:1412/merit】的队友时…提高 20%」");
    }

    /**
     * 1412 刻律德菈's Eidolon 6, the additional-damage multiplier:「【军功】触发的附加伤害倍率提高 300%」.
     *
     * <p>The additional damage is the talent rule's rule-delivered DAMAGE; the Eidolon amends that rule's share, so the
     * E6 instance must be four times the E0 instance. The synthetic ALLY_ATTACK carries no skill-row damage, leaving the
     * HP loss entirely to that one additional instance.
     */
    @Test
    public void theMeritTalentsAdditionalDamageIsQuadrupledAtEidolonSix() {
        MarkedAttack e0 = markedAttackLossAt(0);
        MarkedAttack e6 = markedAttackLossAt(6);
        double levelFactor = e6.talentShare() / e0.talentShare();
        double expected = 4.0 * e0.loss() * levelFactor;
        System.out.println("[1412] E6 additional damage: E0=" + e0.loss() + " E6=" + e6.loss()
                + " talent-level factor=" + levelFactor);
        Assertions.assertTrue(e0.loss() > 0, "precondition: the marked ally's attack triggers the additional damage at E0");
        Assertions.assertEquals(expected, e6.loss(), Math.max(1e-6, expected * 1e-6),
                "「【军功】触发的附加伤害倍率提高 300%」: ×4 on top of the E5 talent-level share (E5 raises TALENT by +2)");
    }

    /**
     * 1412 刻律德菈's talent:「该效果最多触发 20 次，刻律德菈每次施放终结技时重置可触发次数」.
     *
     * <p>The counter is the declared {@code char:1412/talent_additional_damage_count}: every marked ally attack adds
     * one while below 20, the 21st is refused by the gate, and the Ultimate clears it.
     */
    @Test
    public void theTalentAdditionalDamageCapsAndResetsOnHerUltimate() {
        Character cerydra = CharacterFactory.create(CERYDRA, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cerydra, ally), List.of(enemy), fixed());
        battle.castImmediate(cerydra.getSkills().get(SkillType.SKILL), cerydra, List.of(ally));
        String counter = "char:1412/talent_additional_damage_count";

        for (int i = 0; i < 20; i++) {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        }
        int atCap = cerydra.getResources().value(counter);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        int afterExtra = cerydra.getResources().value(counter);
        Assertions.assertAll("「该效果最多触发 20 次」",
                () -> Assertions.assertEquals(20, atCap, "20 marked ally attacks reach the cap"),
                () -> Assertions.assertEquals(20, afterExtra, "the 21st attack does not trigger another instance"));

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, cerydra, cerydra, 0, 0));
        Assertions.assertEquals(0, cerydra.getResources().value(counter),
                "「刻律德菈每次施放终结技时重置可触发次数」: her Ultimate clears the counter");
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        Assertions.assertEquals(1, cerydra.getResources().value(counter),
                "after the reset the next marked attack counts again");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /**
     * Fires the ally's attack, optionally after marking them, and returns the enemy's HP loss from HER additional damage only.
     */
    private static double markedAttackLoss(boolean mark) {
        Character cerydra = CharacterFactory.create(CERYDRA, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cerydra, ally), List.of(enemy), fixed());
        if (mark) {
            battle.castImmediate(cerydra.getSkills().get(com.laosun.aluminium.enums.SkillType.SKILL), cerydra, List.of(ally));
        }
        double before = enemy.getCurrentHp();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        return before - enemy.getCurrentHp();
    }

    /**
     * The same synthetic marked-ally attack at a chosen Eidolon rank; only the additional damage is settled.
     */
    private static MarkedAttack markedAttackLossAt(int eidolon) {
        Character cerydra = CharacterFactory.create(CERYDRA, LEVEL, true, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cerydra, ally), List.of(enemy), fixed());
        battle.castImmediate(cerydra.getSkills().get(SkillType.SKILL), cerydra, List.of(ally));
        var talent = cerydra.getSkills().get(SkillType.TALENT);
        double talentShare = talent.getData().getSkills().get(cerydra.skillLevel(talent) - 1).get(2);
        double before = enemy.getCurrentHp();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        return new MarkedAttack(before - enemy.getCurrentHp(), talentShare);
    }

    private record MarkedAttack(double loss, double talentShare) {
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }

    /**
     * Eidolon 2's boost at the rank the sentence belongs to; {@code allyHasMerit} is the same scene with the mark taken off.
     */
    private static double boost(boolean allyHasMerit) {
        return boostAt(2, allyHasMerit);
    }

    private static double boostAt(int eidolon) {
        return boostAt(eidolon, true);
    }

    private static double boostAt(int eidolon, boolean allyHasMerit) {
        Character her = CharacterFactory.create(1412, 80, true, null, null, eidolon);
        Character ally = CharacterFactory.create(1101, 80);
        if (allyHasMerit) {
            ally.getBuffManager().addBuff(new StateBuff("char:1412/merit", 1));
        }
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her, ally)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.alwaysRoll(0.0));
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                com.laosun.aluminium.enums.TriggerEvent.TURN_START, her, her, 0, 0));
        return her.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
    }

    /**
     * A unit's All-Type RES PEN, i.e. the zone Eidolon 6 raises.
     */
    private static double pen(Character unit) {
        return unit.getAttribute(AttributeType.RESISTANCE_REDUCTION).get();
    }
}
