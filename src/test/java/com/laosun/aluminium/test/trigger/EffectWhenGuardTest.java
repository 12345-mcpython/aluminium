package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Per-effect {@code when}: conditions that switch ONE effect of a rule off while its neighbours still run.
 *
 * <p>Reader: 1513's Eidolon 6 「在阿哈时刻外施放…造成额外伤害时不再消耗【热意】」 - the {@code DAMAGE} still settles,
 * only the {@code SPEND_RESOURCE} after it is conditional. This engine case pins the guard itself and the new
 * {@code aha_moment_already_open} cast fact it uses.
 */
public class EffectWhenGuardTest {
    private static final int AVENTURINE = 1513;
    private static final int LEVEL = 80;
    private static final String HEAT = "char:1513/heat";

    @Test
    public void aGuardedEffectIsSkippedWhileItsNeighbourStillRuns() {
        Assertions.assertEquals(1, heatAfterGuardedGain(0),
                "E0: the guarded +2 is skipped, the unguarded +1 still runs");
        Assertions.assertEquals(3, heatAfterGuardedGain(1),
                "E1: the guard holds and both effects run");
    }

    @Test
    public void ahaMomentAlreadyOpenAnswersZeroForTheOpeningCastAndOneInsideIt() {
        Character owner = CharacterFactory.create(AVENTURINE, LEVEL);
        EffectSpec opener = heat("char:1513/heat", 1);
        guard(opener, "aha_moment_already_open == 0");
        EffectSpec inside = heat("char:1513/heat", 10);
        guard(inside, "aha_moment_already_open == 1");
        owner.setTriggerTable(new TriggerTable(AVENTURINE,
                List.of(TriggerSpecs.rule("CAST_SETUP", List.of("actor == self"), opener, inside))));

        Battle battle = BattleFixture.battle(List.of(owner), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        var elation = owner.getSkills().get(SkillType.ELATION_SKILL);

        battle.castImmediate(elation, owner, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Assertions.assertEquals(1, owner.getResources().value(HEAT),
                "the first cast opens its own moment: already-open reads 0, so only the opener effect runs");

        battle.castImmediate(elation, owner, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Assertions.assertEquals(11, owner.getResources().value(HEAT),
                "the second cast happens while the first cast's moment is still open: already-open reads 1");
    }

    @Test
    public void aMisspelledGuardIsRefusedAtLoadTime() {
        Character owner = CharacterFactory.create(AVENTURINE, LEVEL);
        EffectSpec effect = heat("char:1513/heat", 1);
        guard(effect, "aha_moment_already_opne == 0");
        IllegalArgumentException refused = Assertions.assertThrows(IllegalArgumentException.class,
                () -> new TriggerTable(AVENTURINE,
                        List.of(TriggerSpecs.rule("TURN_START", List.of("actor == self"), effect))));
        Assertions.assertTrue(refused.getMessage().contains("aha_moment_already_opne"), refused.getMessage());
    }

    // ==================================================================

    private static int heatAfterGuardedGain(int eidolon) {
        Character owner = CharacterFactory.create(AVENTURINE, LEVEL, false, null, null, eidolon);
        EffectSpec guarded = heat(HEAT, 2);
        guard(guarded, "eidolon >= 1");
        EffectSpec plain = heat(HEAT, 1);
        owner.setTriggerTable(new TriggerTable(AVENTURINE,
                List.of(TriggerSpecs.rule("TURN_START", List.of("actor == self"), guarded, plain))));
        Battle battle = BattleFixture.battle(List.of(owner), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, owner, owner, 0, 0));
        battle.processRequests();
        return owner.getResources().value(HEAT);
    }

    private static EffectSpec heat(String resource, double amount) {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "GAIN_RESOURCE");
        TriggerSpecs.set(effect, "resource", resource);
        TriggerSpecs.set(effect, "amount", amount);
        TriggerSpecs.set(effect, "target", "self");
        return effect;
    }

    /** Sets the effect-level guard list directly: {@code TriggerSpecs.set} treats a field named "when" as rule-level JSON. */
    private static void guard(EffectSpec effect, String... conditions) {
        try {
            Field field = EffectSpec.class.getDeclaredField("when");
            field.setAccessible(true);
            field.set(effect, List.of(conditions));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot set EffectSpec.when", e);
        }
    }
}
