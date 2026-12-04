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
