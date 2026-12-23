package com.laosun.aluminium.test.content.lightcones;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TestTurns;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 光锥 23066 雨天请勿排班 (No Shifts on Rainy Days):
 * crit DMG + ERR are the cone's ability_property; Basic gives Snack (2 turns, +ATK), battle start / Ultimate
 * gives Iced Drink (3 turns, Basic and Ultimate ignore DEF), and holding both adds the extra Good Mood layer.
 */
public class Cone23066NoShiftsOnRainyDaysTest {
    private static final int CONE = 23066;
    private static final int WEARER = 1001;   // no attack-percent trace; basic, skill and ultimate are all available
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final String SNACK = "char:23066/snack";
    private static final String ICED = "char:23066/iced_drink";

    private static final double[] CRIT_DMG = {0.24, 0.28, 0.32, 0.36, 0.40};
    private static final double[] ATTACK = {0.20, 0.23, 0.26, 0.29, 0.32};
    private static final double[] IGNORE = {0.12, 0.14, 0.16, 0.18, 0.20};
    private static final double[] ERR = {0.12, 0.14, 0.16, 0.18, 0.20};

    @Test
    public void theStaticCritDamageAndEnergyRegenerationAreTheConesOwnProperties() {
        Character bare = CharacterFactory.create(WEARER, LEVEL, true);
        double bareCrit = bare.getAttribute(AttributeType.CRIT_ATTACK).get();
        double bareErr = bare.getAttribute(AttributeType.ENERGY_REGENERATION_RATE).get();
        for (int rank = 1; rank <= 5; rank++) {
            Character wearing = CharacterFactory.create(WEARER, LEVEL, true,
                    Weapon.build(CONE, LEVEL, false, rank));
            Assertions.assertEquals(bareCrit + CRIT_DMG[rank - 1],
                    wearing.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                    "ability_property crit_attack at rank " + rank);
            Assertions.assertEquals(bareErr + ERR[rank - 1],
                    wearing.getAttribute(AttributeType.ENERGY_REGENERATION_RATE).get(), 1e-9,
                    "ability_property energy_regeneration_rate at rank " + rank);
        }
    }

    @Test
    public void aBasicAttackGivesSnackAndItsAttackBonusForTwoTurns() {
        Fixture f = new Fixture(CONE, 1);
        double before = f.wearer.getAttribute(AttributeType.ATTACK).get();
        double base = f.wearer.getAttribute(AttributeType.ATTACK).baseValue();
        Assertions.assertFalse(f.wearer.getBuffManager().hasState(SNACK), "precondition: no Snack yet");

        f.castBasic();
        Assertions.assertTrue(f.wearer.getBuffManager().hasState(SNACK), "施放普攻时获得【零食】");
        Assertions.assertEquals(before + base * ATTACK[0],
                f.wearer.getAttribute(AttributeType.ATTACK).get(), 1e-6,
                "持有【零食】时攻击力 +20% (rank 1)");

        TestTurns.take(f.battle, f.wearer);
        Assertions.assertTrue(f.wearer.getBuffManager().hasState(SNACK), "1 of 2 turns spent");
        TestTurns.take(f.battle, f.wearer);
        Assertions.assertFalse(f.wearer.getBuffManager().hasState(SNACK), "持续 2 回合后消失");
        Assertions.assertEquals(before, f.wearer.getAttribute(AttributeType.ATTACK).get(), 1e-6,
                "the ATK bonus leaves with Snack");

        Fixture plain = new Fixture(null, 1);
        double plainBefore = plain.wearer.getAttribute(AttributeType.ATTACK).get();
        plain.castBasic();
        Assertions.assertFalse(plain.wearer.getBuffManager().hasState(SNACK), "no cone, no Snack (false case)");
        Assertions.assertEquals(plainBefore, plain.wearer.getAttribute(AttributeType.ATTACK).get(), 1e-6);
    }

    @Test
    public void icedDrinkAppearsAtBattleStartAndOnUltimateAndLastsThreeTurns() {
        Fixture f = new Fixture(CONE, 1);
        Assertions.assertTrue(f.wearer.getBuffManager().hasState(ICED), "战斗开始时获得【冰饮】");

        TestTurns.take(f.battle, f.wearer);
        TestTurns.take(f.battle, f.wearer);
        TestTurns.take(f.battle, f.wearer);
        Assertions.assertFalse(f.wearer.getBuffManager().hasState(ICED), "持续 3 回合后消失");

        f.wearer.setCurrentEnergy(f.wearer.getMaxEnergy());
        Assertions.assertTrue(f.battle.castUltra(f.wearer, List.of(f.enemy)), "precondition: the ultimate is cast");
        Assertions.assertTrue(f.wearer.getBuffManager().hasState(ICED), "施放终结技时重新获得【冰饮】");
    }

    @Test
    public void icedDrinkGivesScopedDefenceIgnoreAndSnackAddsTheGoodMoodLayer() {
        Fixture f = new Fixture(CONE, 1);
        f.wearer.setCurrentEnergy(f.wearer.getMaxEnergy());
        Assertions.assertTrue(f.battle.castUltra(f.wearer, List.of(f.enemy)));
        System.out.println("[23066] iced-only ultimate DEF ignore=" + f.maxIgnore);
        Assertions.assertEquals(IGNORE[0], f.maxIgnore, 1e-9,
                "持有【冰饮】时，普攻和终结技伤害无视 12% 防御力（尚未持有零食）");

        // The basic raises Snack at CAST_SETUP, so this very hit holds both states: Good Mood adds another 12%.
        f.resetIgnore();
        f.castBasic();
        Assertions.assertTrue(f.wearer.getBuffManager().hasState(SNACK));
        System.out.println("[23066] with Snack + Iced Drink basic DEF ignore=" + f.maxIgnore);
        Assertions.assertEquals(IGNORE[0] + IGNORE[0], f.maxIgnore, 1e-9,
                "同时持有【零食】和【冰饮】：额外无视 12%，合计 24%");

        // Scoped to BASIC and ULTIMATE: the Skill's instance carries no DEF ignore.
        f.resetIgnore();
        f.battle.castImmediate(f.wearer.getSkills().get(SkillType.SKILL), f.wearer, List.of(f.enemy));
        Assertions.assertEquals(0.0, f.maxIgnore, 1e-9, "战技不是这句话的范围");

        // Without Iced Drink even a Snack-holding Basic gets no DEF ignore.
        Fixture noIced = new Fixture(CONE, 1);
        noIced.wearer.getBuffManager().removeState(ICED);
        noIced.castBasic();
        Assertions.assertEquals(0.0, noIced.maxIgnore, 1e-9, "没有【冰饮】就没有无视防御（反面）");
    }

    // ==================================================================

    private static final class Fixture {
        final Character wearer;
        final Character ally;
        final Enemy enemy;
        final Battle battle;
        double maxIgnore;

        Fixture(Integer cone, int rank) {
            Weapon weapon = cone == null ? null : Weapon.build(cone, LEVEL, false, rank);
            this.wearer = CharacterFactory.create(WEARER, LEVEL, true, weapon);
            this.ally = CharacterFactory.create(ALLY, LEVEL);
            this.enemy = BattleFixture.dummy();
            this.battle = BattleFixture.started(List.of(wearer, ally), List.of(enemy),
                    BattleFixture.alwaysRoll(0.9999));
            battle.processRequests();
            battle.addDamageObserver((damage, applied, loss, shield, died) -> {
                if (damage.getAttacker() == wearer) {
                    maxIgnore = Math.max(maxIgnore, damage.getDefenceIgnore());
                }
            });
        }

        void resetIgnore() {
            maxIgnore = 0.0;
        }

        void castBasic() {
            Assertions.assertTrue(battle.castImmediate(wearer.getSkills().get(SkillType.COMMON),
                    wearer, List.of(enemy)));
        }
    }
}
