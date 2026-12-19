package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.NumberProvider;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1505 绯英 天赋 青春•韶华无限: 「…施放终结技可对敌方全体造成 24% 的物理属性欢愉伤害，并对终结技随机造成伤害的敌方目标造成 28% 的
 * 物理属性欢愉伤害，<b>终结技造成欢愉伤害时至少计入等同于能量上限的【好活当赏】</b>」.
 *
 * <p><b>Why this sat in `_gaps` for so long.</b> The old registration said {@code counted_laughs} could only NAME a
 * number, so there was no way to write 「至少」. That is stale: the engine now has a second, optional field -
 * {@code counted_laughs_at_least}, a FLOOR that takes the larger of the count that would be used anyway and the
 * stated one - and the floor is a number provider, so 「等同于能量上限」 is {@code energy / owner / max}.
 *
 * <p><b>What is pinned.</b> The shipped spelling of both riders' floor, and two readings: with nothing counted yet the
 * ultimate folds her ENERGY CAP (which is what the sentence buys), and - the negative half - a snapshot ABOVE the cap is
 * left alone, because 「至少」 never lowers anything. A third half pins the 持有门 the sentence shares with the two
 * riders before it.
 */
public class EvanesciaUltLaughFloorTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final String GIFT = "elation:certified_banger";
    private static final String LAUGH = "elation:punchline";
    private static final String AREA_RULE = "p1505_ult_elation_rider";
    private static final String RANDOM_RULE = "p1505_ult_random_rider";
    /** 天赋行 #6 / #8 at the level this file pins the talent to (Lv10). */
    private static final double AREA_SHARE = 0.24;
    private static final double RANDOM_SHARE = 0.28;

    /** The curve itself, written out so the expectation is not the code under test. */
    private static double curve(double laughs) {
        return 1 + laughs * 5.0 / (laughs + 240);
    }

    /**
     * Both riders state the floor, and it is her own energy cap read through the provider vocabulary.
     */
    @Test
    public void bothUltimateRidersStateHerEnergyCapAsTheFloor() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        for (String id : List.of(AREA_RULE, RANDOM_RULE)) {
            var rules = evanescia.getTriggerTable().rulesFor(TriggerEvent.CAST_SETUP).stream()
                    .filter(rule -> id.equals(rule.id())).toList();
            Assertions.assertEquals(1, rules.size(), id + " is ONE rule on CAST_SETUP");
            EffectSpec effect = rules.getFirst().effects().getFirst();
            NumberProvider floor = effect.getCountedLaughsAtLeast();
            System.out.println("[1505-floor] " + id + " floor = " + (floor == null ? "(none)"
                    : floor.getType() + "/" + floor.getWhose() + "/" + floor.getRelation()));
            Assertions.assertNotNull(floor, id + " states 「至少计入等同于能量上限的【好活当赏】」");
            Assertions.assertEquals("energy", floor.getType(), "「等同于能量上限」 is an energy reading");
            Assertions.assertEquals("owner", floor.getWhose(), "…of the rule owner, 绯英 herself");
            Assertions.assertEquals("max", floor.getRelation(), "…the CAP, not what she holds right now");
            Assertions.assertNull(effect.getCountedLaughs(),
                    "a floor is not a 「固定计入」 - the two would say different things");
        }
    }

    /**
     * With nothing counted yet, the ultimate's two Elation instances fold her ENERGY CAP.
     */
    @Test
    public void theUltimateCountsAtLeastHerEnergyCap() {
        Arm arm = ultimate(0, true);
        double expected = arm.base() * (AREA_SHARE + RANDOM_SHARE) * (1 + arm.degree()) * (1 + arm.amp())
                * curve(arm.maxEnergy());
        double withoutTheFloor = arm.base() * (AREA_SHARE + RANDOM_SHARE) * (1 + arm.degree()) * (1 + arm.amp());
        System.out.println("[1505-floor] energy cap = " + arm.maxEnergy() + " ; snapshot = 0 ; measured " + arm.loss()
                + " ; expected " + expected + " ; without the floor " + withoutTheFloor);
        Assertions.assertTrue(arm.maxEnergy() > 0, "precondition: she has an energy cap");
        Assertions.assertEquals(expected, arm.loss(), 1e-6,
                "「至少计入等同于能量上限」 - with a snapshot of 0 the two riders fold her cap");
        Assertions.assertTrue(arm.loss() > withoutTheFloor + 1,
                "…and the floor is what raised it: the same instance with nothing counted folds a factor of 1");
    }

    /**
     * ⭐ The negative half of 「至少」: a snapshot above the cap is left alone - the floor must not become a
     * 「固定计入」 under another name.
     */
    @Test
    public void aSnapshotAboveTheCapIsNotLowered() {
        // ⚠ Her cap is 480 at Lv80, so the control snapshot has to clear it - 300 would still be BELOW the floor and the
        // case would silently measure the other arm.
        Arm arm = ultimate(1000, true);
        double expected = arm.base() * (AREA_SHARE + RANDOM_SHARE) * (1 + arm.degree()) * (1 + arm.amp())
                * curve(1000);
        double atTheCap = arm.base() * (AREA_SHARE + RANDOM_SHARE) * (1 + arm.degree()) * (1 + arm.amp())
                * curve(arm.maxEnergy());
        System.out.println("[1505-floor] snapshot = 1000 ; energy cap = " + arm.maxEnergy() + " ; measured " + arm.loss()
                + " ; expected " + expected + " ; at the cap " + atTheCap);
        Assertions.assertTrue(1000 > arm.maxEnergy(), "precondition: the snapshot really is above her cap");
        Assertions.assertEquals(expected, arm.loss(), 1e-6,
                "「至少」 never lowers: 1000 counted points stay 1000");
        Assertions.assertNotEquals(atTheCap, arm.loss(), 1e-6,
                "…and the floor did not replace the snapshot either");
    }

    /**
     * The 持有门 the sentence shares with the two riders before it: without 【好活当赏】 the ultimate adds nothing.
     */
    @Test
    public void withoutTheGiftTheUltimateAddsNoElationInstance() {
        Arm arm = ultimate(0, false);
        System.out.println("[1505-floor] no 【好活当赏】 held: loss = " + arm.loss());
        Assertions.assertEquals(0.0, arm.loss(), 1e-9,
                "「当绯英持有【好活当赏】时」 - the three sentences share one premise");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /**
     * One arm: 绯英's ultimate announced by hand, both riders read, and the single enemy's HP loss measured.
     *
     * <p>⚠ The announcement is raised by hand ({@code CAST_SETUP} with category ULTRA) rather than by casting the
     * Ultimate, so the only instances that settle are the two Elation riders - the row's own hits would otherwise be
     * mixed into the same reading.
     *
     * @param snapshot   the laugh points frozen into 【好活当赏】 before the cast
     * @param holdTheGift whether she holds 【好活当赏】 at all
     */
    private static Arm ultimate(int snapshot, boolean holdTheGift) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy foe = BattleFixture.dummy();
        // ⚠ `alwaysRoll(1.0)` = never crit: the arms must differ by the floor alone, not by a critical hit.
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(foe), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        if (holdTheGift) {
            evanescia.getResources().gain(GIFT, 20);
        }
        if (snapshot > 0) {
            battle.partyResource(LAUGH).gain(snapshot);
            battle.noteElationGift(evanescia, 2);        // freeze the pool into the snapshot, the way the state does
        }
        double before = foe.getCurrentHp();
        battle.fire(TriggerPayload.Cast.of(TriggerEvent.CAST_SETUP, evanescia, foe, 0, 0,
                SkillCategory.ULTRA, 0, 0, List.of(foe)));
        battle.processRequests();
        return new Arm(before - foe.getCurrentHp(), Constant.ELATION_BASIC_LEVEL_DAMAGE.get(LEVEL),
                evanescia.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get(),
                evanescia.getAttribute(AttributeType.ELATION_DAMAGE_AMP).get(), evanescia.getMaxEnergy());
    }

    /** One measured arm: the loss, plus the panel values the expectation is computed from. */
    private record Arm(double loss, double base, double degree, double amp, double maxEnergy) {
    }
}