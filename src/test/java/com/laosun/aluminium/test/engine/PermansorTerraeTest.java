package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1414 Dan Heng - Permansor Terrae, from his own file: ATK-scaled shields and the Bondmate designation.
 *
 * <p>The shield case asserts the DOCUMENT'S arithmetic - 20.00% of his ATK plus 400 - which needs the new `owner_attack` scale; the mutation that drops the
 * flat addend makes it red.
 */
public class PermansorTerraeTest {
    private static final int DHPT = 1414;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * Note: "抵消等同于丹恒-腾荒20.00%攻击力+400伤害的护盾，持续3回合" (a shield absorbing damage equal to 20.00% of Dan Heng - Permansor Terrae's ATK + 400, for 3 turns).
     */
    @Test
    public void hisSkillShieldsThePartyForAShareOfHisAttackPlusAFlatNumber() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), fixed());
        double expected = dhpt.getAttribute(AttributeType.ATTACK).get() * 0.2 + 400;

        battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(ally));

        Assertions.assertTrue(ally.getShield() > 0, "「为我方全体提供…char:1001/shield」 (a shield for all of our side) -- the designated ally");
        Assertions.assertEquals(expected, ally.getShield(), expected * 0.02,
                "「抵消等同于丹恒•腾荒20.00%攻击力+400伤害的护盾」 (a shield that absorbs damage equal to 20.00% of Dan Heng - Permansor Terrae's ATK + 400): expected " + expected + ", shield " + ally.getShield());
        Assertions.assertTrue(ally.getBuffManager().hasState("char:1414/comrade"), "\"makes a designated single ally the Bondmate (【char:1414/comrade】)\" (「使指定我方单体角色成为【char:1414/comrade】」)");
    }

    /**
     * Note: The ultimate states the same shield, so the party is covered even without the Skill.
     */
    @Test
    public void hisUltimateAlsoShieldsTheParty() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), fixed());

        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(enemy));

        Assertions.assertTrue(ally.getShield() > 0, "「为我方全体提供…char:1001/shield」 (a shield for all of our side)");
    }

    /** Eidolon 1: the Ultimate restores one skill point and gives the Bondmate +18% all-type RES PEN for 3 turns. */
    @Test
    public void hisFirstEidolonRestoresASkillPointAndPiercesForTheBondmate() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(1);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), fixed());
        battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(ally));
        Assertions.assertTrue(ally.getBuffManager().hasState("char:1414/comrade"), "precondition: ally is the Bondmate");
        double before = ally.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        int spBefore = battle.getSkillPoints();
        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(enemy));
        Assertions.assertEquals(spBefore + 1, battle.getSkillPoints(), "the Ultimate restores 1 skill point at E1");
        Assertions.assertEquals(before + 0.18, ally.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "the Bondmate gains 18% all-type RES PEN");

        Character noEidolon = CharacterFactory.create(DHPT, LEVEL);
        Character other = CharacterFactory.create(ALLY, LEVEL);
        Battle e0 = BattleFixture.started(List.of(noEidolon, other), List.of(BattleFixture.monster()), fixed());
        e0.castImmediate(noEidolon.getSkills().get(SkillType.SKILL), noEidolon, List.of(other));
        int e0Sp = e0.getSkillPoints();
        double e0Before = other.getAttribute(AttributeType.DAMAGE_PENETRATION).get();
        e0.castImmediate(noEidolon.getSkills().get(SkillType.ULTRA), noEidolon,
                List.of(e0.enemyUnits().getFirst()));
        Assertions.assertEquals(e0Sp, e0.getSkillPoints(), "E0 gets no skill point from the Ultimate");
        Assertions.assertEquals(e0Before, other.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "E0 gives the Bondmate no penetration");
    }

    /** Eidolon 4: only the current Bondmate takes 20% less damage. */
    @Test
    public void hisFourthEidolonLowersDamageTakenForTheBondmate() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(4);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Character bystander = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally, bystander), List.of(enemy), fixed());
        double before = taken(battle, enemy, ally);
        battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(ally));
        ally.setShield(0);
        double after = taken(battle, enemy, ally);
        Assertions.assertEquals(0.8, after / before, 0.02,
                "【同袍】受到的伤害降低20%");

        Character e3 = CharacterFactory.create(DHPT, LEVEL);
        e3.setEidolonRank(3);
        Character other = CharacterFactory.create(ALLY, LEVEL);
        Battle noE4 = BattleFixture.started(List.of(e3, other), List.of(BattleFixture.monster()), fixed());
        double controlBefore = taken(noE4, noE4.enemyUnits().getFirst(), other);
        noE4.castImmediate(e3.getSkills().get(SkillType.SKILL), e3, List.of(other));
        other.setShield(0);
        double controlAfter = taken(noE4, noE4.enemyUnits().getFirst(), other);
        Assertions.assertEquals(1.0, controlAfter / controlBefore, 0.02, "E3 has no such damage reduction");
    }

    private static double taken(Battle battle, Enemy enemy, Character victim) {
        double before = victim.getCurrentHp();
        battle.applyDamage(victim, new com.laosun.aluminium.damage.Damage(enemy, victim,
                com.laosun.aluminium.enums.DamageElement.PHYSICAL,
                com.laosun.aluminium.enums.DamageType.NORMAL, 100));
        return before - victim.getCurrentHp();
    }

    /** Eidolon 6: the current Bondmate ignores 12% of the enemy's Defence when dealing damage. */
    @Test
    public void hisSixthEidolonBondmateIgnoresTwelvePercentDefence() {
        double e5 = bondmateDamageAgainstMonster(5);
        double e6 = bondmateDamageAgainstMonster(6);
        Assertions.assertTrue(e5 > 0, "precondition: the Bondmate's hit resolves");
        Assertions.assertTrue(e6 > e5 * 1.02,
                "E6 ignores 12% of enemy DEF, so the same hit deals strictly more damage (E5=" + e5 + ", E6=" + e6 + ")");
    }

    private static double bondmateDamageAgainstMonster(int eidolon) {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), fixed());
        battle.processRequests();
        battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(ally));
        battle.processRequests();
        Assertions.assertTrue(ally.getBuffManager().hasState("char:1414/comrade"), "precondition: ally is the Bondmate");
        double before = enemy.getCurrentHp();
        battle.applyDamage(enemy, new com.laosun.aluminium.damage.Damage(ally, enemy,
                com.laosun.aluminium.enums.DamageElement.PHYSICAL,
                com.laosun.aluminium.enums.DamageType.NORMAL, 1000));
        battle.processRequests();
        return before - enemy.getCurrentHp();
    }

    /** Eidolon 6, third sentence: his Ultimate makes the Bondmate hit every enemy for 330% ATK as additional damage. */
    @Test
    public void hisSixthEidolonUltimateMakesTheBondmateStrikeAllEnemies() {
        Assertions.assertEquals(0, bondmateUltAdditionalHits(5), "E5 control: no Bondmate rider on the Ultimate");
        Assertions.assertEquals(2, bondmateUltAdditionalHits(6), "E6: one additional hit on each of two enemies");
    }

    private static int bondmateUltAdditionalHits(int eidolon) {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy left = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(left, right), fixed());
        battle.processRequests();
        battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(ally));
        battle.processRequests();
        Assertions.assertTrue(ally.getBuffManager().hasState("char:1414/comrade"), "precondition: ally is the Bondmate");
        List<com.laosun.aluminium.damage.Damage> settled = new java.util.ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        battle.castImmediate(dhpt.getSkills().get(SkillType.ULTRA), dhpt, List.of(left));
        battle.processRequests();
        return (int) settled.stream()
                .filter(d -> d.getAttacker() == ally
                        && d.getType() == com.laosun.aluminium.enums.DamageType.ADDITIONAL)
                .count();
    }

    /** Eidolon 6, first sentence: while a Bondmate exists every enemy takes 20% more damage; losing it ends the aura. */
    @Test
    public void hisSixthEidolonRaisesAllEnemyDamageTakenWhileABondmateExists() {
        Character dhpt = CharacterFactory.create(DHPT, LEVEL);
        dhpt.setEidolonRank(6);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(dhpt, ally), List.of(enemy), fixed());
        battle.processRequests();
        double before = hitEnemy(battle, dhpt, enemy);
        battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(ally));
        battle.processRequests();
        Assertions.assertTrue(ally.getBuffManager().hasState("char:1414/comrade"), "precondition: ally is the Bondmate");
        double during = hitEnemy(battle, dhpt, enemy);
        Assertions.assertEquals(1.2, during / before, 0.03,
                "with a Bondmate on the field every enemy takes 20% more damage");
        battle.fireStateEnded(ally, "char:1414/comrade");
        battle.processRequests();
        double ended = hitEnemy(battle, dhpt, enemy);
        Assertions.assertEquals(1.0, ended / before, 0.03,
                "when the Bondmate state ends, the 20% vulnerability is removed");
        battle.castImmediate(dhpt.getSkills().get(SkillType.SKILL), dhpt, List.of(ally));
        battle.processRequests();
        double again = hitEnemy(battle, dhpt, enemy);
        Assertions.assertEquals(1.2, again / before, 0.03,
                "a new Skill/Bondmate re-applies the aura without stacking to 40%");

        Character e5 = CharacterFactory.create(DHPT, LEVEL);
        e5.setEidolonRank(5);
        Character control = CharacterFactory.create(ALLY, LEVEL);
        Enemy controlEnemy = BattleFixture.monster();
        Battle noE6 = BattleFixture.started(List.of(e5, control), List.of(controlEnemy), fixed());
        noE6.processRequests();
        double cBefore = hitEnemy(noE6, e5, controlEnemy);
        noE6.castImmediate(e5.getSkills().get(SkillType.SKILL), e5, List.of(control));
        noE6.processRequests();
        Assertions.assertEquals(1.0, hitEnemy(noE6, e5, controlEnemy) / cBefore, 0.03, "E5 control: no 20% aura");
    }

    private static double hitEnemy(Battle battle, Character attacker, Enemy enemy) {
        double before = enemy.getCurrentHp();
        battle.applyDamage(enemy, new com.laosun.aluminium.damage.Damage(attacker, enemy,
                com.laosun.aluminium.enums.DamageElement.PHYSICAL,
                com.laosun.aluminium.enums.DamageType.NORMAL, 1000));
        battle.processRequests();
        return before - enemy.getCurrentHp();
    }


    private static Random fixed() {
        return BattleFixture.alwaysRoll(1.0);
    }
}
