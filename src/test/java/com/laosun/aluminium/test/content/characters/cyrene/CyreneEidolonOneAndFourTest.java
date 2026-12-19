package com.laosun.aluminium.test.content.characters.cyrene;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1415 昔涟's Eidolons 1 and 4, both about the bounces of the true-self Ode to Ego.
 *
 * <p>E1: 「德谬歌触发忆灵技【献予「真我」之诗】施放【花与箭的舞曲】时获得6点【追忆】并使本次攻击的弹射次数
 * 额外增加12次。」 E4: 「德谬歌每施放1次【花与箭的舞曲】后，本场战斗中触发忆灵技【献予「真我」之诗】的弹射伤害
 * 倍率提高6%，最多可叠加24层。」
 */
public class CyreneEidolonOneAndFourTest {
    private static final int CYRENE = 1415;
    private static final int LEVEL = 80;
    private static final String ODE = "char:1415/ode_to_true_self";
    private static final String STORY = "char:1415/story";
    private static final String RECOLLECTION = "char:1415/remembrance";
    private static final String BOUNCES = "char:1415/memosprite_extra_hit";
    private static final String STACKS = "char:1415/ego_bounce_stacks";
    private static final String DAMAGE_COUNTER = "test:e1_damage_instances";
    private static final int ODE_SLOT = 26;
    private static final int MINUET_SLOT = 1;

    @Test
    public void theFirstEidolonAddsTwelveBouncesAndSixRecollection() {
        StoryRun zero = storyMinuet(0);
        StoryRun one = storyMinuet(1);

        Assertions.assertTrue(zero.hits > 0, "precondition: the triggered Minuet settles damage");
        Assertions.assertEquals(zero.hits + 12, one.hits,
                "「使本次攻击的弹射次数额外增加12次」: 12 more damage instances");
        Assertions.assertEquals(0, zero.recollectionDelta, "E0 pays no Recollection for the trigger");
        Assertions.assertEquals(6, one.recollectionDelta, "「获得6点【追忆】」");
        Assertions.assertEquals(zero.bouncesBefore, zero.bouncesAfter,
                "E0 leaves the persistent teammate counter untouched");
        Assertions.assertEquals(one.bouncesBefore, one.bouncesAfter,
                "E1's +12 bounces are temporary: the counter is back after the attack");
    }

    @Test
    public void theFourthEidolonStacksAfterEveryMinuetCast() {
        Assertions.assertEquals(0, stacksAfterMinuetCasts(3, 0, 1), "E3 does not carry the E4 counter");
        Assertions.assertEquals(1, stacksAfterMinuetCasts(4, 0, 1), "the first Minuet leaves 1 stack");
        Assertions.assertEquals(2, stacksAfterMinuetCasts(4, 0, 2), "the second leaves 2 stacks");
        Assertions.assertEquals(24, stacksAfterMinuetCasts(4, 24, 1), "the resource caps at 24");
    }

    @Test
    public void theFourthEidolonScalesTheBounceMultiplier() {
        MinuetRun baseRun = minuetRun(4, 0, 0);
        MinuetRun oneBounceRun = minuetRun(4, 1, 0);
        MinuetRun oneStackRun = minuetRun(4, 1, 1);
        double base = baseRun.damage;
        double oneBounce = oneBounceRun.damage;
        double oneStack = oneStackRun.damage;
        double bounce = oneBounce - base;

        System.out.println("[cyrene E4] base " + base + " ; one bounce " + bounce
                + " ; one stack adds " + (oneStack - oneBounce));
        Assertions.assertTrue(bounce > 0, "precondition: one extra hit adds damage");
        Assertions.assertEquals(1.2 * base * (oneBounceRun.demiurgeMaxHp / baseRun.cyreneMaxHp), bounce,
                Math.max(1e-6, base * 1e-6),
                "the bounce uses the cast row's share (60% at COMMON Lv6), not the old 0.3% literal; its damage is "
                        + "Cyrene's, so her 20% party boost applies, while the late-summoned memosprite's Minuet hit "
                        + "does not carry that battle-start buff. Its base reads its own Max HP, while the Minuet row "
                        + "reads the summoner's Max HP (Summon.damageBase), so the two Max HP values enter the ratio");
        Assertions.assertEquals(0.06 * bounce, oneStack - oneBounce, Math.max(1e-6, bounce * 1e-6),
                "「弹射伤害倍率提高6%」 at one stack");
    }

    // ==================================================================

    /** E0 or E1, a story-triggered Minuet, with a DAMAGE_SETTLED counter attached to Cyrene. */
    private static StoryRun storyMinuet(int eidolon) {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL, false, null, null, eidolon);
        Enemy enemy = bigTarget();
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Skill ode = demiurge.skillAt(ODE_SLOT);
        Assertions.assertNotNull(ode, "precondition: the true-self ode is data slot 26");
        SkillExecutor.execute(battle, ode, demiurge, List.of(cyrene));
        battle.processRequests();
        Assertions.assertTrue(cyrene.getBuffManager().hasState(ODE), "precondition: the true-self ode is active");

        countDamageSettlements(cyrene);
        int recollectionBefore = cyrene.getResources().value(RECOLLECTION);
        int bouncesBefore = demiurge.getResources().value(BOUNCES);
        demiurge.getResources().gain(STORY, 3);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.RESOURCE_CHANGED, demiurge, demiurge, 0, 0));
        battle.processRequests();
        return new StoryRun(cyrene.getBuffManager().stacksOf(DAMAGE_COUNTER),
                cyrene.getResources().value(RECOLLECTION) - recollectionBefore,
                bouncesBefore, demiurge.getResources().value(BOUNCES));
    }

    /** One test rule: every settled damage instance stacks a private, harmless counter on Cyrene. */
    private static void countDamageSettlements(Character cyrene) {
        EffectSpec count = new EffectSpec();
        TriggerSpecs.set(count, "op", "ADD_STACK");
        TriggerSpecs.set(count, "buff", DAMAGE_COUNTER);
        TriggerSpecs.set(count, "amount", 1.0);
        TriggerSpecs.set(count, "maxStacks", 1000);
        TriggerSpecs.set(count, "permanent", true);
        TriggerSpecs.set(count, "target", "self");
        TriggerTable extra = new TriggerTable(CYRENE, List.of(TriggerSpecs.rule("DAMAGE_SETTLED",
                List.of(), count)));
        cyrene.setTriggerTable(cyrene.getTriggerTable().plus(extra));
    }

    /** The stack resource after a number of manual Minuet casts, at the given Eidolon rank. */
    private static int stacksAfterMinuetCasts(int eidolon, int startingStacks, int casts) {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL, false, null, null, eidolon);
        Enemy enemy = bigTarget();
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(enemy), BattleFixture.alwaysRoll(0.99));
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        if (startingStacks > 0) {
            cyrene.getResources().gain(STACKS, startingStacks);
        }
        Skill dance = demiurge.skillAt(MINUET_SLOT);
        Assertions.assertNotNull(dance, "precondition: Minuet is data slot 1");
        for (int i = 0; i < casts; i++) {
            SkillExecutor.execute(battle, dance, demiurge, List.of(enemy));
            battle.processRequests();
        }
        return cyrene.getResources().value(STACKS);
    }

    /** The damage and both live Max HP values of one manual Minuet cast with chosen bounces and E4 stacks. */
    private static MinuetRun minuetRun(int eidolon, int extraHits, int stacks) {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL, false, null, null, eidolon);
        Enemy enemy = bigTarget();
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(enemy), BattleFixture.alwaysRoll(0.99));
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        if (extraHits > 0) {
            demiurge.getResources().gain(BOUNCES, extraHits);
        }
        if (stacks > 0) {
            cyrene.getResources().gain(STACKS, stacks);
        }
        Skill dance = demiurge.skillAt(MINUET_SLOT);
        Assertions.assertNotNull(dance, "precondition: Minuet is data slot 1");
        double cyreneMaxHp = cyrene.getMaxHp();
        double demiurgeMaxHp = demiurge.getMaxHp();
        double before = enemy.getCurrentHp();
        SkillExecutor.execute(battle, dance, demiurge, List.of(enemy));
        battle.processRequests();
        return new MinuetRun(before - enemy.getCurrentHp(), cyreneMaxHp, demiurgeMaxHp);
    }

    private static Enemy bigTarget() {
        return Enemy.fromAttributes("target", 100_000_000, 0, 0, 100);
    }

    private record StoryRun(int hits, int recollectionDelta, int bouncesBefore, int bouncesAfter) {
    }

    private record MinuetRun(double damage, double cyreneMaxHp, double demiurgeMaxHp) {
    }
}
