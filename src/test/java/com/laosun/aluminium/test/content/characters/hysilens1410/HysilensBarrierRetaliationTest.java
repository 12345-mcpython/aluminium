package com.laosun.aluminium.test.content.characters.hysilens1410;

import com.laosun.aluminium.buff.DotBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 1410 Hysilens's barrier records each DoT instance an enemy inside it takes, then answers at the next turn start or
 * after an ally's single attack with one Physical DoT (80% ATK, 96% at E6) per recorded instance, capped at 8 (12 at E6).
 */
public class HysilensBarrierRetaliationTest {
    private static final int HYSILENS = 1410;
    private static final int LEVEL = 80;
    private static final String BARRIER = "char:1410/barrier";
    private static final String TALLY = "internal:1410/echo_tally";
    private static final String GUARD = "internal:1410/echo_guard";

    @Test
    public void dotsTakenInsideTheZoneAreAnsweredOnceAfterAnAllyAttackAndDoNotRetrigger() {
        Scene s = scene(0, 1_000_000);
        s.plantDots(s.enemies.get(0), 1);
        s.battle.tickDots(s.enemies.get(0));
        Assertions.assertEquals(1, s.enemies.get(0).getBuffManager().stacksOf(TALLY),
                "one DoT instance taken inside the barrier records one layer");
        s.observe();

        s.allyAttack();
        Assertions.assertEquals(1, s.hits.size(), "the recorded DoT is answered by exactly one Physical DoT instance");
        Assertions.assertEquals(DamageType.DOT, s.hits.get(0).getType(), "the answer is damage-over-time, not an attack");
        Assertions.assertSame(s.her, s.hits.get(0).getAttacker(), "it is Hysilens who deals the answer");
        Assertions.assertEquals(0.8 * s.her.getAttribute(com.laosun.aluminium.enums.AttributeType.ATTACK).get(),
                s.hits.get(0).breakdown().get("base"), 1e-6, "80% of Hysilens's ATK at E0");
        Assertions.assertEquals(0, s.enemies.get(0).getBuffManager().stacksOf(TALLY),
                "the tally is cleared after the checkpoint");
        Assertions.assertFalse(s.her.getBuffManager().hasState(GUARD), "the retrigger guard is removed");

        s.allyAttack();
        Assertions.assertEquals(1, s.hits.size(),
                "the answer does not record itself and a checkpoint with no new DoTs adds no hit");
    }

    @Test
    public void eachTargetAnswersItsOwnTallyAtTurnStartAndE0CapsAtEight() {
        Scene s = scene(0, 1_000_000, 1_000_000);
        Enemy many = s.enemies.get(0);
        Enemy few = s.enemies.get(1);
        s.plantDots(many, 10);
        s.plantDots(few, 2);
        s.battle.tickDots(many);
        s.battle.tickDots(few);
        Assertions.assertEquals(8, many.getBuffManager().stacksOf(TALLY), "10 instances are capped at 8 at E0");
        Assertions.assertEquals(2, few.getBuffManager().stacksOf(TALLY), "the other target keeps its own count");
        s.observe();

        s.battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, s.her, s.her, 0, 0));
        Assertions.assertEquals(8, s.countFor(many), "the heavily dotted target is answered 8 times");
        Assertions.assertEquals(2, s.countFor(few), "the other target is answered only twice, not eight times");
        Assertions.assertEquals(0, many.getBuffManager().stacksOf(TALLY), "first tally cleared");
        Assertions.assertEquals(0, few.getBuffManager().stacksOf(TALLY), "second tally cleared");
    }

    @Test
    public void eidolonSixRaisesTheCapToTwelveAndTheMultiplierByTwentyPercent() {
        // E5 is the control: it already has the lower Eidolons (including E3's Ultimate level raise), so the only
        // difference from E6 is this clause's +20% multiplier.
        Scene e5 = scene(5, 1_000_000);
        e5.plantDots(e5.enemies.get(0), 1);
        e5.battle.tickDots(e5.enemies.get(0));
        e5.observe();
        e5.allyAttack();

        Scene e6 = scene(6, 1_000_000);
        e6.plantDots(e6.enemies.get(0), 13);
        e6.battle.tickDots(e6.enemies.get(0));
        Assertions.assertEquals(12, e6.enemies.get(0).getBuffManager().stacksOf(TALLY),
                "E6 raises the per-target cap to 12 (13 instances still record 12)");
        e6.observe();
        e6.allyAttack();
        Assertions.assertEquals(12, e6.hits.size(), "the E6 checkpoint answers all twelve recorded instances");
        double e5Attack = e5.her.getAttribute(com.laosun.aluminium.enums.AttributeType.ATTACK).get();
        double e6Attack = e6.her.getAttribute(com.laosun.aluminium.enums.AttributeType.ATTACK).get();
        double ratio = (e6.hits.get(0).breakdown().get("base") / e6Attack)
                / (e5.hits.get(0).breakdown().get("base") / e5Attack);
        Assertions.assertEquals(1.2, ratio, 1e-9,
                "against the same-level E5 control, E6 raises the base multiplier of the Physical DoT by 20%");
    }

    @Test
    public void dotsOutsideTheZoneDoNotRecordAndAFollowUpIsAlsoACheckpoint() {
        Scene outside = scene(0, 1_000_000);
        outside.enemies.get(0).getBuffManager().removeState(BARRIER);
        outside.plantDots(outside.enemies.get(0), 1);
        outside.battle.tickDots(outside.enemies.get(0));
        Assertions.assertEquals(0, outside.enemies.get(0).getBuffManager().stacksOf(TALLY),
                "a DoT taken without the barrier records nothing");
        outside.observe();
        outside.allyAttack();
        Assertions.assertEquals(0, outside.hits.size(), "and the checkpoint answers nothing");

        Scene inside = scene(0, 1_000_000);
        inside.plantDots(inside.enemies.get(0), 2);
        inside.battle.tickDots(inside.enemies.get(0));
        inside.observe();
        inside.battle.fire(TriggerPayload.Simple.of(TriggerEvent.FOLLOW_UP, inside.her, inside.enemies.get(0), 0, 0));
        Assertions.assertEquals(2, inside.hits.size(),
                "after an ally follow-up, the two recorded DoTs are answered just like after an ordinary attack");
        Assertions.assertEquals(0, inside.enemies.get(0).getBuffManager().stacksOf(TALLY),
                "the follow-up checkpoint also clears the tally");
    }

    @Test
    public void theUltimatesOwnDotDetonationIsAnsweredAfterThatAttack() {
        Scene s = scene(0, 1_000_000);
        s.plantDots(s.enemies.get(0), 1);
        s.observe();
        s.battle.castImmediate(s.her.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                s.her, List.of(s.enemies.get(0)));
        s.battle.processRequests();
        Assertions.assertEquals(2, s.hits.size(),
                "the trace detonates the planted DoT once (recording one layer), then the ally-attack checkpoint "
                        + "answers with one more Physical DoT from Hysilens");
        Assertions.assertEquals(0, s.enemies.get(0).getBuffManager().stacksOf(TALLY),
                "the tally from the detonation was consumed and cleared");
    }

    @Test
    public void techniqueEntersBattleWithTwoDistinctTalentDots() {
        Character her = CharacterFactory.create(HYSILENS, LEVEL);
        Enemy enemy = Enemy.fromAttributes("technique target", 1_000_000, 100, 100, 100);
        Battle battle = BattleFixture.battle(List.of(her), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.markTechniqueUsed(her);
        battle.startBattle();
        battle.processRequests();
        List<DamageElement> elements = enemy.getBuffManager().allBuffsOf(DotBuff.class).stream()
                .map(DotBuff::getElement).distinct().toList();
        Assertions.assertEquals(2, elements.size(),
                "the technique inflicts two DIFFERENT states out of Wind/Fire/Thunder/Physical, each with the talent's "
                        + "own magnitude and two-turn duration: " + elements);

        Character plain = CharacterFactory.create(HYSILENS, LEVEL);
        Enemy noTechnique = Enemy.fromAttributes("plain target", 1_000_000, 100, 100, 100);
        Battle without = BattleFixture.started(List.of(plain), List.of(noTechnique), BattleFixture.alwaysRoll(0.0));
        without.processRequests();
        Assertions.assertTrue(noTechnique.getBuffManager().allBuffsOf(DotBuff.class).isEmpty(),
                "without the technique the battle start applies no random DoT");
    }

    private static Scene scene(int eidolon, double... health) {
        Character her = CharacterFactory.create(HYSILENS, LEVEL, true, null, null, eidolon);
        List<Enemy> enemies = new ArrayList<>();
        for (int i = 0; i < health.length; i++) {
            enemies.add(Enemy.fromAttributes("DOT target " + i, health[i], 100, 100, 100));
        }
        Battle battle = BattleFixture.started(List.of(her), enemies, BattleFixture.alwaysRoll(0.999));
        battle.processRequests();
        Assertions.assertTrue(enemies.get(0).getBuffManager().hasState(BARRIER),
                "precondition: the battle-start trace opened the barrier on the enemies");
        return new Scene(her, enemies, battle);
    }

    private static final class Scene {
        final Character her;
        final List<Enemy> enemies;
        final Battle battle;
        final List<Damage> hits = new ArrayList<>();

        Scene(Character her, List<Enemy> enemies, Battle battle) {
            this.her = her;
            this.enemies = enemies;
            this.battle = battle;
        }

        void plantDots(Enemy enemy, int count) {
            for (int i = 0; i < count; i++) {
                enemy.getBuffManager().addBuff(new DotBuff(her, DamageElement.FIRE, 100, 3));
            }
        }

        void observe() {
            hits.clear();
            battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
                if (damage.getAttacker() == her && damage.getType() == DamageType.DOT) {
                    hits.add(damage);
                }
            });
        }

        void allyAttack() {
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, her, enemies.get(0), 1, 0));
        }

        int countFor(Enemy enemy) {
            Map<Enemy, Integer> counts = new LinkedHashMap<>();
            for (Damage hit : hits) {
                counts.merge((Enemy) hit.getDefender(), 1, Integer::sum);
            }
            return counts.getOrDefault(enemy, 0);
        }
    }
}
