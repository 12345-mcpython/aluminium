package com.laosun.aluminium.test.content.characters.sam;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.entity.StubEnemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * 1310 Firefly (流萤): the two Action Advances, the talent's energy floor, and the full-energy dispel guard.
 *
 * <p>These were three small files in the same package; one class keeps the character together without changing any
 * assertion.
 */
public class FireflyTest {
    private static final int FIREFLY = 1310;
    private static final int LEVEL = 80;

    /**
     * Note: 25% of the REMAINING wait is skipped: what is left is 0.5 of what it was, and nothing moves without firing.
     */
    @Test
    public void theSkillLeavesThreeQuartersOfTheWait() {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(firefly), List.of(enemy), fixed());
        double before = remaining(battle, firefly);
        Assertions.assertTrue(before > 0, "the fixture must have a wait to skip: " + before);

        fireSkillCast(battle, firefly, enemy);
        double after = remaining(battle, firefly);

        Assertions.assertEquals(0.75, after / before, 1e-6,
                "「使自身下一次行动提前25%」 (advances her own next action by 25%): " + before + " -> " + after);
    }

    /**
     * 战技: 「消耗等同于自身生命上限 40% 的生命值…固定恢复等同于自身 60% 能量上限的能量…若当前生命值不足…降至 1 点」.
     *
     * <p>One cast: the cost is 40% of Max HP, the refund is 60% of Max Energy (the battle-start talent floor already put
     * her at half, so the refund lands exactly on full), and a cast from a sliver of HP stops at 1 instead of killing her.
     */
    @Test
    public void theSkillPaysFortyPercentOfMaxHpAndReturnsSixtyPercentOfTheEnergyCap() {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(firefly), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        double maxHp = firefly.getMaxHp();
        double maxEnergy = firefly.getMaxEnergy();
        double hpBefore = firefly.getCurrentHp();
        Assertions.assertEquals(maxHp, hpBefore, 1e-6, "precondition: she starts at full HP");
        // Below the cap, so the refund is measured rather than swallowed by the clamp.
        firefly.setCurrentEnergy(0);
        double energyBefore = firefly.getCurrentEnergy();

        fireSkillCast(battle, firefly, enemy);
        battle.processRequests();
        double hpAfter = firefly.getCurrentHp();
        double energyAfter = firefly.getCurrentEnergy();
        Assertions.assertAll("「消耗等同于自身生命上限 40% 的生命值」+「固定恢复等同于自身 60% 能量上限的能量」",
                () -> Assertions.assertEquals(hpBefore - maxHp * 0.4, hpAfter, 1e-6,
                        "40% of Max HP is paid"),
                () -> Assertions.assertEquals(maxEnergy * 0.6, energyAfter - energyBefore, 1e-6,
                        "60% of the energy cap is restored"));

        // 「若当前生命值不足…降至 1 点」: a second cast from 1 HP must leave her at 1, not dead.
        firefly.takeDamage(firefly.getCurrentHp() - 1);
        Assertions.assertEquals(1, firefly.getCurrentHp(), 1e-6, "precondition: one point of HP left");
        fireSkillCast(battle, firefly, enemy);
        battle.processRequests();
        Assertions.assertEquals(1, firefly.getCurrentHp(), 1e-6,
                "「若当前生命值不足，施放战技时当前生命值降至 1 点」 - the cost floors at one");
        Assertions.assertFalse(firefly.isDeath(), "the cast must not kill her");
    }

    /**
     * Note: 100% means the wait is gone.
     */
    @Test
    public void theUltimateRemovesTheWaitEntirely() {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(firefly), List.of(enemy), fixed());
        double before = remaining(battle, firefly);
        Assertions.assertTrue(before > 0, "the fixture must have a wait to skip: " + before);

        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, firefly, enemy, 0, 0));

        Assertions.assertEquals(0.0, remaining(battle, firefly), 1e-6,
                "「自身行动提前100%」 (advances her own action by 100%): " + before + " -> 0");
    }

    /**
     * F-9: Firefly's talent raises energy TO 50% at battle start -- a floor, not a gain.
     */
    @Test
    public void theFloorRaisesLowEnergyAndLeavesHighEnergyAlone() {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(firefly), List.of(EnemyFactory.create(1002011, 100, 1)), BattleFixture.seeded());
        battle.processRequests();
        firefly = battle.characters().getFirst();
        double max = firefly.getMaxEnergy();
        Assertions.assertTrue(max > 0, "precondition: she has an energy bar");

        double low = energyAfterTrigger(battle, firefly, 0.1 * max);
        double high = energyAfterTrigger(battle, firefly, 0.8 * max);
        System.out.println("[firefly_floor] max = " + max + " ; from 10% -> " + low + " ; from 80% -> " + high);

        Assertions.assertEquals(0.5 * max, low, 1e-6, "from below the floor, energy is raised TO 50%");
        Assertions.assertEquals(0.8 * max, high, 1e-6, "from above the floor, energy is left exactly as it was");
    }

    /**
     * Firefly (流萤) (1310) TALENT: "when energy is restored to the maximum, remove all of its own negative effects".
     *
     * <p>The first shipped reader of the {@code self_energy_percent} condition variable. matching() evaluates conditions,
     * so both directions are pinned: at full energy the rule matches, below full it must not. The engine mutation (flip
     * the ratio) is caught by the SECOND assertion -- with the ratio inverted a zero-energy unit reads Infinity.
     */
    @Test
    public void theRuleStatesItsGuardAndItsEffect() {
        var rules = new Battle[1];
        Character c = wearer(rules);
        // rulesFor does NOT evaluate conditions -- that is what makes it the shape test. matching() below is the
        // one that evaluates them, and it is why this test would have failed if it had used matching() at zero energy.
        var mine = c.getTriggerTable().rulesFor(TriggerEvent.ENERGY_GAINED).stream()
                .filter(r -> "talent_dispel_when_energy_full".equals(r.id())).toList();
        Assertions.assertEquals(1, mine.size(), "the rule is installed");
        Assertions.assertEquals(List.of("actor == self", "self_energy_percent >= 1.0"),
                mine.getFirst().conditions().stream().map(x -> x.source()).toList(), "its guard");
        Assertions.assertEquals("DISPEL", mine.getFirst().effects().getFirst().getOp(), "its effect");
        System.out.println("[1310] shape ok");
    }

    @Test
    public void theTalentReducesDamageAsHpFalls() {
        double full = incomingLoss(1.0, false);
        double atSixty = incomingLoss(0.6, false);
        double atTwenty = incomingLoss(0.2, false);

        Assertions.assertEquals(0.8, atSixty / full, 1e-6,
                "at 60% HP the linear talent gives 20% reduction (40% x (1-0.6)/(1-0.2))");
        Assertions.assertEquals(0.6, atTwenty / full, 1e-6,
                "at 20% HP the talent reaches its 40% maximum");
    }

    @Test
    public void theTalentConvertsAttackIntoBreakEffect() {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(firefly),
                List.of(EnemyFactory.create(1002011, 100, 1)), BattleFixture.seeded());
        battle.processRequests();

        Assertions.assertTrue(firefly.getAttribute(AttributeType.ATTACK).get() < 1800,
                "precondition: the bare character is below the 1800 ATK threshold");
        double before = firefly.getAttribute(AttributeType.BREAKING_EFFECT).get();

        firefly.getAttribute(AttributeType.ATTACK).addModifier(DoubleValue.Modifier.pure(100));
        Assertions.assertEquals(before, firefly.getAttribute(AttributeType.BREAKING_EFFECT).get(), 1e-9,
                "still below 1800: no Break Effect from the trace");

        double targetAtk = 1835;
        firefly.getAttribute(AttributeType.ATTACK).addModifier(DoubleValue.Modifier.pure(
                targetAtk - firefly.getAttribute(AttributeType.ATTACK).get()));
        double after = firefly.getAttribute(AttributeType.BREAKING_EFFECT).get();

        Assertions.assertEquals(3 * 0.008, after - before, 1e-9,
                "1835 ATK is 3 whole 10-point steps above 1800, so Break Effect gains 3 x 0.8%");
    }

    @Test
    public void theTechniqueAddsFireWeaknessAndDealsDamageAtWaveStart() {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Enemy first = StubEnemy.named("technique-one").withHealth(1_000_000).withDefence(0)
                .withToughness(1000).weakTo(DamageElement.ICE).build();
        Enemy second = StubEnemy.named("technique-two").withHealth(1_000_000).withDefence(0)
                .withToughness(1000).weakTo(DamageElement.ICE).build();
        Battle battle = new Battle(List.of(firefly), List.of(first, second), BattleFixture.alwaysRoll(1.0));
        battle.markTechniqueUsed(firefly);
        double attack = firefly.getAttribute(AttributeType.ATTACK).get();
        double fireDamage = 2.0 * attack * (1 - com.laosun.aluminium.content.Constant.TOUGHNESS_DAMAGE_REDUCTION);

        battle.startBattle();

        Assertions.assertAll("technique: every enemy gets Fire Weakness and 200% ATK Fire DMG",
                () -> Assertions.assertTrue(first.isWeakTo(DamageElement.FIRE), "first enemy has Fire Weakness"),
                () -> Assertions.assertTrue(second.isWeakTo(DamageElement.FIRE), "second enemy has Fire Weakness"),
                () -> Assertions.assertEquals(fireDamage, 1_000_000 - first.getCurrentHp(), 1e-6,
                        "first enemy takes 200% ATK Fire DMG"),
                () -> Assertions.assertEquals(fireDamage, 1_000_000 - second.getCurrentHp(), 1e-6,
                        "second enemy takes 200% ATK Fire DMG"));
    }

    /**
     * Incoming damage loss at one HP fraction, with an optional Ultimate first.
     */
    private static double incomingLoss(double hpFraction, boolean combustion) {
        Character firefly = CharacterFactory.create(FIREFLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(firefly), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        if (combustion) {
            battle.castImmediate(firefly.getSkills().get(SkillType.ULTRA), firefly, List.of(enemy));
        }
        double wanted = firefly.getMaxHp() * hpFraction;
        if (wanted < firefly.getCurrentHp()) {
            firefly.takeDamage(firefly.getCurrentHp() - wanted);
        }
        double before = firefly.getCurrentHp();
        battle.applyDamage(firefly, new com.laosun.aluminium.damage.Damage(enemy, firefly,
                DamageElement.PHYSICAL, com.laosun.aluminium.enums.DamageType.NORMAL, 100));
        return before - firefly.getCurrentHp();
    }

    @Test
    public void onlyAFullEnergyBarMatches() {
        var rules = new Battle[1];
        Character c = wearer(rules);
        Battle b = rules[0];
        Assertions.assertTrue(c.getCurrentEnergy() < c.getMaxEnergy(),
                "a fresh unit starts below its maximum (got " + c.getCurrentEnergy() + "/" + c.getMaxEnergy() + ")");
        Assertions.assertEquals(0, matched(c, b),
                "below full energy the talent must NOT fire");
        c.gainEnergy(c.getMaxEnergy() * 2.0);
        Assertions.assertEquals(c.getMaxEnergy(), c.getCurrentEnergy(), 1e-9, "the grant clamps to the cap");
        Assertions.assertEquals(1, matched(c, b),
                "at full energy the talent must fire -- this is the assertion the engine mutation trips");
        System.out.println("[1310] energy guard ok: " + c.getCurrentEnergy() + "/" + c.getMaxEnergy());
    }

    /**
     * The owner's remaining wait, read off the queue's public snapshot.
     */
    private static void fireSkillCast(Battle battle, Character firefly, Enemy enemy) {
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(TriggerEvent.SKILL_CAST,
                firefly, enemy, 0, 0, com.laosun.aluminium.enums.SkillCategory.BPSKILL, 2, 0, List.of(enemy)));
    }

    private static double remaining(Battle battle, Character unit) {
        for (Signal signal : battle.queue().snapshot()) {
            if (signal.getCanHit() == unit) {
                return battle.queue().getTimeRemaining(signal);
            }
        }
        throw new IllegalStateException("the unit is not in the action queue");
    }

    /**
     * Sets energy, fires the battle-start trigger again, and reports where it ended up.
     */
    private static double energyAfterTrigger(Battle battle, Character firefly, double start) {
        firefly.setCurrentEnergy(start);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.BATTLE_START, firefly, null, 0, 0));
        return firefly.getCurrentEnergy();
    }

    private static Character wearer(Battle[] out) {
        Character c = CharacterFactory.create(FIREFLY, LEVEL);
        Battle b = BattleFixture.started(List.of(c), List.of(EnemyFactory.create(1002011, 90, 1)), BattleFixture.seeded());
        out[0] = b;
        return c;
    }

    private static int matched(Character owner, Battle battle) {
        TriggerTable.TriggerContext ctx = new TriggerTable.TriggerContext(owner, owner, owner, 0, 0, null, battle,
                SkillCategory.UNSPECIFIED);
        return owner.getTriggerTable().matching(TriggerEvent.ENERGY_GAINED, ctx).stream()
                .filter(r -> "talent_dispel_when_energy_full".equals(r.id())).toList().size();
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}
