package com.laosun.aluminium.test.content.characters.dahlia;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.StubEnemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TestTurns;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1321 The Dahlia (大丽花): every clause her file carries beyond the damage rows - the Talent's energy and
 * 【共舞者】 pairing (and its repair), the Skill's zone, the Ultimate's 【败谢】 with every partner's weakness,
 * the Talent follow-up and its two Eidolon tiers, the three traces, the technique, and Eidolons 1 / 2 / 4 / 6.
 *
 * <p>Every case states both halves: the clause does nothing when its premise is absent, and lands on the stated
 * number when the premise holds.
 */
public class DahliaCompletionTest {
    private static final int DAHLIA = 1321;
    private static final int LEVEL = 80;
    private static final int WIND_ALLY = 1002;
    private static final int ICE_ALLY = 1001;
    private static final int FIRE_ALLY = 1003;

    private static final String DANCE_PARTNER = "char:1321/dance_partner";
    private static final String ZONE = "char:1321/zone";
    private static final String WITHERING = "char:1321/withering";
    private static final String TECHNIQUE_MARK = "internal:1321/technique_super_break";

    // ------------------------------------------------------------------ Talent: energy + pairing

    /**
     * 天赋: 「进入战斗时，大丽花恢复#4[i]点能量，并使自身和另一位开战的队友共同成为【共舞者】」 - and the second
     * sentence's 「击破特攻最高的队友」 is what the pair falls back to when nobody started the fight.
     */
    @Test
    public void theTalentOpensWithEnergyAndThePartnerWhoStartedTheFight() {
        Character dahlia = dahlia(0);
        Character starter = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character boosted = CharacterFactory.create(ICE_ALLY, LEVEL);
        boosted.getAttribute(AttributeType.BREAKING_EFFECT).addModifier(DoubleValue.Modifier.pure(1.0));
        Enemy enemy = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, starter, boosted), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(starter, enemy);
        battle.startBattle();
        battle.processRequests();
        double regen = dahlia.getAttribute(AttributeType.ENERGY_REGENERATION_RATE).get();
        System.out.println("[1321] energy=" + dahlia.getCurrentEnergy() + " regen=" + regen
                + " self=" + dahlia.getBuffManager().hasState(DANCE_PARTNER)
                + " starter=" + starter.getBuffManager().hasState(DANCE_PARTNER)
                + " boosted=" + boosted.getBuffManager().hasState(DANCE_PARTNER));
        Assertions.assertEquals(35 * (1 + regen), dahlia.getCurrentEnergy(), 1e-6,
                "「进入战斗时，大丽花恢复#4[i]点能量」= 35 (through her own energy regeneration)");
        Assertions.assertTrue(dahlia.getBuffManager().hasState(DANCE_PARTNER), "「使自身…成为【共舞者】」");
        Assertions.assertTrue(starter.getBuffManager().hasState(DANCE_PARTNER),
                "「…和另一位开战的队友共同成为【共舞者】」: the teammate who started the fight");
        Assertions.assertFalse(boosted.getBuffManager().hasState(DANCE_PARTNER),
                "…even though the other teammate has the higher Break Effect");

        Character alone = dahlia(0);
        Character quiet = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character higher = CharacterFactory.create(ICE_ALLY, LEVEL);
        higher.getAttribute(AttributeType.BREAKING_EFFECT).addModifier(DoubleValue.Modifier.pure(1.0));
        Battle noStarter = BattleFixture.started(List.of(alone, quiet, higher), List.of(enemy()),
                BattleFixture.alwaysRoll(0.9999));
        noStarter.processRequests();
        System.out.println("[1321] no starter: quiet=" + quiet.getBuffManager().hasState(DANCE_PARTNER)
                + " higher=" + higher.getBuffManager().hasState(DANCE_PARTNER));
        Assertions.assertTrue(alone.getBuffManager().hasState(DANCE_PARTNER), "she is always a 【共舞者】 herself");
        Assertions.assertTrue(higher.getBuffManager().hasState(DANCE_PARTNER),
                "with nobody starting the fight the opening pick immediately pairs her with the highest Break Effect teammate");
        Assertions.assertFalse(quiet.getBuffManager().hasState(DANCE_PARTNER),
                "…and not with the other one");

        // Two teammates declared map attacks, and the second was made the higher Break Effect one. The raw opening
        // selection is capped at one ("MaxNumber=1"): the first declared other starter is the partner, not everybody
        // and not a later higher-Break-Effect teammate.
        Character capped = dahlia(0);
        Character firstStarter = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character secondStarter = CharacterFactory.create(ICE_ALLY, LEVEL);
        secondStarter.getAttribute(AttributeType.BREAKING_EFFECT).addModifier(DoubleValue.Modifier.pure(1.0));
        Enemy cappedEnemy = enemy();
        Battle twoStarters = BattleFixture.battle(List.of(capped, firstStarter, secondStarter), List.of(cappedEnemy),
                BattleFixture.alwaysRoll(0.9999));
        twoStarters.declareMapAttack(firstStarter, cappedEnemy);
        twoStarters.declareMapAttack(secondStarter, cappedEnemy);
        twoStarters.startBattle();
        twoStarters.processRequests();
        Assertions.assertTrue(firstStarter.getBuffManager().hasState(DANCE_PARTNER),
                "the first other teammate who started the fight is the one partner");
        Assertions.assertFalse(secondStarter.getBuffManager().hasState(DANCE_PARTNER),
                "a second map attacker is not a second partner");
    }

    /**
     * 天赋: 「每当场上不存在另一位【共舞者】时，使自身和击破特攻最高的队友共同成为【共舞者】」.
     */
    @Test
    public void thePairIsRepairedWhenNoOtherPartnerStands() {
        Character dahlia = dahlia(0);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character other = CharacterFactory.create(ICE_ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(dahlia, partner, other), List.of(enemy()),
                BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        double partnerBreak = partner.getAttribute(AttributeType.BREAKING_EFFECT).get();
        double otherBreak = other.getAttribute(AttributeType.BREAKING_EFFECT).get();

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, partner, partner, 0, 0));
        battle.processRequests();
        Character expected = partnerBreak >= otherBreak ? partner : other;
        Character notExpected = expected == partner ? other : partner;
        System.out.println("[1321] repair: break effect partner=" + partnerBreak + " other=" + otherBreak
                + " chosen=" + expected.getName()
                + " chosenHas=" + expected.getBuffManager().hasState(DANCE_PARTNER)
                + " otherHas=" + notExpected.getBuffManager().hasState(DANCE_PARTNER));
        Assertions.assertTrue(expected.getBuffManager().hasState(DANCE_PARTNER),
                "「使自身和击破特攻最高的队友共同成为【共舞者】」");
        Assertions.assertFalse(notExpected.getBuffManager().hasState(DANCE_PARTNER),
                "only the highest Break Effect teammate joins");

        Character second = dahlia(0);
        Character partner2 = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character other2 = CharacterFactory.create(ICE_ALLY, LEVEL);
        Enemy enemy2 = enemy();
        Battle paired = BattleFixture.battle(List.of(second, partner2, other2), List.of(enemy2),
                BattleFixture.alwaysRoll(0.9999));
        paired.declareMapAttack(partner2, enemy2);
        paired.startBattle();
        paired.processRequests();
        paired.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, partner2, partner2, 0, 0));
        paired.processRequests();
        Assertions.assertFalse(other2.getBuffManager().hasState(DANCE_PARTNER),
                "「每当场上不存在另一位【共舞者】时」 - with a partner standing, nothing is added");
    }

    // ------------------------------------------------------------------ Skill: the zone

    /**
     * 战技: 「开启结界，持续#2[i]回合…结界持续期间，我方全体的弱点击破效率提高#3[i]%」.
     */
    @Test
    public void theSkillOpensAThreeTurnZoneAndBoostsTheWholeSide() {
        Character dahlia = dahlia(0);
        Character ally = CharacterFactory.create(WIND_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.started(List.of(dahlia, ally), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        Assertions.assertFalse(dahlia.getBuffManager().hasState(ZONE), "nothing before the cast");
        Assertions.assertEquals(0.0, ally.getBuffManager().toughnessBoost(), 1e-9, "no boost before the cast");

        battle.castImmediate(dahlia.getSkills().get(SkillType.SKILL), dahlia, List.of(enemy));
        battle.processRequests();
        System.out.println("[1321] zone boost ally=" + ally.getBuffManager().toughnessBoost()
                + " boost self=" + dahlia.getBuffManager().toughnessBoost());
        Assertions.assertTrue(dahlia.getBuffManager().hasState(ZONE), "「开启结界」");
        Assertions.assertEquals(0.5, ally.getBuffManager().toughnessBoost(), 1e-9,
                "「我方全体的弱点击破效率提高#3[i]%」= 50% reaches a teammate");
        Assertions.assertEquals(0.5, dahlia.getBuffManager().toughnessBoost(), 1e-9, "…and her");

        battle.castImmediate(dahlia.getSkills().get(SkillType.SKILL), dahlia, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(0.5, ally.getBuffManager().toughnessBoost(), 1e-9,
                "reopening the same Zone refreshes its named efficiency boost instead of stacking 50% into 100%");

        // 「持续 3 回合」: it survives two of her own turns and is gone after the third.
        TestTurns.take(battle, dahlia);
        Assertions.assertTrue(dahlia.getBuffManager().hasState(ZONE), "still up after her first turn");
        TestTurns.take(battle, dahlia);
        Assertions.assertTrue(dahlia.getBuffManager().hasState(ZONE), "still up after her second turn");
        TestTurns.take(battle, dahlia);
        System.out.println("[1321] zone after her third turn=" + dahlia.getBuffManager().hasState(ZONE));
        Assertions.assertFalse(dahlia.getBuffManager().hasState(ZONE), "「持续#2[i]回合」= 3 of her turns");
    }

    // ------------------------------------------------------------------ Ultimate: 【败谢】

    /**
     * 终结技: 「使敌方全体陷入【败谢】状态，持续#2[i]回合…【败谢】状态下，敌方目标防御力降低#3[i]%，
     * 并且会被添加所有【共舞者】属性的弱点」.
     */
    @Test
    public void theUltimateWithersEveryEnemyAndAddsEveryPartnersWeakness() {
        Character dahlia = dahlia(0);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character other = CharacterFactory.create(ICE_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, partner, other), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(partner, enemy);
        battle.startBattle();
        battle.processRequests();
        double defenceBefore = enemy.getAttribute(AttributeType.DEFENCE).get();
        int weaknessesBefore = enemy.weaknessCount();
        Assertions.assertFalse(enemy.isWeakTo(DamageElement.FIRE), "precondition: no Fire weakness yet");
        Assertions.assertFalse(enemy.isWeakTo(DamageElement.WIND), "precondition: no Wind weakness yet");

        dahlia.setCurrentEnergy(dahlia.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(dahlia, List.of(enemy)), "the Ultimate is cast at full energy");
        battle.processRequests();
        double defenceAfter = enemy.getAttribute(AttributeType.DEFENCE).get();
        System.out.println("[1321] defence " + defenceBefore + " -> " + defenceAfter
                + " ratio=" + (defenceAfter / defenceBefore)
                + " weaknesses " + weaknessesBefore + " -> " + enemy.weaknessCount());
        Assertions.assertTrue(enemy.getBuffManager().hasState(WITHERING), "「使敌方全体陷入【败谢】状态」");
        Assertions.assertEquals(0.82, defenceAfter / defenceBefore, 1e-6,
                "「【败谢】状态下，敌方目标防御力降低#3[i]%」= 18%");
        Assertions.assertTrue(enemy.isWeakTo(DamageElement.FIRE), "her own element is a 【共舞者】 element");
        Assertions.assertTrue(enemy.isWeakTo(DamageElement.WIND), "so is her partner's");
        Assertions.assertFalse(enemy.isWeakTo(DamageElement.ICE),
                "a teammate who is not a 【共舞者】 contributes no weakness");
        Assertions.assertEquals(weaknessesBefore + 2, enemy.weaknessCount(),
                "two real insertions; an element the enemy already has is not inserted twice");

        // 「持续 4 回合」: three of the enemy's own turns leave it up, the fourth ends it.
        for (int turn = 1; turn <= 3; turn++) {
            TestTurns.take(battle, enemy);
            Assertions.assertTrue(enemy.getBuffManager().hasState(WITHERING),
                    "【败谢】 is still up after the enemy's turn " + turn);
        }
        TestTurns.take(battle, enemy);
        System.out.println("[1321] withering after its 4th turn=" + enemy.getBuffManager().hasState(WITHERING));
        Assertions.assertFalse(enemy.getBuffManager().hasState(WITHERING), "「持续#2[i]回合」= 4 of its turns");

        Character alone = dahlia(0);
        Enemy untouched = enemy();
        Battle noCast = BattleFixture.started(List.of(alone), List.of(untouched), BattleFixture.alwaysRoll(0.9999));
        noCast.processRequests();
        Assertions.assertFalse(untouched.getBuffManager().hasState(WITHERING), "control: without the Ultimate, no 【败谢】");
        Assertions.assertEquals(defenceBefore, untouched.getAttribute(AttributeType.DEFENCE).get(), 1e-6,
                "control: the defence is untouched");
    }

    // ------------------------------------------------------------------ Talent follow-up

    /**
     * 天赋: 「敌方目标受到另一位【共舞者】攻击后，大丽花发动追加攻击，造成#2[i]次伤害，每次对敌方随机单体造成
     * 等同于大丽花#1[i]%攻击力的火属性伤害…该效果每回合最多触发1次」.
     */
    @Test
    public void theOtherPartnersAttackLaunchesFiveFollowUpHitsOncePerTurn() {
        Character dahlia = dahlia(0);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character other = CharacterFactory.create(ICE_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, partner, other), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(partner, enemy);
        battle.startBattle();
        battle.processRequests();
        List<Damage> hits = hitsBy(battle, dahlia);
        double attack = dahlia.getAttribute(AttributeType.ATTACK).get();

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, partner, enemy, 1, 0));
        battle.processRequests();
        System.out.println("[1321] follow-up hits=" + hits.size()
                + " types=" + hits.stream().map(Damage::getType).distinct().toList()
                + " elements=" + hits.stream().map(Damage::getElement).distinct().toList()
                + " base=" + hits.getFirst().getSkillBaseValue() + " atk=" + attack);
        Assertions.assertEquals(5, hits.size(), "「造成#2[i]次伤害」= 5");
        Assertions.assertTrue(hits.stream().allMatch(d -> d.getType() == DamageType.ADDITIONAL),
                "a follow-up attack is ADDITIONAL damage");
        Assertions.assertTrue(hits.stream().allMatch(d -> d.getElement() == DamageElement.FIRE),
                "「火属性伤害」");
        Assertions.assertEquals(0.3, hits.getFirst().getSkillBaseValue() / attack, 1e-6,
                "「等同于大丽花#1[i]%攻击力」= 30%");

        hits.clear();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, partner, enemy, 1, 0));
        battle.processRequests();
        Assertions.assertEquals(0, hits.size(), "「该效果每回合最多触发1次」");

        TestTurns.take(battle, dahlia);
        hits.clear();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, other, enemy, 1, 0));
        battle.processRequests();
        Assertions.assertEquals(0, hits.size(), "an attacker who is not a 【共舞者】 launches nothing");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, partner, enemy, 1, 0));
        battle.processRequests();
        Assertions.assertEquals(5, hits.size(), "after her own turn the limit is spent again");
    }

    /**
     * 行迹 致哀，故人: 「施放天赋的追加攻击时，为我方恢复1个战技点，该效果每施放2次天赋的追加攻击可触发1次」.
     */
    @Test
    public void everySecondFollowUpReturnsOneSkillPoint() {
        Character dahlia = dahlia(0);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, partner), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(partner, enemy);
        battle.startBattle();
        battle.processRequests();
        int before = battle.getSkillPoints();

        followUp(battle, dahlia, partner, enemy);
        System.out.println("[1321] after 1 follow-up points=" + battle.getSkillPoints() + " (from " + before + ")");
        Assertions.assertEquals(before, battle.getSkillPoints(), "one cast is not two");
        followUp(battle, dahlia, partner, enemy);
        System.out.println("[1321] after 2 follow-ups points=" + battle.getSkillPoints());
        Assertions.assertEquals(before + 1, battle.getSkillPoints(),
                "「该效果每施放2次天赋的追加攻击可触发1次」");
        followUp(battle, dahlia, partner, enemy);
        followUp(battle, dahlia, partner, enemy);
        Assertions.assertEquals(before + 2, battle.getSkillPoints(), "the third and fourth casts pay again");
    }

    // ------------------------------------------------------------------ traces

    /**
     * 行迹 又一场葬礼: 「当大丽花受到队友提供的治疗效果或护盾时，再次触发该效果…单个回合内不可重复触发」.
     *
     * <p>Heal then shield in the same turn is one trigger, because the raw config uses one shared cooldown marker for
     * both events. A new turn opens the allowance again, and the retrigger reads her current Break Effect rather than
     * freezing the opening value.
     */
    @Test
    public void aTeammateHealAndShieldShareOnePerTurnTrigger() {
        Character dahlia = dahlia(0);
        Character healer = CharacterFactory.create(WIND_ALLY, LEVEL);
        Enemy enemy = enemy();
        double allyBase = healer.getAttribute(AttributeType.BREAKING_EFFECT).get();
        Battle battle = BattleFixture.started(List.of(dahlia, healer), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        double dahliaBefore = dahlia.getAttribute(AttributeType.BREAKING_EFFECT).get();
        double afterOpening = healer.getAttribute(AttributeType.BREAKING_EFFECT).get();
        Assertions.assertEquals(0.24 * dahliaBefore + 0.5, afterOpening - allyBase, 1e-6,
                "the opening trace gives one turn of 24% of her Break Effect + 50%");
        dahlia.takeDamage(dahlia.getMaxHp() * 0.5);

        // Raise her Break Effect first so a retrigger is distinguishable from the identical opening buff.
        dahlia.getAttribute(AttributeType.BREAKING_EFFECT).addModifier(DoubleValue.Modifier.pure(1.0));
        battle.heal(healer, dahlia, 100);
        battle.processRequests();
        double afterHeal = healer.getAttribute(AttributeType.BREAKING_EFFECT).get();
        Assertions.assertEquals(0.24, afterHeal - afterOpening, 1e-6,
                "a teammate heal retriggers the trace at her current Break Effect");

        // Changing her own Break Effect makes a second, forbidden trigger visible in the teammate's frozen share.
        dahlia.getAttribute(AttributeType.BREAKING_EFFECT).addModifier(DoubleValue.Modifier.pure(1.0));
        battle.grantShield(healer, dahlia, 500);
        battle.processRequests();
        Assertions.assertEquals(afterHeal, healer.getAttribute(AttributeType.BREAKING_EFFECT).get(), 1e-9,
                "a shield in the same turn does not trigger again: heal and shield share the single per-turn limit");

        TestTurns.take(battle, dahlia);
        battle.grantShield(healer, dahlia, 500);
        battle.processRequests();
        Assertions.assertEquals(0.24, healer.getAttribute(AttributeType.BREAKING_EFFECT).get() - afterHeal, 1e-6,
                "after her next turn starts the shield can retrigger it with the new Break Effect");
    }

    /**
     * 行迹 弃旧，恋新: 「我方目标为敌方目标添加弱点时，速度提高30%，持续2回合。若我方火属性角色施放攻击期间
     * 添加过弱点，则攻击后对每个添加弱点的目标额外造成20点火属性固定削韧，并恢复10%能量上限的能量」.
     */
    @Test
    public void addingAWeaknessSpeedsTheAdderUpAndAFireAdderCutsToughness() {
        Character dahlia = dahlia(0);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character iceAlly = CharacterFactory.create(ICE_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, partner, iceAlly), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(partner, enemy);
        battle.startBattle();
        battle.processRequests();

        // Control: a non-Fire ally adds a weakness - speed only, no toughness cut, no energy.
        double iceSpeedBefore = iceAlly.getAttribute(AttributeType.SPEED).get();
        double iceEnergyBefore = iceAlly.getCurrentEnergy();
        double stanceBefore = enemy.getStance();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.WEAKNESS_ADDED, iceAlly, enemy, 0, 0));
        battle.processRequests();
        System.out.println("[1321] non-Fire adder speed ratio="
                + (iceAlly.getAttribute(AttributeType.SPEED).get() / iceSpeedBefore)
                + " stance " + stanceBefore + " -> " + enemy.getStance()
                + " energy " + iceEnergyBefore + " -> " + iceAlly.getCurrentEnergy());
        Assertions.assertEquals(1.3, iceAlly.getAttribute(AttributeType.SPEED).get() / iceSpeedBefore, 1e-6,
                "「我方目标为敌方目标添加弱点时，速度提高30%」");
        Assertions.assertEquals(stanceBefore, enemy.getStance(), 1e-9,
                "a non-Fire adder cuts no toughness");
        Assertions.assertEquals(iceEnergyBefore, iceAlly.getCurrentEnergy(), 1e-9,
                "…and gains no energy");

        // The real thing: her Ultimate inserts two weaknesses (her Fire and her partner's Wind).
        double speedBefore = dahlia.getAttribute(AttributeType.SPEED).get();
        dahlia.setCurrentEnergy(dahlia.getMaxEnergy());
        Assertions.assertTrue(battle.castUltra(dahlia, List.of(enemy)));
        battle.processRequests();
        double stanceAfter = enemy.getStance();
        System.out.println("[1321] fire adder: stance " + stanceBefore + " -> " + stanceAfter
                + " speed " + speedBefore + " -> " + dahlia.getAttribute(AttributeType.SPEED).get());
        Assertions.assertEquals(40.0, stanceBefore - stanceAfter, 1e-6,
                "「对每个添加弱点的目标额外造成20点火属性固定削韧」: two insertions = 40 points");
        Assertions.assertTrue(dahlia.getAttribute(AttributeType.SPEED).get() > speedBefore,
                "the speed half applies to her as well");
    }

    /**
     * The energy half of the same trace, measured on the adder itself: a Fire ally that adds a weakness gains
     * 10% of its own energy cap.
     */
    @Test
    public void aFireAdderRecoversTenPercentOfItsEnergyCap() {
        Character dahlia = dahlia(0);
        Character fireAlly = CharacterFactory.create(FIRE_ALLY, LEVEL);
        // The cut is Fire-typed fixed toughness, so it goes through the engine's one weakness rule: a target that is
        // not weak to Fire loses nothing.
        Enemy enemy = enemyWeakTo(DamageElement.FIRE);
        Battle battle = BattleFixture.started(List.of(dahlia, fireAlly), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        double energyBefore = fireAlly.getCurrentEnergy();
        double stanceBefore = enemy.getStance();

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.WEAKNESS_ADDED, fireAlly, enemy, 0, 0));
        battle.processRequests();
        double gain = fireAlly.getCurrentEnergy() - energyBefore;
        System.out.println("[1321] fire ally energy " + energyBefore + " -> " + fireAlly.getCurrentEnergy()
                + " max=" + fireAlly.getMaxEnergy() + " stance " + stanceBefore + " -> " + enemy.getStance());
        Assertions.assertEquals(0.1 * fireAlly.getMaxEnergy(), gain, 1e-6,
                "「并恢复10%能量上限的能量」");
        Assertions.assertEquals(20.0, stanceBefore - enemy.getStance(), 1e-6,
                "「额外造成20点火属性固定削韧」");
    }

    // ------------------------------------------------------------------ Eidolon 1

    /**
     * 星魂 1: 「天赋为【共舞者】提供的超击破伤害倍率对我方全体角色生效，其中【共舞者】的倍率额外提高#4[i]%」.
     */
    @Test
    public void eidolonOneGivesEveryAllyTheSuperBreakAndRaisesThePartnersShare() {
        double partnerE0 = superBreakOf(0, true);
        double partnerE1 = superBreakOf(1, true);
        double otherE0 = superBreakOf(0, false);
        double otherE1 = superBreakOf(1, false);
        System.out.println("[1321] super break partner E0=" + partnerE0 + " E1=" + partnerE1
                + " other E0=" + otherE0 + " E1=" + otherE1);
        Assertions.assertTrue(partnerE0 > 0, "a 【共舞者】 attacking a broken target converts its toughness");
        Assertions.assertEquals(1.0 / 0.6, partnerE1 / partnerE0, 1e-6,
                "「【共舞者】的倍率额外提高#4[i]%」: 60% -> 100%");
        Assertions.assertEquals(0.0, otherE0, 1e-9, "at E0 only 【共舞者】 convert");
        Assertions.assertEquals(0.6, otherE1 / partnerE1, 1e-6,
                "「…对我方全体角色生效」: a teammate who is not a 【共舞者】 gets the 60% (the partner's E1 share is 100%)");
    }

    /**
     * 星魂 1: 「【共舞者】施放攻击后，对受到攻击的敌方目标额外造成等同于其韧性上限#1[i]%的固定削韧
     * （至少#2[i]点，至多#3[i]点）。该效果每个敌方目标只能触发1次」.
     */
    @Test
    public void eidolonOneCutsAQuarterOfTheToughnessBarOncePerTarget() {
        Character dahlia = dahlia(1);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character other = CharacterFactory.create(ICE_ALLY, LEVEL);
        Enemy first = enemy();
        Enemy second = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, partner, other), List.of(first, second),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(partner, first);
        battle.startBattle();
        battle.processRequests();
        double max = first.maxToughness();
        double expected = Math.max(10, Math.min(300, max * 0.25));
        double firstBefore = first.getStance();
        double secondBefore = second.getStance();

        // She is a 【共舞者】 herself, and her own attack launches no follow-up (that needs the OTHER partner).
        strike(battle, dahlia, first);
        System.out.println("[1321] E1 fixed toughness max=" + max + " expected=" + expected
                + " first " + firstBefore + " -> " + first.getStance()
                + " second " + secondBefore + " -> " + second.getStance());
        Assertions.assertEquals(expected, firstBefore - first.getStance(), 1e-6,
                "「等同于其韧性上限#1[i]%的固定削韧（至少#2[i]点，至多#3[i]点）」");
        Assertions.assertEquals(secondBefore, second.getStance(), 1e-9, "only the enemy that was attacked");

        double afterFirstHit = first.getStance();
        strike(battle, dahlia, first);
        Assertions.assertEquals(afterFirstHit, first.getStance(), 1e-9,
                "「该效果每个敌方目标只能触发1次」");
        strike(battle, dahlia, second);
        Assertions.assertEquals(expected, secondBefore - second.getStance(), 1e-6,
                "a different enemy target has its own allowance");

        // The other 【共舞者】 attacking: her follow-up lands on the same enemy, and the once-per-target
        // allowance still allows exactly one cut.
        Enemy single = enemy();
        Character dahlia2 = dahlia(1);
        Character partner2 = CharacterFactory.create(WIND_ALLY, LEVEL);
        Battle oneEnemy = BattleFixture.battle(List.of(dahlia2, partner2), List.of(single),
                BattleFixture.alwaysRoll(0.9999));
        oneEnemy.declareMapAttack(partner2, single);
        oneEnemy.startBattle();
        oneEnemy.processRequests();
        double singleBefore = single.getStance();
        strike(oneEnemy, partner2, single);
        System.out.println("[1321] partner attack: " + singleBefore + " -> " + single.getStance());
        Assertions.assertEquals(expected, singleBefore - single.getStance(), 1e-6,
                "the other 【共舞者】's attack triggers it, and the follow-up does not cut it a second time");

        // Control: a teammate who is not a 【共舞者】 attacks, so neither the clause nor the follow-up fires.
        Enemy quiet = enemy();
        Character dahlia3 = dahlia(1);
        Character partner3 = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character other3 = CharacterFactory.create(ICE_ALLY, LEVEL);
        Battle nonPartner = BattleFixture.battle(List.of(dahlia3, partner3, other3), List.of(quiet),
                BattleFixture.alwaysRoll(0.9999));
        nonPartner.declareMapAttack(partner3, quiet);
        nonPartner.startBattle();
        nonPartner.processRequests();
        double quietBefore = quiet.getStance();
        strike(nonPartner, other3, quiet);
        Assertions.assertEquals(quietBefore, quiet.getStance(), 1e-9,
                "an attacker who is not a 【共舞者】 cuts nothing");

        Character e0 = dahlia(0);
        Enemy e0Enemy = enemy();
        Battle atE0 = BattleFixture.started(List.of(e0), List.of(e0Enemy), BattleFixture.alwaysRoll(0.9999));
        atE0.processRequests();
        double e0Before = e0Enemy.getStance();
        strike(atE0, e0, e0Enemy);
        System.out.println("[1321] E0 stance " + e0Before + " -> " + e0Enemy.getStance());
        Assertions.assertEquals(e0Before, e0Enemy.getStance(), 1e-9, "E0 has no fixed toughness clause");
    }

    // ------------------------------------------------------------------ Eidolon 2 / 4 / 6

    /**
     * 星魂 2: 「大丽花在场时，敌方全体全属性抗性降低20%。敌方目标入场时，立即陷入【败谢】状态，持续3回合」.
     */
    @Test
    public void eidolonTwoLowersAllResistancesAndWithersNewcomers() {
        Character dahlia = dahlia(2);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.started(List.of(dahlia, partner), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        System.out.println("[1321] E2 res reduction="
                + enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION).get());
        Assertions.assertEquals(0.2, enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION).get(), 1e-9,
                "「敌方全体全属性抗性降低20%」");
        Assertions.assertTrue(enemy.getBuffManager().hasState(WITHERING),
                "E2's raw OnEnterBattle applies the same Wilt to the opening enemies");
        Assertions.assertTrue(enemy.isWeakTo(DamageElement.FIRE) && enemy.isWeakTo(DamageElement.WIND),
                "the opening Wilt carries every Dance Partner's weakness, not just its name");

        Enemy newcomer = enemy();
        // addCombatant, not addEnemy: the latter deliberately leaves the newcomer off the action bar, and a state
        // with 「持续 3 回合」 is only ticked by the holder's own turns.
        battle.addCombatant(newcomer);
        battle.processRequests();
        Assertions.assertTrue(newcomer.getBuffManager().hasState(WITHERING),
                "「敌方目标入场时，立即陷入【败谢】状态」");
        Assertions.assertTrue(newcomer.isWeakTo(DamageElement.FIRE) && newcomer.isWeakTo(DamageElement.WIND),
                "an entering enemy's Wilt implants every current Dance Partner's weakness");
        Assertions.assertEquals(0.2, newcomer.getAttribute(AttributeType.RESISTANCE_REDUCTION).get(), 1e-9,
                "E2's field-wide resistance reduction reaches a later entrant too");
        TestTurns.take(battle, newcomer);
        TestTurns.take(battle, newcomer);
        Assertions.assertTrue(newcomer.getBuffManager().hasState(WITHERING), "「持续3回合」: two turns in");
        TestTurns.take(battle, newcomer);
        System.out.println("[1321] newcomer withering after 3 turns="
                + newcomer.getBuffManager().hasState(WITHERING));
        Assertions.assertFalse(newcomer.getBuffManager().hasState(WITHERING), "…and gone after the third");

        Character e0 = dahlia(0);
        Enemy e0Enemy = enemy();
        Battle quiet = BattleFixture.started(List.of(e0, CharacterFactory.create(WIND_ALLY, LEVEL)),
                List.of(e0Enemy), BattleFixture.alwaysRoll(0.9999));
        quiet.processRequests();
        Assertions.assertEquals(0.0, e0Enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION).get(), 1e-9,
                "E0 lowers nothing");
        Assertions.assertFalse(e0Enemy.getBuffManager().hasState(WITHERING),
                "control: E0 does not open the fight with Wilt");
        Assertions.assertFalse(e0Enemy.isWeakTo(DamageElement.FIRE),
                "control: E0 does not implant the partner's weakness at battle start");
    }

    /**
     * 星魂 4: 「天赋的追加攻击的伤害次数增加#3[i]次，施放时使敌方全体目标受到的伤害提高#1[i]%，持续#2[i]回合」.
     */
    @Test
    public void eidolonFourAddsFiveHitsAndMarksEveryEnemy() {
        FollowUpReading marked = followUpReading(4);
        FollowUpReading plain = followUpReading(3);
        System.out.println("[1321] E4 first hit=" + marked.firstHit() + " E3 first hit=" + plain.firstHit()
                + " ratio=" + (marked.firstHit() / plain.firstHit())
                + " ; later ally hit ratio=" + (marked.partnerHitAfter() / plain.partnerHitAfter()));
        Assertions.assertEquals(1.12, marked.firstHit() / plain.firstHit(), 1e-6,
                "「施放时使敌方全体目标受到的伤害提高12%」 lands before the follow-up's own hits (raw OnStart[0])");
        Assertions.assertEquals(1.12, marked.partnerHitAfter() / plain.partnerHitAfter(), 1e-6,
                "「施放时使敌方全体目标受到的伤害提高#1[i]%」= 12%");
    }

    /**
     * 星魂 6: 「【共舞者】的击破特攻提高#1[i]%」与「施放天赋的追加攻击时，使所有【共舞者】下一次行动提前#2[i]%」.
     */
    @Test
    public void eidolonSixRaisesThePartnersBreakEffectAndAdvancesThem() {
        Character dahlia = dahlia(6);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character other = CharacterFactory.create(ICE_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, partner, other), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(partner, enemy);
        battle.startBattle();
        battle.processRequests();
        double partnerAtE6 = partner.getAttribute(AttributeType.BREAKING_EFFECT).get();
        double otherAtE6 = other.getAttribute(AttributeType.BREAKING_EFFECT).get();

        Character dahlia5 = dahlia(5);
        Character partner5 = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character other5 = CharacterFactory.create(ICE_ALLY, LEVEL);
        Enemy enemy5 = enemy();
        Battle atE5 = BattleFixture.battle(List.of(dahlia5, partner5, other5), List.of(enemy5),
                BattleFixture.alwaysRoll(0.9999));
        atE5.declareMapAttack(partner5, enemy5);
        atE5.startBattle();
        atE5.processRequests();
        double partnerAtE5 = partner5.getAttribute(AttributeType.BREAKING_EFFECT).get();
        double otherAtE5 = other5.getAttribute(AttributeType.BREAKING_EFFECT).get();
        System.out.println("[1321] E6 break effect partner " + partnerAtE5 + " -> " + partnerAtE6
                + " other " + otherAtE5 + " -> " + otherAtE6);
        Assertions.assertEquals(1.5, partnerAtE6 - partnerAtE5, 1e-6,
                "「【共舞者】的击破特攻提高#1[i]%」= +150 percentage points");
        Assertions.assertEquals(otherAtE5, otherAtE6, 1e-9, "a non-partner gets nothing");

        double waitBefore = remainingWait(battle, partner);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, partner, enemy, 1, 0));
        battle.processRequests();
        double waitAfter = remainingWait(battle, partner);
        System.out.println("[1321] E6 advance " + waitBefore + " -> " + waitAfter);
        Assertions.assertTrue(waitAfter < waitBefore,
                "「施放天赋的追加攻击时，使所有【共舞者】下一次行动提前#2[i]%」");
    }

    /**
     * 星魂 6 的另一半：中途换上来的【共舞者】也拿到那 +150%。
     */
    @Test
    public void eidolonSixGivesANewPartnerTheBreakEffectToo() {
        Character dahlia = dahlia(6);
        Character first = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character second = CharacterFactory.create(ICE_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, first, second), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(first, enemy);
        battle.startBattle();
        battle.processRequests();
        double secondBefore = second.getAttribute(AttributeType.BREAKING_EFFECT).get();

        // The partner dies, so the pair is repaired with the other teammate.
        first.takeDamage(first.getCurrentHp() + 1);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.DEATH, first, first, 0, 0));
        battle.processRequests();
        double secondAfter = second.getAttribute(AttributeType.BREAKING_EFFECT).get();
        System.out.println("[1321] new partner break effect " + secondBefore + " -> " + secondAfter
                + " partner=" + second.getBuffManager().hasState(DANCE_PARTNER));
        Assertions.assertTrue(second.getBuffManager().hasState(DANCE_PARTNER), "precondition: the pair was repaired");
        Assertions.assertEquals(1.5, secondAfter - secondBefore, 1e-6,
                "a 【共舞者】 paired mid-battle gets the same +150%");
    }

    // ------------------------------------------------------------------ technique

    /**
     * 秘技: 「大丽花立即开启战技的结界，并且对处于弱点击破状态的敌方目标，会将开战削韧值转化为1次#2[i]%的超击破伤害」.
     */
    @Test
    public void theTechniqueOpensTheZoneAndConvertsTheOpeningToughnessOnce() {
        Character dahlia = dahlia(0);
        Character ally = CharacterFactory.create(WIND_ALLY, LEVEL);
        // Weak to Fire, so her own toughness reduction really breaks the target - the clause only converts on a
        // target that is in the weakness-broken state.
        Enemy enemy = enemyWeakTo(DamageElement.FIRE);
        dahlia.getBuffManager().addBuff(new StateBuff("sys:technique", 1));
        Battle battle = BattleFixture.battle(List.of(dahlia, ally), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        battle.startBattle();
        battle.processRequests();
        System.out.println("[1321] technique zone=" + dahlia.getBuffManager().hasState(ZONE)
                + " mark=" + dahlia.getBuffManager().hasState(TECHNIQUE_MARK));
        Assertions.assertTrue(dahlia.getBuffManager().hasState(ZONE), "「大丽花立即开启战技的结界」");
        Assertions.assertEquals(0.5, ally.getBuffManager().toughnessBoost(), 1e-9,
                "the opening Zone is the Skill's full aura: the teammate's Weakness Break Efficiency rises too");
        Assertions.assertEquals(0.5, dahlia.getBuffManager().toughnessBoost(), 1e-9, "…and hers does");

        breakIt(battle, dahlia, enemy);
        List<Damage> hits = hitsBy(battle, dahlia);
        battle.castImmediate(dahlia.getSkills().get(SkillType.COMMON), dahlia, List.of(enemy));
        battle.processRequests();
        long converted = hits.stream().filter(d -> d.getType() == DamageType.SUPER_BREAK).count();
        System.out.println("[1321] technique super breaks=" + converted
                + " mark=" + dahlia.getBuffManager().hasState(TECHNIQUE_MARK));
        Assertions.assertEquals(2, converted,
                "the technique's one conversion plus her own 【共舞者】 conversion");
        Assertions.assertFalse(dahlia.getBuffManager().hasState(TECHNIQUE_MARK), "the one-shot mark is consumed");

        hits.clear();
        battle.castImmediate(dahlia.getSkills().get(SkillType.COMMON), dahlia, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(1, hits.stream().filter(d -> d.getType() == DamageType.SUPER_BREAK).count(),
                "「1次」: the second attack converts only her own 【共舞者】 share");

        Character plain = dahlia(0);
        Enemy plainEnemy = enemy();
        Battle quiet = BattleFixture.battle(List.of(plain), List.of(plainEnemy), BattleFixture.alwaysRoll(0.9999));
        quiet.startBattle();
        quiet.processRequests();
        Assertions.assertFalse(plain.getBuffManager().hasState(ZONE), "control: no technique, no opening zone");
    }

    /**
     * The raw Dancer and Rank06 modifiers carry RemoveWhenCasterDead, and E2's aura is only active while she is on the
     * field. When she falls, the pair marker, her E6 Break Effect gift and the E2 resistance reduction all leave.
     */
    @Test
    public void dahliaFallingEndsThePairTheEidolonSixGiftAndHerAura() {
        Character dahlia = dahlia(6);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, partner), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(partner, enemy);
        battle.startBattle();
        battle.processRequests();
        Assertions.assertTrue(partner.getBuffManager().hasState(DANCE_PARTNER), "precondition: the pair is marked");
        Assertions.assertTrue(enemy.getBuffManager().hasState(WITHERING), "precondition: E2 opened with Wilt");
        Assertions.assertEquals(0.2, enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION).get(), 1e-9,
                "precondition: E2's aura is on the enemy");
        double partnerBreakBefore = partner.getAttribute(AttributeType.BREAKING_EFFECT).get();
        battle.castImmediate(dahlia.getSkills().get(SkillType.SKILL), dahlia, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(0.5, partner.getBuffManager().toughnessBoost(), 1e-9,
                "precondition: the Zone's named efficiency boost is on the teammate");

        dahlia.takeDamage(dahlia.getMaxHp() + 1);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.DEATH, dahlia, dahlia, 0, 0));
        battle.processRequests();
        System.out.println("[1321] after Dahlia falls: partnerMark="
                + partner.getBuffManager().hasState(DANCE_PARTNER)
                + " break delta=" + (partner.getAttribute(AttributeType.BREAKING_EFFECT).get() - partnerBreakBefore)
                + " res=" + enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION).get());
        Assertions.assertFalse(partner.getBuffManager().hasState(DANCE_PARTNER),
                "RemoveWhenCasterDead takes 【共舞者】 off the surviving teammate");
        Assertions.assertEquals(-1.5, partner.getAttribute(AttributeType.BREAKING_EFFECT).get() - partnerBreakBefore,
                1e-6, "the E6 +150% Break Effect modifier leaves with her");
        Assertions.assertEquals(0.0, enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION).get(), 1e-9,
                "E2's 'while she is on the field' resistance reduction ends when she is no longer on the field");
        Assertions.assertEquals(0.0, partner.getBuffManager().toughnessBoost(), 1e-9,
                "the Zone's named efficiency boost also leaves the teammate when the caster falls");
    }

    // ================================================================== helpers

    private static Character dahlia(int eidolon) {
        return CharacterFactory.create(DAHLIA, LEVEL, true, null, null, eidolon);
    }

    /**
     * An enemy with a real toughness bar, no weakness to Fire and no attack, so nothing in this file disturbs a
     * reading by accident.
     */
    private static Enemy enemy() {
        return enemyWeakTo(DamageElement.PHYSICAL);
    }

    /**
     * The same dummy with the weakness the judge needs - a toughness cut only lands when the target is weak to the
     * cutting element, and several clauses here are typed.
     */
    private static Enemy enemyWeakTo(DamageElement element) {
        return StubEnemy.named("dahlia-dummy")
                .withHealth(10_000_000)
                .withDefence(1000)
                .withAttack(0)
                .withToughness(1000)
                .weakTo(element)
                .build();
    }

    private static void breakIt(Battle battle, Character breaker, Enemy enemy) {
        battle.reduceToughness(breaker, enemy, breaker.getElement(), 9999);
    }

    private static List<Damage> hitsBy(Battle battle, Character who) {
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == who) {
                hits.add(damage);
            }
        });
        return hits;
    }

    /**
     * One follow-up: her own turn comes first (that is what spends the per-turn limit), then the other
     * 【共舞者】 attacks.
     */
    private static void followUp(Battle battle, Character dahlia, Character partner, Enemy enemy) {
        TestTurns.take(battle, dahlia);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, partner, enemy, 1, 0));
        battle.processRequests();
    }

    private static void strike(Battle battle, Character attacker, Enemy enemy) {
        battle.castImmediate(attacker.getSkills().get(SkillType.COMMON), attacker, List.of(enemy));
        battle.processRequests();
    }

    private record FollowUpReading(double firstHit, double partnerHitAfter) {
    }

    /**
     * Reads both the first follow-up hit and the partner's next hit after the follow-up. Comparing E4 with its E3
     * control also isolates whether the 12% vulnerability is present for the follow-up's own hits.
     */
    private static FollowUpReading followUpReading(int eidolon) {
        Character dahlia = dahlia(eidolon);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Enemy enemy = enemy();
        Battle battle = BattleFixture.battle(List.of(dahlia, partner), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(partner, enemy);
        battle.startBattle();
        battle.processRequests();
        List<Damage> hits = hitsBy(battle, dahlia);
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, partner, enemy, 1, 0));
        battle.processRequests();
        if (eidolon >= 4) {
            Assertions.assertEquals(10, hits.size(), "「伤害次数增加#3[i]次」: 5 + 5 = 10");
        } else {
            Assertions.assertEquals(5, hits.size(), "the follow-up below E4 has 5 hits");
        }
        double firstHit = hits.getFirst().toValue();
        double before = enemy.getCurrentHp();
        battle.castImmediate(partner.getSkills().get(SkillType.COMMON), partner, List.of(enemy));
        battle.processRequests();
        return new FollowUpReading(firstHit, before - enemy.getCurrentHp());
    }

    /**
     * The super-break damage one ally's basic attack on a broken target produced, read off the ATTACKER's instances.
     */
    private static double superBreakOf(int eidolon, boolean partnerAttacks) {
        Character dahlia = dahlia(eidolon);
        Character partner = CharacterFactory.create(WIND_ALLY, LEVEL);
        Character other = CharacterFactory.create(ICE_ALLY, LEVEL);
        Character attacker = partnerAttacks ? partner : other;
        Enemy enemy = StubEnemy.named("dahlia-super-break")
                .withHealth(10_000_000)
                .withDefence(0)
                .withAttack(0)
                .withToughness(100)
                .weakTo(attacker.getElement())
                .build();
        Battle battle = BattleFixture.battle(List.of(dahlia, partner, other), List.of(enemy),
                BattleFixture.alwaysRoll(0.9999));
        battle.declareMapAttack(partner, enemy);
        battle.startBattle();
        battle.processRequests();
        breakIt(battle, attacker, enemy);
        List<Damage> hits = hitsBy(battle, attacker);
        battle.castImmediate(attacker.getSkills().get(SkillType.COMMON), attacker, List.of(enemy));
        battle.processRequests();
        return hits.stream().filter(d -> d.getType() == DamageType.SUPER_BREAK)
                .mapToDouble(Damage::toValue).sum();
    }

    private static double remainingWait(Battle battle, Character unit) {
        return battle.queue().snapshot().stream()
                .filter(signal -> signal.getCanHit() == unit)
                .findFirst()
                .map(battle.queue()::getTimeRemaining)
                .orElseThrow(() -> new AssertionError("no signal for " + unit.getName()));
    }
}
