package com.laosun.aluminium.test.content.characters.aha;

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

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 战技 此乃令使，阿哈认证™: 「使除自身以外的指定我方单体角色获得【「欢愉」令使】状态，随后立即发动追加攻击，对敌方全体
 * 造成 50% 的量子属性欢愉伤害。【「欢愉」令使】状态持续整场战斗直至切换到下一个目标，持有【「欢愉」令使】状态的目标欢愉度提高 20% 并在回合
 * 开始时使星神★阿哈获得 1 点【愿力】。」
 *
 * <p><b>What the file carries.</b> Three things happen at one moment, so they are one rule's {@code do}: the state, the
 * Elation stat on its holder, and the follow-up hit. The 愿力 half is a different moment - <b>the holder's</b> turn start -
 * so it is its own rule, keyed on {@code actor has_state} (the actor is somebody other than the rule owner).
 *
 * <p><b>What is registered instead of approximated.</b> 「直至切换到下一个目标」 (the state must leave the previous holder) has
 * no spelling: same-name states are replaced <b>per target</b>, and "the previous holder" is not a thing the engine knows.
 * 「追加攻击」 is likewise not readable: this instance is stamped {@code damage_type: ELATION}, and {@code ADDITIONAL} is the
 * other value of the same field, so the follow-up boost zone cannot also apply.
 */
public class AhaEmissaryTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final int ALLY = 1001;
    private static final String EMISSARY = "char:1511/emissary";
    private static final String WILL = "char:1511/will";

    /** 「获得【令使】状态」 + 「持有者欢愉度提高 20%」 on the ALLY the Skill was aimed at. */
    @Test
    public void theAimedAllyGetsTheStateAndTheElationStat() {
        Run run = new Run();
        Assertions.assertFalse(run.ally.getBuffManager().hasState(EMISSARY), "precondition: nothing before the cast");

        run.castSkillOnAlly();

        Assertions.assertTrue(run.ally.getBuffManager().hasState(EMISSARY), "「使…指定我方单体角色获得【令使】状态」");
        Assertions.assertFalse(run.aha.getBuffManager().hasState(EMISSARY), "「除自身以外」: not Aha herself");
        Assertions.assertEquals(0.2, run.allyElatonBoost(), 1e-9, "「持有者欢愉度提高 #1 = 20%」");
    }

    /**
     * 行迹「愚弄众神的玩笑」: the follow-up ALSO deals 20% of the EMMISARY'S element, and pays one skill point.
     *
     * <p>The element is what makes this clause special: 「持有【令使】状态的目标 #1% 的**对应属性**欢愉伤害」 means the damage
     * borrows the holder's element, so it is stated as {@code attacker: holder_of:...} + {@code element: attacker} - the two
     * existing spellings that together say "the damage is his, and it takes his element". The ally in this test is 1001 (Ice).
     */
    @Test
    public void theFollowUpAlsoDealsTheEmissarysElementAndPaysASkillPoint() {
        Run run = new Run();
        double skillPointsBefore = run.skillPoints();

        run.castSkillOnAlly();

        Assertions.assertTrue(run.settledOfElement(com.laosun.aluminium.enums.DamageElement.ICE) > 0,
                "the trace's extra hit takes the emissary holder's element (Ice, 1001's own)");
        Assertions.assertEquals(skillPointsBefore + 1, run.skillPoints(), 1e-9,
                "「并恢复 1 点战技点」 on top of what the cast itself cost");
    }

    /** 「随后立即发动追加攻击」 - every enemy is hit. */
    @Test
    public void everyEnemyIsHitByTheFollowUp() {
        Run run = new Run();
        double before = run.enemyHp();

        run.castSkillOnAlly();

        Assertions.assertTrue(run.enemyHp() < before,
                "「对敌方全体造成…欢愉伤害」: " + before + " -> " + run.enemyHp());
    }

    /** 「在回合开始时使星神★阿哈获得 1 点【愿力】」 - on the HOLDER's turn start, not on Aha's own. */
    @Test
    public void theHoldersTurnStartPaysAhaOneWill() {
        Run run = new Run();
        run.castSkillOnAlly();
        // The Skill cast itself already pays 1 will (the talent's 「施放战技…后」), so this measures the DELTA.
        double afterCast = run.will();

        run.startTurnOf(run.ally);

        Assertions.assertEquals(afterCast + 1.0, run.will(), 1e-9, "「回合开始时…获得 1 点愿力」");
    }

    /** The control: a turn start of somebody WITHOUT the state pays nothing. */
    @Test
    public void aTurnStartWithoutTheStatePaysNothing() {
        Run run = new Run();
        run.castSkillOnAlly();
        double afterCast = run.will();

        run.startTurnOf(run.aha);

        Assertions.assertEquals(afterCast, run.will(), 1e-9,
                "only the holder's turn start pays - Aha's own turn start is not this clause");
    }

    // ==================================================================

    private static final class Run {
        private final Character aha;
        private final Character ally;
        private final Enemy enemy;
        private final Battle battle;
        private final java.util.List<com.laosun.aluminium.damage.Damage> settled = new java.util.ArrayList<>();

        private Run() {
            aha = CharacterFactory.create(AHA, LEVEL);
            ally = CharacterFactory.create(ALLY, LEVEL);
            enemy = BattleFixture.monster();
            battle = new Battle(new ArrayList<>(List.of(aha, ally)),
                    new ArrayList<>(List.of(enemy)), BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
            battle.addDamageObserver((com.laosun.aluminium.damage.Damage damage, double applied, double hpLost,
                                      double shield, boolean died) -> settled.add(damage));
        }

        private double skillPoints() {
            return battle.getSkillPoints();
        }

        private long settledOfElement(com.laosun.aluminium.enums.DamageElement element) {
            return settled.stream().filter(damage -> damage.getElement() == element).count();
        }

        private void castSkillOnAlly() {
            battle.castImmediate(aha.getSkills().get(SkillType.SKILL), aha, List.of(ally));
            battle.processRequests();
        }

        private void startTurnOf(Character unit) {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, unit, unit, 0, 0));
            battle.processRequests();
        }

        private double allyElatonBoost() {
            return ally.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
        }

        private double will() {
            return aha.getResources().value(WILL);
        }

        private double enemyHp() {
            return enemy.getCurrentHp();
        }
    }
}
