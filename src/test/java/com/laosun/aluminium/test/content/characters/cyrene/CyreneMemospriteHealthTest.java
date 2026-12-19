package com.laosun.aluminium.test.content.characters.cyrene;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.data.Memosprites;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1415 昔涟 忆灵技能 3 「等待，在所有的过去」: 「德谬歌在场时，昔涟与德谬歌的生命上限提高#1%」.
 *
 * <p>Skill 3 is the memosprite's passive: its parameter is 0.24 at the memosprite's Lv6, and Eidolon 5 raises the
 * memosprite's slot 3 by one level, so the same rule must read 0.264 there. The rule hangs on SUMMONED with
 * {@code while_summon_count: 1}, the same shared-presence gate as 1222's Fuyuan aura.
 *
 * <p>The same skill's 「昔涟的生命值百分比变化时，德谬歌的生命值百分比也会相应变化」 is the memosprite spec's
 * {@code health_link}: the memosprite recomputes its current HP against Cyrene's current percentage when its HP is
 * read. The link is direct state (not a heal or an instance), so it fires no {@code HEALED}/{@code HP_LOST}.
 */
public class CyreneMemospriteHealthTest {
    private static final int CYRENE = 1415;
    private static final int LEVEL = 80;

    @Test
    public void thePresenceRaisesBothHealthCapsByTheSkillRow() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        double before = cyrene.getMaxHp();
        double base = cyrene.getAttribute(AttributeType.HEALTH).baseValue();

        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");
        Assertions.assertEquals(0.24, demiurge.skillAt(3).getData().getSkills().get(5).get(0), 1e-9,
                "precondition: memosprite skill 3 at Lv6 states #1 = 0.24");
        Assertions.assertEquals(before, demiurge.getAttribute(AttributeType.HEALTH).baseValue(),
                Math.max(1e-6, before * 1e-9), "precondition: the memosprite panel starts at Cyrene's current Max HP");
        Assertions.assertEquals(before + 0.24 * base, cyrene.getMaxHp(), Math.max(1e-6, before * 1e-9),
                "昔涟's Max HP rises by the memosprite's skill-3 #1 of her base");
        Assertions.assertEquals(before * 1.24, demiurge.getMaxHp(), Math.max(1e-6, before * 1e-9),
                "德谬歌 rises by the same #1 of its own (copied) base, which can leave the two Max HP values apart");
    }

    @Test
    public void theFifthEidolonRaisesTheSkillRowAndTheAura() {
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL, false, null, null, 5);
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        double before = cyrene.getMaxHp();
        double base = cyrene.getAttribute(AttributeType.HEALTH).baseValue();

        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");
        Skill skill3 = demiurge.skillAt(3);
        Assertions.assertNotNull(skill3, "precondition: memosprite skill 3 is data slot 3");
        Assertions.assertEquals(7, demiurge.skillLevel(skill3),
                "precondition: Eidolon 5 raises memosprite skill 3 from Lv6 to Lv7");
        Assertions.assertEquals(before + 0.264 * base, cyrene.getMaxHp(), Math.max(1e-6, before * 1e-9),
                "the aura reads the raised row: #1 = 0.264 at Lv7");
        Assertions.assertEquals(before * (1 + 0.264), demiurge.getMaxHp(), Math.max(1e-6, before * 1e-9),
                "and 德谬歌 applies the raised row to its own Max HP");
    }

    @Test
    public void theMemospriteFollowsCyrenesHealthPercentage() {
        Assertions.assertEquals(Boolean.TRUE, Memosprites.of(CYRENE).healthLink(),
                "precondition: memosprites/1415.json declares health_link");
        Character cyrene = CharacterFactory.create(CYRENE, LEVEL);
        Battle battle = BattleFixture.started(List.of(cyrene), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        Summon demiurge = battle.summonServant(cyrene);
        battle.processRequests();
        Assertions.assertNotNull(demiurge, "precondition: 德谬歌 is on the field");
        assertSameHealthShare(cyrene, demiurge, "after summon");

        cyrene.takeDamage(cyrene.getMaxHp() * 0.3);
        assertSameHealthShare(cyrene, demiurge, "after Cyrene loses HP");

        cyrene.heal(cyrene.getMaxHp() * 0.1);
        assertSameHealthShare(cyrene, demiurge, "after Cyrene is healed");

        cyrene.getAttribute(AttributeType.HEALTH).addModifier(DoubleValue.Modifier.pure(cyrene.getMaxHp() * 0.2));
        assertSameHealthShare(cyrene, demiurge, "after Cyrene's Max HP changes");

        double cyreneBefore = cyrene.getCurrentHp();
        demiurge.takeDamage(demiurge.getMaxHp() * 0.4);
        Assertions.assertEquals(cyreneBefore, cyrene.getCurrentHp(), 1e-9,
                "the link is one-way: direct damage to the memosprite does not move Cyrene");
    }

    private static void assertSameHealthShare(Character cyrene, Summon demiurge, String when) {
        Assertions.assertEquals(cyrene.getCurrentHp() / cyrene.getMaxHp(),
                demiurge.getCurrentHp() / demiurge.getMaxHp(), 1e-9,
                "德谬歌's HP percentage follows 昔涟's (" + when + ")");
    }
}
