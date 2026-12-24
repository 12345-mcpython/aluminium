package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Capture {@code 20261224_121633_776}: every Aha moment opens with three Elation casts
 * 1502 -> 1505 -> 1511, and 1511's True rider sees the damage of the earlier casters and its own
 * first hits.
 *
 * <p>Before this judge the engine read {@code self has_state elation:aha_instant} while only the
 * caster held the state, and fired the rider on {@code CAST_SETUP} before any hit: in the captured
 * pattern the accumulator was 0 and the rider settled only the 1.0 floor.
 */
public class AhaMomentCaptureTest {

    private static final int YAOGUANG = 1502;
    private static final int EVANESCIA = 1505;
    private static final int AHA = 1511;
    private static final String MOMENT = "elation:aha_instant";
    private static final String TOTAL = "elation:aha_damage";

    /**
     * 1502 and 1505 cast before 1511: their damage must be in {@code elation:aha_damage} even though
     * 1511 itself does not hold the moment state yet.
     */
    @Test
    public void earlierAllyElationCastersFeedTheAccumulator() {
        Run run = new Run();
        run.cast(run.yaoguang);
        run.cast(run.evanescia);

        Assertions.assertFalse(run.aha.getBuffManager().hasState(MOMENT),
                "precondition: 1511 has not cast yet and does not hold the moment state");
        Assertions.assertTrue(run.battle.partyResourceValue(TOTAL) > 0,
                "1502/1505's damage during the same Aha moment is accumulated for 1511");
    }

    /**
     * 1511's True rider reads the accumulator AFTER its own Elation hits: its total True damage is
     * 20% of everything accumulated in the moment (allies plus this cast's own Elation damage), and
     * the True rider itself is not added back to the non-True total.
     */
    @Test
    public void trueRiderReadsAfterThisCastsOwnHitsAndIsNotAccumulated() {
        Run run = new Run();
        run.cast(run.yaoguang);
        run.cast(run.evanescia);
        double before = run.battle.partyResourceValue(TOTAL);
        Assertions.assertTrue(before > 0, "precondition: earlier ally damage is accumulated");

        run.trueTotal = 0;
        run.cast(run.aha);

        double after = run.battle.partyResourceValue(TOTAL);
        Assertions.assertTrue(run.trueTotal > 2.0,
                "the rider is no longer the 1.0 floor: " + run.trueTotal);
        Assertions.assertTrue(after > before,
                "the cast's own Elation hits joined the moment total before the rider read it");
        Assertions.assertEquals(0.2 * after, run.trueTotal, 1e-6 * Math.max(1, run.trueTotal),
                "the captured rule: True = 20% of the moment's non-True damage, split among enemies");
    }

    /**
     * The moment may be opened by another caster and 1511 may never hold its state: the party-wide
     * total still has to be cleared when that moment ends.
     */
    @Test
    public void aMomentOpenedByAnotherCasterStillResetsTheTotal() {
        Run run = new Run();
        run.cast(run.yaoguang);
        double before = run.battle.partyResourceValue(TOTAL);
        Assertions.assertTrue(before > 0, "precondition: the moment collected damage");
        Assertions.assertFalse(run.aha.getBuffManager().hasState(MOMENT),
                "precondition: only 1502 holds the moment");

        Assertions.assertTrue(run.battle.closeAhaMoment(run.yaoguang), "the moment really closes");

        Assertions.assertEquals(0.0, run.battle.partyResourceValue(TOTAL), 1e-9,
                "the next moment must start from zero even though 1511 never held the moment state");
    }

    // ==================================================================

    private static final class Run {
        final Character yaoguang = CharacterFactory.create(YAOGUANG, 80);
        final Character evanescia = CharacterFactory.create(EVANESCIA, 80);
        final Character aha = CharacterFactory.create(AHA, 80);
        final Battle battle;
        double trueTotal;

        Run() {
            List<Enemy> foes = new ArrayList<>();
            foes.add(BattleFixture.monster());
            foes.add(BattleFixture.monster());
            battle = BattleFixture.started(
                    new ArrayList<>(List.of(yaoguang, evanescia, aha)), foes, BattleFixture.seeded());
            battle.processRequests();
            battle.addDamageObserver((Damage damage, double applied, double hpLoss, double shield, boolean died) -> {
                if (damage.getType() == DamageType.TRUE
                        && damage.getAttacker() == aha) {
                    trueTotal += applied;
                }
            });
        }

        void cast(Character caster) {
            battle.castImmediate(caster.getSkills().get(SkillType.ELATION_SKILL), caster,
                    new ArrayList<>(battle.enemies()));
            battle.processRequests();
        }
    }
}
