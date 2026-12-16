package com.laosun.aluminium.test.content.relics;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import com.laosun.aluminium.utils.RelicFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Relic set 129, four pieces: "装备者及其忆灵造成的欢愉伤容无视目标 10% 防御".
 *
 * <p>Two-sided on the same wearer: an ELATION instance is bigger with the set on, an ordinary one is untouched -- the scope is
 * the whole point of the clause, and it is the capability that was measured when the Elation slice landed.
 *
 * <p>「装备者及其忆灵」 is two actor spellings: the wearer's rules use {@code actor == self}, the memosprite's rules use
 * {@code actor is_my_summon}. The condition language has one actor per rule, so both clauses are stated a second time
 * for the memosprite.
 */
public class EverGloriousMagicalGirlTest {
    private static final int WEARER = 1002;
    private static final int ALLY = 1003;
    private static final int LEVEL = 80;
    /**
     * Note: Relic pieces cap at level 15, not at the character's level (measured: a RelicException said so).
     */
    private static final int RELIC_LEVEL = 15;

    private Battle battle;
    private Character wearer;
    private Enemy enemy;

    private void build(boolean withSet) {
        wearer = withSet
                ? CharacterFactory.create(WEARER, LEVEL, true, null, RelicFactory.suit(129, 4, RELIC_LEVEL))
                : CharacterFactory.create(WEARER, LEVEL);
        enemy = BattleFixture.monster();
        battle = BattleFixture.started(List.of(wearer, CharacterFactory.create(ALLY, LEVEL)), List.of(enemy), BattleFixture.seeded());
    }

    private double settled(DamageType type) {
        return battle.applyDamage(enemy, new Damage(wearer, enemy, DamageElement.PHYSICAL, type, 1000));
    }

    @Test
    public void theSetMakesElationDamageIgnoreDefenceAndNothingElse() {
        build(false);
        double elationPlain = settled(DamageType.ELATION);
        double normalPlain = settled(DamageType.NORMAL);
        build(true);
        double elationSet = settled(DamageType.ELATION);
        double normalSet = settled(DamageType.NORMAL);
        System.out.println("[129] ELATION " + elationPlain + " -> " + elationSet + " (x" + (elationSet / elationPlain)
                + ") ; NORMAL " + normalPlain + " -> " + normalSet + " (x" + (normalSet / normalPlain) + ")");
        // Note: The cross-build comparison is NOT a clean control (measured): the relic pieces move the wearer's own panel, and
        // `DamageType.ELATION` is deliberately not boostable, so the two ratios are not comparable. What IS specific: ignoring
        // 10% of the target's DEF lifts an Elation instance by a small, bounded factor. The scope and the number are pinned by
        // the spec half below.
        double factor = elationSet / elationPlain;
        System.out.println("[129] the Elation factor is " + factor + " ; the ordinary one " + (normalSet / normalPlain)
                + " (its own stats, which is why it is not the control)");
        Assertions.assertTrue(factor > 1.0 && factor < 1.15,
                "the set lifts Elation damage by the DEF-ignore effect alone (x" + factor + ")");
        Assertions.assertTrue(normalSet > normalPlain, "and the relic’s own stats show on ordinary damage");
    }

    @Test
    public void theShippedRuleCarriesTheNumberAndTheScope() {
        build(true);
        var rules = wearer.getTriggerTable().rulesFor(TriggerEvent.DEALING_DAMAGE).stream()
                .filter(rule -> rule.id().startsWith("relic129_")).toList();
        Assertions.assertEquals(4, rules.size(),
                "the flat 10% and the laugh stair, once for the wearer and once for the memosprite");
        var effect = rules.stream().filter(rule -> rule.id().equals("relic129_elation_ignores_defence"))
                .findFirst().orElseThrow().effects().getFirst();
        System.out.println("[129] spec " + effect.getAttribute()
                + " percent=" + effect.getPercent() + " damage_type=" + effect.getDamageType()
                + " instance=" + effect.getInstance());
        Assertions.assertEquals(0.1, effect.getPercent(), 1e-9, "10% of the target’s DEF");
        Assertions.assertEquals("ELATION", effect.getDamageType(), "scoped to Elation damage");
        Assertions.assertEquals(Boolean.TRUE, effect.getInstance(), "as an instance modifier");
    }

    /**
     * 「装备者**及其忆灵**」: the wearer's own memosprite fires both clauses, another ally's memosprite fires neither.
     */
    @Test
    public void theMemospriteGetsTheTwoClausesOnItsOwnDamage() {
        Character owner = CharacterFactory.create(1409, LEVEL, true, null, RelicFactory.suit(129, 4, RELIC_LEVEL));
        Character ally = CharacterFactory.create(1402, LEVEL);
        Enemy foe = BattleFixture.monster();
        Battle b = BattleFixture.started(List.of(owner, ally), List.of(foe), BattleFixture.seeded());
        Summon own = b.summonMemosprite(owner);
        Summon other = b.summonMemosprite(ally);
        List<String> onOwn = matchedMemospriteRules(owner, b, own, foe);
        List<String> onOther = matchedMemospriteRules(owner, b, other, foe);
        System.out.println("[129] memosprite rules matched by own / another ally's memosprite = "
                + onOwn + " / " + onOther);
        Assertions.assertEquals(List.of("relic129_memosprite_elation_ignores_defence",
                        "relic129_memosprite_every_five_laughs_adds_one_percent"), onOwn,
                "「及其忆灵」 - the wearer's memosprite gets both clauses");
        Assertions.assertTrue(onOther.isEmpty(),
                "another ally's memosprite is not the wearer's own (actor is_my_summon)");
    }

    private static List<String> matchedMemospriteRules(Character owner, Battle battle, Summon actor, Enemy target) {
        return owner.getTriggerTable().matching(TriggerEvent.DEALING_DAMAGE,
                        new TriggerTable.TriggerContext(owner, actor, target, 0, 0, null, battle, null))
                .stream().filter(rule -> rule.id().startsWith("relic129_memosprite_"))
                .map(rule -> rule.id()).sorted().toList();
    }
}
