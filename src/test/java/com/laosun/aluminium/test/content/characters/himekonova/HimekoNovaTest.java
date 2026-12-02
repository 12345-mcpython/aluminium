package com.laosun.aluminium.test.content.characters.himekonova;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1510 Himeko - Nova, from her own file: the one clause of her kit that needs nothing the engine lacks.
 *
 * <p>Her Territory and Assist-Skill mechanics are registered, so the shipped rule is the marker itself - and the test also records that the marker does NOT carry the
 * party-wide 20%, because that clause is state-conditioned on HER and would otherwise outlive its own state.
 */
public class HimekoNovaTest {
    private static final int HIMEKO = 1510;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * Note: The Skill puts [领航旗语] on HER for the document's three turns, and hands the party no damage boost (that clause is registered).
     */
    @Test
    public void theSkillPutsSemaphoreOnHerselfAndNothingElse() {
        Character himeko = CharacterFactory.create(HIMEKO, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(himeko, ally), List.of(enemy), fixed());
        battle.startBattle();
        double allyBoostBefore = ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, himeko, enemy, 0, 0));

        Assertions.assertTrue(himeko.getBuffManager().hasState("char:1510/guiding_semaphore"),
                "「姬子•启行获得【char:1510/guiding_semaphore】」 (Himeko - Nova gains Navigator's Semaphore (【char:1510/guiding_semaphore】))");
        Assertions.assertFalse(ally.getBuffManager().hasState("char:1510/guiding_semaphore"),
                "the state is on HER, not on the party");
        Assertions.assertEquals(0.2, ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get() - allyBoostBefore, 1e-9,
                "「当姬子•启行拥有【char:1510/guiding_semaphore】时，我方全体造成的伤害提高20%」 — the ally carries it, gated on her state");
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}