package com.laosun.aluminium.test.content.characters.acheron;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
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
            acheron = CharacterFactory.create(ACHERON, LEVEL, true, null, null, 0, exRank);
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
