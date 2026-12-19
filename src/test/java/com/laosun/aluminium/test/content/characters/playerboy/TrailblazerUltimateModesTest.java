package com.laosun.aluminium.test.content.characters.playerboy;

import com.laosun.aluminium.battle.AutoPolicy;
import com.laosun.aluminium.battle.BattleDriver;
import com.laosun.aluminium.battle.SkillPolicy;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 8001/8002 Trailblazer (Destruction)'s two-mode Ultimate: 「在两种攻击模式中选择其一」.
 *
 * <p>The primary Ultra row (slot 3) is a selector. The attack rows are declared in the character files as
 * {@code ultra_modes: [8, 9]}: 8 = 全胜•再见安打 (450% single target), 9 = 全胜•安息全垒打 (270% main + 162% adjacent).
 * The engine exposes them through {@link Character#ultraModes()} and lets a policy choose one through
 * {@code castUltra(user, targets, mode)} / {@link com.laosun.aluminium.battle.SkillPolicy}. The trace 斗志's
 * second half boosts only the blast mode's main target.
 */
public class TrailblazerUltimateModesTest {

    private static final int LEVEL = 80;

    /**
     * The declarations are readable at the Ultimate's current level, are Ultra rows, and are not inferred for
     * characters that merely happen to have extra Ultra rows (1317/1507 have those for other mechanics).
     */
    @Test
    public void bothUltimateModesAreDeclaredAndNotInferred() {
        for (int cid : new int[]{8001, 8002}) {
            Character tb = CharacterFactory.create(cid, LEVEL);
            Skill base = tb.getSkills().get(SkillType.ULTRA);
            List<Skill> modes = tb.ultraModes();
            Assertions.assertEquals(2, modes.size(), "cid " + cid + ": two declared modes");
            Assertions.assertEquals(8, modes.get(0).getSkillSlot(), "cid " + cid + ": the single-target mode");
            Assertions.assertEquals(9, modes.get(1).getSkillSlot(), "cid " + cid + ": the blast mode");
            int level = tb.skillLevel(base);
            Assertions.assertEquals(level, modes.get(0).getLevel(),
                    "cid " + cid + ": a mode uses the Ultimate's current level");
            Assertions.assertEquals(level, modes.get(1).getLevel(),
                    "cid " + cid + ": a mode uses the Ultimate's current level");
            Assertions.assertEquals("Ultra", modes.get(0).getData().getSkillType());
            Assertions.assertEquals("Ultra", modes.get(1).getData().getSkillType());
        }
        Assertions.assertTrue(CharacterFactory.create(1317, LEVEL).ultraModes().isEmpty(),
                "1317 has extra Ultra rows, but no ultra_modes declaration: the engine must not invent a mode choice");
    }

    /**
     * The 能量 gate is still the Ultimate's, and the chosen mode — not the selector row or a no-op — is what
     * executes. The Blast mode reaches both the aimed enemy and its neighbour.
     */
    @Test
    public void theUltimateGateChargesEnergyAndCastsTheChosenMode() {
        Character tb = CharacterFactory.create(8001, LEVEL);
        Enemy main = target("靶子·主");
        Enemy adjacent = target("靶子·邻");
        Battle battle = BattleFixture.started(List.of(tb), List.of(main, adjacent), BattleFixture.alwaysRoll(1.0));
        Skill blast = mode(tb, 9);

        Assertions.assertFalse(battle.castUltra(tb, List.of(main), blast),
                "before the Ultimate is ready, the mode may not be cast for free");
        tb.setCurrentEnergy(tb.getMaxEnergy());
        double mainBefore = main.getCurrentHp();
        double adjacentBefore = adjacent.getCurrentHp();
        Assertions.assertTrue(battle.castUltra(tb, List.of(main), blast), "with energy, the chosen row is cast");
        Assertions.assertTrue(main.getCurrentHp() < mainBefore, "the aimed target takes the Blast mode's main hit");
        Assertions.assertTrue(adjacent.getCurrentHp() < adjacentBefore, "the Blast mode reaches the adjacent target");
    }

    /**
     * The single-target and Blast rows have their own scale. With two identical, non-weakened targets (0 DEF):
     * <ul>
     *   <li>mode 8 main = 450%; mode 9 main = 270% × the trace 斗志's +25% = 337.5% ⇒ ratio 4/3;</li>
     *   <li>mode 9 main / mode 9 adjacent = 337.5% / 162% ⇒ the trace applies to the designated target only.</li>
     * </ul>
     */
    @Test
    public void theBlastModeAndTheMainTargetTraceUseTheirOwnRows() {
        double[] single = damageByMode(8);
        double[] blast = damageByMode(9);
        Assertions.assertEquals(0.0, single[1], 1e-6, "the single-target mode does not hit an adjacent target");
        Assertions.assertTrue(single[0] > 0 && blast[0] > 0 && blast[1] > 0, "both modes deal damage");
        Assertions.assertEquals(4.5 / (2.7 * 1.25), single[0] / blast[0], 1e-6,
                "mode 8 = 450%; mode 9 main = 270% + the trace's 25%");
        Assertions.assertEquals((2.7 * 1.25) / 1.62, blast[0] / blast[1], 1e-6,
                "the trace boosts the blast mode's main target, not its adjacent target");
    }

    /**
     * E5 raises the Ultimate's level by 2. The mode rows are resolved at the Ultimate's current level, so both
     * declared modes follow that raise (this is what the data's 800108/800109 +2 entries mean for the mode rows).
     */
    @Test
    public void theUltimateLevelRaiseAppliesToBothModes() {
        Character tb = CharacterFactory.create(8001, LEVEL, false, null, null, 5);
        BattleFixture.started(List.of(tb), List.of(target("靶子")), BattleFixture.seeded());
        int ultraLevel = tb.skillLevel(tb.getSkills().get(SkillType.ULTRA));
        Assertions.assertTrue(ultraLevel > 10, "precondition: E5 raised the Ultimate's level");
        for (Skill mode : tb.ultraModes()) {
            Assertions.assertEquals(ultraLevel, mode.getLevel(),
                    "mode " + mode.getSkillSlot() + " follows the raised Ultimate level");
            Assertions.assertEquals(ultraLevel, tb.skillLevel(mode),
                    "the engine's one skill-level resolver reads the mode at the effective level");
        }
    }

    /**
     * The reference policy must not pick the mode-selector row (slot 3, a no-op attack); it offers the first
     * declared mode instead.
     */
    @Test
    public void theDefaultPolicyChoosesAModeInsteadOfTheSelector() {
        Character tb = CharacterFactory.create(8001, LEVEL);
        Battle battle = BattleFixture.started(List.of(tb), List.of(target("靶子")), BattleFixture.seeded());
        tb.setCurrentEnergy(tb.getMaxEnergy());
        SkillPolicy.Decision decision = new AutoPolicy().choose(battle, tb);
        Assertions.assertNotNull(decision, "the default policy should return an action with the ultimate ready");
        Assertions.assertEquals(8, decision.skill().getSkillSlot(),
                "the reference policy chooses the first declared mode, not the slot-3 selector");
    }

    /**
     * A player policy (not just the direct {@code castUltra} API) can choose the Blast mode; the turn loop routes
     * that decision through the Ultimate gate and executes the chosen row.
     */
    @Test
    public void aPolicyCanChooseTheBlastMode() {
        Character tb = CharacterFactory.create(8001, LEVEL);
        Enemy main = target("靶子·主");
        Enemy adjacent = target("靶子·邻");
        Battle battle = BattleFixture.started(List.of(tb), List.of(main, adjacent), BattleFixture.seeded());
        tb.setCurrentEnergy(tb.getMaxEnergy());
        Skill chosen = mode(tb, 9);
        SkillPolicy policy = (b, actor) -> actor == tb && b.isUltraReady(tb)
                ? SkillPolicy.Decision.of(chosen, List.of(main), "choose the Blast Ultimate mode")
                : null;
        BattleDriver driver = new BattleDriver(battle, policy, 8);
        double mainBefore = main.getCurrentHp();
        double adjacentBefore = adjacent.getCurrentHp();
        for (int step = 0; step < 6 && main.getCurrentHp() == mainBefore; step++) {
            driver.step();
        }
        Assertions.assertTrue(main.getCurrentHp() < mainBefore, "the policy's chosen mode was executed");
        Assertions.assertTrue(adjacent.getCurrentHp() < adjacentBefore,
                "the executed row was the Blast mode (it reached the adjacent target)");
    }

    /**
     * The ordinary action gate ({@code Battle.useSkill} / {@code CastService}) must treat a mode row as an Ultimate
     * too, not let a direct caller cast it for free outside the ready threshold.
     */
    @Test
    public void theDirectCastGateAlsoChargesTheUltimateMode() {
        Character tb = CharacterFactory.create(8001, LEVEL);
        Enemy target = Enemy.fromAttributes("慢靶子", 10_000_000, 0, 100, 1);
        Battle battle = BattleFixture.started(List.of(tb), List.of(target), BattleFixture.seeded());
        battle.stepForward();
        Assertions.assertNotNull(battle.currentMove(), "precondition: a turn is open");
        Assertions.assertSame(tb, battle.currentMove().getCanHit(),
                "precondition: the faster Trailblazer acts first");
        Skill blast = mode(tb, 9);

        Assertions.assertFalse(battle.useSkill(blast, List.of(target)),
                "CastService refuses the mode before the Ultimate is ready");
        tb.setCurrentEnergy(tb.getMaxEnergy());
        double before = target.getCurrentHp();
        Assertions.assertTrue(battle.useSkill(blast, List.of(target)),
                "CastService accepts the declared mode through the Ultimate gate");
        Assertions.assertTrue(target.getCurrentHp() < before, "the selected mode dealt its damage");
    }

    private static double[] damageByMode(int slot) {
        Character tb = CharacterFactory.create(8001, LEVEL);
        Enemy main = target("靶子·主");
        Enemy adjacent = target("靶子·邻");
        Battle battle = BattleFixture.started(List.of(tb), List.of(main, adjacent), BattleFixture.alwaysRoll(1.0));
        tb.setCurrentEnergy(tb.getMaxEnergy());
        double mainBefore = main.getCurrentHp();
        double adjacentBefore = adjacent.getCurrentHp();
        Assertions.assertTrue(battle.castUltra(tb, List.of(main), mode(tb, slot)),
                "the ultimate mode " + slot + " should cast");
        return new double[]{mainBefore - main.getCurrentHp(), adjacentBefore - adjacent.getCurrentHp()};
    }

    private static Skill mode(Character tb, int slot) {
        return tb.ultraModes().stream().filter(skill -> skill.getSkillSlot() == slot).findFirst()
                .orElseThrow(() -> new AssertionError("no declared mode at slot " + slot));
    }

    private static Enemy target(String name) {
        return Enemy.fromAttributes(name, 10_000_000, 0, 100, 100);
    }
}
