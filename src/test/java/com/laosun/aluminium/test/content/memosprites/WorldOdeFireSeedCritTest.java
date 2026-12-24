package com.laosun.aluminium.test.content.memosprites;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1415's memosprite skill 21, the fire-seed CRIT clause: "变身时若[火种]大于 #5 点，每超出 1 点，卡厄斯兰那的暴击伤害提高 #6%，最多可提高 #%".
 * <p>
 * The cap is the step count (`#/ #6 = 6`), so the six gates are the sentence. This judge sets [火种] to a chosen value and reads the CRIT DMG the transformation grants.
 */
public class WorldOdeFireSeedCritTest {
    private static final int LEVEL = 80;
    private static final int PHAINON = 1408;
    private static final String FIRE_SEED = "char:1408/ember";

    @Test
    public void theTransformationTurnsExcessSeedsIntoCritDamage() {
        double[] baseline = run(0);
        double[] thirteen = run(13);
        double[] twelve = run(12);
        double[] fifteen = run(15);
        System.out.println("[fire_crit] his own transformation grants +" + baseline[0] + " ; with seeds the total is +" + twelve[0]
                + " (12), +" + thirteen[0] + " (13), +" + fifteen[0] + " (15)");
        // Differences cancel whatever his OWN transformation grants, so each difference is purely the sentence's steps.
        // ANCHORED to `baseline` rather than compared with each other: a difference is blind to a uniform shift, which is exactly what a missing step looks
        // like -- measured, the mutation that disabled step 1 moved all three readings together and the difference-only version of this judge still passed.
        double step = 0.12;     // 1415's memosprite skill 21 at Lv6: #6 = 0.12, cap #7 = 0.72 (six steps)
        Assertions.assertEquals(steps(twelve[1]) * step, twelve[0] - baseline[0], 1e-6, "at the threshold, nothing is over it");
        Assertions.assertEquals(steps(thirteen[1]) * step, thirteen[0] - baseline[0], 1e-6, "one seed past the threshold is one step");
        Assertions.assertEquals(steps(fifteen[1]) * step, fifteen[0] - baseline[0], 1e-6, "three seeds past it, three steps");
    }

    /**
     * How many steps a seed count is past the threshold.
     */
    private static int steps(double seeds) {
        return (int) Math.max(0, Math.min(seeds - 12, 6));
    }

    /**
     * [the CRIT DMG the transformation granted, the seeds it ended with]
     */
    private static double[] run(int seeds) {
        Character him = CharacterFactory.create(PHAINON, LEVEL);
        Battle battle = BattleFixture.started(List.of(him),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        him = battle.characters().getFirst();
        // The step's value lives in 1415's memosprite skill row: cast the world ode on him first (it also grants +6 seeds),
        // then set the seed count to the chosen total. 1415's skill_levels.COMMON is 6 in the shipped data, so the row
        // under test is the Lv6 row (#6 = 0.12, #7 = 0.72), not the Lv1 literal the old content hardcoded.
        var odeSprite = battle.summonServant(CharacterFactory.create(1415, LEVEL));
        battle.processRequests();
        var ode = odeSprite.skillAt(21);
        Assertions.assertNotNull(ode, "precondition: slot 21");
        SkillExecutor.execute(battle, ode, odeSprite, List.of(him));
        battle.processRequests();
        // Give him the seeds DIRECTLY. A hand-built table REPLACES his loaded one -- the trap this project has hit six times -- and that would delete
        // the very rules under test, along with his own transformation.
        him.getResources().get(FIRE_SEED).setExactValue(seeds);
        battle.processRequests();
        // The total is the chosen seed count (the ode's +6 is overwritten above); read it back as the engine sees it.
        int total = him.getResources().value(FIRE_SEED);
        Assertions.assertEquals(seeds, total, "precondition: the seed count under test is in place");

        double before = him.getAttribute(AttributeType.CRIT_ATTACK).get();
        var ult = him.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA);
        Assertions.assertNotNull(ult, "precondition: he has an ultimate");
        SkillExecutor.execute(battle, ult, him, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        double after = battle.characters().getFirst().getAttribute(AttributeType.CRIT_ATTACK).get();
        return new double[]{after - before, total};
    }
}
