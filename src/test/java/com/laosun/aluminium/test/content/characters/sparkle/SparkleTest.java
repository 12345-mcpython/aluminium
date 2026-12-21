package com.laosun.aluminium.test.content.characters.sparkle;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1306 Sparkle (花火), current enhanced kit. The clauses are pinned on observable consequences: stat totals, damage
 * ratios, energy, skill points, and state lifetime. Old pre-enhancement clauses are superseded by the opt-in current
 * skill rows (enhanced_skills.json).
 */
public class SparkleTest {
    private static final int SPARKLE = 1306;
    private static final int ALLY = 1210;
    private static final int LEVEL = 80;
    private static final double EPS = 1e-6;
    private static final String DREAMDIVER = "char:1306/dreamdiver";
    private static final String ILLUSION = "char:1306/illusion";
    private static final String RIDDLE = "char:1306/riddle";
    private static final String OVERFLOW = "char:1306/sp_overflow";
    private static final String SPENT = "char:1306/spent_this_turn";

    @Test
    public void theSkillGivesHerCritDamageShareAndPenetrationToItsTarget() {
        Character other = CharacterFactory.create(ALLY, LEVEL);
        Fixture f = new Fixture(0, CharacterFactory.create(ALLY, LEVEL), other);
        double before = f.ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        double otherBefore = other.getAttribute(AttributeType.CRIT_ATTACK).get();
        double sparkleCrit = f.sparkle.getAttribute(AttributeType.CRIT_ATTACK).get();

        f.castSkillOn(f.ally);

        Assertions.assertEquals(sparkleCrit * 0.24 + 0.45,
                f.ally.getAttribute(AttributeType.CRIT_ATTACK).get() - before, EPS,
                "24% of Sparkle's CRIT DMG plus 45%, read from the enhanced Skill row");
        Assertions.assertEquals(0.10, f.ally.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), EPS,
                "Nocturne: holding the Skill's CRIT DMG boost raises all-type RES PEN by 10%");
        Assertions.assertEquals(otherBefore, other.getAttribute(AttributeType.CRIT_ATTACK).get(), EPS,
                "a teammate outside the Skill receives nothing");
        Assertions.assertEquals(0.0, other.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), EPS,
                "and does not receive Nocturne's RES PEN because it holds no Skill boost");
    }

    @Test
    public void theSkillCritBuffLastsTwoTargetTurnsAndExpiresBeforeTheNextTurnStarts() {
        Fixture f = new Fixture(0);
        f.castSkillOn(f.ally);
        double baseCrit = f.ally.getAttribute(AttributeType.CRIT_ATTACK).get()
                - (f.sparkle.getAttribute(AttributeType.CRIT_ATTACK).get() * 0.24 + 0.45);

        Assertions.assertTrue(f.ally.getBuffManager().hasState(DREAMDIVER));
        passTurn(f.battle, f.ally);
        Assertions.assertTrue(f.ally.getBuffManager().hasState(DREAMDIVER),
                "Artificial Flower: the boost is still there through the first target turn");
        passTurn(f.battle, f.ally);

        Assertions.assertFalse(f.ally.getBuffManager().hasState(DREAMDIVER),
                "after two target turns the effect ends at the next turn boundary");
        Assertions.assertEquals(baseCrit, f.ally.getAttribute(AttributeType.CRIT_ATTACK).get(), EPS,
                "the CRIT DMG contribution leaves together with the named effect");
        Assertions.assertEquals(0.0, f.ally.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), EPS);
    }

    @Test
    public void theSkillAdvancesOnlyWhenCastOnSomeoneElse() {
        Fixture self = new Fixture(0);
        double selfBefore = self.actionValue(self.sparkle);
        self.castSkillOn(self.sparkle);
        Assertions.assertEquals(selfBefore, self.actionValue(self.sparkle), EPS,
                "Sparkle cannot advance herself with Dreamdiver");
        Assertions.assertTrue(self.sparkle.getBuffManager().hasState(DREAMDIVER),
                "but she still receives the CRIT DMG boost");

        Fixture ally = new Fixture(0);
        double allyBefore = ally.actionValue(ally.ally);
        ally.castSkillOn(ally.ally);
        Assertions.assertTrue(ally.actionValue(ally.ally) < allyBefore,
                "the 50% advance lands when the target is a teammate");
    }

    @Test
    public void everySpentPointStacksOneFigmentUpToThreeAndExpiresWithItsTwoTurnClock() {
        Fixture f = new Fixture(0);
        double baseline = hit(f.battle, f.sparkle, f.enemy);
        f.spend(f.ally, 2);
        Assertions.assertEquals(2, f.sparkle.getBuffManager().stacksOf(ILLUSION),
                "two points spent at once give two stacks");
        Assertions.assertEquals(0.0, f.ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), EPS,
                "the enhanced talent is an enemy vulnerability, not an ally damage boost");
        double two = hit(f.battle, f.sparkle, f.enemy);
        hush("two stacks", baseline, two);
        Assertions.assertEquals(1.08, two / baseline, EPS, "two Figment stacks raise damage taken by 8%");

        f.spend(f.ally, 5);
        Assertions.assertEquals(3, f.sparkle.getBuffManager().stacksOf(ILLUSION),
                "Figment is capped at three stacks");
        double three = hit(f.battle, f.sparkle, f.enemy);
        hush("three stacks", baseline, three);
        Assertions.assertEquals(1.12, three / baseline, EPS, "three stacks raise damage taken by 12%");

        passTurn(f.battle, f.sparkle);
        Assertions.assertEquals(3, f.sparkle.getBuffManager().stacksOf(ILLUSION));
        passTurn(f.battle, f.sparkle);
        Assertions.assertEquals(0, f.sparkle.getBuffManager().stacksOf(ILLUSION),
                "Figment lasts two of Sparkle's turns");
        Assertions.assertEquals(baseline, hit(f.battle, f.sparkle, f.enemy), EPS,
                "the live vulnerability drops to zero when Figment expires");
    }

    @Test
    public void theUltimateRestoresSixSkillPointsAndGivesEveryoneCipher() {
        Fixture f = new Fixture(0);
        f.battle.spendSkillPoint();
        int before = f.battle.getSkillPoints();

        f.castUltimate();

        Assertions.assertEquals(Math.min(before + 6, f.battle.getSkillPointMax()), f.battle.getSkillPoints(),
                "the enhanced Ultimate restores six Skill Points");
        Assertions.assertTrue(f.ally.getBuffManager().hasState(RIDDLE));
        Assertions.assertTrue(f.sparkle.getBuffManager().hasState(RIDDLE));
    }

    @Test
    public void ultimateOverflowIsRecordedUpToTenAndOnlyUsedWhenThePoolIsBelowItsCap() {
        Fixture f = new Fixture(0);
        f.battle.gainSkillPoint(20);
        Assertions.assertEquals(7, f.battle.getSkillPoints());

        f.castUltimate();
        Assertions.assertEquals(7, f.battle.getSkillPoints(), "the pool stays at its cap");
        Assertions.assertEquals(6, f.resource(f.sparkle, OVERFLOW),
                "six points overflowed while restoring at full skill points");
        f.castUltimate();
        Assertions.assertEquals(10, f.resource(f.sparkle, OVERFLOW),
                "the overflow record is itself capped at ten");

        f.battle.spendSkillPoint();
        f.battle.spendSkillPoint();
        f.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, f.enemy, f.enemy, 0, 0));
        Assertions.assertEquals(5, f.battle.getSkillPoints(),
                "an enemy's turn ending does not spend Sparkle's overflow record");
        Assertions.assertEquals(10, f.resource(f.sparkle, OVERFLOW));
        passTurn(f.battle, f.ally);
        Assertions.assertEquals(7, f.battle.getSkillPoints(), "after an ally's turn ends the bank restores to the cap");
        Assertions.assertEquals(8, f.resource(f.sparkle, OVERFLOW),
                "only the two points actually restored are consumed");
    }

    @Test
    public void recordedOverflowKeepsFeedingTurnsUntilEmptyAndNeverExceedsThePool() {
        Fixture f = new Fixture(0);
        f.battle.gainSkillPoint(20);
        f.castUltimate();
        Assertions.assertEquals(6, f.resource(f.sparkle, OVERFLOW));

        while (f.battle.spendSkillPoint()) {
            // Spend the whole pool to force the bank to cover as much as it can.
        }
        f.battle.gainSkillPoint(2);
        passTurn(f.battle, f.sparkle);
        Assertions.assertEquals(7, f.battle.getSkillPoints());
        Assertions.assertEquals(1, f.resource(f.sparkle, OVERFLOW),
                "five of the six recorded points were needed and the sixth remains");

        passTurn(f.battle, f.ally);
        Assertions.assertEquals(7, f.battle.getSkillPoints());
        Assertions.assertEquals(1, f.resource(f.sparkle, OVERFLOW),
                "a turn ending at the cap consumes no recorded point");

        f.battle.spendSkillPoint();
        passTurn(f.battle, f.ally);
        Assertions.assertEquals(7, f.battle.getSkillPoints());
        Assertions.assertEquals(0, f.resource(f.sparkle, OVERFLOW));
        passTurn(f.battle, f.ally);
        Assertions.assertEquals(7, f.battle.getSkillPoints(), "an empty bank is a no-op");
    }

    @Test
    public void theUltimateMakesCipherHoldersTriggerSixPercentMoreTalentVulnerabilityPerStack() {
        Fixture f = new Fixture(0);
        double baseline = hit(f.battle, f.sparkle, f.enemy);
        f.spend(f.ally, 3);
        double talentOnly = hit(f.battle, f.sparkle, f.enemy);
        Assertions.assertEquals(1.12, talentOnly / baseline, EPS, "three Figment stacks: 4% each");

        f.castUltimate();
        double withUltimate = hit(f.battle, f.sparkle, f.enemy);
        hush("cipher amplification", talentOnly, withUltimate);
        Assertions.assertEquals(1.30, withUltimate / baseline, EPS,
                "three stacks of 4% plus the Ultimate's extra 6% per stack make 30% vulnerability");
    }

    @Test
    public void eidolonOneRaisesTheAttackOfCipherHoldersAndTheBonusLeavesWithCipher() {
        double e0 = attackDeltaAfterUltimate(0);
        double e1 = attackDeltaAfterUltimate(1);
        Fixture run = new Fixture(1);
        double allyBase = run.ally.getAttribute(AttributeType.ATTACK).baseValue();
        double before = run.ally.getAttribute(AttributeType.ATTACK).get();
        run.castUltimate();
        Assertions.assertEquals(e0, 0.0, EPS, "E0 has no Cipher attack bonus");
        Assertions.assertEquals(0.4 * allyBase, e1, EPS, "E1 gives Cipher holders +40% ATK");
        Assertions.assertEquals(0.4 * allyBase, attackDeltaAfterUltimate(1), EPS);
        Assertions.assertTrue(run.ally.getBuffManager().hasState(RIDDLE));

        run.ally.getBuffManager().removeState(RIDDLE);
        run.battle.setCurrentMove(new Signal(run.ally));
        run.battle.beforeMove();
        run.battle.processRequests();
        Assertions.assertEquals(before, run.ally.getAttribute(AttributeType.ATTACK).get(), EPS,
                "without Cipher the same ally loses the 40% attack bonus");
        Assertions.assertTrue(run.sparkle.getBuffManager().hasState(RIDDLE),
                "removing Cipher from one carrier leaves Sparkle's own Cipher untouched");
    }

    @Test
    public void eidolonOneRaisesSpeedAtBattleStartAndAgainOnSkillCast() {
        Character e0 = sparkle(0);
        Character e1 = sparkle(1);
        BattleFixture.started(List.of(e0), List.of(BattleFixture.monster()), BattleFixture.seeded());
        Battle b1 = BattleFixture.started(List.of(e1), List.of(BattleFixture.monster()), BattleFixture.seeded());
        double base = e0.getAttribute(AttributeType.SPEED).get();
        double e1Base = e1.getAttribute(AttributeType.SPEED).baseValue();
        Assertions.assertEquals(101.0, base, EPS, "the plain E0 panel has no E1 speed modifier at battle start");
        Assertions.assertEquals(base + 0.15 * e1Base, e1.getAttribute(AttributeType.SPEED).get(), EPS,
                "E1 raises Sparkle's speed by 15% at battle start");
        passTurn(b1, e1);
        passTurn(b1, e1);
        Assertions.assertEquals(base, e1.getAttribute(AttributeType.SPEED).get(), EPS,
                "the two-turn battle-start speed buff has expired");
        Assertions.assertTrue(b1.castImmediate(e1.getSkills().get(SkillType.SKILL), e1, List.of(e1)));
        b1.processRequests();
        Assertions.assertEquals(base + 0.15 * e1Base, e1.getAttribute(AttributeType.SPEED).get(), EPS,
                "casting Skill refreshes the same E1 speed buff on Sparkle");
    }

    @Test
    public void eidolonTwoLowersAllEnemyDefenceByTenPercentPerFigmentStack() {
        Fixture e0 = new Fixture(0);
        Fixture e2 = new Fixture(2);
        double enemyBase = e2.enemy.getAttribute(AttributeType.DEFENCE).baseValue();
        double e0Baseline = e0.enemy.getAttribute(AttributeType.DEFENCE).get();
        Assertions.assertEquals(enemyBase, e2.enemy.getAttribute(AttributeType.DEFENCE).get(), EPS,
                "with zero Figment stacks E2 lowers nothing");
        Assertions.assertEquals(enemyBase, e0Baseline, EPS);

        e0.spend(e0.ally, 1);
        e2.spend(e2.ally, 1);
        Assertions.assertEquals(enemyBase, e0.enemy.getAttribute(AttributeType.DEFENCE).get(), EPS,
                "E0 has no defence reduction");
        Assertions.assertEquals(enemyBase * 0.90, e2.enemy.getAttribute(AttributeType.DEFENCE).get(), EPS,
                "one stack lowers the enemy's DEF by 10%");
        e2.spend(e2.ally, 2);
        Assertions.assertEquals(enemyBase * 0.70, e2.enemy.getAttribute(AttributeType.DEFENCE).get(), EPS,
                "three stacks lower DEF by 30%");
        e0.spend(e0.ally, 1);
        Assertions.assertEquals(enemyBase, e0.enemy.getAttribute(AttributeType.DEFENCE).get(), EPS,
                "E1 does not unlock E2's defence reduction");
    }

    @Test
    public void eidolonLevelRaisesMatchTheirSkillTypes() {
        Character e0 = sparkle(0);
        Character e3 = sparkle(3);
        Character e5 = sparkle(5);
        BattleFixture.started(List.of(e0), List.of(BattleFixture.monster()), BattleFixture.seeded());
        BattleFixture.started(List.of(e3), List.of(BattleFixture.monster()), BattleFixture.seeded());
        BattleFixture.started(List.of(e5), List.of(BattleFixture.monster()), BattleFixture.seeded());
        Assertions.assertEquals(e0.skillLevelBonus(SkillType.COMMON) + 1, e3.skillLevelBonus(SkillType.COMMON));
        Assertions.assertEquals(e0.skillLevelBonus(SkillType.SKILL) + 2, e3.skillLevelBonus(SkillType.SKILL));
        Assertions.assertEquals(e0.skillLevelBonus(SkillType.ULTRA), e3.skillLevelBonus(SkillType.ULTRA));
        Assertions.assertEquals(e0.skillLevelBonus(SkillType.ULTRA) + 2, e5.skillLevelBonus(SkillType.ULTRA));
        Assertions.assertEquals(e0.skillLevelBonus(SkillType.TALENT) + 2, e5.skillLevelBonus(SkillType.TALENT));
        Assertions.assertEquals(e3.skillLevelBonus(SkillType.SKILL), e5.skillLevelBonus(SkillType.SKILL),
                "E5 keeps the Skill raise that E3 already gave");
    }

    @Test
    public void eidolonFourRaisesTheCapAndPaysSeventhSkillPoint() {
        Fixture e0 = new Fixture(0);
        Fixture e4 = new Fixture(4);
        Assertions.assertEquals(7, e0.battle.getSkillPointMax());
        Assertions.assertEquals(7, e4.battle.getSkillPointMax());
        e4.castUltimate();
        Assertions.assertEquals(8, e4.battle.getSkillPointMax(), "E4 raises the cap by one more");
        Assertions.assertEquals(8, e4.battle.getSkillPoints(), "E4 adds one more restored point (6 + 1)");
        Assertions.assertEquals(2, e4.resource(e4.sparkle, OVERFLOW),
                "starting from three and restoring seven asks for two beyond the new cap of eight");
        e0.castUltimate();
        Assertions.assertEquals(7, e0.battle.getSkillPoints());
        Assertions.assertEquals(2, e0.resource(e0.sparkle, OVERFLOW));
    }

    @Test
    public void eidolonSixAddsThirtyPercentOfHerCritDamageAndSharesItWithCipherHolders() {
        Character cipher5 = CharacterFactory.create(ALLY, LEVEL);
        Character outsider5 = CharacterFactory.create(ALLY, LEVEL);
        Fixture e5 = new Fixture(5, CharacterFactory.create(ALLY, LEVEL), cipher5, outsider5);
        Character cipher6 = CharacterFactory.create(ALLY, LEVEL);
        Character outsider6 = CharacterFactory.create(ALLY, LEVEL);
        Fixture e6 = new Fixture(6, CharacterFactory.create(ALLY, LEVEL), cipher6, outsider6);
        cipher5.getBuffManager().addBuff(new StateBuff(RIDDLE, 3));
        cipher6.getBuffManager().addBuff(new StateBuff(RIDDLE, 3));

        double e5TargetBefore = e5.ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        double e6TargetBefore = e6.ally.getAttribute(AttributeType.CRIT_ATTACK).get();
        double otherCritBefore = cipher6.getAttribute(AttributeType.CRIT_ATTACK).get();
        double otherPenBefore = cipher6.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        double e5Crit = e5.sparkle.getAttribute(AttributeType.CRIT_ATTACK).get();
        double e6Crit = e6.sparkle.getAttribute(AttributeType.CRIT_ATTACK).get();
        // Both E5 and E6 include E3, which raises the Skill row to level 12 (26.4% of Sparkle's CRIT DMG + 48.6%).
        double e5Share = e5Crit * 0.264 + 0.486;
        double e6Share = e6Crit * 0.264 + 0.486;
        e5.castSkillOn(e5.ally);
        e6.castSkillOn(e6.ally);

        Assertions.assertEquals(e5Share,
                e5.ally.getAttribute(AttributeType.CRIT_ATTACK).get() - e5TargetBefore, EPS,
                "E5: only the Skill's own CRIT DMG share");
        Assertions.assertFalse(cipher5.getBuffManager().hasState(DREAMDIVER),
                "E5 does not share the boost with a Cipher holder who was not targeted");
        Assertions.assertEquals(e6Share + 0.30 * e6Crit,
                e6.ally.getAttribute(AttributeType.CRIT_ATTACK).get() - e6TargetBefore, EPS,
                "E6: the level-12 Skill share plus 30% of her CRIT DMG");
        Assertions.assertEquals(e6Share + 0.30 * e6Crit,
                cipher6.getAttribute(AttributeType.CRIT_ATTACK).get() - otherCritBefore, EPS,
                "E6 shares the same Skill CRIT DMG effect with the Cipher-holding ally");
        Assertions.assertEquals(0.10, cipher6.getAttribute(AttributeType.DAMAGE_PENETRATION).get() - otherPenBefore, EPS,
                "the shared Skill boost also carries Nocturne's 10% RES PEN");
        Assertions.assertEquals(0.0, outsider6.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), EPS,
                "an ally without Cipher gets neither the boost nor its RES PEN");
        Assertions.assertFalse(outsider6.getBuffManager().hasState(DREAMDIVER));
    }

    @Test
    public void eidolonSixUltimateSpreadsAnExistingSkillBoostToCipherHolders() {
        Character second5 = CharacterFactory.create(ALLY, LEVEL);
        Fixture e5 = new Fixture(5, CharacterFactory.create(ALLY, LEVEL), second5);
        Character second6 = CharacterFactory.create(ALLY, LEVEL);
        Fixture e6 = new Fixture(6, CharacterFactory.create(ALLY, LEVEL), second6);
        e5.castSkillOn(e5.ally);
        e6.castSkillOn(e6.ally);
        Assertions.assertTrue(e5.ally.getBuffManager().hasState(DREAMDIVER));
        double second5Crit = second5.getAttribute(AttributeType.CRIT_ATTACK).get();
        double second6Crit = second6.getAttribute(AttributeType.CRIT_ATTACK).get();

        e5.castUltimate();
        e6.castUltimate();

        Assertions.assertTrue(e6.ally.getBuffManager().hasState(RIDDLE));
        Assertions.assertTrue(second6.getBuffManager().hasState(RIDDLE));
        Assertions.assertTrue(second6.getBuffManager().hasState(DREAMDIVER),
                "E6 Ultimate spreads the existing Skill boost to the Cipher-holding teammate");
        Assertions.assertTrue(e6.sparkle.getBuffManager().hasState(DREAMDIVER),
                "Sparkle herself has Cipher and receives the spread effect too");
        Assertions.assertTrue(second6.getAttribute(AttributeType.CRIT_ATTACK).get() > second6Crit + 1,
                "the spread adds real CRIT DMG to the teammate");
        Assertions.assertTrue(e5.ally.getBuffManager().hasState(DREAMDIVER), "E5 keeps only the original holder");
        Assertions.assertFalse(second5.getBuffManager().hasState(DREAMDIVER),
                "E5 does not spread to the other Cipher holder");
        Assertions.assertFalse(e5.sparkle.getBuffManager().hasState(DREAMDIVER));
        Assertions.assertEquals(second5Crit, second5.getAttribute(AttributeType.CRIT_ATTACK).get(), EPS);
    }

    @Test
    public void eidolonSixUltimateDoesNothingWhenNobodyHoldsTheSkillBoost() {
        Character second = CharacterFactory.create(ALLY, LEVEL);
        Fixture f = new Fixture(6, CharacterFactory.create(ALLY, LEVEL), second);
        double before = second.getAttribute(AttributeType.CRIT_ATTACK).get();

        f.castUltimate();

        Assertions.assertTrue(second.getBuffManager().hasState(RIDDLE), "the Ultimate itself always grants Cipher");
        Assertions.assertFalse(second.getBuffManager().hasState(DREAMDIVER),
                "there was no Skill boost to spread, so Cipher alone does not create one");
        Assertions.assertEquals(before, second.getAttribute(AttributeType.CRIT_ATTACK).get(), EPS);
    }

    @Test
    public void theEnhancedTechniqueGivesThreeSkillPointsAndTwentyEnergy() {
        Character plain = sparkle(0);
        Battle without = new Battle(List.of(plain), List.of(BattleFixture.monster()), BattleFixture.seeded());
        without.startBattle();
        Assertions.assertEquals(3, without.getSkillPoints());
        Assertions.assertEquals(0.0, plain.getCurrentEnergy(), EPS);

        Character used = sparkle(0);
        Battle with = new Battle(List.of(used), List.of(BattleFixture.monster()), BattleFixture.seeded(),
                Battle.Techniques.released(SPARKLE));
        with.startBattle();
        Assertions.assertEquals(7, with.getSkillPointMax(), "the talent raises the cap by two");
        Assertions.assertEquals(6, with.getSkillPoints(), "the technique adds three to the opening three");
        Assertions.assertEquals(20.0, used.getCurrentEnergy(), EPS, "and gives Sparkle twenty Energy");
    }

    @Test
    public void thePartyAttackTraceIsAlwaysOnAndIsNotLostWhenEidolonOneApplies() {
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        double baseAttack = ally.getAttribute(AttributeType.ATTACK).baseValue();
        Battle baseline = BattleFixture.started(List.of(ally), List.of(BattleFixture.monster()), BattleFixture.seeded());
        double withoutSparkle = ally.getAttribute(AttributeType.ATTACK).get();
        Assertions.assertTrue(baseline.getSkillPoints() >= 0);

        Character with = CharacterFactory.create(ALLY, LEVEL);
        Fixture f = new Fixture(0, with);
        Assertions.assertEquals(withoutSparkle + 0.45 * baseAttack,
                with.getAttribute(AttributeType.ATTACK).get(), 1e-5,
                "Nocturne raises every ally's ATK by 45% from battle start");
        double beforeUlt = with.getAttribute(AttributeType.ATTACK).get();
        f.castUltimate();
        Assertions.assertEquals(beforeUlt, with.getAttribute(AttributeType.ATTACK).get(), 1e-5,
                "the E0 Ultimate neither removes nor duplicates the permanent 45% trace attack");
    }

    @Test
    public void almanacPaysTenExtraEnergyOnBasicAndOneWhenAChosenHolderSpends() {
        Fixture f = new Fixture(0);
        double energy0 = f.sparkle.getCurrentEnergy();
        Assertions.assertTrue(f.battle.castImmediate(f.sparkle.getSkills().get(SkillType.COMMON),
                f.sparkle, List.of(f.enemy)));
        f.battle.processRequests();
        double afterBasic = f.sparkle.getCurrentEnergy();
        hush("basic energy", energy0, afterBasic);
        Assertions.assertEquals(30.0, afterBasic - energy0, EPS,
                "Basic restores its own 20 Energy plus Almanac's extra 10");

        double beforeUnheldSpend = f.sparkle.getCurrentEnergy();
        f.spend(f.ally, 1);
        Assertions.assertEquals(beforeUnheldSpend, f.sparkle.getCurrentEnergy(), EPS,
                "an ally without the Skill CRIT DMG boost does not trigger the energy clause");
        f.castSkillOn(f.ally);
        double beforeHeldSpend = f.sparkle.getCurrentEnergy();
        f.spend(f.ally, 1);
        Assertions.assertEquals(beforeHeldSpend + 1.0, f.sparkle.getCurrentEnergy(), EPS,
                "while the spender holds Dreamdiver, Sparkle regenerates 1 extra Energy");
    }

    @Test
    public void threeSpentPointsInOneTurnMakeTheNextSkillFreeAndOnlyThatOne() {
        Fixture f = new Fixture(0);
        while (f.battle.spendSkillPoint()) {
            // Leave zero skill points: only a real waiver can let the next Skill resolve.
        }
        f.spend(f.ally, 3);
        Assertions.assertEquals(3, f.resource(f.sparkle, SPENT));
        f.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, f.ally, f.ally, 0, 0));
        Assertions.assertEquals(0, f.resource(f.sparkle, SPENT), "the per-turn tally is cleared on payout");
        var skill = f.sparkle.getSkills().get(SkillType.SKILL);
        Assertions.assertTrue(f.sparkle.waivesSkillPointCost(skill), "the next Skill is armed to cost zero");

        f.battle.setCurrentMove(new Signal(f.sparkle));
        Assertions.assertTrue(f.battle.useSkill(skill, List.of(f.ally)),
                "with zero points the waived Skill is still accepted");
        f.battle.processRequests();
        Assertions.assertEquals(0, f.battle.getSkillPoints());
        Assertions.assertFalse(f.sparkle.waivesSkillPointCost(skill), "the one-use waiver was consumed");
        Assertions.assertTrue(f.ally.getBuffManager().hasState(DREAMDIVER), "the free Skill really resolved");

        f.battle.setCurrentMove(new Signal(f.sparkle));
        Assertions.assertFalse(f.battle.useSkill(skill, List.of(f.ally)),
                "a second Skill at zero points is not free");
    }

    @Test
    public void threePointsMustBeSpentWithinTheSameTurn() {
        Fixture f = new Fixture(0);
        f.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, f.ally, f.ally, 0, 0));
        f.spend(f.ally, 2);
        f.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, f.ally, f.ally, 0, 0));
        Assertions.assertFalse(f.sparkle.waivesSkillPointCost(f.sparkle.getSkills().get(SkillType.SKILL)),
                "only two points do not meet the threshold");
        Assertions.assertEquals(0, f.resource(f.sparkle, SPENT));

        f.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, f.ally, f.ally, 0, 0));
        f.spend(f.ally, 2);
        f.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, f.ally, f.ally, 0, 0));
        Assertions.assertEquals(0, f.resource(f.sparkle, SPENT),
                "the tally resets at the next ally turn start");
        f.spend(f.ally, 1);
        f.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_END, f.ally, f.ally, 0, 0));
        Assertions.assertFalse(f.sparkle.waivesSkillPointCost(f.sparkle.getSkills().get(SkillType.SKILL)),
                "three points split across turns do not grant the free Skill");
    }

    // ------------------------------------------------------------------

    private static Character sparkle(int eidolon) {
        return CharacterFactory.create(SPARKLE, LEVEL, true, null, null, eidolon);
    }

    private static double hit(Battle battle, Character attacker, Enemy enemy) {
        return battle.applyDamage(enemy, new Damage(attacker, enemy, DamageElement.QUANTUM, DamageType.NORMAL, 1000));
    }

    private static void hush(String what, double before, double after) {
        System.out.println("[1306] " + what + ": " + before + " -> " + after + " ratio=" + (after / before));
    }

    private static int resource(Character who, String id) {
        return who.getResources().value(id);
    }

    private static void passTurn(Battle battle, Character who) {
        battle.setCurrentMove(new Signal(who));
        battle.beforeMove();
        battle.afterMove();
        battle.processRequests();
    }

    private static double attackDeltaAfterUltimate(int eidolon) {
        Fixture f = new Fixture(eidolon);
        double before = f.ally.getAttribute(AttributeType.ATTACK).get();
        f.castUltimate();
        return f.ally.getAttribute(AttributeType.ATTACK).get() - before;
    }

    private static final class Fixture {
        private final Character sparkle;
        private final Character ally;
        private final Enemy enemy = BattleFixture.monster();
        private final Battle battle;

        private Fixture(int eidolon, Character... allies) {
            sparkle = SparkleTest.sparkle(eidolon);
            List<Character> party = new ArrayList<>();
            party.add(sparkle);
            if (allies.length == 0) {
                party.add(CharacterFactory.create(ALLY, LEVEL));
            } else {
                party.addAll(List.of(allies));
            }
            this.ally = party.get(1);
            battle = BattleFixture.started(party,
                    new ArrayList<>(List.of(enemy)), BattleFixture.seeded());
            battle.processRequests();
        }

        private void castSkillOn(Character target) {
            Assertions.assertTrue(battle.castImmediate(sparkle.getSkills().get(SkillType.SKILL),
                    sparkle, List.of(target)));
            battle.processRequests();
        }

        private void castUltimate() {
            Assertions.assertTrue(battle.castImmediate(sparkle.getSkills().get(SkillType.ULTRA),
                    sparkle, List.of(sparkle)));
            battle.processRequests();
        }

        private void spend(Character actor, int points) {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.SKILL_POINT_SPENT, actor, null, 0, points));
            battle.processRequests();
        }

        private int resource(Character who, String id) {
            return who.getResources().value(id);
        }

        private double actionValue(Character who) {
            for (var signal : battle.queue().snapshot()) {
                if (signal.getCanHit() == who) {
                    return battle.queue().getTimeRemaining(signal);
                }
            }
            throw new AssertionError("the unit is not in the action order");
        }
    }
}
