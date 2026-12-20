package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** 天黑黑，月寂寂: each of Evernight and Evey pays 5% of its own current HP before any of its skills. */
public class EvernightDarkSkyTraceTest {
    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;
    private static final double TALENT = 0.60;
    private static final double TRACE = 0.15;

    @Test
    public void evernightsBasicAndUltimatePayAndRaiseBothBeforeTheirHits() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle basicBattle = BattleFixture.started(List.of(her), List.of(BattleFixture.dummy()),
                BattleFixture.alwaysRoll(0.0));
        Summon basicEvey = basicBattle.memospriteOf(her);
        Assertions.assertNotNull(basicEvey, "precondition: Evey is on the field");
        double herCrit = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        double eveyCrit = basicEvey.getAttribute(AttributeType.CRIT_ATTACK).get();
        double herHp = her.getCurrentHp();
        List<Damage> basicHits = new ArrayList<>();
        basicBattle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == her && damage.getType() == DamageType.NORMAL) {
                basicHits.add(damage);
            }
        });
        Assertions.assertTrue(basicBattle.castImmediate(her.getSkills().get(SkillType.COMMON), her,
                        List.of(basicBattle.enemies().getFirst())),
                "precondition: Evernight's Basic ATK casts");
        basicBattle.processRequests();
        Assertions.assertEquals(herHp * 0.95, her.getCurrentHp(), herHp * 1e-9,
                "the Basic ATK pays 5% of Evernight's current HP though SKILL_CAST never fires for it");
        Assertions.assertEquals(herCrit + TALENT + TRACE, her.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "her HP loss gives Evernight the talent's +60% and the trace's +15% CRIT DMG");
        Assertions.assertEquals(eveyCrit + TALENT + TRACE, basicEvey.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "and both raises reach Evey before her next action");
        assertSameCastCritUsesRaisedCrit(basicHits, her.getAttribute(AttributeType.CRIT_ATTACK).get(),
                "Evernight's Basic ATK");

        Character ultHer = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle ultBattle = BattleFixture.started(List.of(ultHer), List.of(BattleFixture.dummy()),
                BattleFixture.alwaysRoll(0.0));
        Summon ultEvey = ultBattle.memospriteOf(ultHer);
        Assertions.assertNotNull(ultEvey, "precondition: Evey is on the field");
        double ultHerCrit = ultHer.getAttribute(AttributeType.CRIT_ATTACK).get();
        double ultEveyCrit = ultEvey.getAttribute(AttributeType.CRIT_ATTACK).get();
        double ultHp = ultHer.getCurrentHp();
        List<Damage> ultHits = new ArrayList<>();
        ultBattle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == ultEvey && damage.getType() == DamageType.NORMAL) {
                ultHits.add(damage);
            }
        });
        SkillExecutor.execute(ultBattle, ultHer.getSkills().get(SkillType.ULTRA), ultHer,
                List.of(ultBattle.enemies().getFirst()));
        ultBattle.processRequests();
        Assertions.assertEquals(ultHp * 0.95, ultHer.getCurrentHp(), ultHp * 1e-9,
                "the Ultimate pays 5% of Evernight's current HP before its delegated hit is built");
        Assertions.assertEquals(ultHerCrit + TALENT + TRACE, ultHer.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "the Ultimate's own payment raises Evernight's CRIT DMG before the hit");
        Assertions.assertEquals(ultEveyCrit + TALENT + TRACE, ultEvey.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "and raises Evey's CRIT DMG before her commanded Ultimate damage");
        assertSameCastCritUsesRaisedCrit(ultHits, ultEvey.getAttribute(AttributeType.CRIT_ATTACK).get(),
                "Evey's commanded Ultimate hit");
    }

    @Test
    public void evernightsMemospritePaysFromHerOwnHpBeforeHerSkillsHit() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.dummy()),
                BattleFixture.alwaysRoll(0.0));
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: Evey is on the field");
        double herCrit = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        double eveyCrit = evey.getAttribute(AttributeType.CRIT_ATTACK).get();
        double herHp = her.getCurrentHp();
        double eveyHp = evey.getCurrentHp();
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == evey && damage.getType() == DamageType.NORMAL) {
                hits.add(damage);
            }
        });
        SkillExecutor.execute(battle, evey.skillAt(1), evey, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Assertions.assertEquals(herHp, her.getCurrentHp(), 1e-9,
                "Evey's skill pays from Evey's HP, never Evernight's");
        Assertions.assertEquals(eveyHp * 0.95, evey.getCurrentHp(), eveyHp * 1e-9,
                "Evey pays 5% of her own current HP before her normal memosprite skill");
        Assertions.assertEquals(herCrit + TALENT + TRACE, her.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "Evernight gets the talent's +60% and the trace's +15% from Evey's HP loss");
        Assertions.assertEquals(eveyCrit + TALENT + TRACE, evey.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "Evey gets both raises too");
        assertSameCastCritUsesRaisedCrit(hits, evey.getAttribute(AttributeType.CRIT_ATTACK).get(),
                "Evey's normal memosprite skill");
    }

    @Test
    public void evernightsDreamAlsoPaysAndRaisesBothBeforeItsHit() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Battle battle = BattleFixture.started(List.of(her), List.of(BattleFixture.dummy()),
                BattleFixture.alwaysRoll(0.0));
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: Evey is on the field");
        her.getResources().get("char:1413/myriad_essence").setValue(20);
        double herCrit = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        double eveyCrit = evey.getAttribute(AttributeType.CRIT_ATTACK).get();
        double herHp = her.getCurrentHp();
        List<Damage> hits = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == evey && damage.getType() == DamageType.NORMAL) {
                hits.add(damage);
            }
        });
        SkillExecutor.execute(battle, evey.skillAt(7), evey, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Assertions.assertTrue(evey.isDeath(), "precondition: the Dream's post-cast cost dismisses Evey");
        Assertions.assertEquals(herHp, her.getCurrentHp(), 1e-9,
                "the Dream's trace cost is paid from Evey's HP, not Evernight's");
        Assertions.assertEquals(herCrit + TALENT + TRACE + TALENT,
                her.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "before the hit the Dream triggers the talent's +60% and the trace's +15%; the post-cast full-HP "
                        + "payment triggers another +60% in the next attack window");
        Assertions.assertEquals(eveyCrit + TALENT + TRACE + TALENT,
                evey.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "Evey gets both pre-hit raises and the post-cast talent raise too");
        assertSameCastCritUsesRaisedCrit(hits, eveyCrit + TALENT + TRACE, "Evey's Dream skill");
    }

    private static void assertSameCastCritUsesRaisedCrit(List<Damage> hits, double critDamageAtHit, String what) {
        Assertions.assertFalse(hits.isEmpty(), "precondition: " + what + " settled a normal hit");
        double expectedCritArea = 1 + critDamageAtHit;
        for (Damage hit : hits) {
            Assertions.assertTrue(hit.isCrit(), "precondition: the pinned roll makes " + what + " crit");
            Assertions.assertEquals(expectedCritArea, hit.breakdown().get("CritArea"), 1e-9,
                    what + " already includes the +60%/+15% CRIT DMG raised before the cast resolves");
        }
    }
}
