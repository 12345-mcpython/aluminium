package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.buff.VulnerabilityBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's Ultimate, first half: 「使敌方全体陷入【煞火缠身】，【煞火缠身】状态下的敌方目标防御力降低 30.00%，受到的伤害提高
 * 50.00%，持续 2 回合。随后消耗等同于千冶•刃生命上限 20% 的生命值展开结界」.
 *
 * <p>The two modifiers are gated on the state itself ({@code while_holder_state}), so a state removed early takes them with
 * it; the HP is paid as a cost (the "reduced to 1 when short" floor is {@code consumeHp}'s own rule).
 */
public class MortenaxUltimateTest {
    private static final int MORTENAX = 1507;
    private static final int LEVEL = 80;
    private static final String BALE_FIRE = "char:1507/balefire_bind";

    @Test
    public void theUltimateBindsTheFieldAndPaysTwentyPercentHp() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        List<Enemy> foes = List.of(BattleFixture.monster(), BattleFixture.monster());
        Battle battle = new Battle(List.of(mortenax), foes, BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        double[] defenceBefore = foes.stream()
                .mapToDouble(foe -> foe.getAttribute(AttributeType.DEFENCE).get()).toArray();
        double maxHp = mortenax.getMaxHp();
        double hpBefore = mortenax.getCurrentHp();

        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(foes.getFirst()));
        battle.processRequests();

        for (int i = 0; i < foes.size(); i++) {
            Enemy foe = foes.get(i);
            Assertions.assertTrue(foe.getBuffManager().hasState(BALE_FIRE), "「使敌方全体陷入【煞火缠身】」");
            Assertions.assertEquals(defenceBefore[i] * 0.4, foe.getAttribute(AttributeType.DEFENCE).get(), 1e-6,
                    "「该状态下的敌方目标防御力降低 30.00%」 - the row cell at the ultimate Lv10 is 0.6, so DEF x0.4");
            Assertions.assertEquals(1, foe.getBuffManager().allBuffsOf(VulnerabilityBuff.class).size(),
                    "「受到的伤害提高 50.00%」");
        }
        Assertions.assertEquals(hpBefore - maxHp * 0.2, mortenax.getCurrentHp(), 1e-6,
                "「消耗等同于千冶•刃生命上限 20% 的生命值」");
    }

    /**
     * The modifiers ride the state: taking it off takes them with it, which is why they are not two parallel 2-turn clocks.
     */
    @Test
    public void theBindTakesItsModifiersWithIt() {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Enemy foe = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(foe), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(foe));
        battle.processRequests();
        double bound = foe.getAttribute(AttributeType.DEFENCE).get();

        foe.getBuffManager().removeState(BALE_FIRE);
        foe.getBuffManager().beforeMove();

        Assertions.assertTrue(foe.getAttribute(AttributeType.DEFENCE).get() > bound,
                "with the state gone the defence debuff leaves too");
        Assertions.assertEquals(0, foe.getBuffManager().allBuffsOf(VulnerabilityBuff.class).size(),
                "and so does the damage-taken zone");
    }
}
