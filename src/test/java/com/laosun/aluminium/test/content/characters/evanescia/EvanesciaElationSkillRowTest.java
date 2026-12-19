package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.data.SkillEffects;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.SkillEffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.skill.DefaultSkill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1505 绯英's Elation skill row (slot 20, 150520): 「对敌方全体造成 #2% 的物理属性欢愉伤害<b>并额外获得 #1 点【好活当赏】</b>」.
 *
 * <p><b>Why a curated row.</b> The row is {@code [5, 1.1]} - the point count first, the share second - while the engine's
 * {@code ElationDamage} branch reads the layout of 8009/8010's rows ({@code [hits, per-hit share, final share]}). Read
 * automatically, the cast settles <b>five random single-target hits</b> instead of one area hit: a plausible wrong number.
 * The curated entry names the one part, so the row is read as the sentence is written.
 *
 * <p><b>What is pinned.</b> The row's shape (one {@code AoEAttack} part reading index 1), the instance count it settles
 * (one per living enemy, which the old reading cannot fake), the five points her own cast pays, and the negative half:
 * an ordinary Skill cast pays only what the talent's energy sync already owes it - a rule without the Elation
 * category gate would show five more.
 */
public class EvanesciaElationSkillRowTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final int SLOT = 20;
    private static final String GIFT = "elation:certified_banger";

    /**
     * The shipped row, read off the curated table: ONE area part, priced by the SECOND column.
     */
    @Test
    public void theRowStatesOneAreaPartReadingTheSecondColumn() {
        SkillEffectSpec spec = SkillEffects.forSkill(new DefaultSkill(EVANESCIA, SLOT, LEVEL));
        Assertions.assertNotNull(spec, "skill_effects.json must describe 1505's slot 20");
        List<SkillEffectSpec.DamagePart> parts = spec.getDamageParts();
        Assertions.assertNotNull(parts,
                "without a curated row the ElationDamage branch reads #1 as a HIT COUNT (5 x 110%)");
        Assertions.assertEquals(1, parts.size(), "the sentence states one area hit, and nothing else");
        SkillEffectSpec.DamagePart part = parts.getFirst();
        Assertions.assertEquals("AoEAttack", part.getShape(), "「对敌方全体」");
        Assertions.assertEquals(1, part.getIndex(),
                "the share is #2 (index 1) - #1 is the point count the rule reads");
    }

    /**
     * One instance per living enemy - the count the old reading cannot produce (it dealt five single-target hits,
     * drawn at random, however many enemies stood there).
     */
    @Test
    public void theCastSettlesOneInstancePerEnemy() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy first = BattleFixture.dummy();
        Enemy second = BattleFixture.dummy();
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(evanescia)),
                new ArrayList<>(List.of(first, second)), BattleFixture.alwaysRoll(0.0));
        evanescia.setTriggerTable(new TriggerTable(EVANESCIA, List.of(countingRule())));
        battle.processRequests();

        battle.castImmediate(evanescia.getSkills().get(SkillType.ELATION_SKILL), evanescia, List.of(first));
        battle.processRequests();

        int instances = evanescia.getBuffManager().stacksOf("计数");
        System.out.println("[1505-elation] two enemies, one cast: " + instances + " instance(s)");
        Assertions.assertEquals(2, instances, "「对敌方全体」: one instance per living enemy");
    }

    /**
     * 「并额外获得 5 点【好活当赏】」 - her own Elation cast pays it, on HER.
     */
    @Test
    public void herOwnElationCastPaysFiveBangers() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        int giftsBefore = evanescia.getResources().value(GIFT);

        battle.castImmediate(evanescia.getSkills().get(SkillType.ELATION_SKILL), evanescia, List.of(enemy));
        battle.processRequests();

        int giftsAfter = evanescia.getResources().value(GIFT);
        System.out.println("[1505-elation] gifts " + giftsBefore + " -> " + giftsAfter);
        Assertions.assertEquals(giftsBefore + 5, giftsAfter,
                "「额外获得 #1 点【好活当赏】」 - the row's own #1, paid by the cast");
    }

    /**
     * The negative half: an ordinary Skill cast is not an Elation cast, so the five points are not paid.
     *
     * <p>⚠ The control is not "nothing changes": a Skill cast grants energy, and the talent's
     * 「获得能量时同步获得等值【好活当赏】」 answers it - measured at 30 here. What the assertion rules out is the
     * FIVE on top: a rule without its {@code from_category ElationDamage} gate would read 35.
     */
    @Test
    public void anOrdinarySkillCastPaysOnlyTheEnergySync() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        int giftsBefore = evanescia.getResources().value(GIFT);

        battle.castImmediate(evanescia.getSkills().get(SkillType.SKILL), evanescia, List.of(enemy));
        battle.processRequests();

        int giftsAfter = evanescia.getResources().value(GIFT);
        System.out.println("[1505-elation] a Skill cast: gifts " + giftsBefore + " -> " + giftsAfter);
        Assertions.assertEquals(giftsBefore + 30, giftsAfter,
                "the Skill's energy sync only - a cast that is not Elation pays none of the row's five points");
    }

    /** Counts the damage instances a cast settles, through a scratch rule on DEALING_DAMAGE. */
    private static TriggerSpec countingRule() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "ADD_STACK");
        TriggerSpecs.set(effect, "buff", "计数");
        TriggerSpecs.set(effect, "maxStacks", 99);
        TriggerSpecs.set(effect, "permanent", true);
        TriggerSpecs.set(effect, "target", "self");
        return TriggerSpecs.rule("DEALING_DAMAGE", List.of(), effect);
    }
}
