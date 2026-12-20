package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.buff.ControlBuff;
import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 「召唤忆灵：若忆灵已在场，解除忆灵陷入的所有控制类负面状态」. */
public class EvernightResummonControlTest {
    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;

    @Test
    public void skillSummonClearsControlFromAnExistingEvey() {
        Fixture f = new Fixture();
        f.controlEvey();
        Assertions.assertFalse(f.evey.getBuffManager().allBuffsOf(ControlBuff.class).isEmpty(),
                "precondition: Evey is carrying a control buff");
        Assertions.assertTrue(f.battle.castImmediate(f.her.getSkills().get(SkillType.SKILL), f.her, List.of(f.her)),
                "precondition: the Skill casts");
        f.battle.processRequests();
        Assertions.assertTrue(f.evey.getBuffManager().allBuffsOf(ControlBuff.class).isEmpty(),
                "summoning an already-present Evey clears all of her control-class debuffs");
        Assertions.assertSame(f.evey, f.battle.memospriteOf(f.her), "the same Evey is kept on the field");
    }

    @Test
    public void ultimateSummonAlsoClearsControlFromAnExistingEvey() {
        Fixture f = new Fixture();
        f.controlEvey();
        Assertions.assertTrue(f.battle.castImmediate(f.her.getSkills().get(SkillType.ULTRA), f.her, List.of(f.enemy)),
                "precondition: the Ultimate casts");
        f.battle.processRequests();
        Assertions.assertTrue(f.evey.getBuffManager().allBuffsOf(ControlBuff.class).isEmpty(),
                "the Ultimate's summon also clears control from Evey before she attacks");
        Assertions.assertSame(f.evey, f.battle.memospriteOf(f.her), "Evey remains the same memosprite");
    }

    private static final class Fixture {
        final Character her = CharacterFactory.create(EVERNIGHT, LEVEL);
        final Enemy enemy = BattleFixture.dummy();
        final Battle battle = BattleFixture.started(List.of(her), List.of(enemy), BattleFixture.seeded());
        final Summon evey;

        Fixture() {
            battle.processRequests();
            evey = battle.memospriteOf(her);
            Assertions.assertNotNull(evey, "precondition: Evey is on the field");
        }

        void controlEvey() {
            evey.getBuffManager().addBuff(new ControlBuff(Constant.CONTROL_EFFECTS.get("FROZEN"), 2));
        }
    }
}
