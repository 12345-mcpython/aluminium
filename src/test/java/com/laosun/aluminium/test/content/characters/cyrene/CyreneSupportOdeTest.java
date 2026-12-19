package com.laosun.aluminium.test.content.characters.cyrene;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1415 昔涟's memosprite skill 2, 「此诗，献予一切生命」: the non-Chrysos-Heir branch.
 *
 * <p>When the designated ally is not a Chrysos Heir, the target and its memosprite get +40% damage for two turns.
 * The share is read from the skill row; the Golden Heir branch is still an open gap (see the character file's
 * {@code _gaps}), so this judge also pins that a Chrysos Heir does not receive the non-Heir boost.
 */
public class CyreneSupportOdeTest {
    private static final int CYRENE = 1415;
    private static final int NON_CHRYSOS_HEIR = 1512;
    private static final int CHRYSOS_HEIR = 1403;
    private static final int LEVEL = 80;

    @Test
    public void theNonChrysosHeirGetsTheDamageBoostAndSoDoesItsMemosprite() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character target = CharacterFactory.create(NON_CHRYSOS_HEIR, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, target), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Summon foundMemosprite = battle.memospriteOf(target);
        if (foundMemosprite == null) {
            foundMemosprite = battle.summonServant(target);
            battle.processRequests();
        }
        final Summon targetMemosprite = foundMemosprite;
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");
        Assertions.assertNotNull(targetMemosprite, "precondition: the target has a memosprite on the field");

        double targetBefore = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double memospriteBefore = targetMemosprite.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        castSupport(battle, demiurge, target);
        double targetAfterOne = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double memospriteAfterOne = targetMemosprite.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        castSupport(battle, demiurge, target);
        double targetAfterTwo = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        double memospriteAfterTwo = targetMemosprite.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();

        Assertions.assertAll("「当该角色不是黄金裔时，使其造成的伤害提高40%，持续2回合，该效果对其忆灵也生效」",
                () -> Assertions.assertEquals(0.4, targetAfterOne - targetBefore, 1e-9,
                        "the non-Chrysos Heir target gains the cast row's 40% on top of the 20% talent"),
                () -> Assertions.assertEquals(0.4, targetAfterTwo - targetBefore, 1e-9,
                        "recasting refreshes the same 40% instead of stacking a second one"),
                () -> Assertions.assertEquals(0.4, memospriteAfterOne - memospriteBefore, 1e-9,
                        "the same +40% reaches its memosprite"),
                () -> Assertions.assertEquals(0.4, memospriteAfterTwo - memospriteBefore, 1e-9,
                        "and the memosprite's copy refreshes too"));
    }

    @Test
    public void aChrysosHeirIsNotGivenTheNonChrysosHeirBoost() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Character target = CharacterFactory.create(CHRYSOS_HEIR, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, target), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");

        double targetBefore = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        castSupport(battle, demiurge, target);

        Assertions.assertEquals(targetBefore, target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "a Chrysos Heir gets their own Ode effect, not the non-Heir 40%");
    }

    @Test
    public void theShareFollowsTheRaisedSkillRow() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL, false, null, null, 3);
        Character target = CharacterFactory.create(1001, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene, target), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");

        double targetBefore = target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        castSupport(battle, demiurge, target);

        Assertions.assertEquals(0.44,
                target.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get() - targetBefore, 1e-9,
                "Eidolon 3 raises the memosprite skill 2 from Lv6 to Lv7, so the cast row's #2 is 0.44");
    }

    private static void castSupport(Battle battle, Summon demiurge, Character target) {
        Skill support = demiurge.skillAt(2);
        Assertions.assertNotNull(support, "precondition: skill 2 is the memosprite's data slot 2");
        SkillExecutor.execute(battle, support, demiurge, List.of(target));
        battle.processRequests();
    }
}
