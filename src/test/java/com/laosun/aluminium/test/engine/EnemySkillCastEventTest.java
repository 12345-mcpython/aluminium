package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.entity.EnemySkill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code ENEMY_SKILL_CAST}: an enemy actively casts a skill, announced once before its hits settle and
 * whether or not it attacks the listener. {@code ENEMY_ATTACK} only announces a connected hit, so an
 * enemy skill aimed at another ally (or a non-attacking one) had no event before this.
 */
public class EnemySkillCastEventTest {

    @Test
    public void anEnemySkillIsAnnouncedEvenWhenItTargetsSomeoneElse() {
        Enemy enemy = EnemyFactory.create(1002011, 100, 1);
        Character watcher = CharacterFactory.create(1003, 80);
        Character target = CharacterFactory.create(1005, 80);
        Battle battle = BattleFixture.started(List.of(watcher, target), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();

        for (Character who : List.of(watcher, target)) {
            who.setTriggerTable(new TriggerTable(who.getCid(), List.of(
                    TriggerSpecs.rule("ENEMY_SKILL_CAST", List.of("actor is_enemy"),
                            TriggerSpecs.modifyAttr("ATTACK", 0.5, 2)))));
        }
        double watcherBefore = watcher.getAttribute(AttributeType.ATTACK).get();
        double targetBefore = target.getAttribute(AttributeType.ATTACK).get();

        // The enemy skill hits only `target`; `watcher` is not its victim yet still hears the cast.
        new EnemySkill(DamageElement.PHYSICAL, 1.0, 1, DamageType.NORMAL)
                .execute(battle, enemy, List.of(target));

        double watcherAfter = watcher.getAttribute(AttributeType.ATTACK).get();
        double targetAfter = target.getAttribute(AttributeType.ATTACK).get();
        System.out.println("[enemy-skill-cast] watcher " + watcherBefore + " -> " + watcherAfter
                + " ; target " + targetBefore + " -> " + targetAfter);
        Assertions.assertTrue(watcherAfter > watcherBefore,
                "the bystander hears ENEMY_SKILL_CAST although the skill was aimed at someone else");
        Assertions.assertTrue(targetAfter > targetBefore,
                "and so does the aimed victim");

        // Control: a direct hit that is not an enemy skill cast does not raise it again.
        double beforeDirect = watcher.getAttribute(AttributeType.ATTACK).get();
        battle.applyDamage(watcher, new com.laosun.aluminium.damage.Damage(
                enemy, watcher, DamageElement.PHYSICAL, DamageType.NORMAL, 10));
        Assertions.assertEquals(beforeDirect, watcher.getAttribute(AttributeType.ATTACK).get(), 1e-9,
                "a plain damage instance without an EnemySkill cast does not raise ENEMY_SKILL_CAST");
    }
}
