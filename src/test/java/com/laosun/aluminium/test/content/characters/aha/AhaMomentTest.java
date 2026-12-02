package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 欢愉技 满月，是神在的时间 (槽 20): 「对敌方全体造成 60% 的量子属性欢愉伤害，并基于本次阿哈时刻我方目标造成的非真实伤害
 * 总和的 20% 造成真实伤害，由敌方全体均分。」
 *
 * <p><b>What the moment is.</b> 「阿哈时刻」 is not a phase in this engine: it is the one-turn state {@code elation:aha_instant},
 * applied on the {@code CAST_SETUP} of an Elation skill - the shape 1513's file established, and the one 1501's trace reads when
 * it says 「阿哈时刻结束时」. So the moment's boundary is a state boundary, and the accumulator rides on it:
 *
 * <ul>
 *   <li>the moment itself is opened by the ENGINE on any Elation-skill cast ({@code Battle.openAhaMoment}), so no rule in
 *       this file does it - see {@code ElationMomentIsSystemTest};</li>
 *   <li>{@code moment_damage_accumulates} - while AHA holds it, every ally's settled damage is added to
 *       {@code elation:aha_damage};</li>
 *   <li>{@code moment_total_resets_when_it_ends} - clear that counter when the state ends;</li>
 *   <li>{@code elation_skill_true_damage_rider} - the 20% share, split among the enemies, as TRUE damage.</li>
 * </ul>
 *
 * <p><b>What it does not do.</b> 「非真实伤害」 cannot be excluded (the {@code damage_type_is} keyword takes one type and cannot be
 * negated), so the rider's own true instance is counted as well - after it was read, and cleared at the moment's end, so nothing
 * leaks into the next moment. Recorded in the rule's {@code _note}.
 */
public class AhaMomentTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final String MOMENT = "elation:aha_instant";
    private static final String TOTAL = "elation:aha_damage";

    /** 「阿哈时刻」 starts with the Elation skill: the state is on Aha. */
    @Test
    public void theElationSkillOpensTheMoment() {
        Run run = new Run();
        Assertions.assertFalse(run.aha.getBuffManager().hasState(MOMENT), "precondition: no moment yet");

        run.castElationSkill();

        Assertions.assertTrue(run.aha.getBuffManager().hasState(MOMENT), "「阿哈时刻」 opened by the Elation skill");
    }

    /**
     * 「对敌方全体造成 60% 的量子属性欢愉伤害」: the row's own AoE lands on EVERY enemy.
     *
     * <p>This is the guard for a mistake that was measured, not imagined: before {@code skill_effects.json} curated this row,
     * the engine's {@code ElationDamage} branch read the two-parameter row as 「segment count = round(0.6) = 1, per-segment
     * share = #2」 and settled <b>nothing at all</b> - the Elation skill dealt 0 damage, and only the 20% true rider landed.
     */
    @Test
    public void theRowsAoeLandsOnEveryEnemy() {
        Run run = new Run();

        run.castElationSkill();

        Assertions.assertEquals(2, run.elationInstances(),
                "one AoE instance per enemy: " + run.elationInstances());
    }

    /** 「本次阿哈时刻我方目标造成的…伤害总和」: an ally's damage while the moment runs is added up. */
    @Test
    public void allyDamageDuringTheMomentIsAddedUp() {
        Run run = new Run();
        run.castElationSkill();
        double afterTheSkill = run.total();

        run.allyAttacks();

        Assertions.assertTrue(run.total() > afterTheSkill,
                "the ally's damage joins the total: " + afterTheSkill + " -> " + run.total());
    }

    /** Outside the moment nothing accumulates: the counter only exists while 「本次阿哈时刻」 runs. */
    @Test
    public void damageOutsideTheMomentIsNotCounted() {
        Run run = new Run();

        run.allyAttacks();

        Assertions.assertEquals(0.0, run.total(), 1e-9, "no moment, no total");
    }

    /** 「基于…总和的 20% 造成真实伤害，由敌方全体均分」: the rider settles as TRUE damage. */
    @Test
    public void theTrueDamageRiderSettles() {
        Run run = new Run();
        run.allyAttacks();

        run.castElationSkill();

        Assertions.assertTrue(run.trueInstances() > 0,
                "the 20% share settles as TRUE damage: " + run.trueInstances() + " instance(s)");
    }

    /** 「本次」: the counter is cleared when the moment ends, so the next moment starts from zero. */
    @Test
    public void theTotalIsClearedWhenTheMomentEnds() {
        Run run = new Run();
        run.castElationSkill();
        run.allyAttacks();
        Assertions.assertTrue(run.total() > 0, "precondition: the moment collected something");

        run.endMoment();

        Assertions.assertEquals(0.0, run.total(), 1e-9, "「本次阿哈时刻」 - the next one starts from zero");
    }

    // ==================================================================

    private static final class Run {
        private final Character aha;
        private final Character ally;
        private final Battle battle;
        private int trueSettled;
        private int elationSettled;

        private Run() {
            aha = CharacterFactory.create(AHA, LEVEL);
            ally = CharacterFactory.create(1001, LEVEL);
            List<Enemy> foes = new ArrayList<>();
            foes.add(BattleFixture.monster());
            foes.add(BattleFixture.monster());
            battle = new Battle(new ArrayList<>(List.of(aha, ally)), foes, BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
            battle.addDamageObserver((Damage damage, double applied, double hpLost, double shield, boolean died) -> {
                if (!damage.isOnAttackerSide(aha)) {
                    return;
                }
                if (damage.getType() == DamageType.TRUE) {
                    trueSettled++;
                } else if (damage.getType() == DamageType.ELATION) {
                    elationSettled++;
                }
            });
        }

        private void castElationSkill() {
            battle.castImmediate(aha.getSkills().get(SkillType.ELATION_SKILL), aha,
                    new ArrayList<>(battle.enemies()));
            battle.processRequests();
        }

        private void allyAttacks() {
            battle.castImmediate(ally.getSkills().get(SkillType.COMMON), ally,
                    List.of(battle.enemies().getFirst()));
            battle.processRequests();
        }

        private void endMoment() {
            battle.fireStateEnded(aha, MOMENT, 0);
            battle.processRequests();
        }

        private double total() {
            return battle.partyResourceValue(TOTAL);
        }

        private int trueInstances() {
            return trueSettled;
        }

        private int elationInstances() {
            return elationSettled;
        }
    }
}
