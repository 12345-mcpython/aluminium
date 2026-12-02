package com.laosun.aluminium.test.content.characters.bronya;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1101 Bronya (布洛妮娅): her Battlefield (阵地) trace and her first <b>Eidolon</b>.
 *
 * <p>Eidolon 1, Hone Your Strength (养精蓄锐), is the case {@code SkillPointGameParityTest} carries as "not
 * implemented": "施放战技时,有 50% 的固定概率恢复 1 个战技点,该效果
 * 有 1 回合的触发冷却". The missing part is never one hook: it is a rule-level probability, a cooldown, and a
 * way to say "this belongs to an Eidolon", all three of which are needed together, which is why the rule is
 * written where every other mechanic lives - in her file.
 *
 * <p>Her Battlefield (阵地) trace is in the same file (a battle-start party DEF buff), so this also keeps pinning "one character,
 * several mechanics, one table" - and in this file the three mechanics have three different natures: a trace, an
 * Eidolon, and the relic-style party buff shape.
 */
public class BronyaEidolonTest {
    private static final int BRONYA = 1101;
    /**
     * Tingyun: a real ally with no rule file of her own, so only Bronya's table can act.
     */
    private static final int ALLY = 1202;
    private static final int ULT_ALLY = 1001;
    private static final int LEVEL = 80;
    private static final double DEFENCE_TRACE = 0.2;

    // ==================================================================
    // Battlefield (阵地) (the battlefield trace): "战斗开始时,我方全体的防御力提高20%,持续2回合"
    // ==================================================================

    @Test
    public void herDefenceTraceBuffsTheWholePartyAtBattleStart() {
        Battle battle = battleWith(0, 0.5);
        Character bronya = battle.characters().getFirst();
        Character ally = battle.characters().get(1);

        Assertions.assertEquals(List.of(DEFENCE_TRACE), defenceBuffsOn(bronya), "20% DEF on the wearer");
        Assertions.assertEquals(List.of(DEFENCE_TRACE), defenceBuffsOn(ally),
                "and on all of our side -- without an explicit target the effect would have buffed only Bronya");
    }

    @Test
    public void theDefenceTraceExpiresAfterItsTwoTurns() {
        Battle battle = battleWith(0, 0.5);
        Character bronya = battle.characters().getFirst();
        Assertions.assertEquals(1, defenceBuffsOn(bronya).size(), "precondition: it is on");

        for (int turn = 0; turn < 6 && !battle.isOver(); turn++) {
            battle.stepForward();
            battle.beforeMove();
            battle.afterMove();
        }

        Assertions.assertEquals(0, defenceBuffsOn(bronya).size(), "「持续2回合」 (lasts 2 turns), counted on her own turns");
    }

    // ==================================================================
    // Eidolon 1, Hone Your Strength (养精蓄锐)
    // ==================================================================

    @Test
    public void herFirstEidolonIsGatedOnTheRank() {
        Assertions.assertEquals(0, skillPointsFromOneSkillCast(0, 0.1),
                "rank 0: the rule exists but its gate is not satisfied");
        Assertions.assertEquals(1, skillPointsFromOneSkillCast(1, 0.1),
                "rank 1, with the roll passing (0.1 < 0.5)");
    }

    @Test
    public void theEidolonRollsItsFiftyPercent() {
        Assertions.assertEquals(0, skillPointsFromOneSkillCast(1, 0.9),
                "0.9 is not below 0.5, so nothing is restored -- and the roll is the battle's own generator, "
                        + "which is what lets this be asserted instead of gambled");
    }

    @Test
    public void itsOneTurnCooldownStopsASecondCastInTheSameTurn() {
        Battle battle = battleWith(1, 0.1);
        Character bronya = battle.characters().getFirst();
        drainSkillPoints(battle);

        castSkill(battle, bronya);
        Assertions.assertEquals(1, battle.getSkillPoints(), "the first cast fires");

        castSkill(battle, bronya);
        Assertions.assertEquals(1, battle.getSkillPoints(),
                "「该效果有 1 回合的触发冷却」 (this effect has a 1-turn trigger cooldown): a second cast in the same turn changes nothing");
    }

    // ==================================================================
    // Eidolon 6: the Skill's damage boost lasts one turn longer
    // ==================================================================

    /**
     * "战技对指定我方目标造成的伤害提高效果的持续时间增加1回合" - and nothing else.
     *
     * <p>Note: The other half of the assertion is the point: her "作战再部署" (Combat Redeployment) trace buff (+20% DEFENCE, 2 turns, applied
     * at {@code BATTLE_START}) is <b>also</b> hers and can still be ticking when she casts her Skill. An
     * {@code EXTEND_BUFF} that meant "lengthen everything I applied" would silently add a turn to it as well - which
     * is why the op requires the buff to be named (by state or by attribute).
     */
    @Test
    public void herSixthEidolonLengthensTheSkillDamageBoostAndNothingElse() {
        Battle battle = battleWith(6, 0.0);
        Character bronya = battle.characters().getFirst();
        Character ally = battle.characters().get(1);
        drainSkillPoints(battle);

        castSkillOn(battle, bronya, ally);

        Assertions.assertEquals(2, durationsOf(ally, AttributeType.ALL_DAMAGE_TYPE_BOOST).getFirst(), 0.0,
                "1 turn from the Skill + 1 from Eidolon 6");
        Assertions.assertEquals(2, durationsOf(bronya, AttributeType.DEFENCE).getFirst(), 0.0,
                "the DEFENCE trace is hers too, and its own duration is untouched");
    }

    /**
     * Below rank 6 the boost is the Skill's own one turn - the Eidolon gate, not a shorter extension.
     */
    @Test
    public void theSixthEidolonsExtensionIsGatedOnItsRank() {
        Battle battle = battleWith(5, 0.0);
        Character bronya = battle.characters().getFirst();
        Character ally = battle.characters().get(1);
        drainSkillPoints(battle);

        castSkillOn(battle, bronya, ally);

        Assertions.assertEquals(1, durationsOf(ally, AttributeType.ALL_DAMAGE_TYPE_BOOST).getFirst(), 0.0,
                "at Eidolon 5 the boost still lasts exactly its own 1 turn");
    }

    // ==================================================================
    // Eidolon 3 / 5: the named skill-level raises
    // ==================================================================

    @Test
    public void eidolonsThreeAndFiveRaiseTheSlotsTheyName() {
        int[] e0 = levelsAt(0);
        int[] e3 = levelsAt(3);
        int[] e5 = levelsAt(5);

        Assertions.assertEquals(e0[2] + 2, e3[2], "星魂 3：终结技 +2");
        Assertions.assertEquals(e0[3] + 2, e3[3], "星魂 3：天赋 +2");
        Assertions.assertEquals(e0[1], e3[1], "星魂 3 不动战技");
        Assertions.assertEquals(e0[0], e3[0], "星魂 3 不动普攻");

        Assertions.assertEquals(e3[1] + 2, e5[1], "星魂 5：战技 +2");
        Assertions.assertTrue(e5[0] >= e3[0] && e5[0] <= e3[0] + 1,
                "星魂 5：普攻 +1（被它自己的表夹住时，最多只加 1）");
        Assertions.assertEquals(e3[2], e5[2], "星魂 5 不动终结技");
        Assertions.assertEquals(e3[3], e5[3], "星魂 5 不动天赋");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /**
     * 1101 Bronya (布洛妮娅)'s ultimate: an all-allies ATK share and a DERIVED CRIT DMG amount, both judged on a teammate.
     */
    @Test
    public void theUltimateRaisesThePartysAttackAndDerivedCritDamage() {
        Character bronya = CharacterFactory.create(BRONYA, LEVEL);
        Character ally = CharacterFactory.create(ULT_ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(bronya, ally), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        double attackBefore = ally.getAttribute(AttributeType.ATTACK).get();
        double critBefore = ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        double herCritDamage = bronya.getAttribute(AttributeType.CRIT_ATTACK).get();
        battle.castImmediate(bronya.getSkills().get(SkillType.ULTRA), bronya, List.of(enemy));
        double attackAfter = ally.getAttribute(AttributeType.ATTACK).get();
        double critAfter = ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        Assertions.assertEquals(0.55 * attackBefore, attackAfter - attackBefore, Math.max(0.5, 0.02 * attackBefore),
                "55% of the ally's base ATK: " + attackBefore + " -> " + attackAfter);
        Assertions.assertEquals(0.16 * herCritDamage + 0.20, critAfter - critBefore, 1e-6,
                "16% of her CRIT DMG (" + herCritDamage + ") plus 20%: " + critBefore + " -> " + critAfter);
    }

    /**
     * The remaining durations of a unit's timed stat modifiers on one attribute.
     */
    private static List<Integer> durationsOf(Character who, AttributeType attribute) {
        return who.getBuffManager().allBuffsOf(com.laosun.aluminium.buff.StatModifierBuff.class).stream()
                .filter(buff -> buff.getAttribute() == attribute)
                .map(com.laosun.aluminium.buff.StatModifierBuff::duration)
                .toList();
    }

    private static int skillPointsFromOneSkillCast(int rank, double roll) {
        Battle battle = battleWith(rank, roll);
        Character bronya = battle.characters().getFirst();
        drainSkillPoints(battle);
        castSkill(battle, bronya);
        return battle.getSkillPoints();
    }

    /**
     * The Skill aimed at one ally -- what "战技对指定我方目标" means (the sentence under test is about an ally).
     */
    private static void castSkillOn(Battle battle, Character hero, Character ally) {
        battle.castImmediate(hero.getSkills().get(SkillType.SKILL), hero, List.of(ally));
    }

    private static void castSkill(Battle battle, Character hero) {
        battle.castImmediate(hero.getSkills().get(SkillType.SKILL), hero,
                List.of(battle.enemyUnits().getFirst()));
    }

    private static void drainSkillPoints(Battle battle) {
        while (battle.spendSkillPoint()) {
            // drain to zero
        }
    }

    /**
     * The BUFF-sourced modifiers on DEFENCE, as values - the idiom the relic tests use for a set's bonus.
     */
    private static List<Double> defenceBuffsOn(Character who) {
        return who.getAttribute(AttributeType.DEFENCE)
                .filterBySource(DoubleValue.Modifier.ModifierSource.BUFF)
                .stream()
                .map(DoubleValue.Modifier::getValue)
                .toList();
    }

    private static int[] levelsAt(int rank) {
        Character bronya = battleWith(rank, 0.0).characters().getFirst();
        return new int[]{
                bronya.skillLevel(bronya.getSkills().get(SkillType.COMMON)),
                bronya.skillLevel(bronya.getSkills().get(SkillType.SKILL)),
                bronya.skillLevel(bronya.getSkills().get(SkillType.ULTRA)),
                bronya.skillLevel(bronya.getSkills().get(SkillType.TALENT))};
    }

    private static Battle battleWith(int rank, double roll) {
        Character bronya = CharacterFactory.create(BRONYA, LEVEL, true, null, null, rank);
        Battle battle = new Battle(List.of(bronya, CharacterFactory.create(ALLY, LEVEL)),
                List.of(dummy()), fixed(roll));
        battle.startBattle();
        return battle;
    }

    /**
     * A generator that always answers the same value, so the 50% becomes an assertion.
     */
    private static Random fixed(double value) {
        return BattleFixture.alwaysRoll(value);
    }

    private static Enemy dummy() {
        return Enemy.fromAttributes("dummy", 1_000_000, 0, 100, 100);
    }
}
