package com.laosun.aluminium.test.content.characters.cyrene;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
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
 * 1415 昔涟, Eidolon 6 「记忆，化作涟漪片片♪」:
 * 「昔涟首次施放终结技时，使我方全体行动提前100%。德谬歌每次触发忆灵技【献予「真我」之诗】施放【花与箭的舞曲】时，
 * 根据本场战斗中已触发的次数获得以下效果：1次：德谬歌在场时，敌方全体目标的防御力降低20%；至少2次：使我方全体行动提前24%。」
 */
public class CyreneEidolonSixTest {
    private static final int LEVEL = 80;
    private static final int CYRENE = 1415;
    private static final int ALLY = 1001;
    private static final String ODE = "char:1415/ode_to_true_self";
    private static final String STORY = "char:1415/story";
    private static final String TRIGGERS = "char:1415/true_self_triggers";
    private static final int TRUE_SELF_ODE_SLOT = 26;

    @Test
    public void theFirstUltimateAdvancesTheWholeParty() {
        double atFive = allyRemainingAfterUltimate(5);
        double atSix = allyRemainingAfterUltimate(6);

        Assertions.assertTrue(atFive > 0, "precondition: at E5 the ally still has a wait to shorten");
        Assertions.assertEquals(0.0, atSix, 1e-6,
                "「昔涟首次施放终结技时，使我方全体行动提前100%」");
    }

    @Test
    public void theFirstTriggerLowersEnemyDefenceAndLaterTriggersAdvanceTheParty() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL, false, null, null, 6);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = Enemy.fromAttributes("target", 1_000_000, 100, 0, 100);
        Battle battle = BattleFixture.started(List.of(cyrene, ally), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();

        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Skill ode = demiurge.skillAt(TRUE_SELF_ODE_SLOT);
        Assertions.assertNotNull(ode, "precondition: the true-self ode is data slot 26");
        SkillExecutor.execute(battle, ode, demiurge, List.of(cyrene));
        battle.processRequests();
        Assertions.assertTrue(cyrene.getBuffManager().hasState(ODE), "precondition: the ode marked Cyrene");

        double defenceBefore = enemy.getAttribute(AttributeType.DEFENCE).get();
        Assertions.assertTrue(defenceBefore > 0, "precondition: the dummy has a defence to lower");
        double allyBeforeFirst = remainingOf(battle, ally);
        triggerStory(battle, demiurge);

        Assertions.assertEquals(1, cyrene.getResources().value(TRIGGERS),
                "the first true-self Minuet increments the trigger count to 1");
        Assertions.assertEquals(defenceBefore * 0.8, enemy.getAttribute(AttributeType.DEFENCE).get(),
                Math.max(1e-6, defenceBefore * 1e-9),
                "「1次：德谬歌在场时，敌方全体目标的防御力降低20%」");
        Assertions.assertEquals(allyBeforeFirst, remainingOf(battle, ally), 1e-9,
                "the first trigger alone does not advance the party");

        double allyBeforeSecond = remainingOf(battle, ally);
        Assertions.assertTrue(allyBeforeSecond > 0, "precondition: there is a wait to shorten");
        triggerStory(battle, demiurge);

        Assertions.assertEquals(2, cyrene.getResources().value(TRIGGERS),
                "the second true-self Minuet increments the trigger count to 2");
        Assertions.assertEquals(0.76 * allyBeforeSecond, remainingOf(battle, ally), 1e-6,
                "「至少2次：使我方全体行动提前24%」");
        Assertions.assertEquals(defenceBefore * 0.8, enemy.getAttribute(AttributeType.DEFENCE).get(),
                Math.max(1e-6, defenceBefore * 1e-9),
                "the defence reduction stays while Demiurge is still on the field");
    }

    private static double allyRemainingAfterUltimate(int eidolon) {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, ally),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertTrue(battle.castImmediate(cyrene.getSkills().get(SkillType.ULTRA), cyrene,
                        List.of(battle.enemies().getFirst())),
                "precondition: the Ultimate lands at E" + eidolon);
        battle.processRequests();
        return remainingOf(battle, ally);
    }

    private static void triggerStory(Battle battle, Summon demiurge) {
        demiurge.getResources().gain(STORY, 3);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.RESOURCE_CHANGED, demiurge, demiurge, 0, 0));
        battle.processRequests();
    }

    private static double remainingOf(Battle battle, Character who) {
        return battle.queue().snapshot().stream()
                .filter(signal -> signal.getCanHit() == who)
                .findFirst()
                .map(battle.queue()::getTimeRemaining)
                .orElseThrow(() -> new AssertionError("not on the action bar"));
    }
}
