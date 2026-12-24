package com.laosun.aluminium.test.content.characters.phainon;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Countdown;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1408's last hit, landed by the recording 20261224_165717_154: the ultimate no longer deals its 960% immediately
 * (cast 44 has no OnDamage), it is a split all-enemy Ultimate-typed instance at the start of the last extra turn
 * (index 1451: damage_percentage 9.6, raw 9.6 x ATK, 26025.60 per target with three enemies), and a lethal hit also
 * fires it with the 12.5%-per-remaining-extra-turn reduction.
 */
public class PhainonLastHitTest {
    private static final int PHAINON = 1408;
    private static final int LEVEL = 80;
    private static final double EPS = 1e-6;

    @Test
    public void theUltimateOnlyTransformsAndTheLastExtraTurnPaysTheLastHit() {
        Character owner = CharacterFactory.create(PHAINON, LEVEL);
        Battle battle = BattleFixture.started(List.of(owner),
                List.of(BattleFixture.monster(), BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        owner = battle.characters().getFirst();
        List<Damage> observed = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> observed.add(damage));
        Skill ult = owner.getSkills().get(SkillType.ULTRA);
        Assertions.assertNotNull(ult, "precondition: ultimate");
        SkillExecutor.execute(battle, ult, owner, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        Assertions.assertTrue(observed.isEmpty(),
                "casting the ultimate itself deals no damage (capture cast 44 has zero OnDamage); got "
                        + observed.stream().map(d -> d.getType() + ":" + d.getSkillBaseValue()).toList());
        double attack = owner.getAttribute(AttributeType.ATTACK).get();

        // seven countdown turns: the last hit has not arrived yet
        for (int turn = 0; turn < 7; turn++) {
            beforeCountdownTurn(battle);
            Assertions.assertTrue(observed.isEmpty(), "no last hit after " + (turn + 1) + " turns");
        }
        // the eighth is the last extra turn: one split Ultimate hit per living enemy, base = 9.6 * ATK / 2
        beforeCountdownTurn(battle);
        List<Damage> hits = observed.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA).toList();
        Assertions.assertEquals(2, hits.size(), "the last hit is split over the two living enemies");
        for (Damage hit : hits) {
            Assertions.assertEquals(DamageElement.PHYSICAL, hit.getElement());
            Assertions.assertEquals(attack * 9.6 / 2.0, hit.getSkillBaseValue(), Math.max(EPS, attack * 1e-9),
                    "9.6 x ATK, divided evenly over two enemies (capture: 3 enemies -> 26025.60 each = 8133 x 9.6 / 3)");
        }
        Assertions.assertFalse(owner.getBuffManager().hasState("char:1408/transformation"),
                "the last countdown turn still ends the transformation");
    }

    @Test
    public void aLethalHitAlsoFiresTheLastHitReducedByRemainingExtraTurns() {
        Character owner = CharacterFactory.create(PHAINON, LEVEL);
        Battle battle = BattleFixture.started(List.of(owner),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        owner = battle.characters().getFirst();
        List<Damage> observed = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> observed.add(damage));
        Skill ult = owner.getSkills().get(SkillType.ULTRA);
        SkillExecutor.execute(battle, ult, owner, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        double attack = owner.getAttribute(AttributeType.ATTACK).get();
        double maxHp = owner.getMaxHp();
        owner.consumeHp(maxHp * 0.5);
        // 7 extra turns consumed -> 1 remains -> 1 - 0.125 x 1 = 0.875 of the original 9.6 x ATK
        owner.getResources().get("internal:1408/extra_turn_count").setExactValue(7);
        double beforeHp = owner.getCurrentHp();
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.LETHAL_DAMAGE, owner, owner, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(0.25, (owner.getCurrentHp() - beforeHp) / maxHp, 1e-9,
                "the lethal hit still heals 25% of Max HP");
        List<Damage> hits = observed.stream().filter(d -> d.getCastCategory() == SkillCategory.ULTRA).toList();
        Assertions.assertEquals(1, hits.size(), "the lethal hit also fires the last hit");
        Assertions.assertEquals(attack * 9.6 * 0.875, hits.getFirst().getSkillBaseValue(), Math.max(EPS, attack * 1e-9),
                "one remaining extra turn lowers the original multiplier by 12.5% (1 remaining -> 1 - 0.125 = 0.875)");
    }

    /** Drives one real countdown turn the way the shipped helpers in PhainonTransformationTest do. */
    private static void beforeCountdownTurn(Battle battle) {
        Countdown clock = battle.countdownUnits().isEmpty() ? null : battle.countdownUnits().getFirst();
        Assertions.assertNotNull(clock, "precondition: her clock exists");
        battle.queue().snapshot().stream()
                .filter(signal -> signal.getCanHit() == clock)
                .findFirst()
                .ifPresent(battle::setCurrentMove);
        battle.beforeMove();
        battle.processRequests();
    }
}
