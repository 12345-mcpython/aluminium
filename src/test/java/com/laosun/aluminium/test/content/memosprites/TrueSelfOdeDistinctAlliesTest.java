package com.laosun.aluminium.test.content.memosprites;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.EnemyFactory;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import com.laosun.aluminium.entity.Summon;

/**
 * "每从 1 个除德谬歌以外不同的队友处获得[追忆]后".
 */
public class TrueSelfOdeDistinctAlliesTest {
    private static final String COUNTER = "char:1415/memosprite_extra_hit";

    @Test
    public void onlyTheFirstTimeEachAllyCounts() {
        Character cyrene = CharacterFactory.create(1415, 80);
        Character one = CharacterFactory.create(1405, 80);
        Character two = CharacterFactory.create(1403, 80);
        Battle battle = new Battle(List.of(cyrene, one, two),
                List.of(EnemyFactory.create(1002011, 100, 1)), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        var dragon = battle.summonMemosprite(battle.characters().get(0));
        battle.processRequests();
        act(battle, 1);
        int afterOne = counter(dragon);
        act(battle, 2);
        int afterTwo = counter(dragon);
        // her ultimate hands [未来] out afresh, so the FIRST ally can act again
        Character her = battle.characters().get(0);
        // "after she acts" is her TURN_END, which is what hands the future out again.
        battle.setCurrentMove(new Signal(her));
        battle.afterMove();
        battle.processRequests();
        act(battle, 1);
        int afterRepeat = counter(dragon);
        System.out.println("[distinct_allies] after ally1: " + afterOne + " ; after ally2: " + afterTwo
                + " ; after ally1 acts again: " + afterRepeat);
        Assertions.assertEquals(1, afterOne, "the first ally counts once");
        Assertions.assertEquals(2, afterTwo, "a second, different ally counts again");
        Assertions.assertEquals(2, afterRepeat, "the same ally a second time adds nothing");
    }

    private static void act(Battle battle, int index) {
        battle.setCurrentMove(new Signal(battle.characters().get(index)));
        battle.beforeMove();
        battle.processRequests();
    }

    private static int counter(com.laosun.aluminium.entity.Summon dragon) {
        return dragon.getResources().has(COUNTER) ? dragon.getResources().value(COUNTER) : 0;
    }
}
