package com.laosun.aluminium.test.content.characters.danhengimbibitor;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1213 丹恒•饮月 奇缘星魂「沧溟间，月落潮平」: Squama Sacrosancta cap +1, and every five
 * ally Skill Points spent launch a six-hit all-enemy follow-up treated as Basic ATK DMG.
 */
public class DanHengExRankTest {
    private static final int DAN_HENG = 1213;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;
    private static final String SCALE = "char:1213/reverse_scale";
    private static final String COUNTER = "char:1213/ex_sp_spent";
    private static final String ENHANCE = "char:1213/ex_enhance";

    @Test
    public void everyFiveSkillPointsLaunchSixNormalDamageFollowupHitsAndGainOneScale() {
        Character danHeng = CharacterFactory.create(DAN_HENG, LEVEL, true, null, null, 0, true);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy one = BattleFixture.dummy();
        Enemy two = BattleFixture.dummy();
        Battle battle = new Battle(new ArrayList<>(List.of(danHeng, ally)), new ArrayList<>(List.of(one, two)),
                BattleFixture.alwaysRoll(0.99));
        battle.startBattle();
        battle.processRequests();
        double boostBefore = danHeng.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        List<Damage> dealt = new ArrayList<>();
        battle.addDamageObserver((damage, applied, loss, absorbed, died) -> dealt.add(damage));

        for (int i = 0; i < 4; i++) {
            spent(battle, ally, 1);
        }
        Assertions.assertEquals(0, dealt.size(), "four points are not the authored threshold of five");
        Assertions.assertEquals(4, danHeng.getResources().value(COUNTER));
        Assertions.assertFalse(danHeng.getBuffManager().hasState(ENHANCE));

        spent(battle, ally, 1);
        Assertions.assertEquals(0, danHeng.getResources().value(COUNTER), "five points are consumed by the trigger");
        Assertions.assertTrue(danHeng.getBuffManager().hasState(ENHANCE),
                "the follow-up raises Dan Heng's own damage dealt");
        double boostAfter = danHeng.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        Assertions.assertTrue(boostAfter >= boostBefore + 2.4 - 1e-9,
                "EX param #4 = 2.4 adds at least its 240% all-damage boost over the opening sheet"
                        + " (existing talent stacks may add more): " + boostBefore + " -> " + boostAfter);
        Assertions.assertEquals(1, danHeng.getBuffManager().stacksOf(SCALE),
                "EX param #3 = 1 Squama Sacrosancta is gained");
        Assertions.assertEquals(12, dealt.size(), "six hits against each of two enemies");
        for (Damage hit : dealt) {
            Assertions.assertSame(danHeng, hit.getAttacker());
            Assertions.assertEquals(DamageType.NORMAL, hit.getType(),
                    "the follow-up is considered Basic ATK damage");
            Assertions.assertEquals(SkillCategory.NORMAL, hit.getCastCategory(),
                    "and its cast category is the Basic ATK scope");
        }
        battle.castImmediate(danHeng.getSkills().get(SkillType.ULTRA), danHeng, List.of(one));
        battle.castImmediate(danHeng.getSkills().get(SkillType.ULTRA), danHeng, List.of(one));
        battle.processRequests();
        Assertions.assertEquals(4, danHeng.getBuffManager().stacksOf(SCALE),
                "when the follow-up is the first source of scales, the raised ceiling is still four, not five");
    }

    @Test
    public void theExRankRaisesTheReverseScaleCapFromThreeToFour() {
        Character withEx = CharacterFactory.create(DAN_HENG, LEVEL, true, null, null, 0, true);
        Battle battle = new Battle(new ArrayList<>(List.of(withEx)), new ArrayList<>(List.of(BattleFixture.dummy())),
                BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(withEx.getSkills().get(SkillType.ULTRA), withEx, List.of(battle.enemies().getFirst()));
        battle.castImmediate(withEx.getSkills().get(SkillType.ULTRA), withEx, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Assertions.assertEquals(4, withEx.getBuffManager().stacksOf(SCALE),
                "2 + 2 after the EX cap raise stops at 4, not the base 3");

        Character plain = CharacterFactory.create(DAN_HENG, LEVEL);
        Battle control = new Battle(new ArrayList<>(List.of(plain)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        control.startBattle();
        control.processRequests();
        control.castImmediate(plain.getSkills().get(SkillType.ULTRA), plain, List.of(control.enemies().getFirst()));
        control.castImmediate(plain.getSkills().get(SkillType.ULTRA), plain, List.of(control.enemies().getFirst()));
        control.processRequests();
        Assertions.assertEquals(3, plain.getBuffManager().stacksOf(SCALE),
                "without the EX rank the old cap remains three");
    }

    @Test
    public void withoutTheExRankFiveSpentPointsDoNothing() {
        Character plain = CharacterFactory.create(DAN_HENG, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = new Battle(new ArrayList<>(List.of(plain, ally)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        List<Damage> dealt = new ArrayList<>();
        battle.addDamageObserver((damage, applied, loss, absorbed, died) -> dealt.add(damage));
        spent(battle, ally, 5);
        Assertions.assertTrue(dealt.isEmpty());
        Assertions.assertFalse(plain.getBuffManager().hasState(ENHANCE));
        Assertions.assertEquals(0, plain.getBuffManager().stacksOf(SCALE));
    }

    private static void spent(Battle battle, Character spender, int points) {
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.SKILL_POINT_SPENT, spender, spender, 0, points));
        battle.processRequests();
    }
}
