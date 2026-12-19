package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1505 绯英's Eidolon 1, second clause: 「【狐狸老师】施放攻击后会额外触发一次欢愉技。欢愉技会使自身额外获得 10 点【好活当赏】」.
 *
 * <p>The extra cast is the ENGINE's own Elation-skill path (`CAST_SKILL`), so the check is that an enemy actually takes that
 * skill's damage - and that the 10 points land on her, not on the fox.
 */
public class EvanesciaEidolonOneFoxCastTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final String GIFT = "elation:certified_banger";

    @Test
    public void theFoxAttackTriggersOneMoreElationSkillAndTenGifts() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, 1);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        Summon fox = battle.summonsOf(evanescia).getFirst();
        double before = enemy.getCurrentHp();
        int giftsBefore = evanescia.getResources().value(GIFT);

        battle.fireSummonAttack(fox, enemy, List.of(enemy));
        battle.processRequests();

        Assertions.assertTrue(enemy.getCurrentHp() < before,
                "「额外触发一次欢愉技」 - her Elation skill settles on the enemy the fox attacked");
        Assertions.assertEquals(giftsBefore + 15, evanescia.getResources().value(GIFT),
                "the Eidolon's 10 on HER (not on the fox) plus the Elation skill's own 5 - the cast it commands pays both");
    }

    @Test
    public void withoutTheFirstEidolonTheFoxGrantsNoCast() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        Summon fox = battle.summonsOf(evanescia).getFirst();
        double before = enemy.getCurrentHp();
        int giftsBefore = evanescia.getResources().value(GIFT);

        battle.fireSummonAttack(fox, enemy, List.of(enemy));
        battle.processRequests();

        Assertions.assertEquals(before, enemy.getCurrentHp(), 1e-9, "control: no Eidolon 1, no extra cast");
        Assertions.assertEquals(giftsBefore, evanescia.getResources().value(GIFT), "and no 10 points either");
    }
}
