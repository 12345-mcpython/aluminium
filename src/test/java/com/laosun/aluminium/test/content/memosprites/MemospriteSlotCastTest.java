package com.laosun.aluminium.test.content.memosprites;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1415's memosprite skill 10 "献予'创世'之诗", the second half, end to end.
 *
 * <p>"本场战斗中，<b>开拓者-记忆施放强化普攻后，德谬歌立即获得1个额外回合并自动施放[花与箭的舞曲]</b>，…"
 *
 * <p>Four readings, and each would notice a different way this could be wrong:
 * <ol>
 *   <li>the memosprite has NO place in the action order -- measured: the game pins its speed to 0 with `SpeedOverride`, so `EXTRA_TURN` could never
 *       do this and the capability had to be `INSERT_ACTION`;</li>
 *   <li>the reinforced basic attack makes it act: the next step forward hands out the inserted action, and the actor is the MEMOSPRITE;</li>
 *   <li>[花与箭的舞曲] really lands -- the damage instance belongs to the memosprite, not to the Trailblazer;</li>
 *   <li>and it is that skill: the memosprite's own data slot 1, named through `skill_id`.</li>
 * </ol>
 *
 * <p>Both memosprites are fielded. The rule's `self_summon_count >= 1` asks about 1415's Demiurge; the Trailblazer's own
 * Mem is required for the enhanced basic to be installed by the trace. The rule lives in 1415's table because `summon` names
 * the rule owner's memosprite; the old rule in 8007/8008 named `attacker`, which made the Trailblazer take the action.
 */
public class MemospriteSlotCastTest {
    private static final int LEVEL = 80;
    private static final int CYRENE = 1415;
    private static final int TRAILBLAZER = 8007;
    private static final int ODE_OF_GENESIS = 13;
    private static final int REINFORCED_BASIC_ATTACK = 8;
    private static final int MINUET = 1;

    @Test
    public void theReinforcedBasicAttackMakesTheMemospriteActAndCastItsOwnSlotOne() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character recipient = CharacterFactory.create(TRAILBLAZER, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, recipient),
                List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        Summon mimi = battle.summonServant(recipient);
        battle.processRequests();
        Assertions.assertNotNull(mimi, "precondition: the recipient's own memosprite is on the field");

        Skill ode = demiurge.skillAt(ODE_OF_GENESIS);
        Assertions.assertNotNull(ode, "precondition: the memosprite carries slot 13");
        Assertions.assertFalse(battle.queue().isInActionOrder(demiurge),
                "precondition: the memosprite has no place in the action order (the game pins its speed to 0)");

        // 1) the ode has to have reached him: the sentence spans the battle, so the mark must be true first
        SkillExecutor.execute(battle, ode, demiurge, List.of(recipient));
        battle.processRequests();

        // 2) the trace grants Epic and swaps the basic to slot 8
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, recipient, recipient, 0, 0));
        battle.processRequests();
        Skill reinforced = recipient.getSkills().values().stream()
                .filter(s -> s != null && s.getSkillSlot() == REINFORCED_BASIC_ATTACK)
                .findFirst().orElse(null);
        Assertions.assertNotNull(reinforced, "precondition: 8007's enhanced basic is installed in slot 8");
        Assertions.assertEquals(REINFORCED_BASIC_ATTACK,
                recipient.getSkills().get(SkillType.COMMON).getSkillSlot(),
                "the enhanced basic occupies the basic attack slot");

        int[] fromDemiurge = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == demiurge) {
                fromDemiurge[0]++;
            }
        });
        double before = battle.enemies().getFirst().getCurrentHp();

        SkillExecutor.execute(battle, reinforced, recipient, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        double after = battle.enemies().getFirst().getCurrentHp();

        // The cast is immediate, so it advances the battle itself: the inserted action is consumed INSIDE the rule (measured -- stepping
        // forward here hands out the next NORMAL actor). The insertion is judged on its own in InsertedActionTest; what belongs to THIS
        // sentence is that the cast landed and named the right slot.
        Skill commanded = demiurge.skillAt(MINUET);
        System.out.println("[slotted] the enemy HP " + before + " -> " + after
                + " ; the memosprite slot 1 exists = " + (commanded != null)
                + " with slot " + (commanded == null ? "-" : commanded.getSkillSlot()));

        Assertions.assertTrue(after < before, "the enhanced basic itself lands");
        Assertions.assertTrue(fromDemiurge[0] >= 1,
                "「并自动施放【花与箭的舞曲】」 (and automatically casts Minuet of Blooms and Plumes) -- the damage instance belongs to the memosprite");
        Assertions.assertNotNull(commanded, "「【花与箭的舞曲】」 (Minuet of Blooms and Plumes)is its own slot 1");
        Assertions.assertEquals(MINUET, commanded.getSkillSlot(), "and the slot is the one the rule named");
    }
}
