package com.laosun.aluminium.test.data;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.data.EndgameModes;
import com.laosun.aluminium.data.StageBuffs;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.battle.WaveManager;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.enums.Path;
import com.laosun.aluminium.model.StageBean;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import com.laosun.aluminium.utils.StageFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.ArrayList;
import java.util.List;

/**
 * A stage effect is content in the trigger DSL, named by a project key: the catalog points at the rule file and
 * the rule applies on its event, once per battle rather than once per party member.
 */
public class StageBuffDslTest {

    /** The key the catalog uses for the round-start attack buff (it is the rule file's name, not a game id). */
    private static final String EFFECT = "memory_turbulence_high_hp_attack_up";
    private static final String FOLLOW_UP_EFFECT = "memory_turbulence_followup_resistance_down";
    private static final String ADVANCE_EFFECT = "memory_turbulence_hunt_erudition_advance";

    private static int catalogStageWith(String effectKey) {
        for (EndgameModes.Mode mode : EndgameModes.modes()) {
            for (EndgameModes.Season season : mode.seasons()) {
                for (EndgameModes.Entry entry : season.entries()) {
                    if (entry.effects().contains(effectKey)) {
                        return entry.nodes().get(0);
                    }
                }
            }
        }
        throw new AssertionError("no catalog stage carries " + effectKey);
    }

    @Test
    public void theCatalogNamesTheEffectByKeyAndItsRuleFileExists() {
        EndgameModes.EffectText effect = EndgameModes.effect(EFFECT);
        Assertions.assertTrue(effect.modelled(), "the catalog marks this effect as modelled");
        Assertions.assertTrue(StageBuffs.exists(EFFECT), "the semantic key is also the rule file's name");
        Assertions.assertFalse(StageBuffs.of(EFFECT).isEmpty(), "the rule file loads as a trigger table");
        int stageId = catalogStageWith(EFFECT);
        Assertions.assertTrue(EndgameModes.effectsOf(stageId).contains(EFFECT));
    }

    @Test
    public void atRoundStartTheStageRuleRaisesTheAttackOfHighHpAlliesOnly() {
        Assumptions.assumeFalse(Constant.stages().isEmpty(), "missing stage.json");
        int stageId = catalogStageWith(EFFECT);
        Battle withEffect = StageFactory.load(stageId, StageFactory.realTeam(), new Random(11));

        // A control with the same party, the same stage, but no catalog rules attached.
        StageBean stage = StageFactory.requireStage(stageId);
        Battle control = new Battle(StageFactory.realTeam(), new ArrayList<>(), new Random(11));
        WaveManager waves = new WaveManager(control, stage);
        control.startBattle();
        waves.nextWave();
        control.processRequests();

        for (int i = 0; i < withEffect.characters().size(); i++) {
            Character hero = withEffect.characters().get(i);
            Character plain = control.characters().get(i);
            Assertions.assertEquals(buffRateCount(plain, 0.5) + 1, buffRateCount(hero, 0.5),
                    hero.getName() + " gains one +50% ATK buff from the round-1 rule");
        }

        // The same rule must skip an ally who is not above 80% HP when the round starts.
        Battle lowered = new Battle(StageFactory.realTeam(), new ArrayList<>(), new Random(11));
        Character hurt = lowered.characters().get(0);
        lowered.setHp(hurt, hurt.getMaxHp() * 0.5);
        StageFactory.applyStageRules(lowered, stageId);
        WaveManager loweredWaves = new WaveManager(lowered, stage);
        lowered.startBattle();
        loweredWaves.nextWave();
        lowered.processRequests();
        Assertions.assertEquals(0, buffRateCount(hurt, 0.5),
                "the half-HP ally does not get the above-80% attack buff");
        Assertions.assertEquals(1, buffRateCount(lowered.characters().get(1), 0.5),
                "a full-HP ally still does");
    }

    private static int buffRateCount(Character hero, double rate) {
        return buffCount(hero, AttributeType.ATTACK, rate);
    }

    private static int buffCount(Character hero, AttributeType attribute, double rate) {
        return (int) hero.getAttribute(attribute)
                .filterBySource(com.laosun.aluminium.model.DoubleValue.Modifier.ModifierSource.BUFF)
                .stream().filter(m -> Math.abs(m.rate() - rate) < 1e-9).count();
    }

    @Test
    public void anAlliedFollowUpLowersTheHitEnemysAllTypeResistance() {
        Assumptions.assumeFalse(Constant.stages().isEmpty(), "missing stage.json");
        int stageId = catalogStageWith(FOLLOW_UP_EFFECT);
        Battle battle = StageFactory.load(stageId, StageFactory.realTeam(), new Random(12));
        Character attacker = battle.characters().get(0);
        var enemy = battle.enemyUnits().get(0);
        double before = enemy.getAttribute(AttributeType.ALL_TYPE_RESISTANCE).get();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.FOLLOW_UP, attacker, enemy, 1, 1));
        double after = enemy.getAttribute(AttributeType.ALL_TYPE_RESISTANCE).get();
        Assertions.assertEquals(before - 0.3, after, 1e-9,
                "the hit enemy loses 30% all-type RES when an ally launches a follow-up");
    }

    @Test
    public void atRoundStartOneHuntOrEruditionAllyIsBuffedAndAdvanced() {
        Assumptions.assumeFalse(Constant.stages().isEmpty(), "missing stage.json");
        int stageId = catalogStageWith(ADVANCE_EFFECT);
        Battle battle = StageFactory.load(stageId, StageFactory.realTeam(), new Random(5));
        List<Character> buffed = battle.characters().stream()
                .filter(hero -> buffCount(hero, AttributeType.ALL_DAMAGE_TYPE_BOOST, 0.5) > 0)
                .toList();
        Assertions.assertEquals(1, buffed.size(),
                "exactly one qualifying ally gets the round-start damage boost");
        Character chosen = buffed.get(0);
        Assertions.assertTrue(chosen.getPath() == Path.HUNT || chosen.getPath() == Path.ERUDITION,
                "the chosen ally is a Hunt or Erudition path character");
        Assertions.assertSame(chosen, battle.queue().peekNext(),
                "the same ally is advanced to act immediately");

        // With nobody on those paths the rule skips cleanly instead of failing the round.
        Battle noPath = StageFactory.load(stageId,
                List.of(CharacterFactory.create(1107, 80, true), CharacterFactory.create(1105, 80, true)),
                new Random(5));
        for (Character hero : noPath.characters()) {
            Assertions.assertEquals(0, buffCount(hero, AttributeType.ALL_DAMAGE_TYPE_BOOST, 0.5),
                    "no qualifying ally means no buff");
        }
    }
}
