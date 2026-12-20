package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DebuffClass;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1413: 【至暗之谜】 is a charge-counted state, not a fixed number of turns. */
public class EvernightDarkestRiddleChargeTest {
    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;
    private static final String RIDDLE = "char:1413/darkest_riddle";
    private static final String CHARGE = "char:1413/darkest_riddle_charge";
    private static final String MEMORY = "char:1413/myriad_essence";

    @Test
    public void dreamConsumesOneChargeAndTheEmptyStateEndsAtHerNextTurnStart() {
        Fixture f = new Fixture();

        Assertions.assertTrue(f.castUltimate(), "precondition: the Ultimate casts");
        Assertions.assertEquals(2, f.charge(), "the Ultimate grants 2 charges");
        Assertions.assertTrue(f.her.getBuffManager().hasState(RIDDLE), "the Ultimate enters Darkest Riddle");

        f.dream();
        Assertions.assertEquals(1, f.charge(), "Evey's Dream consumes one of the two charges");
        Assertions.assertTrue(f.her.getBuffManager().hasState(RIDDLE), "one charge remains, so the state stays");

        f.turnStarts();
        Assertions.assertEquals(1, f.charge(), "her turn start does not consume charge");
        Assertions.assertTrue(f.her.getBuffManager().hasState(RIDDLE),
                "at her turn start a remaining charge keeps the state");

        f.resummonEvey();
        f.dream();
        Assertions.assertEquals(0, f.charge(), "the second Dream consumes the last charge");
        Assertions.assertTrue(f.her.getBuffManager().hasState(RIDDLE),
                "zero charges alone do not end the state; only her turn start does");

        f.turnStarts();
        Assertions.assertFalse(f.her.getBuffManager().hasState(RIDDLE),
                "at her next turn start with no charge left, Darkest Riddle ends");
    }

    @Test
    public void leavingDarkestRiddleRemovesItsWholeHaloAndRefreshFollowsANewEvey() {
        Fixture f = new Fixture();
        double herDamageBefore = f.her.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double eveyDamageBefore = f.evey.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double controlResistBefore = f.her.getBuffManager().debuffResistOf(DebuffClass.CONTROL);
        Assertions.assertEquals(0, f.enemyRiddleBuffs(), "precondition: no Darkest Riddle halo on the enemy");

        Assertions.assertTrue(f.castUltimate(), "precondition: the Ultimate casts");
        Assertions.assertEquals(herDamageBefore + 0.60,
                f.her.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "during Darkest Riddle Evernight deals 60% more damage");
        Assertions.assertEquals(eveyDamageBefore + 0.60,
                f.evey.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "during Darkest Riddle Evey deals 60% more damage");
        Assertions.assertEquals(1.0, f.her.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9,
                "during Darkest Riddle she is immune to control");
        Assertions.assertEquals(1, f.enemyRiddleBuffs(), "the enemy carries the state's vulnerability");

        f.dream();
        Assertions.assertEquals(1, f.charge(), "precondition: one charge remains after the first Dream");
        f.resummonEvey();
        Assertions.assertEquals(eveyDamageBefore + 0.60,
                f.evey.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "a new Evey summoned during the state also receives its 60% damage boost");

        f.dream();
        Assertions.assertEquals(0, f.charge(), "precondition: the second Dream empties the charge");
        Assertions.assertTrue(f.her.getBuffManager().hasState(RIDDLE),
                "precondition: the state is still active until her turn starts");
        f.resummonEvey();
        Assertions.assertEquals(eveyDamageBefore + 0.60,
                f.evey.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "with zero charge but before her turn start, the state still boosts a summoned Evey");

        f.turnStarts();
        Assertions.assertFalse(f.her.getBuffManager().hasState(RIDDLE), "the state ends");
        Assertions.assertEquals(herDamageBefore,
                f.her.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "her 60% damage boost leaves with the state");
        Assertions.assertEquals(eveyDamageBefore,
                f.evey.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "Evey's 60% damage boost leaves with the state");
        Assertions.assertEquals(controlResistBefore,
                f.her.getBuffManager().debuffResistOf(DebuffClass.CONTROL), 1e-9,
                "control immunity leaves with the state");
        Assertions.assertEquals(0, f.enemyRiddleBuffs(), "the enemy's vulnerability leaves with the state");
    }

    @Test
    public void recastingTheUltimateAddsChargesWithoutStackingItsHalo() {
        Fixture f = new Fixture();
        double herDamageBefore = f.her.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double eveyDamageBefore = f.evey.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        Assertions.assertTrue(f.castUltimate(), "precondition: the first Ultimate casts");
        Assertions.assertTrue(f.castUltimate(), "precondition: the second Ultimate casts while the state is active");

        Assertions.assertEquals(4, f.charge(), "each Ultimate adds its 2 charges");
        Assertions.assertEquals(herDamageBefore + 0.60,
                f.her.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "recasting refreshes her 60% boost instead of stacking another 60%");
        Assertions.assertEquals(eveyDamageBefore + 0.60,
                f.evey.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "recasting refreshes Evey's 60% boost instead of stacking another 60%");
        Assertions.assertEquals(1, f.enemyRiddleBuffs(),
                "recasting refreshes the single 30% enemy vulnerability instead of stacking it");
    }

    private static final class Fixture {
        final Character her;
        final Enemy enemy;
        final Battle battle;
        Summon evey;

        Fixture() {
            her = CharacterFactory.create(EVERNIGHT, LEVEL);
            enemy = BattleFixture.dummy();
            battle = BattleFixture.started(List.of(her), List.of(enemy), BattleFixture.seeded());
            battle.processRequests();
            evey = battle.memospriteOf(her);
            Assertions.assertNotNull(evey, "precondition: battle start summoned Evey");
        }

        boolean castUltimate() {
            boolean cast = battle.castImmediate(her.getSkills().get(SkillType.ULTRA), her, List.of(enemy));
            battle.processRequests();
            return cast;
        }

        void dream() {
            evey = battle.memospriteOf(her);
            Assertions.assertNotNull(evey, "precondition: Evey is on the field to use Dream");
            her.getResources().get(MEMORY).setValue(16);
            Assertions.assertTrue(battle.castImmediate(evey.skillAt(7), evey, List.of(enemy)),
                    "precondition: Dream casts with 16 Memoria");
            battle.processRequests();
        }

        void resummonEvey() {
            evey = battle.summonMemosprite(her);
            battle.processRequests();
            Assertions.assertNotNull(evey, "precondition: Evey was summoned again");
        }

        void turnStarts() {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, her, her, 0, 0));
            battle.processRequests();
        }

        int charge() {
            return her.getResources().value(CHARGE);
        }

        long enemyRiddleBuffs() {
            return enemy.getBuffManager().activeBuffs().stream()
                    .filter(buff -> RIDDLE.equals(buff.getBuffName()))
                    .count();
        }
    }
}
