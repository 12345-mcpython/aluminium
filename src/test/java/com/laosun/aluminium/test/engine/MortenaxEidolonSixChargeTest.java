package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's Eidolon 6: 「结界持续期间，千冶•刃受到伤害或消耗生命值时，获得 1 点充能，该效果在任意目标回合结束后可再次触发。
 * 【千冶铸一，万劫烬灭】的伤害倍率提高为原倍率的 150%」.
 */
public class MortenaxEidolonSixChargeTest {
    private static final int MORTENAX = 1507;
    private static final int LEVEL = 80;
    private static final String ZONE_MARK = "char:1507/thousand_forged_soul";
    private static final String CHARGE = "char:1507/charge";

    /**
     * One charge per turn boundary: two consumptions in the same turn pay once, and the next turn pays again.
     */
    @Test
    public void payingHpInTheZonePaysOneChargePerTurn() {
        Battle battle = scene(6, true);
        Character mortenax = battle.characters().getFirst();
        Assertions.assertTrue(mortenax.getBuffManager().hasState(ZONE_MARK), "precondition: the zone is up");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.HP_CONSUMED, mortenax, mortenax, 0, 100));
        battle.processRequests();
        Assertions.assertEquals(1, mortenax.getResources().value(CHARGE), "「消耗生命值时，获得 1 点充能」");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.HP_CONSUMED, mortenax, mortenax, 0, 100));
        battle.processRequests();
        Assertions.assertEquals(1, mortenax.getResources().value(CHARGE),
                "「在任意目标回合结束后可再次触发」 - within one turn it pays once");

        // A REAL turn boundary: the per-turn allowance is cleared in `beforeMove`, not by a hand-fired TURN_START.
        battle.setCurrentMove(new com.laosun.aluminium.engine.Signal(mortenax));
        battle.beforeMove();
        battle.processRequests();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.HP_CONSUMED, mortenax, mortenax, 0, 100));
        battle.processRequests();
        Assertions.assertEquals(2, mortenax.getResources().value(CHARGE), "the next turn pays again");
    }

    /**
     * Taking damage counts too; an enemy hitting her pays one.
     */
    @Test
    public void takingDamageInTheZonePaysACharge() {
        Battle battle = scene(6, true);
        Character mortenax = battle.characters().getFirst();
        Enemy enemy = (Enemy) battle.enemies().getFirst();

        battle.applyDamage(mortenax, new Damage(enemy, mortenax, DamageElement.PHYSICAL, DamageType.NORMAL, 500));
        battle.processRequests();

        Assertions.assertEquals(1, mortenax.getResources().value(CHARGE), "「受到伤害…获得 1 点充能」");
    }

    @Test
    public void theSecondUltimatesMultiplierIsHalfAgainAtEidolonSix() {
        double e5 = newUltimateDamage(5);
        double e6 = newUltimateDamage(6);
        Assertions.assertTrue(e6 > e5, "precondition: the new Ultimate settles both times");
        Assertions.assertEquals(1.5, e6 / e5, 1e-6,
                "「【千冶铸一，万劫烬灭】的伤害倍率提高为原倍率的 150%」");
    }

    /** The damage the NEW Ultimate settles, one rank apart, in the same fixture. */
    private static double newUltimateDamage(int eidolon) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL, false, null, null, eidolon);
        // A DUMMY, not the standard monster: the 350%-of-Max-HP hit overkills the monster, and a capped reading would make
        // both ranks read the same number (measured: identical to the digit).
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(14, mortenax.getSkills().get(SkillType.ULTRA).getSkillSlot(),
                "precondition: the form installed the new Ultimate (row 14)");
        double before = enemy.getCurrentHp();
        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();
        return before - enemy.getCurrentHp();
    }

    /** The party with the zone optionally open, at the asked eidolon rank. */
    private static Battle scene(int eidolon, boolean withZone) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        battle.processRequests();
        if (withZone) {
            battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
            battle.processRequests();
        }
        return battle;
    }
}
