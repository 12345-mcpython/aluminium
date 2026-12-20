package com.laosun.aluminium.test.content.characters.yaoguang;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1502 Yaoguang E4: only the Aha extra turn queued by HER ultimate gives allies' Elation skills x1.5. */
public class YaoGuangEidolonFourTest {
    private static final int WEARER = 1502;
    private static final String PENDING = "internal:1502/ult_aha_turn_pending";
    private static final String ACTIVE = "internal:1502/ult_aha_turn_active";

    @Test
    public void theUltimateQueuedAhaTurnRaisesAnElationSkillInstanceAndItsEndRemovesIt() {
        Scene control = scene(4, false);
        double baseLoss = control.elationSkillLoss();
        Assertions.assertFalse(control.yaoguang.getBuffManager().hasState(ACTIVE),
                "before the ultimate-triggered extra turn there is no E4 boost");

        Scene s = scene(4, true);
        Assertions.assertTrue(s.yaoguang.getBuffManager().hasState(PENDING),
                "the ultimate queued Aha's extra turn and left the pending marker");
        Assertions.assertFalse(s.yaoguang.getBuffManager().hasState(ACTIVE),
                "the queued turn has not started yet");
        Summon aha = s.battle.summonsOf(s.yaoguang).getFirst();
        s.battle.fire(TriggerPayload.Simple.of(TriggerEvent.EXTRA_TURN_STARTED, aha, aha, 0, 0));
        Assertions.assertTrue(s.yaoguang.getBuffManager().hasState(ACTIVE),
                "the extra turn starts and activates the E4 state");
        Assertions.assertFalse(s.yaoguang.getBuffManager().hasState(PENDING),
                "the ult's pending marker was consumed by this turn");
        Assertions.assertEquals(0.5, s.ally.getAttribute(AttributeType.ELATION_SKILL_DAMAGE_BOOST).get(), 1e-9,
                "the named E4 modifier gives every ally +50% Elation-skill multiplier while the turn is active");
        // The engine factor itself, isolated from the skill's own side effects: two identical unscaled worlds, one with
        // the attribute set. The settled skill base (before crit) must be exactly the original x1.5.
        Scene plain = scene(4, false);
        Scene tagged = scene(4, false);
        tagged.ally.getAttribute(AttributeType.ELATION_SKILL_DAMAGE_BOOST).base(0.5);
        tagged.ally.getAttribute(AttributeType.ELATION_SKILL_DAMAGE_BOOST).get();
        Assertions.assertEquals(1.5, tagged.elationSkillLoss() / plain.elationSkillLoss(), 1e-4,
                "an ally's Elation-skill damage with this attribute settles at 150% of the same baseline instance");
        Assertions.assertEquals(baseLoss, plain.elationSkillLoss(), 1e-6,
                "the baseline battle without the attribute is stable across the same deterministic cast");

        s.battle.fire(TriggerPayload.Simple.of(TriggerEvent.EXTRA_TURN_ENDED, aha, aha, 0, 0));
        Assertions.assertFalse(s.yaoguang.getBuffManager().hasState(ACTIVE),
                "EXTRA_TURN_ENDED removes the E4 state immediately");
        Assertions.assertEquals(0.0,
                s.ally.getAttribute(AttributeType.ELATION_SKILL_DAMAGE_BOOST).get(), 1e-9,
                "after that extra turn ends the ally's Elation-skill multiplier is back at its original value");
    }

    @Test
    public void anotherSourceOfAhaExtraTurnDoesNotActivateTheUltimateBoundBoost() {
        Scene s = scene(4, false);
        double baseLoss = s.elationSkillLoss();
        Summon aha = s.battle.summonsOf(s.yaoguang).getFirst();
        s.battle.fire(TriggerPayload.Simple.of(TriggerEvent.EXTRA_TURN_STARTED, aha, aha, 0, 0));
        Assertions.assertFalse(s.yaoguang.getBuffManager().hasState(ACTIVE),
                "without the ultimate's pending marker this Aha extra turn is not the one E4 names");
        Assertions.assertEquals(baseLoss, s.elationSkillLoss(), 1e-6,
                "so the ally's Elation skill gets no x1.5 from an unrelated Aha extra turn");
    }

    @Test
    public void eidolonThreeHasTheLifecycleMarkersButNoDamageBoost() {
        Scene s = scene(3, true);
        Summon aha = s.battle.summonsOf(s.yaoguang).getFirst();
        s.battle.fire(TriggerPayload.Simple.of(TriggerEvent.EXTRA_TURN_STARTED, aha, aha, 0, 0));
        Assertions.assertTrue(s.yaoguang.getBuffManager().hasState(ACTIVE),
                "the source/lifecycle marker is independent of the E4 rank gate");
        Assertions.assertEquals(0.0,
                s.ally.getAttribute(AttributeType.ELATION_SKILL_DAMAGE_BOOST).get(), 1e-9,
                "the boost effect is min_eidolon4, so the E3 lifecycle does not grant it");
        Assertions.assertEquals(0.0,
                s.ally.getAttribute(AttributeType.ELATION_SKILL_DAMAGE_BOOST).get(), 1e-9,
                "but at E3 the min_eidolon4 boost is not granted, so its damage multiplier stays at baseline");
    }

    private static Scene scene(int eidolon, boolean castUlt) {
        Character her = CharacterFactory.create(WEARER, 80, false, null, null, eidolon);
        Character ally = CharacterFactory.create(1505, 80);
        Enemy enemy = Enemy.fromAttributes("elation probe", 1.0e15, 100, 100, 100);
        Battle battle = BattleFixture.started(List.of(her, ally), List.of(enemy), BattleFixture.alwaysRoll(0.999));
        battle.processRequests();
        if (castUlt) {
            her.setCurrentEnergy(her.getMaxEnergy());
            battle.castImmediate(her.getSkills().get(SkillType.ULTRA), her, List.of());
            battle.processRequests();
            Assertions.assertTrue(her.getBuffManager().hasState(PENDING),
                    "precondition: the ultimate queued Aha's extra turn and left the pending marker");
        }
        return new Scene(battle, her, ally, enemy);
    }

    private record Scene(Battle battle, Character yaoguang, Character ally, Enemy enemy) {
        double elationSkillLoss() {
            double before = enemy.getCurrentHp();
            battle.castImmediate(ally.getSkills().get(SkillType.ELATION_SKILL), ally, List.of(enemy));
            battle.processRequests();
            return before - enemy.getCurrentHp();
        }
    }
}
