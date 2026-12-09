package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.test.support.BattleFixture;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The three unit flags a battle writes as it goes must not follow a combatant into its next battle.
 *
 * <p><b>What it caught.</b> {@code CanHit.onBattleStart} cleared the firing-limit family and nothing else, so a
 * combatant put into a second battle kept everything the first one wrote. Measured on one object across two
 * battles: it was still untargetable, its last Elation slot still read 21, and three casts still ignored the
 * weakness gate. {@code lastElationSkillId}'s own javadoc says the slot is {@code 0} "before the first one", and a
 * second battle has had no cast yet.
 *
 * <p><b>Why only three.</b> The other per-battle stores of {@code CanHit} - health, energy, shield, buffs, resources
 * and the conditional heal bonuses - are stated BEFORE {@code startBattle()} on purpose: the declared map attacks and
 * the technique states are applied before this hook runs, and fixtures open a battle on a wounded unit, a filled
 * energy bar or a granted shield. Clearing them here took those away across the suite, so this case neither asserts
 * nor clears them; which seam should carry that reset is a separate decision.
 */
public class PerBattleUnitFlagsDoNotSurviveTest {

    @Test
    public void aReusedCombatantDoesNotInheritTheFlagsItsFirstBattleWrote() {
        Character unit = Character.fromAttributes("reused", 1000, 100, 100, 100);
        BattleFixture.started(List.of(unit), List.of(BattleFixture.monster()));

        unit.setUntargetable(true);
        unit.setLastElationSkillId(21);
        unit.markIgnoreWeaknessCasts(3);

        BattleFixture.started(List.of(unit), List.of(BattleFixture.monster()));

        Assertions.assertAll(
                () -> Assertions.assertFalse(unit.isUntargetable(),
                        "a unit that was untargetable in the first battle is still untargetable in the second"),
                () -> Assertions.assertEquals(0, unit.getLastElationSkillId(),
                        "the second battle has had no Elation cast yet, so the slot must read 0 again"),
                () -> Assertions.assertFalse(unit.ignoresWeaknessThisCast(),
                        "the casts allowed to ignore the weakness gate were the first battle's to spend"));
    }
}