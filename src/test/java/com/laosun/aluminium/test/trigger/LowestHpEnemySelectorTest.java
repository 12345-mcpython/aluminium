package com.laosun.aluminium.test.trigger;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** {@code lowest_hp_enemy}: the living opponent with the lowest current HP, whatever its roster position. */
public class LowestHpEnemySelectorTest {
    private static final String CHOSEN = "selector-chosen";

    @Test
    public void picksTheLivingEnemyWithTheLowestCurrentHp() {
        Character owner = CharacterFactory.create(1204, 80);
        EffectSpec mark = new EffectSpec();
        TriggerSpecs.set(mark, "op", "APPLY_BUFF");
        TriggerSpecs.set(mark, "buff", CHOSEN);
        TriggerSpecs.set(mark, "permanent", true);
        TriggerSpecs.set(mark, "target", "lowest_hp_enemy");
        owner.setTriggerTable(new TriggerTable(9950, List.of(
                TriggerSpecs.rule(TriggerEvent.ULT_CAST.name(), null, mark))));

        Enemy high = Enemy.fromAttributes("High", 900, 0, 100, 100);
        Enemy low = Enemy.fromAttributes("Low", 120, 0, 100, 100);
        Enemy middle = Enemy.fromAttributes("Middle", 400, 0, 100, 100);
        Battle battle = BattleFixture.started(List.of(owner), List.of(high, low, middle), BattleFixture.seeded());
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, owner, high, 1, 0));
        Assertions.assertTrue(low.getBuffManager().hasState(CHOSEN), "the 120-HP enemy is chosen over roster-first high");
        Assertions.assertFalse(high.getBuffManager().hasState(CHOSEN), "higher current HP is not the lowest");
        Assertions.assertFalse(middle.getBuffManager().hasState(CHOSEN), "the 400-HP enemy is not the lowest either");

        low.perish();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, owner, high, 1, 0));
        Assertions.assertTrue(middle.getBuffManager().hasState(CHOSEN),
                "after the lowest has fallen, the next lowest LIVING enemy (400 HP) is chosen");
        Assertions.assertFalse(high.getBuffManager().hasState(CHOSEN),
                "the 900-HP enemy is still not lowest");
    }
}
