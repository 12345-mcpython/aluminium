package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1507 千冶•刃's Eidolons 2 and 4 on the damage-boost side: 「我方目标造成的追加攻击伤害提高 75%」 (E2, whole battle) and
 * 「【万淬心】使我方目标造成的伤害额外提高 50%」 (E4, on top of the trace's own 50% while the zone is up).
 */
public class MortenaxEidolonFourTest {
    private static final int MORTENAX = 1507;
    private static final int ALLY = 1210;
    private static final int LEVEL = 80;

    @Test
    public void theSecondEidolonLiftsTheSidesFollowUpDamage() {
        Assertions.assertEquals(0.75, followUpAt(2), 1e-6, "「我方目标造成的追加攻击伤害提高 75%」");
        Assertions.assertEquals(0, followUpAt(1), 1e-6, "control: not before the second Eidolon");
    }

    @Test
    public void theFourthEidolonAddsAnotherFiftyOnTopOfTheTrace() {
        Battle zone = scene(4, true);
        Battle plain = scene(4, false);
        Character mortenaxWithZone = zone.characters().getFirst();
        Character allyWithZone = zone.characters().get(1);
        Character allyWithoutZone = plain.characters().get(1);
        double base = allyWithoutZone.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        Assertions.assertEquals(base + 1.0, mortenaxWithZone.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "「【万淬心】…额外提高 50%」 - the trace's own 0.5 plus 0.5 on him");
        Assertions.assertEquals(base + 1.0, allyWithZone.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "and on every ally");
    }

    /**
     * E2's OTHER half: 「我方角色施放终结技造成伤害时，被视为发动了追加攻击」 - the side's ultimate is reclassified, so it
     * collects the +75% the same Eidolon grants.
     *
     * <p>The reading is taken on an ALLY's ultimate, not on hers: the sentence is about 「我方角色」, and using another
     * character keeps her own kit (the zone, the trace's conditional boosts) out of the measurement. The ally's own
     * additive boosts are removed so the increased share is exactly the E2 rule's 75%.
     */
    @Test
    public void theSecondEidolonMakesTheSidesUltimateCollectTheFollowUpBoost() {
        double atOne = allyUltimateDamage(1);
        double atTwo = allyUltimateDamage(2);
        Assertions.assertEquals(atOne * 1.75, atTwo, atTwo * 1e-6,
                "「我方角色施放终结技造成伤害时，被视为发动了追加攻击」 - the ally's ultimate now collects the +75%");
    }

    /** The side's ultimate settled on a dummy, with 1507 at that rank and the ally's additive boosts removed. */
    private static double allyUltimateDamage(int eidolon) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy dummy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(mortenax, ally), List.of(dummy), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        // Why AFTER the start: the E2 rule's own +75% lands at battle start and must stay; these are the OTHER shares
        // of the same additive bucket, and removing them makes the two ranks comparable.
        ally.setAttribute(AttributeType.CRIT_CHANCE, new DoubleValue(0));
        ally.setAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST, new DoubleValue(0));
        ally.setAttribute(AttributeType.ULTIMATE_DAMAGE_BOOST, new DoubleValue(0));
        ally.setAttribute(AttributeType.FIRE_DAMAGE_BOOST, new DoubleValue(0));
        Skill ultimate = ally.getSkills().get(SkillType.ULTRA);
        Assertions.assertNotNull(ultimate, "precondition: the ally carries an Ultimate");
        double before = dummy.getCurrentHp();
        battle.castImmediate(ultimate, ally, List.of(dummy));
        battle.processRequests();
        return before - dummy.getCurrentHp();
    }

    /** The side's follow-up boost with the character built at that rank. */
    private static double followUpAt(int eidolon) {
        Battle battle = scene(eidolon, false);
        return battle.characters().get(1).getAttribute(AttributeType.FOLLOW_UP_DAMAGE_BOOST).get();
    }

    /** Her and one ally, with the zone optionally already open, at the asked rank. */
    private static Battle scene(int eidolon, boolean withZone) {
        Character mortenax = CharacterFactory.create(MORTENAX, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(mortenax, ally), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.startBattle();
        battle.processRequests();
        if (withZone) {
            battle.castImmediate(mortenax.getSkills().get(SkillType.ULTRA), mortenax, List.of(enemy));
            battle.processRequests();
        }
        return battle;
    }
}
