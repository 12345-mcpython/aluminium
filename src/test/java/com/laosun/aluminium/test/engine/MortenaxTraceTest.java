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
 * 1507 千冶•刃's two traces that ride the zone: 千锻魂's 「受到攻击后…」 half and 万淬心's 「结界持续期间，我方目标造成的伤害提高 50%」.
 */
public class MortenaxTraceTest {
    private static final int MORTENAX = 1507;
    private static final int ALLY = 1210;
    private static final int LEVEL = 80;
    private static final String BALE_FIRE = "char:1507/balefire_bind";
    private static final String ZONE_MARK = "char:1507/thousand_forged_soul";

    /**
     * 千锻魂: an enemy that hits him takes the bind, and he gains one charge.
     */
    @Test
    public void theEnemyThatHitsHimGetsTheBind() {
        Battle battle = scene(true);
        Character mortenax = battle.characters().getFirst();
        Enemy enemy = (Enemy) battle.enemies().getFirst();

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ENEMY_ATTACK, enemy, mortenax, 1, 0.0));
        battle.processRequests();

        Assertions.assertTrue(enemy.getBuffManager().hasState(BALE_FIRE), "「受到攻击后使对应目标陷入【煞火缠身】」");
        Assertions.assertEquals(1, mortenax.getResources().value("char:1507/charge"), "「并使千冶•刃获得 1 点充能」");
    }

    /**
     * 万淬心: while the zone is up the WHOLE side's damage is up 50%, and it leaves with the zone.
     */
    @Test
    public void theZoneLiftsTheWholeSidesDamage() {
        Battle battle = scene(false);
        Character mortenax = battle.characters().getFirst();
        Character ally = battle.characters().get(1);
        Enemy enemy = (Enemy) battle.enemies().getFirst();
        double hersBefore = mortenax.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double allyBefore = ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
        battle.processRequests();

        Assertions.assertTrue(mortenax.getBuffManager().hasState(ZONE_MARK), "precondition: the zone is up");
        Assertions.assertEquals(hersBefore + 0.5, mortenax.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "「我方目标造成的伤害提高 50%」 - on him too");
        Assertions.assertEquals(allyBefore + 0.5, ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "and on every ally");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.COUNTDOWN_TURN,
                battle.countdownsOf(mortenax).getFirst(), mortenax, 0, 0));
        // The ALLY's buff is pruned at a turn boundary of the ally's own (the gate is her state, but the pruning walks
        // the carrier whose turn begins).
        battle.setCurrentMove(new com.laosun.aluminium.engine.Signal(ally));
        battle.beforeMove();
        battle.processRequests();
        Assertions.assertEquals(allyBefore, ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "「结界持续期间」 - the boost leaves with the zone");
    }

    /**
     * 万淬心's two branches: a Nihility ally means the whole side's ULTIMATE damage +75%; without one he himself gets +75%.
     * Both sit on top of the zone's own +50%.
     */
    @Test
    public void aNihilityAllyBranchesToTheUltimateBoost() {
        Battle battle = scene(true, 1210);
        Character mortenax = battle.characters().getFirst();
        Character ally = battle.characters().get(1);
        Assertions.assertEquals(0.75, mortenax.getAttribute(AttributeType.ULTIMATE_DAMAGE_BOOST).get(), 1e-6,
                "「存在除千冶•刃之外的「虚无」命途角色时」 - the ULTIMATE damage rises 75%");
        Assertions.assertEquals(0.75, ally.getAttribute(AttributeType.ULTIMATE_DAMAGE_BOOST).get(), 1e-6,
                "「使我方目标造成的终结技伤害提高 75%」 - for the whole side");
        Assertions.assertEquals(0.5, mortenax.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "and the other branch did NOT fire (only the zone's own 50%)");
    }

    @Test
    public void withoutANihilityAllyHeGetsTheSeventyFive() {
        Battle battle = scene(true, 1002);
        Character mortenax = battle.characters().getFirst();
        Character ally = battle.characters().get(1);
        Assertions.assertEquals(0, ally.getAttribute(AttributeType.ULTIMATE_DAMAGE_BOOST).get(), 1e-6,
                "「否则」 - no ultimate boost on this side");
        Assertions.assertEquals(1.25, mortenax.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "「使千冶•刃造成的伤害额外提高 75%」 - the zone's 0.5 plus 0.75");
        Assertions.assertEquals(0.5, ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "the ally still has the zone's own 50%");
    }
    /**
     * 百炼骨: the energy bar opens battle with a 75% floor, and reaching the cap clears every debuff on him.
     */
    @Test
    public void theEnergyFloorIsSeventyFivePercentAtBattleStart() {
        Battle battle = scene(false);
        Character mortenax = battle.characters().getFirst();
        Assertions.assertEquals(mortenax.getMaxEnergy() * 0.75, mortenax.getCurrentEnergy(), 1e-6,
                "「若能量不足 75% 则立刻恢复至 75%」");
    }

    @Test
    public void reachingTheEnergyCapClearsHisDebuffs() {
        Battle battle = scene(false);
        Character mortenax = battle.characters().getFirst();
        Enemy enemy = (Enemy) battle.enemies().getFirst();
        // A debuff: vulnerability (a negative state).
        mortenax.getBuffManager().addBuff(new com.laosun.aluminium.buff.VulnerabilityBuff(2, 0.12));
        Assertions.assertEquals(1, mortenax.getBuffManager().countBuffs(com.laosun.aluminium.buff.VulnerabilityBuff.class),
                "precondition: a debuff is on him");

        mortenax.setCurrentEnergy(mortenax.getMaxEnergy());
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ENERGY_GAINED, mortenax, mortenax, 1, 0));
        battle.processRequests();

        Assertions.assertEquals(0, mortenax.getBuffManager().countBuffs(com.laosun.aluminium.buff.VulnerabilityBuff.class),
                "「当能量恢复至上限时解除自身所有负面效果」");
    }
    /** Her and one ally, with the zone optionally already open. */
    private static Battle scene(boolean withZone) {
        return scene(withZone, ALLY);
    }

    private static Battle scene(boolean withZone, int allyCid) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL);
        Character ally = CharacterFactory.create(allyCid, LEVEL);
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
