package com.laosun.aluminium.test.content.lightcones;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TestTurns;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 光锥 23067 闪亮如她 (Shine Bright Like Her): ATK% is the cone's own ability_property; after the wearer's
 * Ultimate the whole party's actions advance 24%, the wearer gains 【你我的旋律】 and every ally's CRIT DMG rises
 * by the rank's share for 4 of the wearer's turns.
 */
public class Cone23067ShineBrightLikeHerTest {
    private static final int CONE = 23067;
    private static final int WEARER = 1001;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final String MELODY = "char:23067/our_melody";

    private static final double[] ATTACK = {0.36, 0.45, 0.54, 0.63, 0.72};
    private static final double[] CRIT_DMG = {0.40, 0.50, 0.60, 0.70, 0.80};

    @Test
    public void theAttackPercentIsTheConesOwnPropertyAndScalesWithRank() {
        for (int rank = 1; rank <= 5; rank++) {
            Weapon cone = Weapon.build(CONE, LEVEL, false, rank);
            Weapon stripped = cone.clone();
            stripped.setWeaponAttribute(List.of());
            Character withoutProperty = CharacterFactory.create(WEARER, LEVEL, true, stripped);
            Character wearing = CharacterFactory.create(WEARER, LEVEL, true, cone);
            double base = withoutProperty.getAttribute(AttributeType.ATTACK).get();
            Assertions.assertEquals(base * (1 + ATTACK[rank - 1]),
                    wearing.getAttribute(AttributeType.ATTACK).get(), 1e-6,
                    "ability_property attack_percent at rank " + rank);
        }
    }

    @Test
    public void anUltimateAdvancesEveryAllyAndRaisesThePartysCritDamage() {
        Fixture f = new Fixture(CONE, 1);
        double wearerCritBefore = f.wearer.getAttribute(AttributeType.CRIT_ATTACK).get();
        double allyCritBefore = f.ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        double wearerTimeBefore = timeRemaining(f.battle, f.wearer);
        double allyTimeBefore = timeRemaining(f.battle, f.ally);

        f.fireUlt();

        Assertions.assertTrue(f.wearer.getBuffManager().hasState(MELODY), "装备者获得【你我的旋律】");
        Assertions.assertEquals(wearerCritBefore + CRIT_DMG[0],
                f.wearer.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "我方全体（装备者自己）暴击伤害 +40%");
        Assertions.assertEquals(allyCritBefore + CRIT_DMG[0],
                f.ally.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "以及队友的暴击伤害 +40%");
        Assertions.assertEquals(1 - 0.24, timeRemaining(f.battle, f.wearer) / wearerTimeBefore, 1e-6,
                "使我方全体行动提前 24%（装备者）");
        Assertions.assertEquals(1 - 0.24, timeRemaining(f.battle, f.ally) / allyTimeBefore, 1e-6,
                "使我方全体行动提前 24%（队友）");

        Fixture plain = new Fixture(null, 1);
        double allyPlainBefore = plain.ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        double timePlainBefore = timeRemaining(plain.battle, plain.ally);
        plain.fireUlt();
        Assertions.assertEquals(allyPlainBefore, plain.ally.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "without the cone: no crit damage buff");
        Assertions.assertEquals(timePlainBefore, timeRemaining(plain.battle, plain.ally), 1e-9,
                "and no advance");
    }

    @Test
    public void theMelodyLastsFourOfTheWearersTurnsAndScalesWithRank() {
        for (int rank = 1; rank <= 5; rank++) {
            Fixture f = new Fixture(CONE, rank);
            double before = f.ally.getAttribute(AttributeType.CRIT_ATTACK).get();
            f.fireUlt();
            Assertions.assertEquals(before + CRIT_DMG[rank - 1],
                    f.ally.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                    "rank " + rank + " ally crit damage");
        }

        Fixture f = new Fixture(CONE, 1);
        double before = f.ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        f.fireUlt();
        TestTurns.take(f.battle, f.ally);
        Assertions.assertEquals(before + CRIT_DMG[0],
                f.ally.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "an ally's own turn does not spend the wearer-anchored duration");

        TestTurns.take(f.battle, f.wearer);
        TestTurns.take(f.battle, f.wearer);
        TestTurns.take(f.battle, f.wearer);
        TestTurns.take(f.battle, f.wearer);
        Assertions.assertEquals(before, f.ally.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "4 of the wearer's turns end the party crit-damage buff");
        Assertions.assertFalse(f.wearer.getBuffManager().hasState(MELODY), "and 【你我的旋律】 leaves with it");
    }

    private static double timeRemaining(Battle battle, CanHit target) {
        for (Signal signal : battle.queue().snapshot()) {
            if (signal.getCanHit() == target) {
                return battle.queue().getTimeRemaining(signal);
            }
        }
        return Double.NaN;
    }

    // ==================================================================

    private static final class Fixture {
        final Character wearer;
        final Character ally;
        final Enemy enemy;
        final Battle battle;
        final boolean hasCone;

        Fixture(Integer cone, int rank) {
            Weapon weapon = cone == null ? null : Weapon.build(cone, LEVEL, false, rank);
            this.hasCone = cone != null;
            this.wearer = CharacterFactory.create(WEARER, LEVEL, true, weapon);
            this.ally = CharacterFactory.create(ALLY, LEVEL);
            this.enemy = BattleFixture.dummy();
            this.battle = BattleFixture.started(List.of(wearer, ally), List.of(enemy),
                    BattleFixture.alwaysRoll(0.9999));
            battle.processRequests();
        }

        void fireUlt() {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, wearer, enemy, 0, 0));
        }
    }
}
