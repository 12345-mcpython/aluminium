package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 天赋 与祂共演，奇迹新篇: 「星神★阿哈在施放普攻、战技、欢愉技后获得 1 点【愿力】。」
 *
 * <p><b>Why this is two rules and not three.</b> {@code from_skill} names exactly one slot (1111's note records the
 * lesson), so the basic attack - which the engine broadcasts as {@code ALLY_ATTACK} - needs its own rule. The Skill and
 * the Elation skill both broadcast {@code SKILL_CAST}, and the Ultimate goes through {@code ULT_CAST}, so one
 * {@code SKILL_CAST} rule covers both of the sentence's remaining slots and still excludes the Ultimate.
 *
 * <p><b>What it does not cover.</b> The sentence's second half - 「我方笑点首次达到 40 点后…获得 1 点愿力…全体暴击伤害 +40%，
 * 3 回合，阿哈回合结束后可再次触发」 - is registered as a gap: "首次达到" is a boundary crossing, and no reader in this engine
 * can say "the counter crossed a multiple of 40 on this change" (the {@code steps:} provider answers "how many whole steps",
 * not "did this change cross one").
 */
public class AhaTalentWillTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final String WILL = "char:1511/will";

    /** 「施放普攻…后获得 1 点【愿力】」. */
    @Test
    public void aBasicAttackPaysOneWill() {
        Run run = new Run();
        Assertions.assertEquals(0.0, run.will(), 1e-9, "precondition: nothing yet");

        run.basicAttack();

        Assertions.assertEquals(1.0, run.will(), 1e-9, "「施放普攻…后获得 1 点愿力」");
    }

    /** 「施放战技…后获得 1 点【愿力】」. */
    @Test
    public void aSkillPaysOneWill() {
        Run run = new Run();

        run.skill();

        Assertions.assertEquals(1.0, run.will(), 1e-9, "「施放战技…后获得 1 点愿力」");
    }

    /** The Ultimate is not one of the three slots: it pays nothing by this clause. */
    @Test
    public void theUltimateIsNotOneOfTheThreeSlots() {
        Run run = new Run();
        run.will(8);
        Assertions.assertEquals(8.0, run.will(), 1e-9, "precondition: the gate is open");

        run.ultimate();

        Assertions.assertEquals(0.0, run.will(), 1e-9,
                "the Ultimate spends its 8 and earns none back: 「普攻、战技、欢愉技」 does not include it");
    }

    // ==================================================================

    private static final class Run {
        private final Character aha;
        private final Character ally;
        private final Enemy enemy;
        private final Battle battle;

        private Run() {
            aha = CharacterFactory.create(AHA, LEVEL);
            ally = CharacterFactory.create(1001, LEVEL);
            enemy = BattleFixture.monster();
            battle = new Battle(new ArrayList<>(List.of(aha, ally)),
                    new ArrayList<>(List.of(enemy)), BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
        }

        private void basicAttack() {
            battle.castImmediate(aha.getSkills().get(SkillType.COMMON), aha, List.of(enemy));
            battle.processRequests();
        }

        private void skill() {
            battle.castImmediate(aha.getSkills().get(SkillType.SKILL), aha, List.of(ally));
            battle.processRequests();
        }

        private void ultimate() {
            Assertions.assertTrue(battle.isUltraReady(aha), "precondition: the gate is open");
            battle.castUltra(aha, new ArrayList<>(battle.enemies()));
            battle.processRequests();
        }

        private void will(int amount) {
            aha.getResources().gain(WILL, amount);
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                    com.laosun.aluminium.enums.TriggerEvent.RESOURCE_CHANGED, aha, aha, amount, 0));
            battle.processRequests();
        }

        private double will() {
            return aha.getResources().value(WILL);
        }
    }
}
