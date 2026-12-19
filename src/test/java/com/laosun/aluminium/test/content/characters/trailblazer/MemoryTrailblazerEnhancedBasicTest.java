package com.laosun.aluminium.test.content.characters.trailblazer;

import com.laosun.aluminium.buff.ControlBuff;
import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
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
 * 8007 / 8008 (Remembrance Trailblazer): the trace 「未完的尾声」, the 【史诗】 counter, and the enhanced basic
 * 【明天，一同写下！】.
 *
 * <p>The two halves are read separately: the trace governs when the basic is swapped (Epic gained from the Ultimate,
 * the swap only with Mem on the field, the swap gone again when Epic runs out or Mem leaves), and the enhanced basic
 * itself consumes one Epic, clears Mem's control-class debuffs, adds Mem's share of the joint attack, and pays 10%
 * charge.
 */
public class MemoryTrailblazerEnhancedBasicTest {
    private static final int LEVEL = 80;
    private static final int[] CIDS = {8007, 8008};
    private static final String FROZEN = "ctrl:frozen";

    @Test
    public void ultimateEpicAndMemGovernTheEnhancedBasic() {
        for (int cid : CIDS) {
            Character unit = CharacterFactory.create(cid, LEVEL);
            Battle battle = BattleFixture.started(List.of(unit), List.of(BattleFixture.dummy()),
                    BattleFixture.seeded());
            battle.processRequests();
            String epic = "char:" + cid + "/epic";

            Assertions.assertEquals(1, unit.getSkills().get(SkillType.COMMON).getSkillSlot(),
                    cid + ": ordinary basic at the start");
            Assertions.assertEquals(0, unit.getResources().value(epic), cid + ": Epic starts at 0");

            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, unit, unit, 0, 0));
            battle.processRequests();
            Summon mem = battle.memospriteOf(unit);
            Assertions.assertNotNull(mem, cid + ": the ultimate's summon rule put Mem on the field");
            Assertions.assertEquals(1, unit.getResources().value(epic), cid + ": one Epic after the Ultimate");
            Assertions.assertEquals(8, unit.getSkills().get(SkillType.COMMON).getSkillSlot(),
                    cid + ": holding Epic with Mem out installs the enhanced basic");

            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, unit, unit, 0, 0));
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, unit, unit, 0, 0));
            battle.processRequests();
            Assertions.assertEquals(2, unit.getResources().value(epic), cid + ": at most two Epic");
            Assertions.assertEquals(8, unit.getSkills().get(SkillType.COMMON).getSkillSlot(),
                    cid + ": the enhanced basic stays installed while Epic is held");

            battle.fire(TriggerPayload.Simple.of(TriggerEvent.SUMMON_LEFT, mem, mem, 0, 0));
            battle.processRequests();
            Assertions.assertEquals(1, unit.getSkills().get(SkillType.COMMON).getSkillSlot(),
                    cid + ": without Mem the ordinary basic is back");
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.SUMMONED, mem, mem, 0, 0));
            battle.processRequests();
            Assertions.assertEquals(8, unit.getSkills().get(SkillType.COMMON).getSkillSlot(),
                    cid + ": Mem's return with Epic held installs the enhanced basic again");
        }
    }

    @Test
    public void theEnhancedBasicSpendsEpicClearsControlAndHitsWithMem() {
        for (int cid : CIDS) {
            Character unit = CharacterFactory.create(cid, LEVEL);
            Enemy enemy = BattleFixture.dummy();
            Battle battle = BattleFixture.started(List.of(unit), List.of(enemy), BattleFixture.seeded());
            battle.processRequests();
            String epic = "char:" + cid + "/epic";
            String charge = "char:" + cid + "/charge";

            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, unit, unit, 0, 0));
            battle.processRequests();
            Summon mem = battle.memospriteOf(unit);
            Assertions.assertNotNull(mem, cid + ": Mem is out");
            Assertions.assertEquals(8, unit.getSkills().get(SkillType.COMMON).getSkillSlot(),
                    cid + ": precondition - the enhanced basic is installed");
            Assertions.assertEquals(1, unit.getResources().value(epic), cid + ": precondition - one Epic");
            mem.getBuffManager().addBuff(new ControlBuff(Constant.CONTROL_EFFECTS.get("FROZEN"), 2));
            Assertions.assertTrue(mem.getBuffManager().hasState(FROZEN), cid + ": precondition - Mem is controlled");

            unit.setCurrentEnergy(unit.getMaxEnergy());
            int chargeBefore = mem.getResources().value(charge);
            int[] fromMem = {0};
            double[] memDealt = {0};
            battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
                if (damage.getAttacker() == mem) {
                    fromMem[0]++;
                    memDealt[0] += applied;
                }
            });
            double enemyBefore = enemy.getCurrentHp();

            Assertions.assertTrue(battle.castImmediate(unit.getSkills().get(SkillType.COMMON), unit,
                    List.of(enemy)), cid + ": the enhanced basic is castable");
            battle.processRequests();

            Assertions.assertEquals(0, unit.getResources().value(epic),
                    cid + ": 「消耗 1 层【史诗】」");
            Assertions.assertEquals(1, unit.getSkills().get(SkillType.COMMON).getSkillSlot(),
                    cid + ": the last Epic spent puts the ordinary basic back");
            Assertions.assertFalse(mem.getBuffManager().hasState(FROZEN),
                    cid + ": 「解除迷迷陷入的所有控制类负面状态」");
            Assertions.assertEquals(chargeBefore + 10, mem.getResources().value(charge),
                    cid + ": 「随后使迷迷获得 10% 充能」");
            Assertions.assertTrue(fromMem[0] >= 1,
                    cid + ": Mem's share is a real damage instance from the memosprite");
            Assertions.assertTrue(memDealt[0] > 0, cid + ": and it deals damage");
            Assertions.assertTrue(enemy.getCurrentHp() < enemyBefore, cid + ": the basic attack lands");
        }
    }
}
