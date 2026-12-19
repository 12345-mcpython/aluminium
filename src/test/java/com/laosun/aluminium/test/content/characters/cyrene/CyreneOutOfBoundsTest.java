package com.laosun.aluminium.test.content.characters.cyrene;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.entity.EnemySkill;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillEffectType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1415 昔涟 忆灵技能 3: 「在场时为<u>界外</u>」 and the rule footnote's definition:
 * 「**界外**：我方与敌方无法主动选中界外单位。」
 *
 * <p>The engine's targetability flag is {@code CanHit.untargetable}. The memosprite spec's
 * {@code out_of_bounds: true} sets it on Demiurge. Both camps' active selection uses the battlefield's
 * targetable-opponent/side lists; skill execution also filters a non-self untargetable target.
 */
public class CyreneOutOfBoundsTest {
    private static final int CYRENE = 1415;
    private static final int ALLY = 1001;
    private static final int LEVEL = 80;

    @Test
    public void bothSidesSkipTheOutOfBoundsMemosprite() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cyrene, ally), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");
        Assertions.assertTrue(demiurge.isUntargetable(), "the out_of_bounds spec marks 德谬歌 untargetable");
        Assertions.assertFalse(battle.targetableOpponents(enemy).contains(demiurge),
                "the enemy side cannot actively select 德谬歌");
        Assertions.assertTrue(battle.targetableOpponents(enemy).contains(cyrene),
                "precondition: Cyrene herself is still a target");
        Assertions.assertFalse(battle.targetableSide(cyrene).contains(demiurge),
                "our side cannot actively select 德谬歌 either");
        Assertions.assertTrue(battle.targetableSide(cyrene).contains(cyrene),
                "precondition: Cyrene can still be selected by her own side");
    }

    @Test
    public void anEnemySkillCannotBeAimedAtTheOutOfBoundsMemosprite() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Enemy enemy = EnemyFactory.create(1002011, 100, 1);
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        double cyreneBefore = cyrene.getCurrentHp();
        double demiurgeBefore = demiurge.getCurrentHp();
        EnemySkill single = new EnemySkill(DamageElement.PHYSICAL, 0.1, 1, DamageType.NORMAL,
                SkillEffectType.SINGLE_ATTACK);

        single.execute(battle, enemy, List.of(demiurge));
        Assertions.assertEquals(cyreneBefore, cyrene.getCurrentHp(), 1e-9,
                "the guarded cast does not redirect the hit to Cyrene");
        Assertions.assertEquals(demiurgeBefore, demiurge.getCurrentHp(), 1e-9,
                "德谬歌 is not a legal target for the enemy skill");

        single.execute(battle, enemy, List.of(cyrene));
        Assertions.assertTrue(cyrene.getCurrentHp() < cyreneBefore,
                "control: the same skill aimed at a legal target still lands");
    }

    @Test
    public void aSkillAimedAtTheOutOfBoundsMemospriteIsFilteredOut() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, ally), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        double demiurgeBefore = demiurge.getCurrentHp();
        Skill basic = ally.getSkills().get(SkillType.COMMON);
        Assertions.assertNotNull(basic, "precondition: the ally has a basic attack installed");

        SkillExecutor.execute(battle, basic, ally, List.of(demiurge));
        battle.processRequests();

        Assertions.assertEquals(demiurgeBefore, demiurge.getCurrentHp(), 1e-9,
                "the skill's target selection removes the untargetable 德谬歌");
    }
}
