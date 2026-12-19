package com.laosun.aluminium.test.content.lightcones;


import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Light cone 21031: on a crit, a fixed chance strips one BUFF from the victim, at most once per attack.
 *
 * <p>This is the SPEC half: the op, its direction, the chance and the per-attack limit. Note: The LIMIT's behaviour is
 * measured by {@code OncePerAttackLimitTest} (a hand-built rule, 1/0/1 across the attack boundary), because the cone's own
 * rank-scaled roll (16%..32%) makes a behavioural reading of "at most one" statistical rather than exact.
 */
public class ReturnToDarknessTest {
    private static final int CONE = 21031;
    private static final int WEARER = 1205;
    private static final int LEVEL = 80;
    private static final double[] CHANCE = {0.16, 0.2, 0.24, 0.28, 0.32};

    @Test
    public void theSpecCarriesTheOpTheChanceAndThePerAttackLimit() {
        for (int rank = 1; rank <= 5; rank++) {
            Character unit = CharacterFactory.create(WEARER, LEVEL, true,
                    Weapon.build(CONE, LEVEL, false, rank));
            Enemy enemy = BattleFixture.monster();
            int pinned = 0;
            for (var rule : unit.getTriggerTable().matching(TriggerEvent.CRIT_DEALT,
                    new TriggerTable.TriggerContext(unit, unit, enemy, 0, 0))) {
                if (rule.perAttack() != 1) {
                    continue;
                }
                pinned++;
                var effect = rule.effects().getFirst();
                System.out.println("[21031] rank=" + rank + " spec chance=" + rule.chance()
                        + " oncePerAttack=" + rule.perAttack()
                        + " op=" + effect.getOp() + " amount=" + effect.getAmount()
                        + " target=" + effect.getTarget());
                Assertions.assertEquals(CHANCE[rank - 1], rule.chance(), 1e-9,
                        "rank " + rank + ": the chance comes from weapons.json #2, not the crit-rate constant in #1");
                // Note: Direction: `DISPEL` cleans OUR side's debuffs; removing an ENEMY's buff is its mirror op.
                Assertions.assertEquals("REMOVE_BUFF", effect.getOp(), "the victim loses a buff, not a debuff");
                Assertions.assertEquals(1, effect.getAmount(), 1e-9, "one buff");
                Assertions.assertEquals("target", effect.getTarget(), "the victim");
            }
            Assertions.assertEquals(1, pinned, "rank " + rank + ": exactly one per-attack-limited rule from this cone");
        }
    }
}
