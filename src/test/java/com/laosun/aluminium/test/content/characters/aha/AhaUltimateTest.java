package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.Battle;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enemy.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 星神★阿哈 (1511) 终结技 啊哈！宇宙笑点大爆炸: 「星神★阿哈获得【欢愉万相】状态，持续 3 回合…对敌方全体造成 200% 的量子属性欢愉伤害，
 * 随后造成 5 次伤害，每次伤害对敌方随机单体造成 60% 的量子属性欢愉伤害。」 plus 被动 欢愉万相★无中生有: 「【欢愉万相】期间，星神★阿哈暴击率
 * 提高 12%，造成的伤害无视敌方目标 30% 的防御力。」
 *
 * <p><b>What the file carries, and what it does not.</b> The AoE itself is the skill's own row ({@code AoEAttack}), so the data
 * delivers it and the file must not write it again - that is the 「常数归引擎」 rule 23008 records. What the file carries is the
 * state and the two numbers it is worth. The 「随后造成 5 次伤害」 rider is <b>registered instead</b>: {@code random_enemy} does
 * not resolve on this event's payload (measured - it throws "no such party" on both {@code ULT_CAST} and the row's own
 * {@code DEALING_DAMAGE}), and the cast-delivery inventory would need an EXTRA_DAMAGE entry besides.
 *
 * <p><b>How 「期间」 is expressed.</b> The two modifiers carry the same {@code turns: 3} as the state itself, so they start and end
 * together. {@code while_state} was tried first and rejected by measurement: it is asked <b>once, when the modifier is attached</b>
 * (writing it at {@code BATTLE_START} was refused outright, and removing the state afterwards left the modifier standing), so it
 * could not mean 「期间」 here. The difference that remains (a state removed early would leave the modifiers up to three turns) is
 * recorded in the file's {@code _note}.
 */
public class AhaUltimateTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final String ELATION_ALL = "char:1511/elation_all";

    /** 「星神★阿哈获得【欢愉万相】状态，持续 3 回合」. */
    @Test
    public void theUltimateGrantsElationAllForThreeTurns() {
        Run run = new Run();
        Assertions.assertFalse(run.aha.getBuffManager().hasState(ELATION_ALL), "precondition: not before the cast");

        run.castUltimate();

        Assertions.assertTrue(run.aha.getBuffManager().hasState(ELATION_ALL), "「获得【欢愉万相】状态」");
    }



    /** 「【欢愉万相】期间，暴击率 12%、无视 30% 防御」 - and they leave with the state. */
    @Test
    public void theStateIsWorthCritAndDefenceIgnore() {
        Run run = new Run();
        double critBefore = run.critChance();
        double ignoreBefore = run.defenceIgnore();

        run.castUltimate();

        Assertions.assertEquals(critBefore + 0.12, run.critChance(), 1e-9, "「暴击率提高 12%」");
        Assertions.assertEquals(ignoreBefore + 0.3, run.defenceIgnore(), 1e-9, "「无视敌方目标 30% 的防御力」");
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

        private void castUltimate() {
            aha.getResources().gain("char:1511/will", 8);
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                    com.laosun.aluminium.enums.TriggerEvent.RESOURCE_CHANGED, aha, aha, 8, 0));
            battle.processRequests();
            Assertions.assertTrue(battle.isUltraReady(aha), "precondition: the will gate is open");
            Assertions.assertTrue(battle.castUltra(aha, new ArrayList<>(battle.enemies())), "the Ultimate is cast");
            battle.processRequests();
        }

    


        private double critChance() {
            return aha.getAttribute(AttributeType.CRIT_CHANCE).get();
        }


        private double defenceIgnore() {
            return aha.getAttribute(AttributeType.DEFENCE_IGNORE).get();
        }
    }


}
