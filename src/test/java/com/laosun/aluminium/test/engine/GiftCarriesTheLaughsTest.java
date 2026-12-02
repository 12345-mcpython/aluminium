package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The gift carries the [笑点] count, and 1505 takes half of it -- objective ①-a's whole chain.
 *
 * <p>Content only: 1513's skill grants 4 [笑点], an [阿哈时刻] ends, her reward applies the gift with FOUR instances, and ending
 * it pays 1505 half of four. The cap is spelled `max_stacks`, which is the trap this reading was written around: the Java name
 * is accepted by the key guard and then dropped by Gson, leaving one instance.
 */
public class GiftCarriesTheLaughsTest {
    private static final int SPARKLE = 1513;
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final String LAUGHS = "elation:punchline";
    private static final String GIFT = "elation:certified_banger";
    private static final String MOMENT = "elation:aha_instant";

    /**
     * Four laughs become four instances, and half of them become hers.
     */
    @Test
    public void theGiftCarriesTheLaughsAndSheTakesHalf() {
        Character sparkle = CharacterFactory.create(SPARKLE, LEVEL, false, null, null, 0);
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, 0);
        Enemy victim = BattleFixture.monster();
        Battle battle = new Battle(List.of(sparkle, evanescia), List.of(victim), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();

        battle.castImmediate(sparkle.getSkills().get(SkillType.SKILL), sparkle, List.of(victim));
        battle.processRequests();
        int laughs = battle.partyResourceValue(LAUGHS);
        System.out.println("[gift-laughs] laughs=" + laughs);
        Assertions.assertEquals(4, laughs, "precondition: the skill grants four");

        sparkle.getBuffManager().addBuff(new StateBuff(MOMENT, 1));
        advance(battle);
        int instances = sparkle.getBuffManager().stacksOf(GIFT);
        System.out.println("[gift-laughs] gift instances=" + instances);
        Assertions.assertEquals(4, instances, "the state carries one instance per laugh");
        // "阿哈行动后会消耗全部笑点" (glossary 10000026): the count was read FIRST, then the counter was emptied --
        // asserting both in one scene is what makes the ordering part of the reading rather than of the prose.
        Assertions.assertEquals(0, battle.partyResourceValue(LAUGHS),
                "and all the laughs are spent at the same moment, after the gift has taken its count");

        int before = evanescia.getResources().value(GIFT);
        sparkle.getBuffManager().removeState(GIFT);
        battle.processRequests();
        int after = evanescia.getResources().value(GIFT);
        System.out.println("[gift-laughs] hers " + before + " -> " + after);
        Assertions.assertEquals(before + 2, after, "half of four becomes hers");
    }

    private static void advance(Battle battle) {
        Signal signal = battle.queue().snapshot().stream()
                .filter(candidate -> candidate.getCanHit() == battle.allies().getFirst()).findFirst()
                .orElseThrow(() -> new AssertionError("precondition: a unit is in the queue"));
        battle.setCurrentMove(signal);
        battle.beforeMove();
        battle.afterMove();
        battle.processRequests();
    }
}
