package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.battle.EntryMethod;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The teammate who entered is not necessarily the teammate who used a technique.
 *
 * <p>These cases pin the two declared entrance facts and the selectors that read them. The content-side
 * readers are 1414 and 1412, whose technique marks and automatic Skill casts follow the entrant.
 */
public class TechniqueEntrantTest {
    private static final int CASTER = 1001;
    private static final int ENTRANT = 1002;
    private static final int BYSTANDER = 1003;
    private static final int LEVEL = 80;
    private static final String MARK = "entrant-test-mark";

    /**
     * The entrant selector reaches the teammate who entered by technique, not the teammate who cast another
     * technique; every released technique still gets its own {@code sys:technique} state.
     */
    @Test
    public void aTechniqueEntrantIsMarkedInsteadOfTheTechniqueCaster() {
        Character caster = CharacterFactory.create(CASTER, LEVEL);
        Character entrant = CharacterFactory.create(ENTRANT, LEVEL);
        Character bystander = CharacterFactory.create(BYSTANDER, LEVEL);
        caster.setTriggerTable(new TriggerTable(CASTER, List.of(
                TriggerSpecs.rule("BATTLE_START", List.of(), entrantMark()))));
        Battle battle = BattleFixture.battle(List.of(caster, entrant, bystander), List.of(BattleFixture.monster()),
                BattleFixture.alwaysRoll(0.99));

        battle.markTechniqueUsed(caster);
        battle.markTechniqueUsed(entrant);
        battle.declareEntrant(entrant, EntryMethod.TECHNIQUE);
        battle.startBattle();
        battle.processRequests();
        System.out.println("[entrant] caster=" + caster.getBuffManager().hasState(MARK)
                + " entrant=" + entrant.getBuffManager().hasState(MARK)
                + " bystander=" + bystander.getBuffManager().hasState(MARK)
                + " starters=" + battle.battleStarters().stream().map(CanHit::getName).toList());

        Assertions.assertSame(entrant, battle.entrant(), "the stated entrant is the answer");
        Assertions.assertEquals(EntryMethod.TECHNIQUE, battle.entryMethod(), "and the stated method is kept");
        Assertions.assertAll("the entrant selector",
                () -> Assertions.assertTrue(entrant.getBuffManager().hasState(MARK),
                        "the effect aimed at `entrant` lands on the teammate who entered"),
                () -> Assertions.assertFalse(caster.getBuffManager().hasState(MARK),
                        "the other technique user is not treated as the entrant"),
                () -> Assertions.assertFalse(bystander.getBuffManager().hasState(MARK),
                        "a teammate who neither entered nor used the target's technique is untouched"),
                () -> Assertions.assertTrue(caster.getBuffManager().hasState("sys:technique"),
                        "the caster's own technique still fired"),
                () -> Assertions.assertTrue(entrant.getBuffManager().hasState("sys:technique"),
                        "the entrant's technique fired too"),
                () -> Assertions.assertEquals(List.of(entrant), battle.battleStarters(),
                        "the unified opening list contains the technique entrant"));
    }

    /**
     * A declared map basic attack already states its attacker as the entrant; no second entrance call is needed.
     */
    @Test
    public void aDeclaredMapAttackIsAnOpeningEntryByItself() {
        Character caster = CharacterFactory.create(CASTER, LEVEL);
        Character attacker = CharacterFactory.create(ENTRANT, LEVEL);
        Character bystander = CharacterFactory.create(BYSTANDER, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.battle(List.of(caster, attacker, bystander), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));

        battle.markTechniqueUsed(caster);
        battle.declareMapAttack(attacker, enemy);
        Assertions.assertSame(attacker, battle.entrant(),
                "a map basic attack names who opened the fight even when another teammate used a technique");
        Assertions.assertEquals(EntryMethod.MAP_ATTACK, battle.entryMethod(), "and it says how they entered");
        Assertions.assertEquals(List.of(attacker), battle.battleStarters(), "the opening list contains the map attacker");

        battle.startBattle();
        battle.processRequests();
        Assertions.assertSame(attacker, battle.entrant(), "the declaration survives into the started battle");
        Assertions.assertFalse(attacker.getBuffManager().hasState("sys:technique"),
                "entering by map basic attack does not invent a technique state for the attacker");
        Assertions.assertTrue(caster.getBuffManager().hasState("sys:technique"), "the caster's technique still fired");
    }

    /**
     * The entrance is refused before battle start when the stated facts could not produce it.
     */
    @Test
    public void aDeclaredEntranceMustMatchThePartysStatedFacts() {
        Character caster = CharacterFactory.create(CASTER, LEVEL);
        Character entrant = CharacterFactory.create(ENTRANT, LEVEL);
        Enemy enemy = BattleFixture.monster();

        Battle notARelease = BattleFixture.battle(List.of(caster, entrant), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));
        notARelease.markTechniqueUsed(caster);
        notARelease.declareEntrant(entrant, EntryMethod.TECHNIQUE);
        IllegalArgumentException missingTechnique = Assertions.assertThrows(IllegalArgumentException.class,
                notARelease::startBattle);
        Assertions.assertTrue(missingTechnique.getMessage().contains("not declared to have used their technique"),
                missingTechnique.getMessage());

        Battle missingAttack = BattleFixture.battle(List.of(caster, entrant), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));
        missingAttack.declareEntrant(entrant, EntryMethod.MAP_ATTACK);
        IllegalArgumentException noHit = Assertions.assertThrows(IllegalArgumentException.class,
                missingAttack::startBattle);
        Assertions.assertTrue(noHit.getMessage().contains("no map basic attack"), noHit.getMessage());

        Battle outsider = BattleFixture.battle(List.of(caster, entrant), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));
        outsider.markTechniqueUsed(CharacterFactory.create(BYSTANDER, LEVEL));
        Character stranger = CharacterFactory.create(BYSTANDER, LEVEL);
        outsider.markTechniqueUsed(stranger);
        outsider.declareEntrant(stranger, EntryMethod.TECHNIQUE);
        IllegalArgumentException notInParty = Assertions.assertThrows(IllegalArgumentException.class,
                outsider::startBattle);
        Assertions.assertTrue(notInParty.getMessage().contains("not a character in this battle's party"),
                notInParty.getMessage());
        Assertions.assertEquals(Battle.Status.NOT_STARTED, outsider.getStatus(),
                "a refused entrance leaves the battle unstarted rather than half-open");
    }

    private static EffectSpec entrantMark() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "ADD_STACK");
        TriggerSpecs.set(effect, "buff", MARK);
        TriggerSpecs.set(effect, "amount", 1.0);
        TriggerSpecs.set(effect, "permanent", Boolean.TRUE);
        TriggerSpecs.set(effect, "target", "entrant");
        return effect;
    }
}
