package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's 天赋: 「结界持续期间，我方目标每次攻击敌方后，使对应敌方目标陷入【煞火缠身】状态并使千冶•刃获得 1 点充能」.
 *
 * <p>The accrual half is judged here: an ally's attack lands the bind on the enemies it hit and pays one charge; an enemy's
 * own attack pays nothing, and without the zone nothing accrues at all.
 */
public class MortenaxTalentChargeTest {
    private static final int MORTENAX = 1507;
    private static final int ALLY = 1210;
    private static final int LEVEL = 80;
    private static final String BALE_FIRE = "char:1507/balefire_bind";
    private static final String ZONE_MARK = "char:1507/thousand_forged_soul";

    @Test
    public void anAllyAttackBindsTheFieldAndPaysOneCharge() {
        Battle battle = scene(true);
        Character ally = battle.characters().get(1);
        Enemy enemy = (Enemy) battle.enemies().getFirst();
        Character mortenax = battle.characters().getFirst();
        Assertions.assertTrue(mortenax.getBuffManager().hasState(ZONE_MARK), "precondition: the zone is up");

        battle.fire(TriggerPayload.Cast.of(TriggerEvent.ATTACK_FINISHED, ally, enemy, 1, 0.0, null, 3, 0,
                List.of(enemy)));
        battle.processRequests();

        Assertions.assertTrue(enemy.getBuffManager().hasState(BALE_FIRE), "「使对应敌方目标陷入【煞火缠身】」");
        Assertions.assertEquals(1, mortenax.getResources().value("char:1507/charge"), "「获得 1 点充能」");
    }

    @Test
    public void anEnemyAttackPaysNothing() {
        Battle battle = scene(true);
        Enemy enemy = (Enemy) battle.enemies().getFirst();
        Character mortenax = battle.characters().getFirst();

        battle.fire(TriggerPayload.Cast.of(TriggerEvent.ATTACK_FINISHED, enemy, mortenax, 1, 0.0, null, 0, 0,
                List.of(mortenax)));
        battle.processRequests();

        Assertions.assertEquals(0, mortenax.getResources().value("char:1507/charge"),
                "「我方目标」 - an enemy attack is not one (the bind already on it came from the Ultimate that opened the zone)");
    }

    @Test
    public void withoutTheZoneNothingAccrues() {
        Battle battle = scene(false);
        Character ally = battle.characters().get(1);
        Enemy enemy = (Enemy) battle.enemies().getFirst();
        Character mortenax = battle.characters().getFirst();

        battle.fire(TriggerPayload.Cast.of(TriggerEvent.ATTACK_FINISHED, ally, enemy, 1, 0.0, null, 3, 0,
                List.of(enemy)));
        battle.processRequests();

        Assertions.assertEquals(0, mortenax.getResources().value("char:1507/charge"), "「结界持续期间」 - no zone, no charge");
        Assertions.assertFalse(enemy.getBuffManager().hasState(BALE_FIRE), "and no bind");
    }

    /** The party with or without the zone open (the Ultimate is the only way in). */
    private static Battle scene(boolean withZone) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax, ally), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        if (withZone) {
            battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
            battle.processRequests();
        }
        return battle;
    }
}
