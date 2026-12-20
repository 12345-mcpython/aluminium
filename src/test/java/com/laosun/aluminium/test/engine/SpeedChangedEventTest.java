package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.buff.StatModifierBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code SPEED_CHANGED}: the moment a speed modifier has landed or left, or a speed attribute was set to a new value.
 *
 * <p>Reader: 1406 Cipher's trace 神行宝鞋 - "while Speed is 140/170 or higher, CRIT Rate is raised by 25%/50%". The
 * buff has to follow the current speed, so it cannot wait for the next turn start after a speed buff or debuff.
 * This pins the announcement itself: who receives it, who the actor is, that the new speed rides in amount, and
 * that non-speed changes stay silent.
 */
public class SpeedChangedEventTest {

    private static final int HOLDER = 1101;
    private static final int OBSERVER = 1102;
    private static final int LEVEL = 80;

    /** A speed buff landing and leaving both announce; a buff on the observer's ATTACK does not. */
    @Test
    public void attachingAndRemovingASpeedBuffAnnouncesTheNewValue() {
        Character holder = CharacterFactory.create(HOLDER, LEVEL);
        Character observer = CharacterFactory.create(OBSERVER, LEVEL);
        Battle battle = BattleFixture.started(List.of(holder, observer),
                List.of(BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        holder.setTriggerTable(probeTable(HOLDER, List.of("actor == self")));
        observer.setTriggerTable(probeTable(OBSERVER, List.of("actor is_ally", "actor != self")));
        double holderBefore = holder.getCurrentEnergy();
        double observerBefore = observer.getCurrentEnergy();
        double baseSpeed = holder.getAttribute(AttributeType.SPEED).get();

        StatModifierBuff speed = StatModifierBuff.flatBuff(AttributeType.SPEED, 36, 2);
        holder.getBuffManager().addBuff(speed);
        battle.processRequests();
        Assertions.assertEquals(holderBefore + 1, holder.getCurrentEnergy(), 1e-9,
                "the holder's own table heard the speed buff land");
        Assertions.assertEquals(observerBefore + 1, observer.getCurrentEnergy(), 1e-9,
                "a teammate's table heard it too, with actor = the changed unit");
        Assertions.assertEquals(baseSpeed + 36, holder.getAttribute(AttributeType.SPEED).get(), 1e-9,
                "precondition: the speed attribute really rose by 36");

        holder.getBuffManager().removeBuff(speed);
        battle.processRequests();
        Assertions.assertEquals(holderBefore + 2, holder.getCurrentEnergy(), 1e-9,
                "removing the speed buff announces the drop");
        Assertions.assertEquals(observerBefore + 2, observer.getCurrentEnergy(), 1e-9,
                "and the teammate hears the removal as well");
        Assertions.assertEquals(baseSpeed, holder.getAttribute(AttributeType.SPEED).get(), 1e-9,
                "precondition: the speed attribute returned to its base");

        holder.getBuffManager().addBuff(StatModifierBuff.percentBuff(AttributeType.ATTACK, 0.5, 2));
        battle.processRequests();
        Assertions.assertEquals(holderBefore + 2, holder.getCurrentEnergy(), 1e-9,
                "an ATTACK buff must not pose as a speed change");
        Assertions.assertEquals(observerBefore + 2, observer.getCurrentEnergy(), 1e-9,
                "the teammate stays silent for a non-speed buff too");
    }

    /** {@code setAttribute} announces the new speed in amount, and only when the value actually differs. */
    @Test
    public void theEventCarriesThePostChangeSpeedAndSkipsAnEqualWrite() {
        Character holder = CharacterFactory.create(HOLDER, LEVEL);
        holder.setAttribute(AttributeType.SPEED, new DoubleValue(100));
        Battle battle = BattleFixture.started(List.of(holder), List.of(BattleFixture.dummy()),
                BattleFixture.seeded());
        battle.processRequests();
        holder.setTriggerTable(probeTable(HOLDER, List.of("actor == self", "event_amount == 150")));
        double before = holder.getCurrentEnergy();

        holder.setAttribute(AttributeType.SPEED, new DoubleValue(150));
        battle.processRequests();
        Assertions.assertEquals(before + 1, holder.getCurrentEnergy(), 1e-9,
                "the announcement carried the new speed 150, so the amount-gated probe paid");

        holder.setAttribute(AttributeType.SPEED, new DoubleValue(150));
        battle.processRequests();
        Assertions.assertEquals(before + 1, holder.getCurrentEnergy(), 1e-9,
                "writing the same speed again is not a change and announces nothing");

        holder.setAttribute(AttributeType.SPEED, new DoubleValue(149));
        battle.processRequests();
        Assertions.assertEquals(before + 1, holder.getCurrentEnergy(), 1e-9,
                "a real change to 149 announces, but its amount is not 150");
        Assertions.assertEquals(149, holder.getAttribute(AttributeType.SPEED).get(), 1e-9,
                "precondition: the speed attribute is now 149");
    }

    private static TriggerTable probeTable(int owner, List<String> when) {
        EffectSpec pay = TriggerSpecs.gainEnergy(1.0);
        TriggerSpecs.set(pay, "fixed", true);
        TriggerSpecs.set(pay, "target", "self");
        TriggerSpec spec = TriggerSpecs.rule("SPEED_CHANGED", when, pay);
        TriggerSpecs.set(spec, "id", "hears_speed_change");
        return new TriggerTable(owner, List.of(spec));
    }
}
