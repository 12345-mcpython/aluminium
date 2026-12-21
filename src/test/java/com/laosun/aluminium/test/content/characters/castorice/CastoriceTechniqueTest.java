package com.laosun.aluminium.test.content.characters.castorice;

import com.laosun.aluminium.data.Memosprites;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Castorice's technique: the battle opens with Netherwing at half its Newbud-sized HP, acting at once,
 * the Netherland resistance shred, and the party paying 40% of its current HP (Netherwing excluded).
 */
public class CastoriceTechniqueTest {
    private static final int CASTORICE = 1407;
    private static final int ALLY = 1404;
    private static final int LEVEL = 80;
    private static final String ROSEBUD = "char:1407/rosebud";

    @Test
    public void theTechniqueSummonsTheDragonAtHalfMaxHealthAndConsumesPartyHealth() {
        Character caster = CharacterFactory.create(CASTORICE, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        enemy.addWeakness(DamageElement.QUANTUM);
        double casterBefore = caster.getCurrentHp();
        double allyBefore = ally.getCurrentHp();
        double casterMax = caster.getMaxHp();
        Battle battle = new Battle(List.of(caster, ally), List.of(enemy), BattleFixture.alwaysRoll(0.99));
        double[] lowest = {casterBefore, allyBefore};
        battle.addRuleObserver((owner, op) -> {
            if ("CONSUME_HP".equals(op)) {
                lowest[0] = Math.min(lowest[0], caster.getCurrentHp());
                lowest[1] = Math.min(lowest[1], ally.getCurrentHp());
            }
        });
        battle.markTechniqueUsed(caster);
        battle.startBattle();
        battle.processRequests();

        Summon dragon = battle.summonsOf(caster).stream().findFirst().orElseThrow(
                () -> new AssertionError("the technique did not summon Netherwing"));
        double expectedDragonHp = Memosprites.of(CASTORICE).panel().get(0).percent() * 34000
                * 0.5;
        Assertions.assertEquals(expectedDragonHp, dragon.getCurrentHp(), 1e-6,
                "the dragon opens at 50% of its Newbud-sized max HP");
        Assertions.assertEquals(0.0, battle.queue().getTimeRemaining(
                        battle.getQueueSnapshot().stream().filter(sig -> sig.getCanHit() == dragon).findFirst().orElseThrow()),
                1e-6, "the technique advances the dragon by 100%");
        Assertions.assertEquals(0.6 * casterBefore, lowest[0], 1e-6,
                "Castorice pays 40% of her current HP");
        Assertions.assertEquals(0.6 * allyBefore, lowest[1], 1e-6,
                "the other character pays 40% of their current HP");
        Assertions.assertEquals(0, battle.partyResourceValue(ROSEBUD), 1e-9,
                "Newbud cannot be gained through the talent while the dragon is on the field");
        Assertions.assertEquals(0.2, enemy.getAttribute(AttributeType.RESISTANCE_REDUCTION).get(), 1e-9,
                "the Netherland lowers every enemy's all-type RES by 20%");
    }
}
