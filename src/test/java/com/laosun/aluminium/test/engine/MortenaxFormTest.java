package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's 【无量忿怒】: 「暴击率提高 20%，暴击伤害提高 60.00%，普攻获得强化，同时解放战技并获得全新终结技
 * 【千冶铸一，万劫烬灭】」 - and the countdown takes the whole form away with the zone.
 */
public class MortenaxFormTest {
    private static final int MORTENAX = 1507;
    private static final int LEVEL = 80;
    private static final String FURY = "char:1507/infinite_fury";

    /**
     * 「未处于【无量忿怒】状态…时，千冶•刃无法施放战技」 - read through the gate EVERY cast path consults.
     *
     * <p>The skill's second row (the enhanced one) is only installed while the form is up, so the gate belongs to the base
     * row alone; the remaining half of the sentence (「当前生命值小于等于 1」) has no raw-HP condition in the vocabulary and
     * stays registered.
     */
    @Test
    public void theSkillIsLockedOutsideTheForm() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        Assertions.assertFalse(com.laosun.aluminium.trigger.SkillCastability.allows(
                        mortenax.getSkills().get(SkillType.SKILL), mortenax, battle),
                "outside the form the base Skill is uncastable");

        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        Assertions.assertTrue(com.laosun.aluminium.trigger.SkillCastability.allows(
                        mortenax.getSkills().get(SkillType.SKILL), mortenax, battle),
                "in the form the equipped Skill (row 9) is castable");

    }

    @Test
    public void theUltimateEntersTheFormAndSwapsThreeSlots() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        double critBefore = mortenax.getAttribute(AttributeType.CRIT_CHANCE).get();
        double critDamageBefore = mortenax.getAttribute(AttributeType.CRIT_ATTACK).get();

        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();

        Assertions.assertTrue(mortenax.getBuffManager().hasState(FURY), "「结界持续期间…获得【无量忿怒】状态」");
        Assertions.assertEquals(critBefore + 0.2, mortenax.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-6,
                "「暴击率提高 20%」");
        Assertions.assertEquals(critDamageBefore + 0.5, mortenax.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-6,
                "「暴击伤害提高 60.00%」 - the row cell at the ultimate Lv10 is 0.5 (0.6 is its Lv15 value)");
        Assertions.assertEquals(8, mortenax.getSkills().get(SkillType.COMMON).getSkillSlot(), "普攻获得强化 (row 8)");
        Assertions.assertEquals(9, mortenax.getSkills().get(SkillType.SKILL).getSkillSlot(), "解放战技 (row 9)");
        Assertions.assertEquals(14, mortenax.getSkills().get(SkillType.ULTRA).getSkillSlot(),
                "获得全新终结技【千冶铸一，万劫烬灭】 (row 14)");
    }

    /**
     * 「倒计时回合开始时结界解除且退出【无量忿怒】状态」 - the form, its two panel modifiers and its three slots all leave
     * together. The `while_state` modifiers are pruned at the next turn boundary, so the panel is read after one.
     */
    @Test
    public void theCountdownEndsTheFormAndItsSwaps() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        double crit = mortenax.getAttribute(AttributeType.CRIT_CHANCE).get();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        Assertions.assertTrue(mortenax.getBuffManager().hasState(FURY), "precondition: the form is up");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.COUNTDOWN_TURN,
                battle.countdownsOf(mortenax).getFirst(), mortenax, 0, 0));
        battle.setCurrentMove(new com.laosun.aluminium.engine.Signal(mortenax));
        battle.beforeMove();
        battle.processRequests();

        Assertions.assertFalse(mortenax.getBuffManager().hasState(FURY), "「退出【无量忿怒】状态」");
        Assertions.assertEquals(crit, mortenax.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-6,
                "the +20% rode the state and left with it");
        Assertions.assertEquals(1, mortenax.getSkills().get(SkillType.COMMON).getSkillSlot(), "the base basic is back");
        Assertions.assertEquals(2, mortenax.getSkills().get(SkillType.SKILL).getSkillSlot(), "the base Skill is back");
        Assertions.assertEquals(3, mortenax.getSkills().get(SkillType.ULTRA).getSkillSlot(), "the base Ultimate is back");
    }
}
