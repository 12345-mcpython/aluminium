package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1513's trace, first sentence: 「战斗开始时若队伍中只存在砂金•戏浪1名「欢愉」命途角色，砂金•戏浪施放欢愉技造成伤害时，
 * 被视为发动了追加攻击。」.
 *
 * <p>The skill row settles as {@code DamageType.ELATION} (its base, laugh/degree/amp fold and unboostable zone all
 * depend on that type), so "counts as a follow-up attack" is a classification beside the type, observed here as the
 * {@code FOLLOW_UP} event every other follower in the engine subscribes to. A neutral observer (1003 Himeko, another
 * Path) counts the event; the two arms differ only in whether a second Elation character (1501) is on the field.
 */
public class ElationCountsAsFollowUpTest {
    private static final int AVENTURINE = 1513;
    private static final int OTHER_ELATION = 1501;
    private static final int OBSERVER = 1003;
    private static final int LEVEL = 80;
    private static final String COUNT = "FOLLOW_UP计数";

    @Test
    public void soloElationMakesHerElationSkillHitsFollowUps() {
        Result solo = run(null);
        Assertions.assertTrue(solo.marker(), "solo (allies_with_path:欢愉 == 1): the trace applies its marker");
        Assertions.assertEquals(11, solo.followUps(),
                "one enemy: the row's 1 area hit + 10 random hits each announce FOLLOW_UP");

        Result withAnother = run(OTHER_ELATION);
        Assertions.assertFalse(withAnother.marker(),
                "a second Elation character (1501) makes allies_with_path:欢愉 == 2: no marker");
        Assertions.assertEquals(0, withAnother.followUps(),
                "without the marker the same skill settles as before and announces no FOLLOW_UP");
    }

    private record Result(boolean marker, int followUps) {
    }

    private static Result run(Integer secondElation) {
        Character wolf = CharacterFactory.create(AVENTURINE, LEVEL);
        Character observer = CharacterFactory.create(OBSERVER, LEVEL);
        observer.setTriggerTable(new TriggerTable(OBSERVER, List.of(countFollowUps())));
        List<Character> party = new ArrayList<>(List.of(wolf, observer));
        if (secondElation != null) {
            Character other = CharacterFactory.create(secondElation, LEVEL);
            other.setTriggerTable(TriggerTable.EMPTY);
            party.add(other);
        }
        Enemy enemy = BattleFixture.monster();
        enemy.setAttribute(AttributeType.HEALTH, new DoubleValue(50_000_000));
        enemy.heal(50_000_000);
        Battle battle = BattleFixture.battle(party, List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        battle.processRequests();
        boolean marker = wolf.getBuffManager().hasState(Battle.ELATION_COUNTS_AS_FOLLOW_UP_STATE);

        battle.castImmediate(wolf.getSkills().get(SkillType.ELATION_SKILL), wolf, List.of(enemy));
        battle.processRequests();
        return new Result(marker, observer.getBuffManager().stacksOf(COUNT));
    }

    private static TriggerSpec countFollowUps() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "ADD_STACK");
        TriggerSpecs.set(effect, "buff", COUNT);
        TriggerSpecs.set(effect, "maxStacks", 99);
        TriggerSpecs.set(effect, "permanent", true);
        TriggerSpecs.set(effect, "target", "self");
        return TriggerSpecs.rule("FOLLOW_UP", List.of(), effect);
    }
}
