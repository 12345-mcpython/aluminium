package com.laosun.aluminium.test.content.characters.cyrene;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1415 昔涟's enhanced ultimate 「一如初见的重逢」 (141514): 「使德谬歌立即获得1个额外回合。」
 *
 * <p>The base ultimate (141503) is once per battle and is gated out inside 【往昔的涟漪】. Its rule now installs the
 * enhanced row into the ULTRA slot; the enhanced row only gives Demiurge an insert action and does not re-run the base
 * ultimate's summon, ripple, enhanced-basic, crit, ally-activation or barrier clauses.
 */
public class CyreneEnhancedUltimateTest {
    private static final int CYRENE = 1415;
    private static final int LEVEL = 80;
    private static final String RIPPLE = "char:1415/ripples_of_the_past";
    private static final String BARRIER = "char:1415/barrier";

    @Test
    public void theBaseUltimateInstallsTheEnhancedUltimate() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Skill base = cyrene.getSkills().get(SkillType.ULTRA);
        Assertions.assertEquals(3, base.getSkillSlot(), "precondition: the base ultimate is data slot 3");

        Assertions.assertTrue(battle.castImmediate(base, cyrene, List.of(battle.enemies().getFirst())),
                "precondition: the base ultimate lands");
        battle.processRequests();
        Assertions.assertEquals(14, cyrene.getSkills().get(SkillType.ULTRA).getSkillSlot(),
                "the base ultimate installs the enhanced row (141514) into the ULTRA slot");
    }

    @Test
    public void theEnhancedUltimateGivesDemiurgeItsExtraTurn() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        installEnhancedUltimate(cyrene);
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();

        Skill enhanced = cyrene.getSkills().get(SkillType.ULTRA);
        Assertions.assertEquals(14, enhanced.getSkillSlot(),
                "precondition: the test installs the enhanced row through REPLACE_SKILL");
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");
        Assertions.assertFalse(battle.queue().isInActionOrder(demiurge),
                "precondition: its speed is pinned to 0, so its turn must be an inserted action");

        Assertions.assertTrue(battle.castImmediate(enhanced, cyrene, List.of(battle.enemies().getFirst())),
                "precondition: the enhanced ultimate lands");
        battle.processRequests();
        Assertions.assertFalse(cyrene.getBuffManager().hasState(RIPPLE),
                "the enhanced row does not re-enter the base ultimate's ripple");
        Assertions.assertFalse(cyrene.getBuffManager().hasState(BARRIER),
                "the enhanced row does not re-run the base ultimate's barrier");

        battle.stepForward();
        Assertions.assertSame(demiurge, battle.queue().getCurrentActor().getCanHit(),
                "「使德谬歌立即获得 1 个额外回合」: the inserted action is 德谬歌's");
    }

    /** Install slot 14 at battle start, without going through the base ultimate. */
    private static void installEnhancedUltimate(Character cyrene) {
        EffectSpec install = new EffectSpec();
        TriggerSpecs.set(install, "op", "REPLACE_SKILL");
        TriggerSpecs.set(install, "skill", "ULTRA");
        TriggerSpecs.set(install, "skillId", 14);
        TriggerSpecs.set(install, "permanent", true);
        TriggerSpecs.set(install, "target", "self");
        TriggerTable extra = new TriggerTable(CYRENE, List.of(
                TriggerSpecs.rule("BATTLE_START", List.of(), install)));
        cyrene.setTriggerTable(cyrene.getTriggerTable().plus(extra));
    }
}
