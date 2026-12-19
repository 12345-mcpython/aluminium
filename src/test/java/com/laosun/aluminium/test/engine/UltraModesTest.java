package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.data.TriggerTables;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/**
 * The {@code ultra_modes} declaration: the loader reads a valid slot list and refuses malformed shapes, and the
 * character assembly refuses a declared row that is not an Ultra attack row.
 */
public class UltraModesTest {

    @Test
    public void theLoaderReadsTheListAndRefusesMalformedShapes() {
        Assertions.assertEquals(List.of(8, 9), TriggerTables.of(8001).getUltraModes(),
                "the shipped Trailblazer declaration is read in file order");

        for (int cid : new int[]{9027, 9028, 9029, 9030}) {
            IllegalStateException refused = Assertions.assertThrows(IllegalStateException.class,
                    () -> TriggerTables.of(cid), "fixture " + cid + " should be refused at load");
            Assertions.assertTrue(refused.getMessage() != null && refused.getMessage().contains("ultra_modes"),
                    "fixture " + cid + " should name ultra_modes: " + refused.getMessage());
        }
    }

    @Test
    public void theAssemblyRefusesAModeRowThatIsNotAnUltraAttack() {
        TriggerTable table = new TriggerTable(1002, List.of(), List.of(), Map.of(), List.of(9));
        IllegalArgumentException refused = Assertions.assertThrows(IllegalArgumentException.class,
                () -> Character.builder().cid(1002).level(80).triggerTable(table).build(),
                "a mode row that is not an Ultra attack must not become a silent wrong cast");
        Assertions.assertTrue(refused.getMessage() != null && refused.getMessage().contains("ultra_modes"),
                "the assembly error should name ultra_modes: " + refused.getMessage());
    }

    /**
     * The trigger tables of a character and its light cone/relics are merged into the one table the combatant
     * carries; the mode declaration must survive that merge.
     */
    @Test
    public void theModeListSurvivesTheEquipmentTableMerge() {
        Character tb = CharacterFactory.create(8001, 80, true, Weapon.build(20003, 80, false, 5));
        Assertions.assertEquals(List.of(8, 9),
                tb.ultraModes().stream().map(skill -> skill.getSkillSlot()).toList(),
                "the character's ultra_modes must survive the light-cone trigger-table merge");
    }
}
