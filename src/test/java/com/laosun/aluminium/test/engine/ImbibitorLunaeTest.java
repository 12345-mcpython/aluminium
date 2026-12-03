package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.skill.DefaultSkill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1213 Dan Heng - Imbibitor Lunae, from his own file.
 *
 * <p>His talent is the same stackable-modifier shape Argenti's file already ships, and the ultimate's [逆鳞] is an ADD_STACK resource.
 * Round 11's "ADD_STACK lands nothing" was a bad escape in the TEST (鱾 is 鱾, not 鳞, "that character is not this one"); rounds 12's hand-built table and file-loaded
 * comparison settled it.
 */
public class ImbibitorLunaeTest {
    private static final int DHIL = 1213;
    private static final int LEVEL = 80;
    private static final String OUTROAR = "char:1213/exultation";
    private static final String SQUAMA = "char:1213/reverse_scale";

    /**
     * Note: "施放每段攻击后获得1层[亢心]…可叠加6层": the count reaches the cap and stops there.
     */
    @Test
    public void hisTalentStacksPerHitUpToTheCap() {
        Character dhil = CharacterFactory.create(DHIL, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(dhil), List.of(enemy), fixed());
        battle.startBattle();
        double boostBefore = dhil.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        for (int i = 0; i < 6; i++) {
            battle.castImmediate(dhil.getSkills().get(SkillType.COMMON), dhil, List.of(enemy));
        }
        Assertions.assertEquals(6, dhil.getBuffManager().stacksOf(OUTROAR),
                "\"gains 1 stack of Righteous Heart (【char:1213/exultation】) after each attack segment ... this effect can stack 6 times\" (「施放每段攻击后获得1层【char:1213/exultation】…该效果可以叠加6层」)");
        Assertions.assertTrue(dhil.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get() > boostBefore,
                "「使自身造成的伤害提高10.00%」 (raises its own DMG dealt by 10.00%) per stack");

        battle.castImmediate(dhil.getSkills().get(SkillType.COMMON), dhil, List.of(enemy));
        Assertions.assertEquals(6, dhil.getBuffManager().stacksOf(OUTROAR),
                "the seventh hit must not push past the cap");
    }


    /**
     * 星魂 6: 「我方其他角色施放终结技后，丹恒•饮月下一次施放【盘拏耀跃】时虚数属性抗性穿透提高 **20%**，该效果最多叠加
     * **3** 层」.
     *
     * <p>Four teammate Ultimates pin the cap (and the 19th does not push past it), his own Ultimate pins the gate
     * (「其他角色」), and casting the Leap pins the lifetime: the NEXT slot-12 cast consumes every layer. The control is
     * one rank lower, where nothing is applied.
     */
    @Test
    public void theSixthEidolonStacksImaginaryPenetrationForTheNextLeap() {
        Leap leap = new Leap(6);
        double base = leap.penetration();
        for (int hit = 1; hit <= 4; hit++) {
            leap.teammateUltimate();
            Assertions.assertEquals(base + 0.2 * Math.min(hit, 3), leap.penetration(), 1e-9,
                    "「虚数属性抗性穿透提高 20%，最多叠加 3 层」: teammate Ultimate #" + hit);
        }
        leap.hisOwnUltimate();
        Assertions.assertEquals(base + 0.6, leap.penetration(), 1e-9,
                "「我方**其他**角色」: his own Ultimate adds no layer");

        leap.castLeap();
        Assertions.assertEquals(base, leap.penetration(), 1e-9,
                "「下一次施放【盘拏耀跃】」: that cast consumes every layer");

        Leap atFive = new Leap(5);
        double fiveBase = atFive.penetration();
        atFive.teammateUltimate();
        atFive.teammateUltimate();
        atFive.teammateUltimate();
        Assertions.assertEquals(fiveBase, atFive.penetration(), 1e-9,
                "control: the clause is Eidolon 6");
    }

    /**
     * 星魂 1: 「使【亢心】的可叠加层数增加 **4** 层」 - the talent's `max_stacks` 6 → 10.
     *
     * <p>Twelve hits in one battle (no turn boundary, so no expiry) reach each rank's ceiling: six at E0, ten at E1.
     */
    @Test
    public void theFirstEidolonRaisesTheExultationCap() {
        Assertions.assertEquals(6, exultationStacksAfterTwelveHits(0),
                "「该效果可以叠加6层」: the E0 ceiling");
        Assertions.assertEquals(10, exultationStacksAfterTwelveHits(1),
                "「使【亢心】的可叠加层数增加4层」: six plus four");
    }

    /** 【亢心】's stacks after twelve basic-attack hits at the asked rank. */
    private static int exultationStacksAfterTwelveHits(int eidolon) {
        Character dhil = CharacterFactory.create(DHIL, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(dhil), List.of(enemy), fixed());
        battle.startBattle();
        battle.processRequests();
        for (int i = 0; i < 12; i++) {
            battle.castImmediate(dhil.getSkills().get(SkillType.COMMON), dhil, List.of(enemy));
        }
        return dhil.getBuffManager().stacksOf(OUTROAR);
    }

    /**
     * 星魂 4: 「【叱咤】的增益效果会持续到下一个自身回合结束」 - one extra of his own turn ends.
     *
     * <p>The talent's own sentence is 「持续至自身回合结束」, so the buff is applied during a turn and gone at that turn's
     * end; the Eidolon makes it survive exactly one more boundary.
     */
    @Test
    public void theFourthEidolonKeepsTheExultationThroughTheNextTurn() {
        Assertions.assertEquals(0, exultationAfterTurnEnds(0, 1),
                "E0: 「持续至自身回合结束」 - the first turn end takes it");
        Assertions.assertEquals(1, exultationAfterTurnEnds(4, 1),
                "E4: 「持续到下一个自身回合结束」 - it survives the first boundary");
        Assertions.assertEquals(0, exultationAfterTurnEnds(4, 2),
                "and the NEXT one ends it");
    }

    /** 【亢心】's stacks after {@code ends} of his own turn ends, with one hit's stack applied first. */
    private static int exultationAfterTurnEnds(int eidolon, int ends) {
        Character dhil = CharacterFactory.create(DHIL, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(dhil), List.of(enemy), fixed());
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(dhil.getSkills().get(SkillType.COMMON), dhil, List.of(enemy));
        Assertions.assertEquals(1, dhil.getBuffManager().stacksOf(OUTROAR),
                "precondition: the hit applied one stack");
        for (int i = 0; i < ends; i++) {
            dhil.getBuffManager().afterMove();
        }
        return dhil.getBuffManager().stacksOf(OUTROAR);
    }

    /** 「盘拏耀跃」's data slot in {@code skills.json} - the row the E6 lifetime names. */
    private static final int LEAP_SLOT = 12;

    /** Him plus one teammate, on a dummy that no single hit can kill. */
    private static final class Leap {
        final Character dhil;
        final Character mate;
        final Enemy enemy;
        final Battle battle;

        Leap(int eidolon) {
            dhil = CharacterFactory.create(DHIL, LEVEL, false, null, null, eidolon);
            mate = CharacterFactory.create(1002, LEVEL);
            enemy = BattleFixture.dummy();
            battle = new Battle(List.of(dhil, mate), List.of(enemy), fixed());
            battle.startBattle();
            battle.processRequests();
        }

        void teammateUltimate() {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, mate, enemy, 0, 0));
            battle.processRequests();
        }

        void hisOwnUltimate() {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, dhil, enemy, 0, 0));
            battle.processRequests();
        }

        void castLeap() {
            Assertions.assertTrue(battle.castImmediate(new DefaultSkill(DHIL, LEAP_SLOT, LEVEL), dhil,
                    List.of(enemy)), "precondition: 【盘拏耀跃】 is castable");
        }

        double penetration() {
            return dhil.getAttribute(AttributeType.DAMAGE_PENETRATION_IMAGINARY).get();
        }
    }


    private static Random fixed() {
        return BattleFixture.alwaysRoll(1.0);
    }
}