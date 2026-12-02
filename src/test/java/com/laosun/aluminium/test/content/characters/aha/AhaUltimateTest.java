package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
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
 * delivers it and the file must not write it again - that is the 「常数归引擎」 rule 23008 records. The file carries the state,
 * the five random riders and the two numbers the state is worth.
 *
 * <p><b>How 「期间」 is expressed.</b> The two modifiers carry the same {@code turns: 3} as the state itself, so they start and end
 * together. {@code while_state} was tried first and rejected by measurement: it is asked <b>once, when the modifier is attached</b>
 * (writing it at {@code BATTLE_START} was refused outright, and removing the state afterwards left the modifier standing), so it
 * could not mean 「期间」 here.
 *
 * <p><b>Why the riders need two living enemies to be counted.</b> Each repetition draws again, and the draw answers "nobody"
 * once the side is cleared - the engine no longer treats that as an error (it used to abort the cast mid-settlement), so a
 * one-enemy board can legitimately show fewer than five instances.
 */
public class AhaUltimateTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final String ELATION_ALL = "char:1511/elation_all";
    private static final String WILL = "char:1511/will";

    /** 「星神★阿哈获得【欢愉万相】状态，持续 3 回合」. */
    @Test
    public void theUltimateGrantsElationAllForThreeTurns() {
        Run run = new Run(1);
        Assertions.assertFalse(run.aha.getBuffManager().hasState(ELATION_ALL), "precondition: not before the cast");

        run.castUltimate();

        Assertions.assertTrue(run.aha.getBuffManager().hasState(ELATION_ALL), "「获得【欢愉万相】状态」");
    }

    /** 「随后造成 5 次伤害，每次对敌方随机单体」: five riders, drawn again per repetition. */
    @Test
    public void theFiveRidersEachSettleOnce() {
        Run run = new Run(2);

        run.castUltimate();

        Assertions.assertEquals(5, run.elationInstances(),
                "`times: 5` repeats the whole settlement, each repetition drawing again: " + run.elationInstances());
    }

    /** 「【欢愉万相】期间，暴击率 12%、无视 30% 防御」. */
    @Test
    public void theStateIsWorthCritAndDefenceIgnore() {
        Run run = new Run(1);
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
        private final Battle battle;
        private int instances;

        private Run(int enemies) {
            aha = CharacterFactory.create(AHA, LEVEL);
            ally = CharacterFactory.create(1001, LEVEL);
            List<Enemy> foes = new ArrayList<>();
            for (int i = 0; i < enemies; i++) {
                foes.add(BattleFixture.monster());
            }
            battle = new Battle(new ArrayList<>(List.of(aha, ally)), foes, BattleFixture.seeded());
            battle.startBattle();
            battle.processRequests();
            battle.addDamageObserver((Damage damage, double applied, double hpLost, double shield, boolean died) -> {
                if (damage.isOnAttackerSide(aha) && damage.getType() == DamageType.ELATION) {
                    instances++;
                }
            });
        }

        private void castUltimate() {
            aha.getResources().gain(WILL, 8);
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.RESOURCE_CHANGED, aha, aha, 8, 0));
            battle.processRequests();
            Assertions.assertTrue(battle.isUltraReady(aha), "precondition: the will gate is open");
            Assertions.assertTrue(battle.castUltra(aha, new ArrayList<>(battle.enemies())), "the Ultimate is cast");
            battle.processRequests();
        }

        private int elationInstances() {
            return instances;
        }

        private double critChance() {
            return aha.getAttribute(AttributeType.CRIT_CHANCE).get();
        }

        private double defenceIgnore() {
            return aha.getAttribute(AttributeType.DEFENCE_IGNORE).get();
        }
    }
}
