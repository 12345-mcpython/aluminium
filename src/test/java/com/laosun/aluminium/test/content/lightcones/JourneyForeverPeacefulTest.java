package com.laosun.aluminium.test.content.lightcones;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Light cone 21053: "使装备者提供的护盾量提高 12%，我方目标持有护盾时，造成的伤害提高 12%".
 *
 * <p>Unlike 22003/23009/23015 this cone has NO ability_property row, so the constant half is ours too. The conditional half is
 * an aura that needs no new vocabulary: `actor is_ally` plus the existing `actor has_shield`.
 *
 * <p>愿旅途永远坦然 (21053): 「使装备者提供的护盾量提高 12%；<b>我方目标持有护盾时</b>，造成的伤害提高 12%」.
 *
 * <p><b>What the old note was stuck on.</b> It wanted a judge and stopped at 「BOOST_DAMAGE 要一次真实施放才读得到」 - a manual
 * {@code fire} throws 「没有实例」 because the op reads the instance being settled. So this test performs a REAL cast: the shielded
 * ally attacks, and the instance it settles carries the boost.
 */
public class JourneyForeverPeacefulTest {
    private static final int CONE = 21053;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    // From the merged JourneyForeverPeacefulConeTest: a wearer and a DIFFERENT ally, because that judge shields the ally.
    private static final int WEARER = 1001;
    private static final int SHIELD_ALLY = 1204;

    private Character ally(boolean withCone) {
        return withCone
                ? CharacterFactory.create(ALLY, LEVEL, true, Weapon.build(CONE, LEVEL, false, 1))
                : CharacterFactory.create(ALLY, LEVEL);
    }

    private double hit(Character unit, boolean shielded) {
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(unit), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        if (shielded) {
            battle.grantShield(unit, unit, 500);
        }
        return battle.applyDamage(enemy, new Damage(unit, enemy, DamageElement.QUANTUM, DamageType.NORMAL, 1000));
    }

    @Test
    public void bothHalvesAreWrittenAndTheConstantIsOurs() {
        Character unit = ally(true);
        int constants = 0;
        for (var rule : unit.getTriggerTable().matching(TriggerEvent.BATTLE_START,
                new TriggerTable.TriggerContext(unit, unit, unit, 0, 0))) {
            for (var effect : rule.effects()) {
                if ("SHIELD_BOOST".equals(effect.getAttribute())) {
                    constants++;
                    System.out.println("[21053] shield boost rule percent=" + effect.getPercent());
                    Assertions.assertEquals(0.12, effect.getPercent(), 1e-9, "rank 1 states 12%");
                }
            }
        }
        Assertions.assertEquals(1, constants, "this cone has no ability_property row, so we write the constant");
        // Note: BATTLE_START must actually FIRE before the attribute moves: reading the trigger table alone proves nothing
        // (measured: boostedShield returned exactly 1000 until a battle was started).
        Character bare = ally(false);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(unit, bare), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        double boostWith = Battle.boostedShield(unit, 1000);
        double boostWithout = Battle.boostedShield(bare, 1000);
        System.out.println("[21053] boostedShield with cone=" + boostWith + " without=" + boostWithout);
        Assertions.assertEquals(1000 * 0.12, boostWith - 1000, 1e-6, "the shield really is 12% bigger");
        Assertions.assertEquals(1000, boostWithout, 1e-9, "and nothing without the cone");
    }

    @Test
    public void theShieldGatedHalfNeedsBothTheConeAndAShield() {
        double shielded = hit(ally(true), true);
        double bare = hit(ally(true), false);
        double control = hit(ally(false), true);
        System.out.println("[21053] shielded=" + shielded + " bare=" + bare + " control(no cone)=" + control);
        // MEASURED first, then pinned: the shielded hit is exactly 12% bigger. "shielded > bare" alone let a halved
        // percentage survive (measured: reds 0), because the inequality still held.
        Assertions.assertEquals(1.12, shielded / bare, 1e-6,
                "holding a shield raises the damage dealt by exactly the authored 12%");
        // Note: The pair above does NOT move when the shield CONDITION is removed: both readings then carry the boost and
        // the ratio survives (measured: reds 0). The pair that does move pairs the shielded hit with a CONE-LESS shielded
        // control, whose reading nothing in this cone touches.
        System.out.println("[21053] shielded/control = " + (shielded / control));
        Assertions.assertEquals(1.12, shielded / control, 1e-6,
                "the shield condition is what separates a shielded hit from the same hit without the cone");
        // Note: But BOTH readings above hold a shield, so the condition is TRUE in each and removing it changes nothing
        // (measured: reds 0, three attempts). What proves the condition is a reading where it is FALSE: the SAME cone
        // wearer with no shield must deal exactly what a cone-less wearer deals.
        System.out.println("[21053] bare/control = " + (bare / control));
        Assertions.assertEquals(1.0, bare / control, 1e-6,
                "without a shield this cone adds nothing: the condition is doing the work");
        Assertions.assertEquals(bare, control, 1e-6, "without the cone a shield changes nothing");
    }

    // ==================================================================
    // Merged from JourneyForeverPeacefulConeTest.

    private static final class Run {
        private final Character wearer;
        private final Character ally;
        private final Battle battle;
        private final Enemy enemy;
        private final double[] last = new double[1];

        Run(boolean withCone) {
            wearer = withCone
                    ? CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(21053, LEVEL, false, 1))
                    : CharacterFactory.create(WEARER, LEVEL);
            ally = CharacterFactory.create(SHIELD_ALLY, LEVEL);
            enemy = BattleFixture.monster();
            battle = new Battle(new ArrayList<>(List.of(wearer, ally)), new ArrayList<>(List.of(enemy)),
                    BattleFixture.seeded());
            battle.startBattle();
            // NORMAL only: a break instance is settled on the same attack and is an order of magnitude larger (measured:
            // the second hit broke the target and the last-settled value was 4843.99 against a 536.48 normal hit).
            battle.addDamageObserver((Damage damage, double applied, double hpLost, double shield, boolean died) -> {
                if (damage.getType() == com.laosun.aluminium.enums.DamageType.NORMAL) {
                    last[0] = damage.toValue();
                }
            });
        }

        double allyAttack() {
            battle.castImmediate(ally.getSkills().get(SkillType.COMMON), ally, List.of(enemy));
            battle.processRequests();
            return last[0];
        }

        void shieldTheAlly() {
            battle.grantShield(wearer, ally, 400, "judge");
        }
    }

    /**
     * The shielded ally hits harder - and only while it is shielded.
     */
    @Test
    public void aShieldedAllyDealsMoreDamage() {
        Run withCone = new Run(true);
        double bare = withCone.allyAttack();
        withCone.shieldTheAlly();
        double shielded = withCone.allyAttack();
        System.out.println("[21053] ally " + bare + " -> " + shielded + " (x" + (shielded / bare) + ")");
        Assertions.assertEquals(1.12, shielded / bare, 1e-3,
                "「我方目标持有护盾时，造成的伤害提高 12%」");

        Run noCone = new Run(false);
        double plainBare = noCone.allyAttack();
        noCone.shieldTheAlly();
        double plainShielded = noCone.allyAttack();
        Assertions.assertEquals(1.0, plainShielded / plainBare, 1e-6,
                "without the cone a shield changes nothing");
    }

    /**
     * And the shield half follows its own share.
     */
    @Test
    public void theShippedNumbersAreTheTwoShares() {
        Character wearer = CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(21053, LEVEL, false, 1));
        Battle battle = new Battle(new ArrayList<>(List.of(wearer)),
                new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.seeded());
        battle.startBattle();
        Assertions.assertEquals(0.12, wearer.getAttribute(AttributeType.SHIELD_BOOST).get(), 1e-9,
                "「使装备者提供的护盾量提高 12%」");
    }
}
