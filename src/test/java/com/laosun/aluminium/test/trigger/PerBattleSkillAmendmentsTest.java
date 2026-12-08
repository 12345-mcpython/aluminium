package com.laosun.aluminium.test.trigger;


import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Every per-battle skill raise is cleared when a battle starts - not only the level ones.
 *
 * <p><b>What was wrong.</b> {@code SkillBonuses} keeps four per-battle maps and says so in its own class
 * javadoc ("level by slot, level by memosprite data slot, and extra hit segments"), and its
 * {@code MultiplierAmendment} record says the multiplier is "per-battle bookkeeping about skill slots, exactly
 * like the level raises above". But {@code clearLevels()} - the only thing {@code onBattleStart} calls on it -
 * cleared the two level maps and left the hit-segment and multiplier maps behind. So a combatant put into a
 * second battle inherited the first one's extra segments and its raised row share.
 *
 * <p><b>Why a second battle is a real case and not a hypothetical.</b> {@code CanHit.onBattleStart} exists for
 * exactly this ("a second battle must not inherit the first one's cooldowns"), and
 * {@code SkillLevelTest.theRaiseDoesNotSurviveIntoTheNextBattle} already pins the level half by reusing one
 * object across two {@code startBattle()} calls. This class pins the other two halves the same way, plus a
 * case that keeps the two working halves honest.
 *
 * <p>Each case empties the combatant's own trigger table first: a BATTLE_START rule of its own could re-file
 * what the reset is supposed to have cleared, and then the assertion would pass for the wrong reason.
 */
public class PerBattleSkillAmendmentsTest {

    private static final int HIMEKO = 1003;
    private static final int LEVEL = 80;
    private static final int DATA_SLOT = 1;
    private static final int HITS = 2;
    private static final double PERCENT = 0.5;
    private static final int LEVEL_RAISE = 9;
    private static final int MEMOSPRITE_RAISE = 3;

    /**
     * 「弹射次数增加 N」 is a fact about this battle, so a second battle starts without it.
     */
    @Test
    public void theExtraHitSegmentsDoNotSurviveIntoTheNextBattle() {
        Character hero = bare(HIMEKO);
        hero.raiseSkillHits(DATA_SLOT, HITS, null, null);
        Assertions.assertEquals(HITS, hero.skillHitBonus(DATA_SLOT, 1),
                "precondition: the first battle filed the extra segments");

        start(hero);

        Assertions.assertEquals(0, hero.skillHitBonus(DATA_SLOT, 1),
                "a second battle must not inherit the first one's extra hit segments");
    }

    /**
     * 「伤害倍率提高 N%」 is the same kind of fact, and was leaking the same way.
     */
    @Test
    public void theRowMultiplierDoesNotSurviveIntoTheNextBattle() {
        Character hero = bare(HIMEKO);
        Skill ultra = hero.getSkills().get(SkillType.ULTRA);
        Assertions.assertNotNull(ultra, "precondition: the character has an ultimate to price");
        hero.amendSkillMultiplier(SkillType.ULTRA, PERCENT, null, null);
        Assertions.assertEquals(1.0 + PERCENT, hero.skillMultiplier(ultra, 1), 1e-9,
                "precondition: the first battle filed the multiplier");

        start(hero);

        Assertions.assertEquals(1.0, hero.skillMultiplier(ultra, 1), 1e-9,
                "a second battle must not inherit the first one's row multiplier");
    }

    /**
     * The two halves that were already right stay right: a fix that over-clears or that stops clearing them
     * must go red here.
     */
    @Test
    public void theLevelRaisesAreStillCleared() {
        Character hero = bare(HIMEKO);
        hero.raiseSkillLevel(SkillType.ULTRA, LEVEL_RAISE);
        hero.raiseMemospriteSkillLevel(DATA_SLOT, MEMOSPRITE_RAISE);
        Assertions.assertAll("precondition: both level raises are filed",
                () -> Assertions.assertEquals(LEVEL_RAISE, hero.skillLevelBonus(SkillType.ULTRA),
                        "the slot's own raise"),
                () -> Assertions.assertEquals(MEMOSPRITE_RAISE, hero.memospriteSkillLevelBonus(DATA_SLOT),
                        "the memosprite data slot's raise"));

        start(hero);

        Assertions.assertAll("a second battle starts with no level raises",
                () -> Assertions.assertEquals(0, hero.skillLevelBonus(SkillType.ULTRA),
                        "the slot's own raise is cleared"),
                () -> Assertions.assertEquals(0, hero.memospriteSkillLevelBonus(DATA_SLOT),
                        "the memosprite data slot's raise is cleared"));
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /**
     * A combatant with no rules of its own, so nothing re-files what the reset clears.
     */
    private static Character bare(int cid) {
        Character hero = CharacterFactory.create(cid, LEVEL);
        hero.setTriggerTable(new TriggerTable(cid, List.of()));
        return hero;
    }

    /**
     * The real opening path: {@code startBattle()} is what calls {@code onBattleStart} for every combatant.
     */
    private static void start(Character hero) {
        new Battle(List.of(hero), List.of(BattleFixture.monster()), BattleFixture.seeded()).startBattle();
    }
}
