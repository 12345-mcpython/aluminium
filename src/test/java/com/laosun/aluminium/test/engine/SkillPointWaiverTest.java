package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code WAIVE_SKILL_COST}: a waived data slot can be cast from zero skill points and spends nothing.
 */
public class SkillPointWaiverTest {

    private static final int OWNER = 1001;
    private static final int LEVEL = 80;
    private static final int SKILL_ROW = 2;

    @Test
    public void aWaivedSkillCastsFromZeroPointsAndSpendsNone() {
        Battle battle = startWithWaiver(SKILL_ROW);
        Character owner = battle.characters().getFirst();
        while (battle.spendSkillPoint()) {
            // drain the pool so affordability would refuse an ordinary Skill
        }
        Assertions.assertEquals(0, battle.getSkillPoints(), "precondition: no skill points left");

        battle.setCurrentMove(new Signal(owner));
        boolean cast = battle.useSkill(owner.getSkills().get(SkillType.SKILL),
                List.of(battle.enemies().getFirst()));

        Assertions.assertTrue(cast, "the waived Skill is cast with an empty pool");
        Assertions.assertEquals(0, battle.getSkillPoints(), "and it spends no point");
    }

    @Test
    public void anOrdinarySkillStillNeedsAPoint() {
        Battle battle = startWithWaiver(-1);
        Character owner = battle.characters().getFirst();
        while (battle.spendSkillPoint()) {
            // drain
        }
        battle.setCurrentMove(new Signal(owner));
        boolean cast = battle.useSkill(owner.getSkills().get(SkillType.SKILL),
                List.of(battle.enemies().getFirst()));
        Assertions.assertFalse(cast, "without the waiver zero points refuse the Skill");
    }

    @Test
    public void theOpNeedsARealSkillId() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "WAIVE_SKILL_COST");
        TriggerSpec rule = TriggerSpecs.rule("BATTLE_START", null, effect);
        IllegalArgumentException error = Assertions.assertThrows(IllegalArgumentException.class,
                () -> new TriggerTable(OWNER, List.of(rule)));
        Assertions.assertTrue(error.getMessage().contains("skill_id"), error.getMessage());
    }

    private static Battle startWithWaiver(int skillId) {
        Character owner = CharacterFactory.create(OWNER, LEVEL);
        Battle battle = BattleFixture.battle(List.of(owner), List.of(BattleFixture.dummy()),
                BattleFixture.seeded());
        if (skillId > 0) {
            EffectSpec effect = new EffectSpec();
            TriggerSpecs.set(effect, "op", "WAIVE_SKILL_COST");
            TriggerSpecs.set(effect, "skillId", skillId);
            owner.setTriggerTable(new TriggerTable(OWNER, List.of(
                    TriggerSpecs.rule("BATTLE_START", null, effect))));
        }
        battle.startBattle();
        return battle;
    }
}
