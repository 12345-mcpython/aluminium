package com.laosun.aluminium.test.content.characters.acheron;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1308 黄泉 奇缘星魂「虚隙一顾…枯骨眠霜」: a teammate attacking a Crimson-Knot enemy launches
 * an all-enemy + six random hits follow-up considered Ultimate damage, once per turn.
 */
public class AcheronExRankTest {
    private static final int ACHERON = 1308;
    private static final int HIMEKO = 1003;
    private static final int KAFKA = 1005;
    private static final int SILVER_WOLF = 1006;
    private static final int LEVEL = 80;
    private static final String TRUE_RED = "char:1308/true_red";
    private static final String DREAM = "char:1308/residual_dream";

    @Test
    public void aTeammatesHitOnAMarkedEnemyLaunchesOncePerTurnAndResetsOnHers() {
        Board board = new Board(true, HIMEKO);
        Enemy enemy = board.enemy;
        board.mark(enemy);
        List<Damage> acheronHits = board.observe();

        board.allyAttack(enemy);
        Assertions.assertEquals(7, acheronHits.size(), "one all-enemy hit plus six random hits");
        for (Damage hit : acheronHits) {
            Assertions.assertSame(board.acheron, hit.getAttacker());
            Assertions.assertEquals(DamageType.ULTRA, hit.getType(),
                    "the follow-up's damage is treated as Ultimate DMG");
            Assertions.assertEquals(SkillCategory.ULTRA, hit.getCastCategory(),
                    "and belongs to the Ultimate scope");
        }
        Assertions.assertEquals(1, board.acheron.getResources().value(DREAM),
                "EX param #2 = 1 Slashed Dream is gained");
        Assertions.assertEquals(2, enemy.getBuffManager().stacksOf(TRUE_RED),
                "the marked enemy already had one Crimson Knot and gains one more");

        board.allyAttack(enemy);
        Assertions.assertEquals(7, acheronHits.size(), "the second attack in the same turn is capped at one trigger");

        board.acheron.tickTriggerCooldowns();
        board.allyAttack(enemy);
        Assertions.assertEquals(14, acheronHits.size(),
                "Acheron's turn start resets the once-per-turn count and the next attack triggers again");
        Assertions.assertEquals(3, enemy.getBuffManager().stacksOf(TRUE_RED));
    }

    @Test
    public void withoutTheExRankTheMarkedTargetDoesNotLaunchTheFollowup() {
        Board board = new Board(false, HIMEKO);
        List<Damage> hits = board.observe();
        board.mark(board.enemy);
        board.allyAttack(board.enemy);
        Assertions.assertEquals(0, hits.stream().filter(d -> d.getAttacker() == board.acheron).count(),
                "the unequipped character has no EX follow-up");
    }

    @Test
    public void theAbyssTraceMultipliesTheExFollowupByOneFifteenOrOneSixty() {
        double alone = totalAgainstNihilityFriends(0);
        double oneOther = totalAgainstNihilityFriends(1);
        double twoOthers = totalAgainstNihilityFriends(2);
        Assertions.assertEquals(1.15, oneOther / alone, 1e-6,
                "one other Nihility ally makes the EX damage 115% of its original value");
        Assertions.assertEquals(1.60, twoOthers / alone, 1e-6,
                "two other Nihility allies make it 160%");
    }

    /**
     * The Crimson Knot counter has no authored ceiling: without the EX rank the three base rules must still be able to
     * stack it past one. Before the fix every base {@code ADD_STACK} took the default cap of one, so the talent, the
     * Technique follow-up and Eidolon 2 could never raise more than a single layer.
     */
    @Test
    public void baseRulesAccumulateCrimsonKnotPastOneWithoutTheExRank() {
        Board board = new Board(false, HIMEKO, 2);
        Enemy enemy = board.enemy;
        String technique = "sys:technique";

        board.battle.fire(TriggerPayload.Simple.of(TriggerEvent.DEBUFF_APPLIED, board.ally, enemy, 0, 0));
        Assertions.assertEquals(1, enemy.getBuffManager().stacksOf(TRUE_RED), "the talent marks the debuffed enemy once");
        board.acheron.tickTriggerCooldowns();
        board.battle.fire(TriggerPayload.Simple.of(TriggerEvent.DEBUFF_APPLIED, board.ally, enemy, 0, 0));
        Assertions.assertEquals(2, enemy.getBuffManager().stacksOf(TRUE_RED),
                "the next skill that applies a debuff adds a second Crimson Knot to the same enemy");

        board.acheron.getBuffManager().addBuff(new StackBuff(technique, 1, true, 1));
        board.battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, board.acheron, enemy, 0, 0));
        board.battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, board.acheron, enemy, 0, 0));
        Assertions.assertEquals(4, enemy.getBuffManager().stacksOf(TRUE_RED),
                "two Ultimates under the Technique's state add two more layers");

        board.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, board.acheron, enemy, 0, 0));
        board.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, board.acheron, enemy, 0, 0));
        Assertions.assertEquals(6, enemy.getBuffManager().stacksOf(TRUE_RED),
                "Eidolon 2's two turn starts put two more layers on the enemy that already has the most");
    }

    /**
     * A teammate's rule-generated follow-up attack (Himeko's Talent, settled as {@code DamageType.TALENT} through the
     * additional-damage path) is still an attack for "after being attacked". Before the fix the EX trigger's
     * {@code damage_is_attack} read {@code countsAsAttack == false} and missed it.
     */
    @Test
    public void aTeammatesRuleGeneratedFollowUpAttackTriggersTheExFollowUp() {
        Board board = new Board(true, HIMEKO);
        Enemy enemy = board.enemy;
        board.mark(enemy);
        List<Damage> acheronHits = board.observe();
        board.ally.getResources().gain("char:1003/charge", 2);
        Assertions.assertEquals(3, board.ally.getResources().value("char:1003/charge"), "precondition: Himeko is charged");

        board.battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, board.ally, null, 1, 0));
        board.battle.processRequests();

        Assertions.assertEquals(0, board.ally.getResources().value("char:1003/charge"),
                "precondition: the charged Himeko spent her charge on her Talent follow-up");
        Assertions.assertEquals(7, acheronHits.size(),
                "the Talent follow-up hit the marked enemy, so Acheron's EX follow-up launched (1 area + 6 random hits)");
        Assertions.assertEquals(2, enemy.getBuffManager().stacksOf(TRUE_RED),
                "and the EX follow-up added its one Crimson Knot to the marked enemy");
    }

    /**
     * The counter-example to the widening: a teammate's periodic damage instance is not an attack and must not spend
     * the once-per-turn EX trigger. Its damage type is {@code DOT} even though a tick is the main instance of its own
     * settlement ({@code countsAsAttack} stays true).
     */
    @Test
    public void aTeammatesDotTickDoesNotTriggerTheExFollowUp() {
        Board board = new Board(true, HIMEKO);
        Enemy enemy = board.enemy;
        board.mark(enemy);
        List<Damage> acheronHits = board.observe();

        board.battle.applyDamage(enemy, new Damage(board.ally, enemy, DamageElement.FIRE, DamageType.DOT, 500));
        board.battle.processRequests();

        Assertions.assertEquals(0, acheronHits.size(), "a DOT tick is not an attack");
        Assertions.assertEquals(1, enemy.getBuffManager().stacksOf(TRUE_RED), "and it does not add a Crimson Knot");
    }

    /**
     * The Abyss trace applies to the three base categories as well as the EX follow-up: 115% with one other Nihility
     * ally and 160% with two. The base hits are ordinary damage with the cast category carrying basic/skill/ultimate;
     * the EX follow-up is {@code DamageType.ULTRA} and must not collect this rule a second time.
     */
    @Test
    public void theAbyssTraceMultipliesBaseBasicSkillAndUltimateDamage() {
        for (SkillCategory category : List.of(SkillCategory.NORMAL, SkillCategory.BPSKILL, SkillCategory.ULTRA)) {
            double alone = baseHitWithNihilityFriends(category, 0);
            double oneOther = baseHitWithNihilityFriends(category, 1);
            double twoOthers = baseHitWithNihilityFriends(category, 2);
            Assertions.assertEquals(1.15, oneOther / alone, 1e-6,
                    category + ": one other Nihility ally makes the base hit 115%");
            Assertions.assertEquals(1.60, twoOthers / alone, 1e-6,
                    category + ": two other Nihility allies make the base hit 160%");
        }
    }

    private static double baseHitWithNihilityFriends(SkillCategory category, int others) {
        Character acheron = CharacterFactory.create(ACHERON, LEVEL);
        List<Character> members = new ArrayList<>();
        members.add(acheron);
        members.add(CharacterFactory.create(HIMEKO, LEVEL));
        if (others >= 1) {
            members.add(CharacterFactory.create(KAFKA, LEVEL));
        }
        if (others >= 2) {
            members.add(CharacterFactory.create(SILVER_WOLF, LEVEL));
        }
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(members, new ArrayList<>(List.of(enemy)), BattleFixture.alwaysRoll(0.99));
        battle.startBattle();
        battle.processRequests();
        double[] total = {0};
        battle.addDamageObserver((damage, applied, loss, absorbed, died) -> {
            if (damage.getAttacker() == acheron) {
                total[0] += applied;
            }
        });
        battle.applyDamage(enemy, new Damage(acheron, enemy, DamageElement.THUNDER, DamageType.NORMAL, 1000, category));
        Assertions.assertTrue(total[0] > 0, "precondition: the base hit dealt damage");
        return total[0];
    }

    private static double totalAgainstNihilityFriends(int others) {
        List<Integer> party = new ArrayList<>();
        party.add(ACHERON);
        party.add(HIMEKO);
        if (others >= 1) {
            party.add(KAFKA);
        }
        if (others >= 2) {
            party.add(SILVER_WOLF);
        }
        Character acheron = CharacterFactory.create(ACHERON, LEVEL, true, null, null, 0, true);
        List<Character> members = new ArrayList<>();
        members.add(acheron);
        for (int i = 1; i < party.size(); i++) {
            members.add(CharacterFactory.create(party.get(i), LEVEL));
        }
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(members, new ArrayList<>(List.of(enemy)), BattleFixture.alwaysRoll(0.99));
        battle.startBattle();
        battle.processRequests();
        enemy.getBuffManager().addBuff(new StackBuff(TRUE_RED, 1, true, 99));
        Character ally = members.get(1);
        double[] total = {0};
        battle.addDamageObserver((damage, applied, loss, absorbed, died) -> {
            if (damage.getAttacker() == acheron) {
                total[0] += applied;
            }
        });
        battle.castImmediate(ally.getSkills().get(SkillType.COMMON), ally, List.of(enemy));
        battle.processRequests();
        Assertions.assertTrue(total[0] > 0, "precondition: the EX follow-up dealt damage");
        return total[0];
    }

    private static final class Board {
        final Character acheron;
        final Character ally;
        final Enemy enemy = BattleFixture.dummy();
        final Battle battle;
        final List<Damage> damaged = new ArrayList<>();

        Board(boolean exRank, int allyCid) {
            this(exRank, allyCid, 0);
        }

        Board(boolean exRank, int allyCid, int eidolon) {
            acheron = CharacterFactory.create(ACHERON, LEVEL, true, null, null, eidolon, exRank);
            ally = CharacterFactory.create(allyCid, LEVEL);
            battle = new Battle(new ArrayList<>(List.of(acheron, ally)), new ArrayList<>(List.of(enemy)),
                    BattleFixture.alwaysRoll(0.99));
            battle.startBattle();
            battle.processRequests();
        }

        void mark(Enemy target) {
            target.getBuffManager().addBuff(new StackBuff(TRUE_RED, 1, true, 99));
        }

        List<Damage> observe() {
            List<Damage> mine = new ArrayList<>();
            battle.addDamageObserver((damage, applied, loss, absorbed, died) -> {
                if (damage.getAttacker() == acheron) {
                    mine.add(damage);
                    damaged.add(damage);
                }
            });
            return mine;
        }

        void allyAttack(Enemy target) {
            battle.castImmediate(ally.getSkills().get(SkillType.COMMON), ally, List.of(target));
            battle.processRequests();
        }
    }
}
