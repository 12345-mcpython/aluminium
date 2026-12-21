package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.battle.EntryMethod;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * {@code first_other_map_attacker}: the one-teammate sibling of {@code other_map_attackers}.
 *
 * <p>Reader: 1321 The Dahlia's Dance Partner pairing. Her raw ability caps the teammate who triggered combat at
 * {@code MaxNumber=1}, while the plural selector remains the right answer for light cone 23050, which gives its bonus
 * to every other declared starter. This test builds its own marker rule so the contract is independent of either
 * content file.
 */
public class FirstOtherMapAttackerSelectorTest {
    private static final int OWNER = 1001;
    private static final int FIRST = 1002;
    private static final int SECOND = 1003;
    private static final int LEVEL = 80;
    private static final String MARK = "selector-test-mark";

    @Test
    public void itPicksOnlyTheFirstOtherStarterAndNobodyWhenNoneExists() {
        Fixture both = new Fixture();
        both.battle.declareMapAttack(both.first, both.enemy);
        both.battle.declareMapAttack(both.second, both.enemy);
        both.battle.startBattle();
        both.battle.processRequests();
        System.out.println("[first_map_attacker] both: owner=" + both.stacks(both.owner)
                + " first=" + both.stacks(both.first) + " second=" + both.stacks(both.second));
        Assertions.assertEquals(0, both.stacks(both.owner), "the rule owner is never its own other starter");
        Assertions.assertEquals(1, both.stacks(both.first), "the first declared other starter is reached");
        Assertions.assertEquals(0, both.stacks(both.second), "the second other starter is not: the selector caps at one");

        Fixture onlyOwner = new Fixture();
        onlyOwner.battle.declareMapAttack(onlyOwner.owner, onlyOwner.enemy);
        onlyOwner.battle.startBattle();
        onlyOwner.battle.processRequests();
        Assertions.assertEquals(0, onlyOwner.stacks(onlyOwner.owner), "the owner's own map attack does not name another");
        Assertions.assertEquals(0, onlyOwner.stacks(onlyOwner.first), "a teammate who did not start the fight is not named");
        Assertions.assertEquals(0, onlyOwner.stacks(onlyOwner.second), "nor is the other non-starter");

        Fixture none = new Fixture();
        none.battle.startBattle();
        none.battle.processRequests();
        Assertions.assertEquals(0, none.stacks(none.first), "nobody declared: an empty selection, not an error");
        Assertions.assertEquals(0, none.stacks(none.second), "and no fallback pick inside the selector itself");
    }

    /**
     * An attacking technique can be the way a teammate opens the fight; the selector reads the unified
     * opening fact, so that teammate is reached without any map basic attack declaration.
     */
    @Test
    public void aTeammateWhoEntersByTechniqueIsTheOtherStarter() {
        Fixture entered = new Fixture();
        entered.battle.markTechniqueUsed(entered.first);
        entered.battle.declareEntrant(entered.first, EntryMethod.TECHNIQUE);
        entered.battle.startBattle();
        entered.battle.processRequests();

        Assertions.assertEquals(1, entered.stacks(entered.first),
                "the technique entrant is the other teammate who opened the fight");
        Assertions.assertEquals(0, entered.stacks(entered.owner), "the rule owner is not their own other starter");
        Assertions.assertEquals(0, entered.stacks(entered.second), "a teammate who did not enter is not named");
    }

    private static EffectSpec marker() {
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "ADD_STACK");
        TriggerSpecs.set(effect, "buff", MARK);
        TriggerSpecs.set(effect, "amount", 1.0);
        TriggerSpecs.set(effect, "permanent", Boolean.TRUE);
        TriggerSpecs.set(effect, "target", "first_other_map_attacker");
        return effect;
    }

    private static final class Fixture {
        final Battle battle;
        final Character owner;
        final Character first;
        final Character second;
        final Enemy enemy;

        Fixture() {
            owner = CharacterFactory.create(OWNER, LEVEL);
            first = CharacterFactory.create(FIRST, LEVEL);
            second = CharacterFactory.create(SECOND, LEVEL);
            enemy = BattleFixture.monster();
            owner.setTriggerTable(new TriggerTable(OWNER, List.of(
                    TriggerSpecs.rule("BATTLE_START", List.of(), marker()))));
            battle = BattleFixture.battle(List.of(owner, first, second), List.of(enemy), BattleFixture.seeded());
        }

        int stacks(Character unit) {
            return unit.getBuffManager().stacksOf(MARK);
        }
    }
}
