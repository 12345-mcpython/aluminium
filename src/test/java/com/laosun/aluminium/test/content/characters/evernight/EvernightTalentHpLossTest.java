package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** The HP-loss half of Evernight's talent covers damage, not only HP prices, and raises both units. */
public class EvernightTalentHpLossTest {
    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;
    private static final String MEMORY = "char:1413/myriad_essence";

    @Test
    public void evernightTakingDamageRaisesBothCritDamagesOncePerAttack() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(her), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: Evey is on the field");
        double herCrit = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        double eveyCrit = evey.getAttribute(AttributeType.CRIT_ATTACK).get();
        int memory = her.getResources().value(MEMORY);

        // Two instances of the SAME attack: the talent may answer only once for Evernight as its target.
        battle.applyTrueDamage(enemy, her, DamageElement.ICE, 10);
        battle.applyTrueDamage(enemy, her, DamageElement.ICE, 10);
        Assertions.assertEquals(herCrit + 0.60,
                her.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "damage lost to an attack raises Evernight's CRIT DMG by 60%");
        Assertions.assertEquals(eveyCrit + 0.60,
                evey.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "the same trigger also raises the on-field Evey's CRIT DMG by 60%");
        Assertions.assertEquals(memory + 2, her.getResources().value(MEMORY),
                "two instances of one attack give one +2 Memoria trigger, not two");

        // Close that attack and hit her again: the next attack is a new trigger window.
        battle.fireAfterAttack(enemy, her, List.of(her), 20);
        battle.applyTrueDamage(enemy, her, DamageElement.ICE, 10);
        Assertions.assertEquals(memory + 4, her.getResources().value(MEMORY),
                "a later attack triggers the +2 Memoria gain again");
    }

    @Test
    public void eveyTakingDamageRaisesBothCritDamagesAndLosingHerLethallyStillTriggers() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(her), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(her);
        Assertions.assertNotNull(evey, "precondition: Evey is on the field");
        double herCrit = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        double eveyCrit = evey.getAttribute(AttributeType.CRIT_ATTACK).get();
        int memory = her.getResources().value(MEMORY);

        double lowEnough = evey.getCurrentHp() * 0.1;
        battle.applyTrueDamage(enemy, evey, DamageElement.ICE, lowEnough);
        battle.applyTrueDamage(enemy, evey, DamageElement.ICE, lowEnough);
        Assertions.assertFalse(evey.isDeath(), "precondition: the two small hits are not lethal");
        Assertions.assertEquals(herCrit + 0.60,
                her.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "Evey losing HP raises Evernight's CRIT DMG");
        Assertions.assertEquals(eveyCrit + 0.60,
                evey.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "and Evey's own CRIT DMG");
        Assertions.assertEquals(memory + 2, her.getResources().value(MEMORY),
                "one trigger for that target in that attack");

        // A fresh battle: HP_LOST is announced after a lethal hit has already marked Evey dead. The talent must
        // still answer its owner's loss (the living-only `summon` selector would have missed exactly this case).
        Character dyingOwner = CharacterFactory.create(EVERNIGHT, LEVEL);
        Enemy foe = BattleFixture.dummy();
        Battle lethal = BattleFixture.started(List.of(dyingOwner), List.of(foe), BattleFixture.seeded());
        lethal.processRequests();
        Summon victim = lethal.memospriteOf(dyingOwner);
        Assertions.assertNotNull(victim, "precondition: Evey is on the field");
        double critBefore = dyingOwner.getAttribute(AttributeType.CRIT_ATTACK).get();
        int memoryBefore = dyingOwner.getResources().value(MEMORY);
        lethal.applyTrueDamage(foe, victim, DamageElement.ICE, victim.getCurrentHp() + 100);
        Assertions.assertTrue(victim.isDeath(), "precondition: the hit is lethal for Evey");
        Assertions.assertEquals(critBefore + 0.60,
                dyingOwner.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "even a lethal Evey HP loss raises Evernight's CRIT DMG");
        Assertions.assertEquals(memoryBefore + 2, dyingOwner.getResources().value(MEMORY),
                "and still grants the 2 Memoria");
    }

    @Test
    public void skillCastWithEveyAbsentPaysBeforeSummoningHer() {
        Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(her), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        Summon first = battle.memospriteOf(her);
        Assertions.assertNotNull(first, "precondition: Evey is on the field");
        first.perish();
        battle.processRequests();
        Assertions.assertNull(battle.memospriteOf(her), "precondition: Evey has left the field");
        double herCritBefore = her.getAttribute(AttributeType.CRIT_ATTACK).get();
        double share = her.getSkills().get(SkillType.SKILL).getData()
                .getSkills().get(her.skillLevel(her.getSkills().get(SkillType.SKILL)) - 1).get(0);

        Assertions.assertTrue(battle.castImmediate(her.getSkills().get(SkillType.SKILL), her, List.of(her)),
                "precondition: the Skill casts");
        battle.processRequests();
        Summon second = battle.memospriteOf(her);
        Assertions.assertNotNull(second, "the Skill summoned Evey again");
        double herCritAfter = herCritBefore + 0.60 + 0.15;
        Assertions.assertEquals(herCritAfter, her.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-9,
                "the Skill's HP cost raises Evernight's CRIT DMG by 60% and the trace adds 15%");
        // The trace is OnBeforeSkillUse: Evernight pays and takes her buffs while Evey is still absent. The new Evey is
        // summoned by the Skill afterwards, so the pre-cast +60%/+15% never had her as a target. She still gets the
        // Skill's own +5% memosprite CRIT DMG and the share copied from Evernight's (already buffed) CRIT DMG.
        double expectedEveyCrit = first.getAttribute(AttributeType.CRIT_ATTACK).get() + 0.05 + herCritAfter * share;
        Assertions.assertEquals(expectedEveyCrit, second.getAttribute(AttributeType.CRIT_ATTACK).get(), 1e-6,
                "the pre-cast buffs answer only Evernight when Evey is absent; the newly summoned Evey receives the "
                        + "one-Remembrance Skill-duration +5% and the Skill's CRIT-DMG share");
        Assertions.assertTrue(her.getCurrentHp() < her.getMaxHp(), "precondition: the HP costs were paid");
    }
}
