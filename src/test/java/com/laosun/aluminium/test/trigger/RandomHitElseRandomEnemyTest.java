package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.buff.StackBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * {@code random_hit_enemy_else_random_enemy}: a random LIVING enemy the attack hit, falling back to any living
 * enemy once the hit set is gone. Readers: 1514 Ellen (艾莲)'s extra Ice Sea Diving hits and zero-link bounces.
 */
public class RandomHitElseRandomEnemyTest {
    private static final int CASTER = 1003;      // Himeko: slot 2 is a Fire Blast
    private static final String MARK = "test:hit_fallback_mark";

    private static EffectSpec mark() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "ADD_STACK");
        TriggerSpecs.set(effect, "buff", MARK);
        TriggerSpecs.set(effect, "amount", 1.0);
        TriggerSpecs.set(effect, "maxStacks", 1);
        TriggerSpecs.set(effect, "permanent", true);
        TriggerSpecs.set(effect, "target", "random_hit_enemy_else_random_enemy");
        return effect;
    }

    private static Battle fight(List<Enemy> foes, long seed) {
        Character caster = CharacterFactory.create(CASTER, 80);
        caster.setTriggerTable(new TriggerTable(CASTER, List.of(
                TriggerSpecs.rule("ATTACK_FINISHED", List.of("actor == self"), mark()))));
        return BattleFixture.started(new ArrayList<>(List.of(caster)), foes, new Random(seed));
    }

    private static void castHimekosSkill(Battle battle) {
        Character caster = battle.characters().getFirst();
        var skill = caster.getSkills().values().stream()
                .filter(s -> s.getData() != null && s.getData().getCategory() == SkillCategory.BPSKILL)
                .findFirst().orElseThrow();
        Assertions.assertTrue(battle.castImmediate(skill, caster, new ArrayList<>(battle.enemyUnits())));
    }

    @Test
    public void itPicksOnlyAmongTheLivingHitEnemies() {
        for (long seed = 0; seed < 8; seed++) {
            List<Enemy> foes = new ArrayList<>(List.of(BattleFixture.monster(), BattleFixture.monster(),
                    BattleFixture.monster()));
            Battle battle = fight(foes, seed);
            castHimekosSkill(battle);
            int marked = 0;
            for (int i = 0; i < foes.size(); i++) {
                if (foes.get(i).getBuffManager().stacksOf(MARK) > 0) {
                    marked++;
                    Assertions.assertTrue(i <= 1, "a Blast on the first foe hits only the first two; marked index=" + i);
                }
            }
            Assertions.assertEquals(1, marked, "exactly one living hit target is picked (seed " + seed + ")");
        }
    }

    @Test
    public void itFallsBackToALivingEnemyWhenEveryHitTargetDied() {
        Enemy weakOne = Enemy.fromAttributes("weak-one", 1, 0, 0, 100);
        Enemy weakTwo = Enemy.fromAttributes("weak-two", 1, 0, 0, 100);
        Enemy survivor = BattleFixture.dummy();
        List<Enemy> foes = new ArrayList<>(List.of(weakOne, weakTwo, survivor));
        Battle battle = fight(foes, 3);
        castHimekosSkill(battle);
        Assertions.assertTrue(weakOne.isDeath() && weakTwo.isDeath(), "precondition: both hit targets died");
        Assertions.assertFalse(survivor.isDeath());
        Assertions.assertEquals(1, survivor.getBuffManager().stacksOf(MARK),
                "hit set empty of the living -> the fallback lands on the one living enemy");
        Assertions.assertEquals(0, weakOne.getBuffManager().stacksOf(MARK),
                "a dead hit target is not chosen (single-target stack cannot land on a corpse)");
    }
}
