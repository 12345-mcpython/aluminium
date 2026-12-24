package com.laosun.aluminium.test.content.enemies;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.buff.DotBuff;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.entity.EnemySkill;
import com.laosun.aluminium.test.support.BattleFixture;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * Enemy-owned rules are delivered to the owner's table and use the owner's camp for allies.
 */
public class EnemyOwnedRulesTest {

    private static final String DEFENCE_DOWN = "MCommon_DefenceRatioDown";

    @Test
    public void aMonsterOwnsItsTableAndUnownedMonstersStayEmpty() {
        Assertions.assertFalse(EnemyFactory.create(2012010, 90, 1).getTriggerTable().isEmpty());
        Assertions.assertTrue(EnemyFactory.create(2013010, 90, 1).getTriggerTable().isEmpty(),
                "only a monster with an authored enemy file receives a table");
    }

    @Test
    public void theLanternDragonfishesDeathrattleHitsOnlyTheOtherMonsterAllies() {
        Character hero = Character.fromAttributes("hero", 1_000_000, 100, 100, 100);
        Enemy lantern = EnemyFactory.create(2012010, 90, 1);
        Enemy firstAlly = EnemyFactory.create(3024020, 90, 1);
        Enemy secondAlly = EnemyFactory.create(4012010, 90, 1);
        Battle battle = BattleFixture.started(List.of(hero), List.of(lantern, firstAlly, secondAlly));

        double firstHp = firstAlly.getCurrentHp();
        double secondHp = secondAlly.getCurrentHp();
        double firstDefence = firstAlly.getAttribute(AttributeType.DEFENCE).get();
        double firstStance = firstAlly.getStance();

        battle.applyDamage(lantern, new Damage(hero, lantern, DamageElement.PHYSICAL, DamageType.NORMAL,
                lantern.getMaxHp() * 3));
        battle.processRequests();

        Assertions.assertTrue(lantern.isDeath(), "the caster actually died, so DEATH fired through settlement");
        Assertions.assertEquals(1_000_000, hero.getCurrentHp(), 1e-6,
                "AllTeammate is the monster camp: the player is not hit by this deathrattle");
        Assertions.assertTrue(firstAlly.getCurrentHp() < firstHp, "the first monster ally takes the fire damage");
        Assertions.assertTrue(secondAlly.getCurrentHp() < secondHp, "every other monster ally is a target");
        Assertions.assertEquals(firstStance - 30, firstAlly.getStance(), 1e-6,
                "the same instance reduces each ally's stance by 30");
        Assertions.assertTrue(firstAlly.getBuffManager().hasState("MCommon_DefenceRatioDown"),
                "the named defence-down state is attached");
        Assertions.assertTrue(firstAlly.getAttribute(AttributeType.DEFENCE).get() < firstDefence,
                "the state lowers defence, not merely stores a label");
        Assertions.assertTrue(secondAlly.getBuffManager().hasState("MCommon_DefenceRatioDown"),
                "the second ally also receives the 100% base-chance debuff");
    }

    @Test
    public void brilliantNightDebuffsTwoDistinctOpponentsWhenMoreThanTwoAreAlive() {
        List<Character> players = party(4);
        Enemy lantern = requiredRotationCarrier();
        Battle battle = BattleFixture.started(players, List.of(lantern), new FixedDoubleRandom(0.0));
        double[] hp = players.stream().mapToDouble(Character::getCurrentHp).toArray();

        EnemySkill move = lantern.nextActionSkill();
        Assertions.assertNotNull(move);
        Assertions.assertEquals(201201001, move.getSourceId(), "the normal action carries its sourced ability id");
        move.execute(battle, lantern, List.of(players.getFirst()));

        for (int i = 0; i < players.size(); i++) {
            Assertions.assertTrue(players.get(i).getCurrentHp() < hp[i], "the 150% Fire attack is an AoE");
        }
        Assertions.assertEquals(2, marked(players), "more than two players selects two distinct candidates");
    }

    @Test
    public void brilliantNightUsesOneCandidateAtTwoOpponentsAndHonoursItsEightyPercentChance() {
        List<Character> two = party(2);
        Enemy lantern = requiredRotationCarrier();
        Battle battle = BattleFixture.started(two, List.of(lantern), new FixedDoubleRandom(0.0));
        lantern.nextActionSkill().execute(battle, lantern, List.of(two.getFirst()));
        Assertions.assertEquals(1, marked(two), "the <=2 branch retargets one random player");

        List<Character> four = party(4);
        Enemy missedLantern = requiredRotationCarrier();
        Battle missedBattle = BattleFixture.started(four, List.of(missedLantern), new FixedDoubleRandom(1.0));
        missedLantern.nextActionSkill().execute(missedBattle, missedLantern, List.of(four.getFirst()));
        Assertions.assertEquals(0, marked(four), "a roll above the final hit chance misses each selected player's debuff roll");
    }

    @Test
    public void brilliantNightExcludesPlayersAlreadyHoldingTheDefenceDownState() {
        for (int seed = 0; seed < 24; seed++) {
            List<Character> players = party(5);
            players.get(0).getBuffManager().addBuff(new StateBuff(DEFENCE_DOWN, 2));
            players.get(1).getBuffManager().addBuff(new StateBuff(DEFENCE_DOWN, 2));
            Enemy lantern = requiredRotationCarrier();
            Battle battle = BattleFixture.started(players, List.of(lantern), new FixedDoubleRandom(seed, 0.0));
            lantern.nextActionSkill().execute(battle, lantern, List.of(players.getFirst()));

            Assertions.assertEquals(4, marked(players),
                    "seed " + seed + ": the two already marked players are excluded, two of the remaining three gain the state");
            Assertions.assertTrue(players.get(0).getBuffManager().hasState(DEFENCE_DOWN));
            Assertions.assertTrue(players.get(1).getBuffManager().hasState(DEFENCE_DOWN));
        }
    }

    @Test
    public void wolfMealsApplyTheSourcedElectricDotForKuiAndDireShade() {
        for (int monsterId : List.of(2022050, 2022051)) {
            Character victim = Character.fromAttributes("shocked", 1_000_000, 100, 100, 100);
            Enemy wolf = EnemyFactory.create(monsterId, 90, 1);
            Battle battle = BattleFixture.started(List.of(victim), List.of(wolf), BattleFixture.alwaysRoll(0.0));
            EnemySkill move = wolf.nextActionSkill();
            Assertions.assertEquals(monsterId == 2022050 ? 202205001 : 202205101, move.getSourceId());
            double hpBefore = victim.getCurrentHp();

            move.execute(battle, wolf, List.of(victim));

            Assertions.assertTrue(victim.getCurrentHp() < hpBefore, "the direct Thunder hit settles");
            List<DotBuff> dots = victim.getBuffManager().allBuffsOf(DotBuff.class);
            Assertions.assertEquals(1, dots.size(), "one hit adds one electric-charge DOT");
            DotBuff charge = dots.getFirst();
            Assertions.assertEquals(DamageElement.THUNDER, charge.getElement());
            Assertions.assertEquals("MCommon_DOT_Electric", charge.getBuffName());
            Assertions.assertEquals(wolf, charge.getSource());
            Assertions.assertEquals(3, charge.remainingTurns());
            Assertions.assertEquals(wolf.getAttribute(AttributeType.ATTACK).get() * 1.5,
                    charge.damagePerTick(), 1e-6, "the fixed tick is 150% of the applying monster's ATK");
        }
    }

    @Test
    public void outerFlamesBellowAddsBurnAndEveryRainProjectileAddsItsOwnLayer() {
        Character victim = Character.fromAttributes("burned", 10_000_000, 100, 100, 100);
        Enemy outerFlame = EnemyFactory.create(8003020, 90, 1);
        Battle battle = BattleFixture.started(List.of(victim), List.of(outerFlame), BattleFixture.alwaysRoll(0.0));
        EnemySkill bellow = outerFlame.nextActionSkill();
        Assertions.assertEquals(800302001, bellow.getSourceId());

        bellow.execute(battle, outerFlame, List.of(victim));

        Assertions.assertEquals(1, burnLayers(victim), "the single-target Fire hit adds one layer");
        DotBuff burn = burn(victim).getFirst();
        Assertions.assertEquals(DamageElement.FIRE, burn.getElement());
        Assertions.assertEquals("MMonster_XP_Elite01_00_Burn", burn.getBuffName());
        Assertions.assertEquals(outerFlame, burn.getSource());
        Assertions.assertEquals(2, burn.remainingTurns());
        Assertions.assertEquals(0, burn.getMaxStacks(), "the raw modifier states no explicit layer ceiling");
        Assertions.assertEquals(outerFlame.getAttribute(AttributeType.ATTACK).get() * 0.5,
                burn.damagePerTick(), 1e-6, "one burn layer ticks for 50% of the applier's ATK");

        EnemySkill drawEssence = outerFlame.nextActionSkill();
        Assertions.assertEquals(800302002, drawEssence.getSourceId());
        Assertions.assertTrue(drawEssence.isNonDamaging(), "汲取炎华 is a real cast with no damage task");
        double hpBeforeUtilityCast = victim.getCurrentHp();
        drawEssence.execute(battle, outerFlame, List.of(victim));
        Assertions.assertEquals(hpBeforeUtilityCast, victim.getCurrentHp(), 0,
                "a non-damaging action must not enter the minimum-damage hit path");
        Assertions.assertEquals(1, outerFlame.getResources().value("xp_fire_elite_burning_modifier_2"));
        Assertions.assertEquals(2, outerFlame.getResources().value("phase_flag"));
        Assertions.assertEquals(1, outerFlame.getResources().value("stance_break_sign"));

        EnemySkill rain = outerFlame.nextActionSkill();
        Assertions.assertEquals(800302003, rain.getSourceId());
        rain.execute(battle, outerFlame, List.of(victim));

        Assertions.assertEquals(6, burnLayers(victim),
                "five projectiles all landed, and each connected instance added one separate burn layer");
        Assertions.assertTrue(burn(victim).stream().allMatch(dot -> dot.getSource() == outerFlame));
    }

    @Test
    public void outerFlameAlternatesItsBurningPhaseAndBreakClearsTheStackedAttackBuffs() {
        Character victim = Character.fromAttributes("durable", 100_000_000, 100, 100, 100);
        Enemy outerFlame = EnemyFactory.create(8003020, 90, 1);
        Battle battle = BattleFixture.started(List.of(victim), List.of(outerFlame), BattleFixture.alwaysRoll(0.0));
        double baseAttack = outerFlame.getAttribute(AttributeType.ATTACK).get();

        EnemySkill opening = outerFlame.nextActionSkill();
        Assertions.assertEquals(800302001, opening.getSourceId());
        opening.execute(battle, outerFlame, List.of(victim));
        EnemySkill drawEssence = outerFlame.nextActionSkill();
        Assertions.assertEquals(800302002, drawEssence.getSourceId());
        drawEssence.execute(battle, outerFlame, List.of(victim));

        for (int layer = 1; layer <= 3; layer++) {
            EnemySkill rain = outerFlame.nextActionSkill();
            Assertions.assertEquals(800302003, rain.getSourceId(), "the burning phase starts again with 净炎之雨");
            rain.execute(battle, outerFlame, List.of(victim));

            EnemySkill molten = outerFlame.nextActionSkill();
            Assertions.assertEquals(800302004, molten.getSourceId(), "each rain is followed by 熔聚");
            Assertions.assertTrue(molten.isNonDamaging());
            molten.execute(battle, outerFlame, List.of(victim));
            Assertions.assertEquals(layer,
                    outerFlame.getBuffManager().stacksOf("internal:8003020/molten_layers"));
            Assertions.assertEquals(baseAttack * (1 + 0.3 * layer),
                    outerFlame.getAttribute(AttributeType.ATTACK).get(), 1e-6,
                    "each 熔聚 application adds 30% of base ATK, not 30% of the current panelled value");
        }

        EnemySkill rainAgain = outerFlame.nextActionSkill();
        Assertions.assertEquals(800302003, rainAgain.getSourceId());
        rainAgain.execute(battle, outerFlame, List.of(victim));
        EnemySkill cappedMolten = outerFlame.nextActionSkill();
        Assertions.assertEquals(800302004, cappedMolten.getSourceId());
        cappedMolten.execute(battle, outerFlame, List.of(victim));
        Assertions.assertEquals(3, outerFlame.getBuffManager().stacksOf("internal:8003020/molten_layers"),
                "a fourth 熔聚 does not create a fourth layer");
        Assertions.assertEquals(baseAttack * 1.9,
                outerFlame.getAttribute(AttributeType.ATTACK).get(), 1e-6);

        DamageElement breakElement = outerFlame.getStanceWeak().stream().findFirst()
                .orElseThrow(() -> new AssertionError("8003020 must have a weakness for the break path"));
        battle.reduceToughness(victim, outerFlame, breakElement, outerFlame.getMaxStance(), null);
        Assertions.assertTrue(outerFlame.isBroken(), "the actual break event must have fired");
        Assertions.assertEquals(1, outerFlame.getResources().value("phase_flag"));
        Assertions.assertEquals(0, outerFlame.getResources().value("xp_fire_elite_burning_modifier_2"));
        Assertions.assertEquals(0, outerFlame.getResources().value("stance_break_sign"));
        Assertions.assertEquals(0, outerFlame.getBuffManager().stacksOf("internal:8003020/molten_layers"));
        Assertions.assertEquals(baseAttack, outerFlame.getAttribute(AttributeType.ATTACK).get(), 1e-6,
                "break removes the named attack-up modifier together with all of its layers");
        Assertions.assertEquals(800302001, outerFlame.nextActionSkill().getSourceId(),
                "after break the enemy opens again on the calm-phase rotation");
    }

    @Test
    public void eachArborElderHitAddsOneCappedWindshearApplication() {
        Character victim = Character.fromAttributes("windsheared", 10_000_000, 100, 100, 100);
        Enemy elder = EnemyFactory.create(2023030, 90, 1);
        Battle battle = BattleFixture.started(List.of(victim), List.of(elder), BattleFixture.alwaysRoll(0.0));

        EnemySkill ritual = elder.nextActionSkill();
        Assertions.assertEquals(202303001, ritual.getSourceId());
        ritual.execute(battle, elder, List.of(victim));
        Assertions.assertEquals(4, poison(victim).size(),
                "four random single-target projectiles all hit the sole player and each applies its own layer");
        for (DotBuff layer : poison(victim)) {
            Assertions.assertEquals(DamageElement.WIND, layer.getElement());
            Assertions.assertEquals("MCommon_DOT_Poison", layer.getBuffName());
            Assertions.assertEquals(elder, layer.getSource());
            Assertions.assertEquals(0.7 * elder.getAttribute(AttributeType.ATTACK).get(),
                    layer.damagePerTick(), 1e-6, "each layer ticks for 70% of the applier's frozen ATK");
            Assertions.assertEquals(3, layer.remainingTurns());
            Assertions.assertEquals(5, layer.getMaxStacks(), "only five of the applications may deal damage on one tick");
        }
        double beforeTick = victim.getCurrentHp();
        battle.tickDots(victim);
        Assertions.assertTrue(victim.getCurrentHp() < beforeTick, "the wind damage actually settles on a tick");

        EnemySkill guiding = elder.nextActionSkill();
        Assertions.assertEquals(202303002, guiding.getSourceId());
        guiding.execute(battle, elder, List.of(victim));
        Assertions.assertEquals(5, poison(victim).size(), "the Blast main target takes the direct rider too");

        EnemySkill thorns = elder.nextActionSkill();
        Assertions.assertEquals(202303003, thorns.getSourceId());
        thorns.execute(battle, elder, List.of(victim));
        Assertions.assertEquals(6, poison(victim).size(), "the next single-target hit adds its own layer");
        Assertions.assertTrue(poison(victim).stream().allMatch(dot -> dot.getMaxStacks() == 5),
                "every application carries the sourced five-layer tick ceiling");
    }

    private static List<DotBuff> poison(Character victim) {
        return victim.getBuffManager().allBuffsOf(DotBuff.class).stream()
                .filter(dot -> "MCommon_DOT_Poison".equals(dot.getBuffName())).toList();
    }

    private static List<DotBuff> burn(Character victim) {
        return victim.getBuffManager().allBuffsOf(DotBuff.class).stream()
                .filter(dot -> "MMonster_XP_Elite01_00_Burn".equals(dot.getBuffName())).toList();
    }

    private static int burnLayers(Character victim) {
        return burn(victim).size();
    }

    private static Enemy requiredRotationCarrier() {
        return EnemyFactory.create(2012010, 90, 1);
    }

    private static List<Character> party(int size) {
        java.util.ArrayList<Character> players = new java.util.ArrayList<>();
        for (int i = 0; i < size; i++) {
            players.add(Character.fromAttributes("hero" + i, 1_000_000, 100, 100, 100));
        }
        return players;
    }

    private static long marked(List<Character> players) {
        return players.stream().filter(player -> player.getBuffManager().hasState(DEFENCE_DOWN)).count();
    }

    /** Buff rolls use nextDouble; the draw for excluded candidates uses nextInt and still varies by seed. */
    private static final class FixedDoubleRandom extends Random {
        private final double value;

        FixedDoubleRandom(double value) {
            this(0, value);
        }

        FixedDoubleRandom(long seed, double value) {
            super(seed);
            this.value = value;
        }

        @Override
        public double nextDouble() {
            return value;
        }
    }
}
