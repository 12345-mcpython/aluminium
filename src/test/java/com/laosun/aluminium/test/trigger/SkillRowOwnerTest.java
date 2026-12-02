package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * A share read out of the skill row must be the RULE HOLDER's row, on every event - not whoever happens to be the actor.
 *
 * <p><b>Why this exists.</b> 2026-10-31: converting Hyacine (风堇)'s Eidolon 1 heal to {@code percent_from_skill_param}
 * gave 0.1 where her Skill's row states 0.08, and her Eidolon 2 speed gave 0.33 where the Ultimate's row states 0.3. The
 * slot mapping was verified correct, so the question is whose row is being read. This test isolates it: a hand-built rule
 * on HER, fired by an ALLY's attack, with the heal scaled off her own Max HP.
 */
public class SkillRowOwnerTest {

    private static final int HYACINE = 1409;

    @Test
    public void theRowReadIsTheRuleHoldersOwnRow() {
        Character hyacine = CharacterFactory.create(HYACINE, 80);
        Character ally = CharacterFactory.create(1001, 80);
        Battle battle = new Battle(List.of(hyacine, ally),
                List.of(BattleFixture.monster()), BattleFixture.alwaysRoll(0.0));

        EffectSpec heal = new EffectSpec();
        TriggerSpecs.set(heal, "op", "HEAL");
        TriggerSpecs.set(heal, "scale", "owner_max_hp");
        TriggerSpecs.set(heal, "percentFromSkillParam", "SKILL:0");
        TriggerSpecs.set(heal, "target", "attacker");
        // No level convention in this hand-built table any more: the row is the data's `skill_levels`, applied at assembly,
        // so replacing the table cannot move it. (Before 2026-12-02 this fixture had to re-state the +9, which is exactly
        // the coupling the migration removed.)
        hyacine.setTriggerTable(new TriggerTable(HYACINE, List.of(
                TriggerSpecs.rule("ALLY_ATTACK", null, heal))));

        battle.startBattle();
        Assertions.assertEquals(10, hyacine.skillLevel(hyacine.getSkills().get(SkillType.SKILL)),
                "precondition: the data's `skill_levels.SKILL` puts the Skill on the Lv10 row");

        ally.takeDamage(ally.getMaxHp() * 0.5);
        double before = ally.getCurrentHp();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, ally, ally, 1, 0));
        double healed = ally.getCurrentHp() - before;

        double row10 = hyacine.getSkills().get(SkillType.SKILL).getData().getSkills().get(9).get(0);
        System.out.println("[owner-probe] row10#1=" + row10 + " row1#1="
                + hyacine.getSkills().get(SkillType.SKILL).getData().getSkills().get(0).get(0)
                + " maxHp=" + hyacine.getMaxHp() + " healed=" + healed
                + " implied share=" + (healed / (hyacine.getMaxHp() * 1.0)));
        Assertions.assertEquals(row10 * hyacine.getMaxHp(), healed, hyacine.getMaxHp() * 1e-6,
                "the heal is HER Skill row's #1 of HER Max HP");

        // …and the row cannot be LOST by replacing the table: the level is a property of the character (assembly), not of the
        // rules, so a hand-built table still reads the row the file quotes. Before 2026-12-02 this half showed the opposite -
        // a bare table fell back to row 1 - which is exactly the coupling the migration removed.
        Character bare = CharacterFactory.create(HYACINE, 80);
        bare.setTriggerTable(new TriggerTable(HYACINE, List.of(TriggerSpecs.rule("ALLY_ATTACK", null, healAgain()))));
        Assertions.assertEquals(10, bare.skillLevel(bare.getSkills().get(SkillType.SKILL)),
                "the data's `skill_levels.SKILL` survives a replaced table");
    }

    /** The same heal the first half builds, for the "replaced table" case. */
    private static EffectSpec healAgain() {
        EffectSpec heal = new EffectSpec();
        TriggerSpecs.set(heal, "op", "HEAL");
        TriggerSpecs.set(heal, "scale", "owner_max_hp");
        TriggerSpecs.set(heal, "percentFromSkillParam", "SKILL:0");
        TriggerSpecs.set(heal, "target", "attacker");
        return heal;
    }

}