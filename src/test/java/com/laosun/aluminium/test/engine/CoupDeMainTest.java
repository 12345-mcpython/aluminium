package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1412："奇袭：复制一次即将施放的技能并提前施放，随后施放原技能。奇袭不会再次触发奇袭"＋
 * "奇袭结束后，消耗 6 点充能使[爵位]变回[军功]".
 *
 * <p>SAME SCENE, ONE VARIABLE: six casts promote the ally either way; the control merely removes [爵位] before the
 * peer's own skill, so the only difference is whether the copy happens.
 *
 * <p>Note: The upper bound is the anti-recursion proof: two casts, not an unbounded chain.
 */
public class CoupDeMainTest {
    private static final int OWNER = 1412;
    private static final int ALLY = 1002;
    private static final String PEERAGE = "char:1412/peerage";
    private static final String MERIT = "char:1412/merit";
    private static final String CHARGE = "char:1412/charge";

    /**
     * The peer's skill is cast twice -- the copy first, then the original -- and not forever.
     */
    @Test
    public void thePeerCastsItsSkillTwice() {
        double withCoup = damageDealt(true);
        double without = damageDealt(false);
        Assertions.assertTrue(without > 0, "precondition: the control deals damage (" + without + ")");
        Assertions.assertTrue(withCoup > without * 1.5,
                "「复制一次…提前施放，随后施放原技能」 (copies it once ... casts it in advance, then casts the original Skill) (with=" + withCoup + ", without=" + without + ")");
        Assertions.assertTrue(withCoup < without * 2.5,
                "「奇袭不会再次触发奇袭」 (a Coup de Main does not trigger another Coup de Main) -- two casts, not a chain (with=" + withCoup + ", without=" + without + ")");
    }

    /**
     * After the coup, she pays six Charge and the peerage reverts to the merit.
     *
     * <p>The talent also says 「奇袭期间无法使刻律德菈获得充能」: the copied cast does not grant its usual +1 to
     * Cerydra, while the original Skill (after the copy ends) still does. Net change from the six Charge cost and the
     * original Skill's +1 is -5, not -4.
     */
    @Test
    public void theCoupEndsBySpendingSixCharge() {
        Character owner = CharacterFactory.create(OWNER, 80);
        Character ally = CharacterFactory.create(ALLY, 80);
        Battle battle = BattleFixture.started(List.of(owner, ally),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();

        Skill hers = owner.getSkills().get(SkillType.SKILL);
        for (int i = 0; i < 6; i++) {
            SkillExecutor.execute(battle, hers, owner, List.of(ally));
            battle.processRequests();
        }
        Assertions.assertTrue(ally.getBuffManager().hasState(PEERAGE), "precondition: the holder is a peer");
        double charge = owner.getResources().value(CHARGE);
        Assertions.assertTrue(charge >= 6, "precondition: at least six Charge (" + charge + ")");

        Skill his = ally.getSkills().get(SkillType.SKILL);
        SkillExecutor.execute(battle, his, ally, List.of(battle.enemies().get(0)));
        battle.processRequests();

        Assertions.assertEquals(charge - 6 + 1, owner.getResources().value(CHARGE), 1e-9,
                "\"consumes 6 points of Charge\" (「消耗 6 点充能」) — and 「奇袭期间无法使刻律德菈获得充能」 suppresses the "
                        + "copied Skill's charge; only the original Skill's +1 (the Military Merit clause) still lands: "
                        + "net -5 (before=" + charge + ")");
        Assertions.assertFalse(ally.getBuffManager().hasState(PEERAGE),
                "\"turns Peerage (【char:1412/peerage】) back into Military Merit (【char:1412/merit】)\" (「使【char:1412/peerage】变回【char:1412/merit】」)");
        Assertions.assertTrue(ally.getBuffManager().hasState(MERIT),
                "\"turns back into Military Merit (【char:1412/merit】)\" (「变回【char:1412/merit】」) -- the merit is still there");
    }

    private static double damageDealt(boolean keepPeerage) {
        Character owner = CharacterFactory.create(OWNER, 80);
        Character ally = CharacterFactory.create(ALLY, 80);
        Battle battle = BattleFixture.started(List.of(owner, ally),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();

        Skill hers = owner.getSkills().get(SkillType.SKILL);
        for (int i = 0; i < 6; i++) {
            SkillExecutor.execute(battle, hers, owner, List.of(ally));
            battle.processRequests();
        }
        Assertions.assertTrue(ally.getBuffManager().hasState(PEERAGE), "precondition: six casts promote");
        if (!keepPeerage) {
            ally.getBuffManager().removeState(PEERAGE);
            battle.processRequests();
        }
        double before = battle.enemies().get(0).getCurrentHp();
        Skill his = ally.getSkills().get(SkillType.SKILL);
        SkillExecutor.execute(battle, his, ally, List.of(battle.enemies().get(0)));
        battle.processRequests();
        return before - battle.enemies().get(0).getCurrentHp();
    }
}
