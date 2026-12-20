package com.laosun.aluminium.test.content.characters.evernight;

import com.laosun.aluminium.buff.ControlBuff;
import com.laosun.aluminium.buff.StatModifierBuff;
import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1413 Dream: may be cast only at 16+ Memoria and while Evernight is not affected by Crowd Control. */
public class EvernightDreamControlGateTest {
    private static final int EVERNIGHT = 1413;
    private static final int LEVEL = 80;
    private static final String MEMORY = "char:1413/myriad_essence";

    @Test
    public void controlBlocksDreamBeforeItSpendsMemoryOrDismissesEvey() {
        Fixture f = new Fixture();
        f.her.getBuffManager().addBuff(new ControlBuff(Constant.CONTROL_EFFECTS.get("FROZEN"), 2));
        double hpBefore = f.enemy.getCurrentHp();

        Assertions.assertFalse(f.castDream(),
                "Evernight is controlled, so 「且长夜月不处于控制状态时施放」 refuses the Dream cast");
        Assertions.assertEquals(16, f.her.getResources().value(MEMORY),
                "a refused Dream cast spends no Memoria");
        Assertions.assertFalse(f.evey.isDeath(), "a refused Dream cast does not make Evey disappear");
        Assertions.assertSame(f.evey, f.battle.memospriteOf(f.her), "Evey stays on the field");
        Assertions.assertEquals(hpBefore, f.enemy.getCurrentHp(), 1e-9, "the refused cast settles no damage");
    }

    @Test
    public void aNonControlDebuffDoesNotBlockDream() {
        Fixture f = new Fixture();
        f.her.getBuffManager().addBuff(StatModifierBuff.percentDebuff(AttributeType.SPEED, -0.12, 2));
        Assertions.assertTrue(f.her.getBuffManager().debuffCount() > 0,
                "precondition: Evernight really carries a negative effect, just not a control");

        Assertions.assertTrue(f.castDream(),
                "only a control-class state blocks the Dream skill; a slow does not");
        Assertions.assertTrue(f.evey.isDeath(), "the allowed Dream cast makes Evey disappear");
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
            her.getResources().get(MEMORY).setValue(16);
        }

        boolean castDream() {
            boolean cast = battle.castImmediate(evey.skillAt(7), evey, List.of(enemy));
            battle.processRequests();
            return cast;
        }
    }
}
