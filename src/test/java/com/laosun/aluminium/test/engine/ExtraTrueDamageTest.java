package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.buff.AbstractBuff;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.event.AttackEvent;
import com.laosun.aluminium.skill.DefaultSkill;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/**
 * acceptance: additional damage (附加伤害) and true damage (真实伤害), reproduced from the
 * real kits of 1309 Robin (知更鸟) and 1403 Tribbie (缇宝) (see {@code E:\code\blog\hsr\1309_知更鸟.md} /
 * {@code 1403_缇宝.md}).
 *
 * <p><b>Additional damage (附加伤害)</b> official definition: "makes the hit target take 1 extra
 * instance of damage; this damage is not considered to have dealt 1 attack"
 * to it goes through the full zones (its base is a panel value: ATK / MaxHP  x  multiplier) and is
 * flagged {@code notCountsAsAttack()}.
 *
 * <p><b>True damage (真伤, true damage)</b> (Tribbie E1): the base is derived from this attack's total damage
 * value, so it skips every zone.
 *
 * <p>Attackers are plain Lv80 characters with ATK 100 / MaxHP 1000 and no boost or crit panel
 * attributes; defenders below use DEFENCE 0 unless stated otherwise.
 */
public class ExtraTrueDamageTest {
    private static final double EPS = 1e-6;

    private static Character character() {
        return Character.fromAttributes("ally", 1000, 100, 100, 100);   // ATK 100 / MaxHP 1000
    }

    private static Enemy enemy(String name) {
        return enemy(name, 1_000_000, 0);
    }

    private static Enemy enemy(String name, double hp, double defence) {
        return Enemy.fromAttributes(name, hp, defence, 100, 100);
    }

    private static Battle battle(List<Character> allies, List<Enemy> enemies) {
        return new Battle(allies, enemies, BattleFixture.seeded());
    }

    private static double damageTaken(Enemy enemy) {
        return enemy.getMaxHp() - enemy.getCurrentHp();
    }

    private static Skill singleAttack() {
        return new DefaultSkill(1001, 1, 1);       // real data: SingleAttack  x 0.5
    }

    private static Skill aoeAttack() {
        return new DefaultSkill(1001, 3, 1);       // real data: AoEAttack  x 0.9
    }

    @Test
    public void concertoStyleAdditionalDamageHitsTheMainTargetOnceWithFixedCritAndNoRetrigger() {
        // clause 1: the additional damage lands only on the main target, exactly once per attack cast
        Character robin = character();
        Character mainC = character();
        Enemy first = enemy("e1");
        Enemy main = enemy("e2");
        Enemy third = enemy("e3");
        Battle aoeBattle = battle(List.of(robin, mainC), List.of(first, main, third));
        ConcertoBuff concerto = new ConcertoBuff(2, robin);
        robin.getBuffManager().addBuff(concerto);

        aoeBattle.castImmediate(aoeAttack(), mainC, List.of(main));    // main target = e2

        // mainC's AOE: 90 per enemy; additional damage triggers only 1 time and lands only on the main target
        // 120 (120%  x  Robin's ATK 100)  x  fixed crit 2.5 (100% crit rate / 150% crit DMG) = 300
        double firstTaken = damageTaken(first);
        double mainTaken = damageTaken(main);
        double thirdTaken = damageTaken(third);
        int aoeTriggerCount = concerto.triggerCount;

        // clause 2: the fixed crit is not overwritten by the attacker's panel; attacker's panel crit rate = 0,
        // so if assemble still rolled by the panel, additional damage would be only 120 instead of 300
        Character robinFixedCrit = character();
        Character mainCFixedCrit = character();
        Enemy boss = enemy("boss");
        Battle fixedCritBattle = battle(List.of(robinFixedCrit, mainCFixedCrit), List.of(boss));
        robinFixedCrit.getBuffManager().addBuff(new ConcertoBuff(2, robinFixedCrit));

        fixedCritBattle.castImmediate(singleAttack(), mainCFixedCrit, List.of(boss));

        double fixedCritTaken = damageTaken(boss);

        // clause 3: the additional damage instance "is not considered to have dealt 1 attack" to no recursive trigger
        Character robinNoRetrigger = character();
        Character mainCNoRetrigger = character();
        Enemy bossNoRetrigger = enemy("boss");
        Battle noRetriggerBattle = battle(List.of(robinNoRetrigger, mainCNoRetrigger), List.of(bossNoRetrigger));
        ConcertoBuff noRetrigger = new ConcertoBuff(2, robinNoRetrigger);
        robinNoRetrigger.getBuffManager().addBuff(noRetrigger);

        noRetriggerBattle.castImmediate(singleAttack(), mainCNoRetrigger, List.of(bossNoRetrigger));

        int noRetriggerCount = noRetrigger.triggerCount;
        double noRetriggerTaken = damageTaken(bossNoRetrigger);

        Assertions.assertAll("concerto additional damage on the main target",
                () -> Assertions.assertEquals(90, firstTaken, EPS,
                        "concerto: a non-main AOE target takes only the AOE hit"),
                () -> Assertions.assertEquals(90 + 300, mainTaken, EPS,
                        "concerto: the main target takes the AOE hit plus one 120% ATK instance at fixed crit"),
                () -> Assertions.assertEquals(90, thirdTaken, EPS,
                        "concerto: the other non-main AOE target takes only the AOE hit"),
                () -> Assertions.assertEquals(1, aoeTriggerCount,
                        "concerto: triggers only once after each attack cast"),
                () -> Assertions.assertEquals(50 + 300, fixedCritTaken, EPS,
                        "concerto: the fixed 100% / 150% crit is not overwritten by the 0% panel crit"),
                () -> Assertions.assertEquals(1, noRetriggerCount,
                        "concerto: the additional instance does not retrigger the attack event"),
                () -> Assertions.assertEquals(50 + 300, noRetriggerTaken, EPS,
                        "concerto: the additional instance still lands once alongside the basic attack"));
    }

    @Test
    public void additionalDamageStopsWhenTheMainDamageAlreadyKilledTheTarget() {
        Character robin = character();
        Character mainC = character();
        Enemy fragile = enemy("boss", 50, 0);        // mainC's basic attack is exactly 50 to killed on the spot
        Battle battle = battle(List.of(robin, mainC), List.of(fragile));
        ConcertoBuff concerto = new ConcertoBuff(2, robin);
        robin.getBuffManager().addBuff(concerto);

        battle.castImmediate(singleAttack(), mainC, List.of(fragile));

        // the event fires as usual (an attack did happen), but the main target is already dead to no more additional damage
        Assertions.assertAll("concerto additional damage on an already dead main target",
                () -> Assertions.assertEquals(1, concerto.triggerCount,
                        "concerto: the attack event still fires when the main target dies"),
                () -> Assertions.assertEquals(50, damageTaken(fragile), EPS,
                        "concerto: no additional damage instance is applied to the corpse"));
    }

    @Test
    public void zoneStyleAdditionalDamageHitsTheHighestHpSurvivorAndFallsBackWhenItDies() {
        // clause 1: the zone fires once per hit target and each instance picks the highest current HP
        Character tribbie = character();
        Character mainC = character();
        Enemy high = enemy("e1", 300_000, 0);
        Enemy mid = enemy("e2", 200_000, 0);
        Enemy low = enemy("e3", 100_000, 0);
        Battle aoeBattle = battle(List.of(tribbie, mainC), List.of(high, mid, low));
        tribbie.getBuffManager().addBuff(new TribbieZoneBuff(2, tribbie));

        aoeBattle.castImmediate(aoeAttack(), mainC, List.of(mid));

        // AOE  x 0.9 to 90 each; the zone fires "for each target that is attacked" to 3 times  x  (12%  x  MaxHP 1000 = 120)
        // each time it picks the "highest current HP among the hit targets" to all of them land on e1
        double highTaken = damageTaken(high);
        double midTaken = damageTaken(mid);
        double lowTaken = damageTaken(low);

        // clause 2: a killed highest-HP target is skipped and the instances fall back to the survivors
        Character tribbieFallback = character();
        Character mainCFallback = character();
        Enemy fragile = enemy("e1", 50, 0);          // the highest current-HP target, but it will be killed by the main damage
        Enemy survivor = enemy("e2", 200_000, 0);
        Enemy lowFallback = enemy("e3", 100_000, 0);
        Battle fallbackBattle = battle(List.of(tribbieFallback, mainCFallback), List.of(fragile, survivor, lowFallback));
        tribbieFallback.getBuffManager().addBuff(new TribbieZoneBuff(2, tribbieFallback));

        fallbackBattle.castImmediate(aoeAttack(), mainCFallback, List.of(survivor));

        // AOE 90 per enemy: e1 is killed to all 3 additional damage instances land on e2, the "currently alive + highest HP" one
        double fragileTaken = damageTaken(fragile);
        double survivorTaken = damageTaken(survivor);
        double lowFallbackTaken = damageTaken(lowFallback);

        Assertions.assertAll("zone-style additional damage on the highest-HP hit target",
                () -> Assertions.assertEquals(90 + 360, highTaken, EPS,
                        "zone: the highest-HP hit target takes the AOE hit plus 3 x 12% MaxHP"),
                () -> Assertions.assertEquals(90, midTaken, EPS,
                        "zone: the main target takes only the AOE hit"),
                () -> Assertions.assertEquals(90, lowTaken, EPS,
                        "zone: the lowest-HP hit target takes only the AOE hit"),
                () -> Assertions.assertEquals(50, fragileTaken, EPS,
                        "zone: a corpse takes no more damage"),
                () -> Assertions.assertEquals(90 + 360, survivorTaken, EPS,
                        "zone: all 3 instances fall back to the highest-HP survivor"),
                () -> Assertions.assertEquals(90, lowFallbackTaken, EPS,
                        "zone: the other survivor takes only the AOE hit"));
    }

    @Test
    public void zoneStyleAdditionalDamageDoesNotTriggerWhenEveryHitTargetDies() {
        Character tribbie = character();
        Character mainC = character();
        Enemy fragile = enemy("boss", 50, 0);
        Battle battle = battle(List.of(tribbie, mainC), List.of(fragile));
        tribbie.getBuffManager().addBuff(new TribbieZoneBuff(2, tribbie));

        battle.castImmediate(aoeAttack(), mainC, List.of(fragile));

        // every hit target dies to none of the 3 additional damage instances is produced (no retargeting to targets that were not attacked)
        Assertions.assertEquals(50, damageTaken(fragile), EPS);
    }

    @Test
    public void zoneE1StyleTrueDamageUsesTheAttackTotalAndIgnoresEveryZone() {
        Character tribbie = character();
        Character mainC = character();
        Enemy boss = enemy("boss", 1_000_000, 10_000);                    // DEFENCE 10000
        boss.setDamageResist(Map.of(DamageElement.QUANTUM, 0.9));         // quantum RES 0.9
        Battle battle = battle(List.of(tribbie, mainC), List.of(boss));
        tribbie.getBuffManager().addBuff(new TribbieE1Buff(2, tribbie));

        // mainC's basic attack (ice,  x 0.5): 100  x  0.5 = 50 to defence zone 1000 / (10000 + 1000)
        double mainDamage = 50.0 * 1000.0 / 11_000.0;

        battle.castImmediate(singleAttack(), mainC, List.of(boss));

        // true damage = this attack's total damage  x  24% (D2 undecided: no overflow occurs here, so both readings agree)
        Assertions.assertEquals(mainDamage * 1.24, damageTaken(boss), 1e-9);
    }

    @Test
    public void additionalDamageGoesThroughZonesWhileTrueDamageSkipsThem() {
        Character attacker = character();
        Enemy armoured = enemy("boss", 1_000_000, 1150);                  // DEFENCE 1150
        Battle battle = battle(List.of(attacker), List.of(armoured));

        double additional = battle.applyAdditionalDamage(attacker, armoured, DamageElement.PHYSICAL, 1000);
        double trueDamage = battle.applyTrueDamage(attacker, armoured, DamageElement.PHYSICAL, 1000);

        // additional damage's base is a panel value to goes through the defence zone; true damage to as-is
        Assertions.assertAll("zones on the same armoured target",
                () -> Assertions.assertEquals(1000.0 * 1000.0 / 2150.0, additional, EPS,
                        "additional damage: goes through the defence zone"),
                () -> Assertions.assertEquals(1000, trueDamage, EPS,
                        "true damage: skips the defence zone as-is"));
    }

    // ==================================================================
    // "Character effects" embedded in the test: the real implementation is not wired up yet;
    // here they are reproduced with the documented values
    // ==================================================================

    /**
     * Skeleton for a damage-reacting buff with no actual effect (applyEffect / removeBuff left empty; only the duration decreases).
     */
    private abstract static class DamageReactor extends AbstractBuff {
        protected final CanHit owner;

        private DamageReactor(int duration, CanHit owner) {
            super(duration, false);
            this.owner = owner;
        }

        @Override
        public boolean canAct() {
            return true;
        }

        @Override
        public void applyEffect(CanHit target) {
        }

        @Override
        public void removeBuff(CanHit target) {
        }

        @Override
        public void tickEffect(CanHit target) {
            decreaseDuration();
        }

        /**
         * The "highest current HP" survivor among the hit targets; null if all are dead.
         */
        protected static CanHit highestHpAlive(List<? extends CanHit> candidates) {
            CanHit best = null;
            for (CanHit candidate : candidates) {
                if (candidate.isDeath()) {
                    continue;
                }
                if (best == null || candidate.getCurrentHp() > best.getCurrentHp()) {
                    best = candidate;
                }
            }
            return best;
        }
    }

    /**
     * 1309 Robin [协奏]: after an ally target casts an attack, deal 1 instance of physical
     * additional damage equal to 120% of her own ATK, with a fixed 100% crit rate / 150% crit DMG.
     * The target is the main target (D1(i)); if the main target is already dead, this instance is
     * skipped.
     */
    private static class ConcertoBuff extends DamageReactor implements AttackEvent {
        private int triggerCount;

        private ConcertoBuff(int duration, CanHit owner) {
            super(duration, owner);
        }

        @Override
        public void afterAttack(Battle battle, CanHit attacker, CanHit mainTarget,
                                List<? extends CanHit> hitTargets, double totalDamage) {
            triggerCount++;
            if (mainTarget == null || mainTarget.isDeath()) {
                return;                                   // D1(i): main target already dead to no damage this instance
            }
            double base = owner.getAttribute(AttributeType.ATTACK).get() * 1.2;
            Damage extra = new Damage(owner, mainTarget, DamageElement.PHYSICAL, DamageType.ADDITIONAL, base);
            extra.fixedCrit(true, 1.5).notCountsAsAttack();   // fixed 100% / 150%
            battle.applyDamage(mainTarget, extra);
        }
    }

    /**
     * 1403 Tribbie zone (结界, zone): after an ally attacks, "for each target that is attacked", deal
     * 1 instance of quantum additional damage equal to 12% of Tribbie's MaxHP to the hit target with
     * the highest current HP.
     */
    private static class TribbieZoneBuff extends DamageReactor implements AttackEvent {
        private TribbieZoneBuff(int duration, CanHit owner) {
            super(duration, owner);
        }

        @Override
        public void afterAttack(Battle battle, CanHit attacker, CanHit mainTarget,
                                List<? extends CanHit> hitTargets, double totalDamage) {
            double base = owner.getMaxHp() * 0.12;
            for (int i = 0; i < hitTargets.size(); i++) {
                CanHit target = highestHpAlive(hitTargets);
                if (target == null) {
                    return;                               // all dead to the remaining instances are void
                }
                battle.applyAdditionalDamage(owner, target, DamageElement.QUANTUM, base);
            }
        }
    }

    /**
     * 1403 Tribbie E1: to the target (of the additional damage) deal extra true damage equal to 24%
     * of this attack's total damage value.
     * Here the main target is used as an approximation of "the target the additional damage was
     * dealt to" (TODO: wire it up through E1's full chain).
     */
    private static class TribbieE1Buff extends DamageReactor implements AttackEvent {
        private TribbieE1Buff(int duration, CanHit owner) {
            super(duration, owner);
        }

        @Override
        public void afterAttack(Battle battle, CanHit attacker, CanHit mainTarget,
                                List<? extends CanHit> hitTargets, double totalDamage) {
            if (mainTarget == null || mainTarget.isDeath()) {
                return;
            }
            battle.applyTrueDamage(owner, mainTarget, DamageElement.QUANTUM, totalDamage * 0.24);
        }
    }
}
