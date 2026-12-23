package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code CAST_SKILL { skill: "COMMON", skill_id: 18 }} casts a character's numbered data row instead of the
 * skill currently sitting in COMMON, at COMMON's BASE level (1514's Ice Sea Diving row is data slot 18).
 *
 * <p>Measured behaviourally: the same one-rule table casts COMMON alone (100% single) and gets one quarter of
 * the damage the data-slot cast gets (151418 aliases 151408 at level 6 = 400% Blast main), and the enhanced
 * Basic row's own HP cost/spend does not run.
 */
public class CharacterDataSlotCastTest {

    private static EffectSpec cast(String skill, Integer skillId) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "CAST_SKILL");
        TriggerSpecs.set(effect, "skill", skill);
        if (skillId != null) {
            TriggerSpecs.set(effect, "skillId", skillId);
        }
        TriggerSpecs.set(effect, "target", "self");
        return effect;
    }

    private static double damageOf(Integer skillId) {
        Character ellen = CharacterFactory.create(1514, 80);
        ellen.setTriggerTable(new TriggerTable(1514, List.of(
                TriggerSpecs.rule("BATTLE_START", List.of(), cast("COMMON", skillId)))));
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(ellen), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        return 1_000_000 - enemy.getCurrentHp();
    }

    @Test
    public void skillIdCastsTheNumberedRowAtTheNamedSlotsBaseLevel() {
        double plainBasic = damageOf(null);
        double dataSlot18 = damageOf(18);
        System.out.println("[cast-skill] COMMON=" + plainBasic + " COMMON+skill_id18=" + dataSlot18
                + " ratio=" + (dataSlot18 / plainBasic));
        Assertions.assertTrue(plainBasic > 0, "precondition: a BATTLE_START CAST_SKILL COMON lands");
        Assertions.assertEquals(4.0, dataSlot18 / plainBasic, 0.02,
                "151418 (skill_effects param_slot 8) at COMMON's base level 6 is 400% Blast main, "
                        + "while 151401 is 100% single: the COMMON row is replaced by the data slot");
    }

    @Test
    public void dataSlotOnACharacterNeedsTheLevelSlotStated() {
        Character ellen = CharacterFactory.create(1514, 80);
        ellen.setTriggerTable(new TriggerTable(1514, List.of(
                TriggerSpecs.rule("BATTLE_START", List.of(), cast(null, 18)))));
        Assertions.assertThrows(IllegalStateException.class, () -> {
            try {
                BattleFixture.started(List.of(ellen), List.of(BattleFixture.dummy()),
                        BattleFixture.alwaysRoll(1.0));
            } catch (RuntimeException wrapped) {
                if (wrapped.getClass() == RuntimeException.class && wrapped.getCause() != null) {
                    throw wrapped.getCause();
                }
                throw wrapped;
            }
        }, "a character data-slot cast without a base skill slot must be loud, not silently pick a level");
    }
}
