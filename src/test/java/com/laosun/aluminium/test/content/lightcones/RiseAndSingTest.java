package com.laosun.aluminium.test.content.lightcones;

import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Light cone 23063, from the shipped file (discipline 232).
 */
public class RiseAndSingTest {
    private static final int WEAPON_ID = 23063;
    private static final int WEARER = 1210;
    private static final int LEVEL = 80;

    @Test
    public void theShippedRulesCarryTheNumbers() {
        Character c = CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(WEAPON_ID, LEVEL));
        var casts = c.getTriggerTable().rulesFor(TriggerEvent.CAST_SETUP).stream()
                .filter(r -> r.id().startsWith("cone23063_")).toList();
        var starts = c.getTriggerTable().rulesFor(TriggerEvent.BATTLE_START).stream()
                .filter(r -> r.id().startsWith("cone23063_")).toList();
        System.out.println("[23063] cast rules=" + casts.size() + " battle rules=" + starts.size());
        Assertions.assertEquals(1, casts.size(), "the ultimate's skill point");
        Assertions.assertEquals(1, starts.size(), "the battle-start rule");
        var sp = casts.getFirst().effects().getFirst();
        var adv = starts.getFirst().effects().getFirst();
        System.out.println("[23063] spec sp op=" + sp.getOp() + " amount=" + sp.getAmount()
                + " ; advance op=" + adv.getOp() + " percent=" + adv.getPercent() + " target=" + adv.getTarget());
        Assertions.assertEquals(1.0, sp.getAmount(), 1e-9, "one skill point");
        Assertions.assertEquals("self", sp.getTarget(), "the skill point goes to the wearer");
        Assertions.assertEquals("GAIN_SKILL_POINT", sp.getOp(), "a skill point");
        // 2026-10-19: the text says 30% (#2), not 40% - the file was wrong and is fixed.
        Assertions.assertEquals(0.3, adv.getPercent(), 1e-9, "30% action advance");
        Assertions.assertEquals("self", adv.getTarget(), "the advance targets the wearer");
        Assertions.assertEquals("ADVANCE", adv.getOp(), "an action advance");
        Assertions.assertEquals("self", adv.getTarget(), "for the wearer");
        var effects = starts.getFirst().effects();
        System.out.println("[23063] battle effects=" + effects.stream()
                .map(e -> e.getOp() + "@" + e.getTarget()).toList());
        Assertions.assertEquals(3, effects.size(), "advance, the named state, and the speed boost");
        var state = effects.stream().filter(e -> "APPLY_BUFF".equals(e.getOp()))
                .findFirst().orElseThrow();
        System.out.println("[23063] the state is " + state.getBuff());
        Assertions.assertEquals("char:23063/new_voice", state.getBuff(), "the state name");
        var speed = effects.stream().filter(e -> "MODIFY_ATTR".equals(e.getOp()))
                .findFirst().orElseThrow();
        System.out.println("[23063] speed percent=" + speed.getPercent() + " target=" + speed.getTarget());
        Assertions.assertEquals(0.2, speed.getPercent(), 1e-9, "20% speed at rank 1");
        Assertions.assertEquals(2.0, speed.getTurns(), 1e-9, "for the same two turns");
        var stateEffect = effects.stream().filter(e -> "APPLY_BUFF".equals(e.getOp()))
                .findFirst().orElseThrow();
        Assertions.assertEquals(2.0, stateEffect.getTurns(), 1e-9, "the state lasts two turns");
        Assertions.assertEquals("self", stateEffect.getTarget(), "on the wearer");
        Assertions.assertEquals("all_allies", speed.getTarget(), "for the party");
    }
}
