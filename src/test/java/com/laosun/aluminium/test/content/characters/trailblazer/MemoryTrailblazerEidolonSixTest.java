package com.laosun.aluminium.test.content.characters.trailblazer;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 8007 / 8008 (Remembrance Trailblazer), Eidolon 6: 「终结技的暴击率固定为100%」.
 *
 * <p>The instance the clause is about is the RULE's own {@code DAMAGE} - the Ultimate's skill row is handed away, so
 * there is exactly one hit to read. The dice are pinned to a roll that can never crit on its own, so anything that
 * crits did so because the rule stated the rate.
 *
 * <p>The control is the same cast one rank lower. A second reading rides along: the E6 rule REPLACES the base one
 * ({@code max_eidolon: 5} against {@code min_eidolon: 6}), so one cast must still settle one instance - two would
 * mean both ranks fired.
 */
public class MemoryTrailblazerEidolonSixTest {
    private static final int LEVEL = 80;

    @Test
    public void theUltimateAlwaysCritsAtTheSixthEidolon() {
        for (int cid : new int[]{8007, 8008}) {
            List<Damage> below = ultimate(cid, 5);
            List<Damage> at = ultimate(cid, 6);

            Assertions.assertAll("cid " + cid + ": 「终结技的暴击率固定为100%」",
                    () -> Assertions.assertEquals(1, below.size(),
                            "cid " + cid + ": precondition - the Ultimate settles ONE instance at E5"),
                    () -> Assertions.assertEquals(1, at.size(),
                            "cid " + cid + ": the E6 rule replaces the base rule, it does not stack on it"),
                    () -> Assertions.assertEquals(0, crits(below),
                            "cid " + cid + ": control - the clause is Eidolon 6, and these dice never crit"),
                    () -> Assertions.assertEquals(1, crits(at),
                            "cid " + cid + ": 「终结技的暴击率固定为100%」 - it crits although the dice never would"));
        }
    }

    /** The instances one Ultimate settled at the given Eidolon rank, with dice that never crit on their own. */
    private static List<Damage> ultimate(int cid, int eidolon) {
        Character unit = CharacterFactory.create(cid, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.monster();
        // A toughness bar big enough that the 60-point hit cannot break it: breaking would add a BREAK instance.
        enemy.setMaxStance(100_000);
        enemy.setStance(100_000);
        Battle battle = new Battle(List.of(unit), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.startBattle();

        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        battle.castImmediate(unit.getSkills().get(SkillType.ULTRA), unit, List.of(enemy));
        battle.processRequests();
        return settled;
    }

    private static long crits(List<Damage> segments) {
        return segments.stream().filter(Damage::isCrit).count();
    }
}
