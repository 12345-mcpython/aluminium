package com.laosun.aluminium.test.content.characters.trailblazer;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 8007 / 8008 (Remembrance Trailblazer), Eidolon 4, first half: 「使能量上限为0的我方目标主动施放技能时，迷迷也能够获得 3%
 * 充能」.
 *
 * <p>The caster is a memosprite - the units with no energy bar - which is exactly what {@code actor_max_energy == 0} asks
 * about. The control is the same cast one rank lower, where the clause is absent.
 */
public class MemoryTrailblazerEidolonFourTest {
    private static final int LEVEL = 80;
    private static final int AGLAEA = 1402;

    @Test
    public void aZeroEnergyCasterChargesMem() {
        for (int cid : new int[]{8007, 8008}) {
            Assertions.assertEquals(0, chargeGain(cid, 3), "cid " + cid + ": control, the clause is Eidolon 4");
            Assertions.assertEquals(3, chargeGain(cid, 4), "cid " + cid + ": 「迷迷也能够获得3%充能」");
        }
    }

    /**
     * 星魂 4, second half: 「该目标通过【迷迷的声援】造成的真实伤害倍率额外提高 6%」 - on a 0-energy holder (a memosprite),
     * the same 100-point hit pays 28 + 6 instead of 28.
     */
    @Test
    public void theZeroEnergyHolderRidesHarder() {
        for (int cid : new int[]{8007, 8008}) {
            Assertions.assertEquals(0.28, riderAfterHundredPoints(cid, 3), 1e-9,
                    "cid " + cid + ": control, the rider is 28% at E3");
            Assertions.assertEquals(0.34, riderAfterHundredPoints(cid, 4), 1e-9,
                    "cid " + cid + ": 「真实伤害倍率额外提高6%」 -> 28 + 6");
        }
    }

    /** Rider damage on a 100-point hit by Mem (holding 【迷迷的声援】) at the given Eidolon rank. */
    private static double riderAfterHundredPoints(int cid, int eidolon) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(1002, LEVEL);
        com.laosun.aluminium.entity.Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(trailblazer, ally), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(trailblazer.getSkills().get(SkillType.SKILL), trailblazer,
                List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Summon mem = battle.memospriteOf(trailblazer);
        Assertions.assertNotNull(mem, "precondition: Mem is on the field");
        // The support goes on MEM itself: a memosprite is the "ally target with 0 Max Energy" the clause names.
        Assertions.assertTrue(battle.castImmediate(trailblazer.getSkills().get(SkillType.SKILL),
                trailblazer, List.of(mem)), "precondition: the Skill lands on Mem");
        battle.processRequests();
        Assertions.assertTrue(mem.getBuffManager().hasState("char:" + cid + "/mimi_support"),
                "precondition: Mem holds 【迷迷的声援】");
        double before = enemy.getCurrentHp();
        // A NORMAL (attack) instance, not true damage: the rider requires `damage_is_attack`, which true damage clears.
        double settled = battle.applyDamage(enemy, new com.laosun.aluminium.damage.Damage(mem, enemy,
                com.laosun.aluminium.enums.DamageElement.ICE, com.laosun.aluminium.enums.DamageType.NORMAL, 100));
        battle.processRequests();
        double rider = (before - enemy.getCurrentHp()) - settled;
        return rider / settled;
    }

    /** Charge Mem gains when a 0-energy ally casts a skill ({@code eidolon} selects the rank). */
    private static int chargeGain(int cid, int eidolon) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Battle battle = new Battle(List.of(trailblazer, aglaea),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        // Mem has to be on the field for the charge to have a recipient.
        battle.castImmediate(trailblazer.getSkills().get(SkillType.SKILL), trailblazer,
                List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Summon mem = battle.memospriteOf(trailblazer);
        Assertions.assertNotNull(mem, "precondition: Mem is on the field");
        Assertions.assertEquals(0, mem.getMaxEnergy(), "precondition: the summon has no energy bar");
        battle.castImmediate(aglaea.getSkills().get(SkillType.SKILL), aglaea,
                List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Summon garmentmaker = battle.memospriteOf(aglaea);
        Assertions.assertNotNull(garmentmaker, "precondition: Aglaea's memosprite is on the field");
        int before = mem.getResources().value("char:" + cid + "/charge");
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, garmentmaker, garmentmaker, 0, 0));
        battle.processRequests();
        return mem.getResources().value("char:" + cid + "/charge") - before;
    }
}
