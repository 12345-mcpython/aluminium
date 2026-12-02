package com.laosun.aluminium.test.content.characters.yukong;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.data.TriggerTables;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

/**
 * Yukong (驭空) (120), from her own file: [鸣弦号令] (Bowstring Command), and the pair of capabilities it needed.
 *
 * <p><b>What it needed.</b> {@code TURN_END} ("at the end of each of our targets' turns" - the next unit's start is a different fact, and a
 * buff's duration tick is not an event) and {@code REMOVE_STACK} by name ("remove 1 stack of [鸣弦号令] from Yukong": the attribute
 * form cannot address a named stack, and `REMOVE_STATE` takes all of them off). The ordering inside one event is what
 * makes "while holding ..." and "the layer count reaches zero" both expressible: conditions are evaluated when a rule is reached, so the trace sees the
 * pre-removal count and the cleanup sees the post-removal one.
 */
public class YukongCommandTest {
    private static final int YUKONG = 1207;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * The Skill grants two layers and the party boost; the layers are one buff each.
     */
    @Test
    public void herSkillGrantsTwoLayersAndThePartyBoost() {
        Fixture f = new Fixture();
        double allyAttack = f.ally.getAttribute(AttributeType.ATTACK).get();

        f.castSkill();

        Assertions.assertEquals(2, f.yukong.getBuffManager().stacksOf("char:1207/string_command"), "「gains 2 layers of [char:1207/string_command] (Roaring Bowstrings)」");
        Assertions.assertTrue(f.ally.getAttribute(AttributeType.ATTACK).get() > allyAttack,
                "「increases the ATK of all of our side by 80%」 -- the boost lands on the whole side, not just on her");
    }

    /**
     * 「at the end of each of our targets' turns, remove 1 layer」 — <b>including Yukong's own</b>, except on the turn she casts.
     *
     * <p>Note: <b>This test used to pin the approximation.</b> It was called
     * {@code anAllysTurnEndRemovesOneLayerButHersDoesNot} and asserted that her own turn end never took a layer, because the
     * clause was spelled {@code target != self}. The sentence only exempts the turn she <b>casts</b> on, so that reading let
     * two layers survive two full rounds. The marker rule ({@code skill_cast_marks_the_turn}) now carries the fact to her own
     * turn end, and the assertions below say what the sentence says.
     */
    @Test
    public void herOwnTurnEndTakesALayerAfterTheCastingTurn() {
        Fixture f = new Fixture();
        f.castSkill();

        f.turnEndOf(f.yukong);
        Assertions.assertEquals(2, f.yukong.getBuffManager().stacksOf("char:1207/string_command"),
                "「on the turn Yukong casts the Skill and gains [char:1207/string_command] (Roaring Bowstrings), it is not removed」");

        f.turnEndOf(f.ally);
        Assertions.assertEquals(1, f.yukong.getBuffManager().stacksOf("char:1207/string_command"),
                "「at the end of each of our targets' turns, remove 1 layer from Yukong」");

        f.turnEndOf(f.yukong);
        Assertions.assertEquals(0, f.yukong.getBuffManager().stacksOf("char:1207/string_command"),
                "and her own next turn end takes one too — 「each of our targets」 includes her");
    }

    /**
     * When the last layer goes, the party boost goes with it - one removal, everyone.
     */
    @Test
    public void thePartyBoostEndsWithTheLastLayer() {
        Fixture f = new Fixture();
        double before = f.ally.getAttribute(AttributeType.ATTACK).get();
        f.castSkill();
        double boosted = f.ally.getAttribute(AttributeType.ATTACK).get();

        f.turnEndOf(f.ally);
        f.turnEndOf(f.ally);

        Assertions.assertEquals(0, f.yukong.getBuffManager().stacksOf("char:1207/string_command"), "two ally turn ends, two layers");
        Assertions.assertTrue(boosted > before, "precondition: the boost was up");
        Assertions.assertEquals(before, f.ally.getAttribute(AttributeType.ATTACK).get(), 1e-6,
                "「while Yukong holds [char:1207/string_command] (Roaring Bowstrings)」 -- with no layers left the boost is off, for every ally");
    }

    /**
     * The ultimate's crit buffs only appear while she holds a layer.
     */
    @Test
    public void herUltimateNeedsALayerToBuffTheParty() {
        Fixture without = new Fixture();
        double base = without.ally.getAttribute(AttributeType.CRIT_CHANCE).get();
        without.castUltimate();
        Assertions.assertEquals(base, without.ally.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-6,
                "「if Yukong holds [char:1207/string_command] (Roaring Bowstrings)」 is false, so nothing is granted");

        Fixture with = new Fixture();
        with.castSkill();
        double before = with.ally.getAttribute(AttributeType.CRIT_CHANCE).get();
        with.castUltimate();
        Assertions.assertTrue(with.ally.getAttribute(AttributeType.CRIT_CHANCE).get() > before,
                "…and with a layer up, the party gets +28% crit and +65% crit damage");
    }

    /**
     * 襄尺: the first debuff is refused outright, the next one is not (the charge is spent).
     */
    @Test
    public void herTraceRefusesExactlyOneDebuffThenSpendsTheCharge() {
        Fixture f = new Fixture();
        Assertions.assertFalse(f.battle.tryApplyDebuff(f.enemy, f.yukong, new StateBuff("测试负面一", 1), 1.0, null),
                "「可抵抗1次负面效果」 -- the first application is refused before any roll");
        Assertions.assertFalse(f.yukong.getBuffManager().hasState("测试负面一"),
                "a refused application leaves no state behind");

        Assertions.assertTrue(f.battle.tryApplyDebuff(f.enemy, f.yukong, new StateBuff("测试负面二", 1), 1.0, null),
                "the one charge is spent, so the next application lands normally");
        Assertions.assertTrue(f.yukong.getBuffManager().hasState("测试负面二"));
    }

    /**
     * The file is present as described, and the registered clauses are absent on purpose.
     */
    @Test
    public void herFileCarriesWhatItSays() {
        Assertions.assertEquals(5, TriggerTables.of(YUKONG).ruleCount(TriggerEvent.TURN_END),
                "census: the energy trace, the other-allies' removal, her own removal and her own marker-clear (2026-11-02), "
                        + "and the cleanup");
        Assertions.assertEquals(2, TriggerTables.of(YUKONG).ruleCount(TriggerEvent.SKILL_CAST),
                "the Skill's layers and boost, plus (2026-11-02) the one-turn marker that exempts the casting turn");
        Assertions.assertEquals(1, TriggerTables.of(YUKONG).ruleCount(TriggerEvent.BASIC_ATTACK),
                "the talent's additional damage (its 「toughness reduction increased by 100%」 half is registered)");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private static final class Fixture {
        private final Character yukong = CharacterFactory.create(YUKONG, LEVEL);
        private final Character ally = CharacterFactory.create(ALLY, LEVEL);
        private final Enemy enemy = BattleFixture.monster();
        private final Battle battle = new Battle(List.of(yukong, ally), List.of(enemy), fixed());

        private Fixture() {
            battle.startBattle();
        }

        private void castSkill() {
            battle.castImmediate(yukong.getSkills().get(SkillType.SKILL), yukong, List.of(ally));
        }

        private void castUltimate() {
            battle.castImmediate(yukong.getSkills().get(SkillType.ULTRA), yukong, List.of(enemy));
        }

        /**
         * One unit's turn end, the way the engine delivers it.
         */
        private void turnEndOf(Character unit) {
            battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.TURN_END, unit, unit, 0, 0));
        }
    }

    private static Random fixed() {
        return BattleFixture.alwaysRoll(0.0);
    }
}
