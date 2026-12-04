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
 * 8007 / 8008 (Remembrance Trailblazer), Eidolon 2: 「除迷迷以外的我方忆灵行动时，开拓者恢复 8 点能量。该效果每回合最多
 * 触发 1 次」.
 *
 * <p>Two arms, each on its OWN battle so the per-turn cap of one cannot mask the other: Aglaea's 衣匠 pays 8 (and only once
 * per turn), while the Trailblazer's own Mem pays nothing - that is what {@code !actor is_my_summon} is for.
 */
public class MemoryTrailblazerEidolonTwoTest {
    private static final int LEVEL = 80;
    private static final int AGLAEA = 1402;

    @Test
    public void anotherMemospritePaysEightEnergyOncePerTurn() {
        for (int cid : new int[]{8007, 8008}) {
            Scene scene = sceneWithAglaea(cid);
            Summon garmentmaker = scene.aglaeaScene(true);
            double before = scene.trailblazer().getCurrentEnergy();
            scene.fire(garmentmaker);
            Assertions.assertEquals(before + 8, scene.trailblazer().getCurrentEnergy(), 1e-9,
                    "cid " + cid + ": 「除迷迷以外的我方忆灵行动时，开拓者恢复8点能量」");
            double once = scene.trailblazer().getCurrentEnergy();
            scene.fire(garmentmaker);
            Assertions.assertEquals(once, scene.trailblazer().getCurrentEnergy(), 1e-9,
                    "cid " + cid + ": 「每回合最多触发1次」");
        }
    }

    @Test
    public void theOwnMemPaysNothing() {
        for (int cid : new int[]{8007, 8008}) {
            Scene scene = sceneWithAglaea(cid);
            scene.trailblazer().setCurrentEnergy(0);
            Battle battle = scene.battle();
            battle.castImmediate(scene.trailblazer().getSkills().get(SkillType.SKILL), scene.trailblazer(),
                    List.of(battle.enemies().getFirst()));
            battle.processRequests();
            Summon mem = battle.memospriteOf(scene.trailblazer());
            Assertions.assertNotNull(mem, "precondition: Mem is on the field");
            double before = scene.trailblazer().getCurrentEnergy();
            scene.fire(mem);
            Assertions.assertEquals(before, scene.trailblazer().getCurrentEnergy(), 1e-9,
                    "cid " + cid + ": 「除迷迷以外」 - the own Mem pays nothing");
        }
    }

    private static Scene sceneWithAglaea(int cid) {
        Character trailblazer = CharacterFactory.create(cid, LEVEL, false, null, null, 2);
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Battle battle = new Battle(List.of(trailblazer, aglaea),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        return new Scene(battle, trailblazer, aglaea);
    }

    /** One fixture: the battle, the Trailblazer, and the ally whose memosprite acts. */
    private record Scene(Battle battle, Character trailblazer, Character aglaea) {

        Summon aglaeaScene(boolean summon) {
            Assertions.assertTrue(summon, "precondition");
            battle.castImmediate(aglaea.getSkills().get(SkillType.SKILL), aglaea,
                    List.of(battle.enemies().getFirst()));
            battle.processRequests();
            Summon mem = battle.memospriteOf(aglaea);
            Assertions.assertNotNull(mem, "precondition: Aglaea summoned her memosprite");
            return mem;
        }

        void fire(Summon actor) {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, actor, actor, 0, 0));
            battle.processRequests();
        }
    }
}
