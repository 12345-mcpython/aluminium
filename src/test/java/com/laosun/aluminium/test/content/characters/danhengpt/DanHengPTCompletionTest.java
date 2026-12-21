package com.laosun.aluminium.test.content.characters.danhengpt;

import com.laosun.aluminium.battle.EntryMethod;
import com.laosun.aluminium.buff.DotBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 1414 Dan Heng - Permansor Terrae's remaining clauses: the Souldragon's summon, action, enhancement, death,
 * the level-scoped shield ceiling, and the target-side effects of Cyrene's Ode to Earth.
 */
public class DanHengPTCompletionTest {
    private static final int DHPT = 1414;
    private static final int ALLY = 1002;
    private static final int OTHER_ALLY = 1002;
    private static final int THIRD_ALLY = 1003;
    private static final int CYRENE = 1415;
    private static final int LEVEL = 80;
    private static final double EPS = 1e-6;
    private static final String COMRADE = "char:1414/comrade";
    private static final String ODE = "char:1414/ode_to_earth";

    @Test
    public void theNewestBondmateOwnsThePersistentMarkAndItsAttackBuff() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character first = CharacterFactory.create(ALLY, LEVEL);
        Character second = CharacterFactory.create(OTHER_ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = BattleFixture.started(List.of(dhpt, first, second), List.of(enemy), BattleFixture.seeded());

        double firstBase = first.getAttribute(AttributeType.ATTACK).get();
        double secondBase = second.getAttribute(AttributeType.ATTACK).get();
        double hisAttack = dhpt.getAttribute(AttributeType.ATTACK).get();
        castSkill(battle, dhpt, first);

        Assertions.assertTrue(first.getBuffManager().hasState(COMRADE), "the first aim becomes the Bondmate");
        Assertions.assertEquals(firstBase + 0.15 * hisAttack, first.getAttribute(AttributeType.ATTACK).get(), 1e-5,
                "Shenxiu grants the Bondmate 15% of Dan Heng's ATK");
        Assertions.assertEquals(secondBase, second.getAttribute(AttributeType.ATTACK).get(), 1e-5,
                "the other ally does not hold the mark and gets no attack");

        for (int turn = 0; turn < 4; turn++) {
            first.getBuffManager().beforeMove();
            first.getBuffManager().afterMove();
        }
        Assertions.assertTrue(first.getBuffManager().hasState(COMRADE),
                "the raw LongLing mark has no turn clock: four turns later the Bondmate is still marked");
        Assertions.assertEquals(0.0, first.getShield(), 1e-6,
                "control: the same skill's shield did expire after its three-turn clock");
        Assertions.assertEquals(firstBase + 0.15 * hisAttack, first.getAttribute(AttributeType.ATTACK).get(), 1e-5,
                "the attack buff follows the Bondmate, not the expired shield clock");

        castSkill(battle, dhpt, second);
        Assertions.assertFalse(first.getBuffManager().hasState(COMRADE), "only the latest Skill target holds the mark");
        Assertions.assertTrue(second.getBuffManager().hasState(COMRADE), "the second ally is the new Bondmate");
        Assertions.assertEquals(firstBase, first.getAttribute(AttributeType.ATTACK).get(), 1e-5,
                "the old Bondmate's Shenxiu attack is taken back");
        Assertions.assertEquals(secondBase + 0.15 * hisAttack, second.getAttribute(AttributeType.ATTACK).get(), 1e-5,
                "the new Bondmate gets exactly the same attack buff, with no stale copy from the first");
    }

    /**
     * 1414 丹恒•腾荒's technique:「使用秘技后获得【同袍】，切换行动角色时【同袍】转移至当前行动角色。下一次战斗开始时
     * 自动对持有【同袍】的角色施放 1 次战技，此次战技不消耗战技点」. Dan Heng and teammate B both released their
     * techniques, but B entered: B holds 【同袍】, the Souldragon answers B, and the automatic Skill is cast on B for free.
     */
    @Test
    public void theTechniqueMarksTheEnteringTeammateAndAutoCastsOnThatHolder() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character enteringAlly = CharacterFactory.create(ALLY, LEVEL);
        Character bystander = CharacterFactory.create(THIRD_ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = new Battle(List.of(dhpt, enteringAlly, bystander), List.of(enemy), BattleFixture.seeded());
        battle.markTechniqueUsed(dhpt);
        battle.markTechniqueUsed(enteringAlly);
        battle.declareEntrant(enteringAlly, EntryMethod.TECHNIQUE);
        int pointsBefore = battle.getSkillPoints();
        battle.startBattle();
        battle.processRequests();

        Assertions.assertAll("the technique follows the entering teammate",
                () -> Assertions.assertTrue(enteringAlly.getBuffManager().hasState(COMRADE),
                        "the teammate who entered holds 【同袍】"),
                () -> Assertions.assertFalse(dhpt.getBuffManager().hasState(COMRADE),
                        "Dan Heng released the technique but did not enter, so he is not the holder"),
                () -> Assertions.assertFalse(bystander.getBuffManager().hasState(COMRADE),
                        "a teammate who neither entered nor held the mark is untouched"),
                () -> Assertions.assertTrue(enteringAlly.getShield() > 0,
                        "the automatic Skill cast its shield on the entering holder"),
                () -> Assertions.assertNotNull(battle.summonOf(dhpt),
                        "the Skill cast on the entering Bondmate summoned the Souldragon"),
                () -> Assertions.assertEquals(pointsBefore, battle.getSkillPoints(),
                        "「此次战技不消耗战技点」 -- the automatic cast is free"));
    }

    /**
     * The other legal entrance: Dan Heng released the technique, the teammate entered by map basic attack, and
     * that teammate is still the 【同袍】 holder. Without Dan Heng's technique there is no mark and no auto-cast.
     */
    @Test
    public void theTechniqueFollowsAMapAttackEntrant() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character attackingAlly = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = new Battle(List.of(dhpt, attackingAlly), List.of(enemy), BattleFixture.seeded());
        battle.markTechniqueUsed(dhpt);
        battle.declareMapAttack(attackingAlly, enemy);
        battle.startBattle();
        battle.processRequests();
        Assertions.assertAll("the map-attack entrance holder",
                () -> Assertions.assertTrue(attackingAlly.getBuffManager().hasState(COMRADE),
                        "the first map attacker entered, so 【同袍】 lands on that teammate"),
                () -> Assertions.assertFalse(dhpt.getBuffManager().hasState(COMRADE),
                        "the technique's caster is not the holder just because he released it"),
                () -> Assertions.assertTrue(attackingAlly.getShield() > 0,
                        "the automatic Skill fired on that holder"));

        Character plain = CharacterFactory.create(DHPT, LEVEL);
        Character otherAttacker = CharacterFactory.create(ALLY, LEVEL);
        Enemy otherEnemy = hugeEnemy();
        Battle control = new Battle(List.of(plain, otherAttacker), List.of(otherEnemy), BattleFixture.seeded());
        control.declareMapAttack(otherAttacker, otherEnemy);
        control.startBattle();
        control.processRequests();
        Assertions.assertFalse(otherAttacker.getBuffManager().hasState(COMRADE),
                "control: without Dan Heng's released technique the map attacker gets no 【同袍】");
        Assertions.assertEquals(0, otherAttacker.getShield(), 1e-6,
                "control: and no automatic Skill grants a shield");
    }

    /**
     * The E6 opening aura reads the Bondmate holder, not Dan Heng himself: when the entering teammate holds the
     * mark, every enemy still takes the extra damage without Dan Heng carrying 【同袍】.
     */
    @Test
    public void theEidolonSixTechniqueAuraFollowsTheEnteringBondmate() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(6);
        Character enteringAlly = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = new Battle(List.of(dhpt, enteringAlly), List.of(enemy), BattleFixture.seeded());
        battle.markTechniqueUsed(dhpt);
        battle.markTechniqueUsed(enteringAlly);
        battle.declareEntrant(enteringAlly, EntryMethod.TECHNIQUE);
        battle.startBattle();
        battle.processRequests();

        Assertions.assertAll("E6's opening aura while the entrant holds 【同袍】",
                () -> Assertions.assertTrue(enteringAlly.getBuffManager().hasState(COMRADE),
                        "precondition: the entering teammate holds 【同袍】"),
                () -> Assertions.assertFalse(dhpt.getBuffManager().hasState(COMRADE),
                        "precondition: Dan Heng himself does not hold it"),
                () -> Assertions.assertTrue(enemy.getBuffManager().hasState("char:1414/comrade_vulnerability"),
                        "「场上存在【同袍】时，使敌方全体受到的伤害提高20%」: the aura is on the enemies"));
    }

    @Test
    public void shieldGrantsStackAcrossSkillAndUltimateAndTheCapFollowsTheRaisedSkillRow() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = BattleFixture.started(List.of(dhpt), List.of(enemy), BattleFixture.seeded());
        castSkill(battle, dhpt, dhpt);
        double skillShield = dhpt.getShield();
        double attackBeforeUlt = dhpt.getAttribute(AttributeType.ATTACK).get();
        double ultAmount = rowValue(dhpt, SkillType.ULTRA, 3) * attackBeforeUlt
                + rowValue(dhpt, SkillType.ULTRA, 4);
        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(skillShield + ultAmount, dhpt.getShield(), ultAmount * 1e-3,
                "the Ultimate's shield stacks onto the Skill's same-provider shield instead of overwriting it");

        Character e5 = CharacterFactory.create(DHPT, LEVEL);
        e5.setEidolonRank(5);
        Enemy e5Enemy = hugeEnemy();
        Battle capped = BattleFixture.started(List.of(e5), List.of(e5Enemy), BattleFixture.seeded());
        for (int i = 0; i < 10; i++) {
            castSkill(capped, e5, e5);
        }
        double finalShield = e5.getShield();
        double hisAttack = e5.getAttribute(AttributeType.ATTACK).get();
        double oldLv10Cap = 3 * (0.2 * hisAttack + 400);
        double lv12Share = rowValue(e5, SkillType.SKILL, 0);
        double lv12Flat = rowValue(e5, SkillType.SKILL, 1);
        double lv12Cap = 3 * (lv12Share * hisAttack + lv12Flat);
        Assertions.assertEquals(0.212, lv12Share, 1e-9, "E5 raises Skill to Lv12, whose shield share is 21.2%");
        Assertions.assertTrue(finalShield > oldLv10Cap, "the ceiling moved above the old Lv10 300% ceiling: "
                + finalShield + " vs " + oldLv10Cap);
        Assertions.assertTrue(finalShield <= lv12Cap * 1.0001, "and it still stops at 300% of the CURRENT Skill row: "
                + finalShield + " vs " + lv12Cap);
    }

    @Test
    public void theSouldragonIsSummonedOnceAt165SpeedAndCleansesAndShieldsForItsWholeTurn() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), BattleFixture.seeded());
        castSkill(battle, dhpt, ally);

        Summon dragon = battle.summonOf(dhpt);
        Assertions.assertNotNull(dragon, "becoming the Bondmate summons the Souldragon");
        Assertions.assertTrue(dragon.isPanelLess(), "it is the panel-less summon kind: the page gives only its speed");
        Assertions.assertEquals(165.0, dragon.getAttribute(AttributeType.SPEED).get(), 1e-9,
                "「初始拥有165点速度」");
        Assertions.assertEquals(1, battle.summonsOf(dhpt).size(), "one Souldragon");

        castSkill(battle, dhpt, dhpt);
        Assertions.assertSame(dragon, battle.summonOf(dhpt), "another Skill/Bondmate reuses the same one");
        Assertions.assertEquals(1, battle.summonsOf(dhpt).size(), "it never stacks a second Souldragon");

        dhpt.getBuffManager().addBuff(new DotBuff(dhpt, DamageElement.FIRE, 100, 3));
        ally.getBuffManager().addBuff(new DotBuff(ally, DamageElement.FIRE, 100, 3));
        ally.getBuffManager().addBuff(new DotBuff(ally, DamageElement.FIRE, 100, 3));
        int dhptDebuffs = dhpt.getBuffManager().debuffCount();
        int allyDebuffs = ally.getBuffManager().debuffCount();
        ally.takeDamage(100, false);
        double dhptBefore = dhpt.getShield();
        double allyBefore = ally.getShield();
        double hisAttack = dhpt.getAttribute(AttributeType.ATTACK).get();
        double main = rowValue(dhpt, SkillType.TALENT, 0) * hisAttack + rowValue(dhpt, SkillType.TALENT, 1);
        double extra = 0.05 * hisAttack + 100;
        List<Damage> observed = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, absorbed, died) -> observed.add(damage));

        takeTurn(battle, dragon);

        Assertions.assertEquals(dhptDebuffs - 1, dhpt.getBuffManager().debuffCount(),
                "the action dispels one negative effect from Dan Heng");
        Assertions.assertEquals(allyDebuffs - 1, ally.getBuffManager().debuffCount(),
                "and one from the ally too (all allies, not just the owner)");
        Assertions.assertEquals(dhptBefore + main, dhpt.getShield(), 0.1,
                "Dan Heng gets the talent shield; the ally's shield was damaged, so it is not the lowest");
        Assertions.assertEquals(allyBefore + main + extra, ally.getShield(), 0.1,
                "the ally had the lowest shield before the action, so it gets the talent shield plus Sublimity's extra");
        Assertions.assertTrue(observed.isEmpty(), "without Ultimate or Ode enhancement its ordinary action deals no damage");
    }

    @Test
    public void theUltimateEnhancesTwoSouldragonActionsAndPaysBothAttackShares() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), BattleFixture.seeded());
        castSkill(battle, dhpt, ally);
        Summon dragon = battle.summonOf(dhpt);
        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(enemy));
        battle.processRequests();
        List<Damage> observed = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, absorbed, died) -> observed.add(damage));
        for (int action = 1; action <= 2; action++) {
            observed.clear();
            double hisAttack = dhpt.getAttribute(AttributeType.ATTACK).get();
            double partnerAttack = ally.getAttribute(AttributeType.ATTACK).get();
            takeTurn(battle, dragon);
            List<Damage> fromDragon = byAttacker(observed, dragon);
            List<Damage> fromBondmate = byAttacker(observed, ally);
            Assertions.assertEquals(1, fromDragon.size(), "enhanced action " + action + " launches one follow-up hit");
            Assertions.assertEquals(DamageType.ADDITIONAL, fromDragon.getFirst().getType(),
                    "the Souldragon follow-up is additional damage");
            Assertions.assertEquals(DamageElement.PHYSICAL, fromDragon.getFirst().getElement(),
                    "the Dan Heng half is Physical");
            Assertions.assertEquals(rowValue(dhpt, SkillType.ULTRA, 1) * hisAttack,
                    fromDragon.getFirst().getSkillBaseValue(), 0.01,
                    "80% of Dan Heng's current ATK at Lv10");
            assertEqualsAnyOrder(List.of(0.8, 0.4), bases(fromBondmate), partnerAttack,
                    "the Bondmate deals 80% of its own ATK as its own element, plus Sublimity's 40% instance");
            for (Damage damage : fromBondmate) {
                Assertions.assertEquals(DamageType.ADDITIONAL, damage.getType());
                Assertions.assertEquals(ally.getElement(), damage.getElement(), "the element is the Bondmate's own");
            }
        }
        observed.clear();
        takeTurn(battle, dragon);
        Assertions.assertTrue(observed.isEmpty(), "the two actions are spent; the third Souldragon action is ordinary");
    }

    @Test
    public void aBondmateAttackAdvancesTheSouldragonByFifteenPercent() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), BattleFixture.seeded());
        castSkill(battle, dhpt, ally);
        Summon dragon = battle.summonOf(dhpt);
        double before = remaining(battle, dragon);
        Assertions.assertTrue(before > 0, "precondition: the freshly summoned Souldragon has waiting time to shorten");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, dhpt, enemy, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(before, remaining(battle, dragon), 1e-6,
                "the non-Bondmate's attack does not advance the Souldragon");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(before * 0.85, remaining(battle, dragon), 1e-6,
                "when the Bondmate attacks, the Souldragon's remaining wait is reduced by 15%");
    }

    @Test
    public void theEnhancedSublimityHitChoosesTheHighestHpEnemy() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy high = Enemy.fromAttributes("High", 5_000_000, 100, 100, 100);
        Enemy low = Enemy.fromAttributes("Low", 4_000_000, 100, 100, 100);
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(low, high), BattleFixture.seeded());
        castSkill(battle, dhpt, ally);
        Summon dragon = battle.summonOf(dhpt);
        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(low));
        battle.processRequests();
        double lowBefore = low.getCurrentHp();
        double highBefore = high.getCurrentHp();
        List<Damage> observed = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, absorbed, died) -> observed.add(damage));

        takeTurn(battle, dragon);

        Damage highestOnly = byAttacker(observed, ally).stream()
                .filter(d -> d.getSkillBaseValue() > 0.39 * ally.getAttribute(AttributeType.ATTACK).get())
                .filter(d -> d.getSkillBaseValue() < 0.41 * ally.getAttribute(AttributeType.ATTACK).get())
                .findFirst().orElseThrow(() -> new AssertionError("missing the 40% Sublimity instance"));
        Assertions.assertSame(high, highestOnly.getDefender(), "40% goes to the living enemy with the highest current HP");
        Assertions.assertTrue(highBefore - high.getCurrentHp() > lowBefore - low.getCurrentHp(),
                "the higher-HP enemy also took the larger total (the two all-enemy hits plus this one)");
    }

    @Test
    public void eidolonTwoExtendsTheEnhancementDoublesTheSharesAndShieldAndAdvancesTheDragon() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(2);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), BattleFixture.seeded());
        castSkill(battle, dhpt, ally);
        Summon dragon = battle.summonOf(dhpt);
        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(0.0, remaining(battle, dragon), 1e-6,
                "after E2's Ultimate the Souldragon's action is advanced by 100%");
        double attackAfterUlt = dhpt.getAttribute(AttributeType.ATTACK).get();
        double main = (rowValue(dhpt, SkillType.TALENT, 0) * attackAfterUlt + rowValue(dhpt, SkillType.TALENT, 1)) * 2;
        double allyShieldBefore = ally.getShield();
        double allyAttack = ally.getAttribute(AttributeType.ATTACK).get();
        List<Damage> observed = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, absorbed, died) -> observed.add(damage));

        for (int action = 1; action <= 5; action++) {
            observed.clear();
            takeTurn(battle, dragon);
            List<Damage> fromDragon = byAttacker(observed, dragon);
            List<Damage> fromBondmate = byAttacker(observed, ally);
            if (action <= 4) {
                Assertions.assertEquals(1, fromDragon.size(), "E2 runs four enhanced actions, hit on action " + action);
                assertEqualsAnyOrder(List.of(1.6, 0.8), bases(fromBondmate), allyAttack,
                        "E2 doubles the Bondmate's ultimate share (0.8 -> 1.6) and Sublimity's share (0.4 -> 0.8)");
            } else {
                Assertions.assertTrue(observed.isEmpty(), "the fifth action is unenhanced");
            }
            if (action == 1) {
                Assertions.assertEquals(allyShieldBefore + main, ally.getShield(), main * 1e-3,
                        "E2's enhanced action provides twice the ordinary Souldragon shield");
            }
        }
    }

    @Test
    public void theEarthOdeArmsThreeShieldBonusHitsAndOneFreeActionWithoutSpendingTheUltimateCount() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Character other = CharacterFactory.create(OTHER_ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = BattleFixture.started(List.of(cyrene, dhpt, ally, other), List.of(enemy), BattleFixture.seeded());
        castSkill(battle, dhpt, ally);
        Summon dragon = battle.summonOf(dhpt);
        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(2.0, dragon.getBuffManager().stacksOf("internal:1414/souldragon_enhanced_actions"),
                "precondition: the Ultimate armed two enhanced actions");

        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Skill ode = demiurge.skillAt(25);
        Assertions.assertNotNull(ode, "precondition: Cyrene's memosprite carries Ode to Earth at slot 25");
        double expectedRatio = ode.getData().getSkills().get(demiurge.skillLevel(ode) - 1).get(3);
        double beforeAllyBoost = ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double otherBoost = other.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        SkillExecutor.execute(battle, ode, demiurge, List.of(dhpt));
        battle.processRequests();

        Assertions.assertTrue(dhpt.getBuffManager().hasState(ODE), "the ode lands on Dan Heng");
        Assertions.assertEquals(0.0, remaining(battle, dragon), 1e-6,
                "the Ode advances Souldragon's action by 100%");
        Assertions.assertEquals(beforeAllyBoost + 0.24, ally.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "the current Bondmate gains the Ode's cast_param #1 = 24% damage boost");
        Assertions.assertEquals(otherBoost, other.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "the non-Bondmate does not get it");

        List<Damage> observed = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, absorbed, died) -> observed.add(damage));
        for (int action = 1; action <= 4; action++) {
            observed.clear();
            double allyShieldBeforeAction = ally.getShield();
            double hisAttack = dhpt.getAttribute(AttributeType.ATTACK).get();
            takeTurn(battle, dragon);
            List<Damage> fromBondmate = byAttacker(observed, ally);
            if (action <= 3) {
                Assertions.assertEquals(1, byAttacker(observed, dragon).size(),
                        "action " + action + " remains an Ultimate-enhanced Souldragon attack");
                Assertions.assertEquals(3, fromBondmate.size(),
                        "80% ultimate rider + 40% Sublimity + Ode's shield-based additional instance on action " + action);
                double shieldAfter = ally.getShield();
                double expectedOde = shieldAfter * expectedRatio;
                Assertions.assertTrue(fromBondmate.stream().anyMatch(d ->
                                Math.abs(d.getSkillBaseValue() - expectedOde) < 0.02),
                        "on action " + action + " one instance equals the Bondmate's live shield x cast_param #4 = " + expectedOde
                                + " (bases " + bases(fromBondmate) + ")");
                Assertions.assertTrue(shieldAfter >= allyShieldBeforeAction,
                        "the same action supplied a shield (at least until the 300% ceiling), which the Ode instance reads");
                if (action <= 2) {
                    Assertions.assertTrue(shieldAfter > allyShieldBeforeAction,
                            "before the ceiling is reached, each Souldragon action really adds its shield");
                }
                if (action == 1) {
                    double ordinaryMain = rowValue(dhpt, SkillType.TALENT, 0) * hisAttack
                            + rowValue(dhpt, SkillType.TALENT, 1);
                    Assertions.assertEquals(1.5 * ordinaryMain, shieldAfter - allyShieldBeforeAction, 0.01,
                            "the Ode's free enhanced action supplies 150% of the Souldragon's ordinary shield");
                }
            } else {
                Assertions.assertTrue(observed.isEmpty(), "all three Ode attacks and both Ultimate enhancements are spent by action four");
            }
        }
        Assertions.assertNotNull(demiurge, "sanity");
    }

    @Test
    public void theEarthOdeBoostFollowsTheCurrentBondmateAfterAnotherSkill() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character first = CharacterFactory.create(ALLY, LEVEL);
        Character second = CharacterFactory.create(OTHER_ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, dhpt, first, second), List.of(hugeEnemy()),
                BattleFixture.seeded());
        castSkill(battle, dhpt, first);
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        SkillExecutor.execute(battle, demiurge.skillAt(25), demiurge, List.of(dhpt));
        battle.processRequests();
        double firstBoost = first.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double secondBefore = second.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double beforeSwitchBaseline = firstBoost - 0.24;

        castSkill(battle, dhpt, second);
        Assertions.assertEquals(secondBefore + 0.24, second.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-6,
                "the new Bondmate receives the Ode boost without recasting the Ode");
        Assertions.assertEquals(0.0, first.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get() - beforeSwitchBaseline, 1e-6,
                "the old Bondmate no longer gets the while-Bondmate boost");
    }

    @Test
    public void ordinarySouldragonActionsDoNotSpendTheEarthOdeAttackCharges() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(2);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = BattleFixture.started(List.of(cyrene, dhpt, ally), List.of(enemy), BattleFixture.seeded());
        castSkill(battle, dhpt, ally);
        Summon dragon = battle.summonOf(dhpt);
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        SkillExecutor.execute(battle, demiurge.skillAt(25), demiurge, List.of(dhpt));
        battle.processRequests();

        List<Damage> observed = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, absorbed, died) -> observed.add(damage));
        // 1: Ode-free action; 2: ordinary action; 3/4: two Ult actions still carrying the last two Ode charges;
        // 5/6: the two remaining Ult-enhanced actions with no Ode charge left; 7: ordinary again.
        int[] bondmateInstances = {3, 0, 3, 3, 2, 2, 0};
        for (int i = 0; i < bondmateInstances.length; i++) {
            if (i == 2) {
                battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(enemy));
                battle.processRequests();
            }
            observed.clear();
            double shieldBefore = ally.getShield();
            double hisAttack = dhpt.getAttribute(AttributeType.ATTACK).get();
            takeTurn(battle, dragon);
            if (i == 0) {
                double ordinaryMain = rowValue(dhpt, SkillType.TALENT, 0) * hisAttack
                        + rowValue(dhpt, SkillType.TALENT, 1);
                Assertions.assertEquals(3.0 * ordinaryMain, ally.getShield() - shieldBefore, 0.01,
                        "E2's 200% and the Ode's 150% multiply on the Ode-empowered action");
            }
            if (i == 1) {
                double ordinaryMain = rowValue(dhpt, SkillType.TALENT, 0) * hisAttack
                        + rowValue(dhpt, SkillType.TALENT, 1);
                Assertions.assertEquals(ordinaryMain, ally.getShield() - shieldBefore, 0.01,
                        "an ordinary E2 Souldragon action still supplies only the original shield");
            }
            Assertions.assertEquals(bondmateInstances[i], byAttacker(observed, ally).size(),
                    "Bondmate-instance count on Souldragon action " + (i + 1));
            Assertions.assertEquals(bondmateInstances[i] == 0 ? 0 : 1, byAttacker(observed, dragon).size(),
                    "Souldragon follow-up count on Souldragon action " + (i + 1));
        }
    }

    @Test
    public void theSouldragonLeavesWhenTheBondmateFallsAndE6AuraEnds() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(6);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = hugeEnemy();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), BattleFixture.seeded());
        double before = hitEnemy(battle, dhpt, enemy);
        castSkill(battle, dhpt, ally);
        Summon dragon = battle.summonOf(dhpt);
        Assertions.assertNotNull(dragon, "precondition: Souldragon is out");
        Assertions.assertTrue(enemy.getBuffManager().hasState("char:1414/comrade_vulnerability"));
        Assertions.assertEquals(1.2, hitEnemy(battle, dhpt, enemy) / before, 0.03, "E6 aura applies while the Bondmate lives");

        ally.setShield(0);
        battle.applyDamage(ally, new Damage(enemy, ally, DamageElement.PHYSICAL, DamageType.NORMAL, 1_000_000));
        battle.processRequests();
        Assertions.assertTrue(ally.isDeath(), "precondition: the Bondmate fell");
        Assertions.assertTrue(dragon.isDeath(), "the Souldragon disappears when its Bondmate is knocked down");
        Assertions.assertFalse(enemy.getBuffManager().hasState("char:1414/comrade_vulnerability"),
                "E6's aura ends with the fallen Bondmate");
        Assertions.assertEquals(1.0, hitEnemy(battle, dhpt, enemy) / before, 0.03,
                "the enemy takes only the baseline damage again after the Bondmate dies");
    }

    @Test
    public void theSouldragonLeavesWhenDanHengFallsAndTheBondmateMarkIsRemoved() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(4);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(hugeEnemy()), BattleFixture.seeded());
        double baselineAttack = ally.getAttribute(AttributeType.ATTACK).get();
        castSkill(battle, dhpt, ally);
        Summon dragon = battle.summonOf(dhpt);
        Assertions.assertTrue(dragon != null && ally.getBuffManager().hasState(COMRADE));
        Assertions.assertTrue(ally.getAttribute(AttributeType.ATTACK).get() > baselineAttack);

        dhpt.setShield(0);
        battle.applyDamage(dhpt, new Damage(ally, dhpt, DamageElement.WIND, DamageType.NORMAL, 1_000_000));
        battle.processRequests();
        Assertions.assertTrue(dhpt.isDeath(), "precondition: Dan Heng fell");
        Assertions.assertTrue(dragon.isDeath(), "the Souldragon disappears with its summoner");
        Assertions.assertFalse(ally.getBuffManager().hasState(COMRADE),
                "RemoveWhenCasterDead: the Bondmate mark ends when Dan Heng falls");
        Assertions.assertFalse(ally.getBuffManager().hasState("char:1414/empyrean_blessing"),
                "the Bound-mate-only trace buff no longer applies");
        Assertions.assertEquals(baselineAttack, ally.getAttribute(AttributeType.ATTACK).get(), 1e-5,
                "without the Bondmate mark, Shenxiu's 15% attack is gone");
    }

    private static double hitEnemy(Battle battle, CanHit attacker, Enemy enemy) {
        double before = enemy.getCurrentHp();
        battle.applyDamage(enemy, new Damage(attacker, enemy, DamageElement.PHYSICAL, DamageType.NORMAL, 1000));
        battle.processRequests();
        return before - enemy.getCurrentHp();
    }

    private static List<Double> bases(List<Damage> instances) {
        return instances.stream().map(Damage::getSkillBaseValue).sorted(Comparator.naturalOrder()).toList();
    }

    private static void assertEqualsAnyOrder(List<Double> shares, List<Double> actualBases, double attack, String message) {
        Assertions.assertEquals(shares.size(), actualBases.size(), message + " (instance count)");
        List<Double> expected = shares.stream().map(share -> share * attack).sorted().toList();
        for (int i = 0; i < expected.size(); i++) {
            Assertions.assertEquals(expected.get(i), actualBases.get(i), 0.02 * attack,
                    message + " (sorted base share " + shares.get(i) + ")");
        }
    }

    private static List<Damage> byAttacker(List<Damage> observed, CanHit who) {
        return observed.stream().filter(d -> d.getAttacker() == who).toList();
    }

    private static Enemy hugeEnemy() {
        return Enemy.fromAttributes("Souldragon target", 100_000_000, 100, 100, 100);
    }

    private static double rowValue(Character character, SkillType slot, int index) {
        Skill skill = character.getSkills().get(slot);
        return skill.getData().getSkills().get(character.skillLevel(skill) - 1).get(index);
    }

    private static void castSkill(Battle battle, Character who, Character target) {
        battle.castImmediate(who.getSkills().get(SkillType.SKILL), who, List.of(target));
        battle.processRequests();
    }

    private static void takeTurn(Battle battle, CanHit actor) {
        battle.setCurrentMove(new Signal(actor));
        battle.beforeMove();
        battle.processRequests();
        battle.afterMove();
    }

    private static double remaining(Battle battle, CanHit unit) {
        for (Signal signal : battle.queue().snapshot()) {
            if (signal.getCanHit() == unit) {
                return battle.queue().getTimeRemaining(signal);
            }
        }
        throw new AssertionError("unit is not on the action order: " + unit.getName());
    }
}
