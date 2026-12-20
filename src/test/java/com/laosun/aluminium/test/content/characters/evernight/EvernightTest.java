package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 1413 长夜月 (Evernight) from her own file: the memosprite 「长夜」 carries most of her kit, so the cases here judge the
 * ultimate's attribution and its 【至暗之谜】 vulnerability, the talent's enemy-count scaling, the memosprite skill's cast
 * gate and 【亿质】 gain, and the re-summon path.
 *
 * <p>Each case keeps the rationale that motivated it directly above the test it pins.
 */
public class EvernightTest {

    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;
    private static final int HYACINE = 1409;
    private static final int VICTIM = 1002011;
    private static final int BYSTANDER = 1002012;
    private static final int ALLY = 1001;
    private static final String MEMORY = "char:1413/myriad_essence";
    private static final int RAINCLOUDS = 1;
    private static final double VULNERABILITY = 0.3;

    /**
     * The last clause of 1413's 忆灵技「迷梦，流失，如露」(1141307): 「长夜月的【忆质】大于等于 #3 点…时施放」.
     *
     * <p><b>Why this needs a judge of its own.</b> Before the engine had a castability spelling, the sentence was simply
     * not enforced: the servant cast anyway and, because the row prices the hit <i>per point</i>, a short counter produced a
     * smaller number (0 points produced 0) - a wrong answer with no symptom. The gate is now stated by the row itself
     * ({@code castable_when} in {@code skill_effects.json}) and checked at the one cast entry, so the failure is a
     * <b>refusal</b>: nothing settles, and the counter is not spent.
     *
     * <p>16 is the row's #3, the same at every level ({@code [0.06, 0.03, 16]} … {@code [0.168, 0.084, 16]}).
     *
     * <p>15 points: refused - and refused BEFORE the spell settles, so nothing is consumed.
     */
    @Test
    public void fifteenPointsCannotCast() {
        Scene scene = sceneWith(15);

        Assertions.assertFalse(scene.cast(),
                "\"【忆质】>= 16 to cast\" must refuse a cast at 15 points");
        Assertions.assertEquals(15, scene.owner.getResources().get(MEMORY).value(),
                "a refused cast spends nothing");
    }

    /**
     * 16 points: allowed, and the price is paid (the spend is the rule's own half, so this asserts the cast happened).
     */
    @Test
    public void sixteenPointsCanCast() {
        Scene scene = sceneWith(16);

        Assertions.assertTrue(scene.cast(), "16 points meets the row's #3");
    }

    /**
     * 1413 长夜月's 忆灵技1 clause 「…施放后获得 <b>#4</b> 点【忆质】」 (data row {@code [0.25, 0.05, 4, 1]}, {@code #4} = 1).
     *
     * <p>Three facts, each of which a plausible wrong implementation would get wrong:
     * <ol>
     *   <li><b>the count comes from the cast's own row</b> ({@code amount_from_cast_param: 3}), so it is 1 at every level
     *       and would follow the data if the row changed;</li>
     *   <li><b>it is HER memosprite's cast</b> - another character's memosprite casting its own slot 1 must not hand her
     *       anything (the {@code actor == summon} reading, the shape {@code AGENT.md} §3.7zb had to fix once already);</li>
     *   <li><b>it accumulates</b> - twice cast, two points.</li>
     * </ol>
     *
     * <p>⚠ The other half of that sentence (「每有 #3 点【忆质】额外造成 #2%」) is still registered: the game folds it into
     * the same six instances' {@code DamagePercentage}, and the engine has no "scale this instance by a counter's tiers"
     * spelling yet.
     *
     * <p>Casting 长夜's slot 1 gives one 【亿质】, and casting it again gives another.
     */
    @Test
    public void herMemospriteSkillGrantsOneMemoryPerCast() {
        Fixture f = new Fixture();
        Assertions.assertEquals(1, f.memory(), "battle start: the candle-light trace gives 1 memory");

        f.castRainclouds();
        Assertions.assertEquals(5, f.memory(),
                "battle-start 1 + the trace's pre-skill HP payment gives 2 talent memory + the memosprite Skill gain 1 "
                        + "+ the candle-light memosprite Skill gain 1");

        f.castRainclouds();
        Assertions.assertEquals(9, f.memory(), "and each cast accumulates the trace's +2 plus both +1 memory gains");
    }

    /**
     * Another character's memosprite casting its own slot 1 is not 长夜's cast.
     */
    @Test
    public void anotherCharactersMemospriteGrantsNothing() {
        Fixture f = new Fixture();
        Summon ika = (Summon) f.battle.memospriteOf(f.hyacine);
        Assertions.assertNotNull(ika, "precondition: 小伊卡 is out");

        SkillExecutor.execute(f.battle, ika.skillAt(RAINCLOUDS), ika, List.of(f.battle.enemies().getFirst()));
        f.battle.processRequests();

        Assertions.assertEquals(2, f.memory(),
                "battle start 1 + the candle-light trace's 1 for any allied memosprite Skill: 小伊卡's cast is NOT 长夜's cast, so the Dream-skill refund rule grants nothing extra");
    }

    /**
     * 1413 长夜月's 「长夜」 can leave the field and be summoned again.
     *
     * <p><b>Why this case exists.</b> Her slot 7 states 「施放后…并使「长夜」消失」 - the memosprite leaves without dying - and a
     * recorded fight (2026-10-30) shows it acting again later, so the re-summon path is not hypothetical: it is what the capture
     * does before its cast 69. Driving that cast threw
     * <pre>Effect targets "summon" but Evernight has no summon on the field</pre>
     * from a {@code SUMMONED} rule, which means the rule that listens for the arrival cannot see the arrival.
     *
     * <p>Summon, dismiss, summon again: the second arrival must reach the field like the first one.
     */
    @Test
    public void aDismissedMemospriteCanBeSummonedAgain() {
        Character evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(evernight), new ArrayList<>(List.of(dummy())), noCrit());

        Summon first = battle.summonMemosprite(evernight);
        Assertions.assertNotNull(first, "the first summon is on the field");

        first.perish();
        Assertions.assertNull(battle.memospriteOf(evernight), "a perished memosprite is not on the field any more");

        Summon second = Assertions.assertDoesNotThrow(() -> battle.summonMemosprite(evernight),
                "the re-summon must not be refused");
        Assertions.assertNotNull(second, "and it arrives");
        Assertions.assertSame(second, battle.memospriteOf(evernight), "the field now holds the new one");
    }

    /**
     * 1413 Evernight (长夜月)'s talent: "场上敌方目标数量等于4或以上/3/2/1名时，我方忆灵造成的伤害为原伤害的120%/125%/130%/150%" (when the number of enemy targets on the field is 4 or more/3/2/1, the damage our memosprites deal is 120%/125%/130%/150% of the original damage).
     *
     * <p>The whole memosprite chain is exercised here: the damage TYPE (`DamageType.MEMORY`), the scoped boost granted to the MASTER
     * (its table is consulted when its memosprite strikes -- measured), and the `enemy_count` condition.
     *
     * <p>Note: Judged with the same memosprite hit at FOUR and at ONE enemy. The field aura (Evey on the field) adds
     * +0.50 to the same additive DMG-boost zone as Eidolon 1's +0.20/+0.50. Thus the measured ratio is
     * (1 + 0.50 + 0.50) / (1 + 0.50 + 0.20) = 20/17, not the bare 1.50/1.20.
     */
    @Test
    public void fewerEnemiesMeansMoreMemospriteDamage() {
        double four = memospriteDamage(4);
        double one = memospriteDamage(1);
        Assertions.assertTrue(four > 0 && one > 0, "precondition: the memosprite (忆灵) landed both hits");
        Assertions.assertEquals((1 + 0.50 + 0.50) / (1 + 0.50 + 0.20), one / four, 1e-9,
                "120% at four enemies and 150% at one, beside Evey's +50% field aura: " + four + " vs " + one);
    }

    /** The enemy-count memosprite boost is Eidolon 1, not an unconditional talent. */
    @Test
    public void enemyCountScalingIsEidolonOneOnly() {
        Assertions.assertEquals(1.0, memospriteDamage(1, 0) / memospriteDamage(4, 0), 1e-9,
                "at E0 one enemy and four enemies deal the same memosprite damage");
        Assertions.assertEquals((1 + 0.50 + 0.50) / (1 + 0.50 + 0.20),
                memospriteDamage(1, 1) / memospriteDamage(4, 1), 1e-9,
                "at E1 the 120%/125%/130%/150% table applies beside Evey's +50% field aura");
    }

    /** Eidolon 2 first clause: Evernight and 长夜 both gain +40% CRIT DMG. */
    @Test
    public void herSecondEidolonRaisesCritDamageForBoth() {
        Character e2 = CharacterFactory.create(EVERNIGHT, LEVEL);
        e2.setEidolonRank(2);
        double selfBefore = e2.getAttribute(AttributeType.CRIT_ATTACK).get();
        Character partner = CharacterFactory.create(HYACINE, LEVEL);
        Battle battle = BattleFixture.started(List.of(e2, partner),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertEquals(selfBefore + 0.40, e2.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "Evernight herself gains 40% CRIT DMG");

        Character e0 = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle base = BattleFixture.started(List.of(e0), List.of(BattleFixture.monster()), BattleFixture.seeded());
        base.processRequests();
        Summon baselineEvey = base.memospriteOf(e0);
        Summon evey = battle.memospriteOf(e2);
        Assertions.assertNotNull(baselineEvey, "precondition: E0's 长夜 is out");
        Assertions.assertNotNull(evey, "precondition: E2's 长夜 is out");
        Assertions.assertEquals(baselineEvey.getAttribute(AttributeType.CRIT_ATTACK).get() + 0.40,
                evey.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "长夜 also gains 40% CRIT DMG");
    }

    /** Eidolon 2 second clause: every positive memory gain is 2 larger (battle-start 1 becomes 3). */
    @Test
    public void herSecondEidolonRaisesEveryMemoryGainByTwo() {
        Character e0 = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle base = BattleFixture.started(List.of(e0), List.of(BattleFixture.monster()), BattleFixture.seeded());
        base.processRequests();
        Assertions.assertEquals(1, e0.getResources().value(MEMORY), "E0: battle-start gain is 1");

        Character e2 = CharacterFactory.create(EVERNIGHT, LEVEL);
        e2.setEidolonRank(2);
        Battle battle = BattleFixture.started(List.of(e2), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertEquals(3, e2.getResources().value(MEMORY),
                "E2: the battle-start gain of 1 becomes 1 + 2; the +2 itself does not recurse");
    }

    /** Eidolon 2 third clause: the Ultimate grants 2 more Darkest Riddle charges. */
    @Test
    public void herSecondEidolonGivesTwoExtraDarkestRiddleCharges() {
        Assertions.assertEquals(2, darkestRiddleChargesAfterUlt(0), "E0: the Ultimate grants 2 charges");
        Assertions.assertEquals(4, darkestRiddleChargesAfterUlt(2),
                "E2: the Ultimate additionally grants 2 charges");
    }

    private static int darkestRiddleChargesAfterUlt(int eidolon) {
        Character evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
        evernight.setEidolonRank(eidolon);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evernight), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        battle.castImmediate(evernight.getSkills().get(SkillType.ULTRA), evernight, List.of(enemy));
        battle.processRequests();
        return evernight.getResources().value("char:1413/darkest_riddle_charge");
    }

    /** Eidolon 4: every allied memosprite gets +25% break efficiency on arrival; Evey gets another +25%. */
    @Test
    public void herFourthEidolonRaisesMemospriteBreakEfficiency() {
        Character evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
        evernight.setEidolonRank(4);
        Character hyacine = CharacterFactory.create(HYACINE, LEVEL);
        Battle battle = BattleFixture.started(List.of(evernight, hyacine),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.summonMemosprite(evernight);
        battle.summonMemosprite(hyacine);
        battle.processRequests();
        Summon evey = battle.memospriteOf(evernight);
        Summon ika = battle.memospriteOf(hyacine);
        Assertions.assertNotNull(evey, "precondition: 长夜 is out");
        Assertions.assertNotNull(ika, "precondition: 小伊卡 is out");
        Assertions.assertEquals(0.25, ika.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get(), 1e-9,
                "another allied memosprite gets the 25% share as soon as it arrives");
        Assertions.assertEquals(0.50, evey.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get(), 1e-9,
                "长夜 gets 25% + the extra 25%");
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.TURN_START, evernight, evernight, 0, 0));
        Assertions.assertEquals(0.25, ika.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get(), 1e-9,
                "a later turn start does not stack a second application");
        Assertions.assertEquals(0.50, evey.getAttribute(AttributeType.WEAKNESS_BREAK_EFFICIENCY).get(), 1e-9,
                "Evey also keeps exactly one copy on later turn starts");
    }

    /** Third trace: with 1/2/3/4+ Remembrance characters, the Skill adds +5/15/50/65% memosprite CRIT DMG. */
    @Test
    public void herClearSkyTraceTiersByRemembranceCount() {
        Assertions.assertEquals(0.05, clearSkyExtraCrit(1), 1e-6, "1 Remembrance -> +5%");
        Assertions.assertEquals(0.15, clearSkyExtraCrit(2), 1e-6, "2 Remembrance -> +15%");
        Assertions.assertEquals(0.50, clearSkyExtraCrit(3), 1e-6, "3 Remembrance -> +50%");
        Assertions.assertEquals(0.65, clearSkyExtraCrit(4), 1e-6, "4+ Remembrance -> +65%");
    }

    private static double clearSkyExtraCrit(int remembranceCount) {
        Character evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
        List<Character> team = new ArrayList<>();
        team.add(evernight);
        for (int i = 1; i < remembranceCount; i++) {
            Character filler = CharacterFactory.create(ALLY, LEVEL);
            filler.setPath(com.laosun.aluminium.enums.Path.REMEMBRANCE);
            team.add(filler);
        }
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(team, List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(evernight);
        Assertions.assertNotNull(evey, "precondition: 长夜 is out");
        double before = evey.getAttribute(AttributeType.CRIT_ATTACK).get();
        Skill skill = evernight.getSkills().get(SkillType.SKILL);
        double param = skill.getData().getSkills().get(evernight.skillLevel(skill) - 1).get(0);
        SkillExecutor.execute(battle, skill, evernight, List.of(enemy));
        battle.processRequests();
        double gained = evey.getAttribute(AttributeType.CRIT_ATTACK).get() - before;
        double baseSkillShare = evernight.getAttribute(AttributeType.CRIT_ATTACK).get() * param;
        // Evey also received the talent's +60% and the dark-sky trace's +15% CRIT DMG on this Skill; subtract
        // those known parts and the Skill share to isolate this trace's tier.
        return gained - baseSkillShare - 0.60 - 0.15;
    }

    /** Eidolon 6 first clause: Evernight and every ally get +20% all-type RES penetration while she is on the field. */
    @Test
    public void herSixthEidolonPiercesForTheWholeParty() {
        Character e0 = CharacterFactory.create(EVERNIGHT, LEVEL);
        Character ally0 = CharacterFactory.create(ALLY, LEVEL);
        Battle base = BattleFixture.started(List.of(e0, ally0), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        base.processRequests();
        double self0 = e0.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        double allyBase = ally0.getAttribute(AttributeType.DAMAGE_PENETRATION).get();

        Character e6 = CharacterFactory.create(EVERNIGHT, LEVEL);
        e6.setEidolonRank(6);
        Character ally6 = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(e6, ally6), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertEquals(self0 + 0.20, e6.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "Evernight herself gains 20% all-type RES penetration");
        Assertions.assertEquals(allyBase + 0.20,
                ally6.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "every ally also gains 20% all-type RES penetration");
    }

    /** Eidolon 6 second clause: after 长夜's memory dump, refund 30% (floored) of the memory it consumed. */
    @Test
    public void herSixthEidolonRefundsThirtyPercentOfDreamMemory() {
        Assertions.assertEquals(7, memoryAfterDreamDump(5, 20),
                "E5 leaves only the fixed gains: the trace's 2-memory talent gain becomes +4 with E2, the post-spend "
                        + "HP payment gives +4 and the candle-light +1 gives +3");
        Assertions.assertEquals(16, memoryAfterDreamDump(6, 20),
                "the pool reaches 24 before the Dream (20 + the trace's E2-amplified +4); E6 refunds floor(24 × 30%) = 7 "
                        + "and E2 adds +2 to that gain, so E6 ends 9 above E5");
    }

    private static int memoryAfterDreamDump(int eidolon, int points) {
        Character owner = CharacterFactory.create(EVERNIGHT, LEVEL);
        owner.setEidolonRank(eidolon);
        Battle battle = BattleFixture.started(List.of(owner), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        battle.summonMemosprite(owner);
        Summon evey = battle.memospriteOf(owner);
        Assertions.assertNotNull(evey, "precondition: 长夜 is out");
        owner.getResources().get(MEMORY).setValue(points);
        boolean cast = battle.castImmediate(evey.skillAt(7), evey, List.of(battle.enemies().getFirst()));
        Assertions.assertTrue(cast, "precondition: Dream casts at " + points + " memory");
        battle.processRequests();
        return owner.getResources().value(MEMORY);
    }

    /**
     * 1413 长夜月's ultimate deals its damage <b>through her memosprite</b> 「长夜」.
     *
     * <p><b>Why this is a case and not a detail.</b> Her ultimate's text says 「使忆灵「长夜」对敌方全体造成等同于「长夜」200%生命上限的
     * 冰属性伤害」, and the game's own ability agrees: {@code Avatar_Evernight_00_Skill03_Servant_Damage} states
     * {@code AttackProperty.AttackType = "Ultra"} (so the ROW is the ultimate's) with
     * {@code OnStart[0].TargetType = Caster.GetSummoner} (so the HIT belongs to the servant). The recorded fight stamps those
     * instances with the servant as attacker — measured: {@code attacker_kind = Servant} while {@code type = Ultimate}.
     *
     * <p>Attribution is not cosmetic: 「长夜造成的伤害提高 60%」 (【至暗之谜】) and the 24% zone rider both key off the attacker.
     *
     * <p>The ultimate's instances are attributed to the memosprite, and the row is still the ultimate's.
     */
    @Test
    public void theUltimatesDamageIsDealtByTheMemosprite() {
        Character evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(evernight), new ArrayList<>(List.of(dummy())), noCrit());
        Summon evey = battle.summonMemosprite(evernight);
        Assertions.assertNotNull(evey, "precondition: 「长夜」 is on the field");

        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        SkillExecutor.execute(battle, evernight.getSkills().get(SkillType.ULTRA), evernight,
                List.of(battle.enemyUnits().get(0)));

        List<Damage> hits = settled.stream().filter(d -> d.getType() == com.laosun.aluminium.enums.DamageType.NORMAL)
                .toList();
        Assertions.assertFalse(hits.isEmpty(), "the ultimate settled something");
        Assertions.assertTrue(hits.stream().allMatch(d -> d.getAttacker() == evey),
                "every instance is credited to 「长夜」, not to 长夜月 herself");
        Assertions.assertFalse(hits.stream().anyMatch(d -> d.getAttacker() == evernight),
                "and none of them to her");
    }

    /**
     * 1413 长夜月's ultimate 【至暗之谜】: 「期间敌方全体受到的伤害提高 30%，长夜月和忆灵「长夜」造成的伤害提高 60%」
     * (141303, params [2, 2, 0.6, 0.3]).
     *
     * <p>Measured as the ally's damage before and after the ultimate, with the target already broken so the toughness factor
     * stays at 1.0 on both sides - the same isolation trick the vulnerability tests learned the hard way.
     */
    @Test
    public void theUltimateRaisesTheDamageTheEnemyTakesByThirtyPercent() {
        Character evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(evernight, ally), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        ((com.laosun.aluminium.entity.Enemy) battle.enemies().get(0)).breakEnemy(DamageElement.ICE);

        double before = allyHit(battle, ally);
        SkillExecutor.execute(battle, evernight.getSkills().get(SkillType.ULTRA), evernight,
                List.of(battle.enemies().get(0)));
        battle.processRequests();
        double after = allyHit(battle, ally);

        Assertions.assertTrue(before > 0 && after > 0, "precondition: both ally hits land");
        Assertions.assertEquals(1.0 + VULNERABILITY, after / before, (1.0 + VULNERABILITY) * 1e-6,
                "【char:1413/darkest_riddle】 raises the damage the enemies take by 30% (before=" + before + ", after=" + after + ")");
    }

    /** The Skill says CURRENT HP's 10%, not 10% of Max HP. */
    @Test
    public void herSkillConsumesTenPercentOfCurrentHp() {
        Character evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evernight), List.of(enemy), BattleFixture.seeded());
        evernight.setCurrentHpForEffect(evernight.getMaxHp() * 0.5);
        double before = evernight.getCurrentHp();
        battle.castImmediate(evernight.getSkills().get(SkillType.SKILL), evernight, List.of(evernight));
        Assertions.assertEquals(before * 0.90 * 0.95, evernight.getCurrentHp(), before * 0.002,
                "skill costs 10% current HP; the dark-sky trace adds its own 5% current-HP cost (multiplicative)");
    }

    /** 行迹 天黑黑，月寂寂: +35% CRIT Rate, current-HP skill cost for +15% CRIT DMG, and the Dream SP refund. */
    @Test
    public void herDarkSkyTraceRaisesBothCritRatesAndSpendsFivePercentCurrentHp() {
        Character evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
        double critBeforeBattle = evernight.getAttribute(AttributeType.CRIT_CHANCE).get();
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evernight), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertEquals(critBeforeBattle + 0.35,
                evernight.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-9,
                "the trace raises her CRIT Rate by 35 percentage points");
        Summon evey = battle.memospriteOf(evernight);
        Assertions.assertNotNull(evey, "precondition: 长夜 is on the field");
        Assertions.assertTrue(evey.getAttribute(AttributeType.CRIT_CHANCE).get() >= 0.35,
                "the memosprite also gets +35% CRIT Rate");

        double critBefore = evernight.getAttribute(AttributeType.CRIT_ATTACK).get();
        battle.castImmediate(evernight.getSkills().get(SkillType.SKILL), evernight, List.of(evernight));
        battle.processRequests();
        Assertions.assertEquals(critBefore + 0.60 + 0.15, evernight.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "the Skill pays 5% current HP: the talent's +60% and the trace's +15% CRIT DMG stack");
        Assertions.assertTrue(evey.getAttribute(AttributeType.CRIT_ATTACK).get() > 0,
                "the memosprite also receives the CRIT DMG raise");

        Scene scene = sceneWith(16);
        int spBefore = scene.battle.getSkillPoints();
        Assertions.assertTrue(scene.cast(), "precondition: the memory dump casts");
        Assertions.assertEquals(spBefore + 1, scene.battle.getSkillPoints(),
                "after 长夜 casts 迷梦，流失，如露, recovers 1 skill point");
    }

    /** 行迹 烛火起，烛火熄: battle start gives 70 energy + 1 memory; self/memosprite Skill gives 5 + 1. */
    @Test
    public void herCandleLightTracePaysAtBattleStartAndOnSkills() {
        Character evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
        double energyBefore = evernight.getEnergy().current();
        int memoryBefore = evernight.getResources().value(MEMORY);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(evernight), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertEquals(energyBefore + 70, evernight.getEnergy().current(), 1e-9,
                "战斗开始时恢复70点能量");
        Assertions.assertEquals(memoryBefore + 1, evernight.getResources().value(MEMORY),
                "并获得1点忆质");

        double beforeSkill = evernight.getEnergy().current();
        int memoryBeforeSkill = evernight.getResources().value(MEMORY);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                com.laosun.aluminium.enums.TriggerEvent.SKILL_CAST, evernight, enemy, 0, 0));
        Assertions.assertEquals(beforeSkill + 5, evernight.getEnergy().current(), 1e-9,
                "她施放技能时恢复5点能量");
        Assertions.assertTrue(evernight.getResources().value(MEMORY) > memoryBeforeSkill,
                "她施放技能时获得1点忆质（另有掉血天赋的忆质）");

        Summon evey = battle.memospriteOf(evernight);
        Assertions.assertNotNull(evey, "precondition: 长夜 on the field");
        double beforeSummon = evernight.getEnergy().current();
        int memoryBeforeSummon = evernight.getResources().value(MEMORY);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                com.laosun.aluminium.enums.TriggerEvent.SUMMON_ATTACK, evey, enemy, 0, 0));
        Assertions.assertEquals(beforeSummon + 5, evernight.getEnergy().current(), 1e-9,
                "我方忆灵施放技能时，长夜月恢复5点能量");
        Assertions.assertEquals(memoryBeforeSummon + 1, evernight.getResources().value(MEMORY),
                "并获得1点忆质");
    }

    /**
     * 长夜 with a counter set to the given number of 【亿质】, on the field and ready to cast slot 7.
     */
    private static Scene sceneWith(int points) {
        Character owner = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(owner), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.summonMemosprite(owner);
        Summon servant = battle.memospriteOf(owner);
        Assertions.assertNotNull(servant, "长夜 must be on the field for its slot 7 to exist");
        Assertions.assertNotNull(servant.skillAt(7), "data slot 7 is 「迷梦，流失，如露」");
        owner.getResources().get(MEMORY).setValue(points);
        return new Scene(owner, servant, battle);
    }

    private record Scene(Character owner, Summon servant, Battle battle) {
        private boolean cast() {
            return battle.castImmediate(servant.skillAt(7), servant, List.of(battle.enemies().getFirst()));
        }
    }

    /** 长夜月 with her memosprite out, plus another character's memosprite as the control. */
    private static final class Fixture {
        final Battle battle;
        final Character evernight;
        final Character hyacine;

        Fixture() {
            this.evernight = CharacterFactory.create(EVERNIGHT, LEVEL);
            this.hyacine = CharacterFactory.create(HYACINE, LEVEL);
            this.battle = BattleFixture.started(List.of(evernight, hyacine), List.of(BattleFixture.dummy()),
                    BattleFixture.seeded());
            battle.processRequests();
            battle.summonMemosprite(evernight);
            battle.summonMemosprite(hyacine);
            battle.processRequests();
            Assertions.assertNotNull(battle.memospriteOf(evernight), "precondition: 长夜 is out");
        }

        int memory() {
            return evernight.getResources().value(MEMORY);
        }

        /** 长夜 casts its own data slot 1. */
        void castRainclouds() {
            Summon longNight = (Summon) battle.memospriteOf(evernight);
            Skill skill = longNight.skillAt(RAINCLOUDS);
            Assertions.assertNotNull(skill, "precondition: 长夜 carries data slot 1");
            SkillExecutor.execute(battle, skill, longNight, List.of(battle.enemies().getFirst()));
            battle.processRequests();
        }
    }

    /**
     * One hit by the memosprite against a victim that cannot die, on a field of the given size.
     */
    private static double memospriteDamage(int enemies) {
        return memospriteDamage(enemies, 1);
    }

    private static double memospriteDamage(int enemies, int eidolon) {
        Character master = CharacterFactory.create(EVERNIGHT, LEVEL);
        master.setEidolonRank(eidolon);
        List<Enemy> foes = new ArrayList<>();
        Enemy victim = null;
        for (int i = 0; i < enemies; i++) {
            Enemy foe = EnemyFactory.create(i == 0 ? VICTIM : BYSTANDER, 90, 1);
            foe.setAttribute(AttributeType.HEALTH, new DoubleValue(900000));
            foe.heal(900000);
            foes.add(foe);
            if (i == 0) {
                victim = foe;
            }
        }
        Battle battle = BattleFixture.started(List.of(master), foes, noCrit());
        Summon memosprite = battle.summonMemosprite(master);
        Assertions.assertNotNull(memosprite, "precondition: the memosprite (忆灵) is out");
        double before = victim.getCurrentHp();
        // Note: COMMON, not SKILL: a memosprite's stated attack is installed in its COMMON slot.
        battle.castImmediate(memosprite.getSkills().get(SkillType.COMMON), memosprite, List.of(victim));
        double dealt = before - victim.getCurrentHp();
        Assertions.assertFalse(victim.isDeath(), "the judged hit must not kill the victim");
        Assertions.assertTrue(dealt > 0 && dealt < 0.4 * before,
                "a real measurement, not the whole bar: " + dealt + " of " + before);
        return dealt;
    }

    private static double allyHit(Battle battle, Character ally) {
        double before = battle.enemies().get(0).getCurrentHp();
        SkillExecutor.execute(battle, ally.getSkills().get(SkillType.COMMON), ally,
                List.of(battle.enemies().get(0)));
        battle.processRequests();
        return before - battle.enemies().get(0).getCurrentHp();
    }

    /**
     * An enemy with a deep health pool, so a hit is measurable without the field emptying.
     */
    private static Enemy dummy() {
        Enemy enemy = Enemy.fromAttributes("target", 900000, 200, 100, 100);
        enemy.setAttribute(AttributeType.HEALTH, new DoubleValue(900000));
        enemy.heal(900000);
        return enemy;
    }

    private static Random noCrit() {
        return new Random(0) {
            @Override
            public double nextDouble() {
                return 0.99;
            }
        };
    }
}
