package com.laosun.aluminium.test.content.characters;

import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Declaring a technique opens the battle with the technique row's authored toughness reduction.
 * The data lives in slot 7's stance list; it is not the map basic attack's slot 6.
 */
public class TechniqueOpeningToughnessTest {

    @Test
    public void anOrdinaryTechniqueReducesWeakEnemiesToughnessFromItsSlotSevenRow() {
        for (int cid : List.of(1001, 1005, 1205, 1317)) {
            assertOpeningStance(cid, false, cid == 1317 ? 90 : 60);
        }
    }

    @Test
    public void aTechniqueThatWritesItsOwnToughnessIsNotChargedTwice() {
        for (int cid : List.of(1006, 1308)) {
            Character caster = CharacterFactory.create(cid, 80);
            Enemy enemy = BattleFixture.monster();
            enemy.setStance(100);
            enemy.addWeakness(GameData.DEFAULT.skills().get(cid).get(7).element());
            Battle battle = new Battle(new ArrayList<>(List.of(caster)), new ArrayList<>(List.of(enemy)),
                    BattleFixture.alwaysRoll(0.99));
            battle.markTechniqueUsed(caster);
            battle.startBattle();
            battle.processRequests();
            Assertions.assertEquals(40, enemy.getStance(), 1e-6,
                    cid + "'s explicit rule owns its technique hit and must not stack with the slot-7 default");
        }
    }

    @Test
    public void withoutADeclaredTechniqueTheSlotSevenBarIsUntouched() {
        assertOpeningStance(1005, true, 0);
    }

    /**
     * Declaring Cyrene's technique must not make startBattle classify her list-valued state conditions as if each were
     * a single string. The opening path asks every technique rule for its source, even when it only wants to decide
     * whether to apply the default toughness hit.
     */
    @Test
    public void aListValuedStateRuleDoesNotBreakTheTechniqueOpening() {
        Character caster = CharacterFactory.create(1415, 80);
        Enemy enemy = BattleFixture.monster();
        enemy.setStance(1000);
        Battle battle = new Battle(new ArrayList<>(List.of(caster)), new ArrayList<>(List.of(enemy)),
                BattleFixture.alwaysRoll(0.99));
        battle.markTechniqueUsed(caster);

        Assertions.assertDoesNotThrow(battle::startBattle,
                "the technique classifier must read list-valued state predicates without treating them as a string");
        Assertions.assertTrue(caster.getBuffManager().hasState("sys:technique"),
                "the declared technique still opens through the normal path");
    }

    private static void assertOpeningStance(int cid, boolean techniqueOff, double expectedLoss) {
        Character caster = CharacterFactory.create(cid, 80);
        Enemy weak = BattleFixture.monster();
        DamageElement element = GameData.DEFAULT.skills().get(cid).get(7).element();
        weak.addWeakness(element);
        weak.setStance(100);
        Battle battle = new Battle(new ArrayList<>(List.of(caster)), new ArrayList<>(List.of(weak)),
                BattleFixture.alwaysRoll(0.99));
        if (!techniqueOff) {
            battle.markTechniqueUsed(caster);
        }
        battle.startBattle();
        battle.processRequests();
        Assertions.assertTrue(caster.getSkills().get(SkillType.TECHNIQUE).getData().isLoaded(),
                "precondition: the technique row is attached");
        Assertions.assertEquals(100 - expectedLoss, weak.getStance(), 1e-6,
                cid + " opening technique toughness reduction");
    }
}
