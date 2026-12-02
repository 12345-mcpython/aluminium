package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1112 Topaz, the skill's [负债证明]: "使其受到的追加攻击伤害提高 50%".
 *
 * <p>The engine's own follow-up path is {@code Battle.applyAdditionalDamage} (its comment calls DamageType.ADDITIONAL "the engine's one and only notion of a
 * follow-up attack"), so the two readings differ in exactly one thing: the damage type. Everything else in the fixture is identical.
 */
public class TopazFollowUpTakenTest {
    private static final int WEARER = 1112;
    private static final int LEVEL = 80;

    @Test
    public void theRuleStatesTheFollowUpScopeAndShare() {
        Character unit = CharacterFactory.create(WEARER, LEVEL);
        Enemy enemy = BattleFixture.monster();
        String scope = null;
        double share = -1;
        for (var rule : unit.getTriggerTable().matching(TriggerEvent.SKILL_CAST,
                new TriggerTable.TriggerContext(unit, unit, enemy, 0, 0))) {
            for (var effect : rule.effects()) {
                if ("MODIFY_DAMAGE_TAKEN".equals(effect.getOp())) {
                    scope = effect.getDamageType();
                    share = com.laosun.aluminium.test.support.RowLookup.shareOf(1112, effect);
                    System.out.println("[1112] rule id=" + rule.id() + " damageType=" + scope + " percent=" + share
                            + " turns=" + effect.getTurns());
                }
            }
        }
        Assertions.assertEquals("ADDITIONAL", scope, "the engine spells a follow-up attack ADDITIONAL");
        Assertions.assertEquals(0.5, share, 1e-9, "the clause states 50%");
    }

    @Test
    public void followUpDamageIsAmplifiedAndPlainDamageIsNot() {
        Character unit = CharacterFactory.create(WEARER, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(unit), List.of(enemy), BattleFixture.seeded());
        battle.startBattle();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.SKILL_CAST, unit, enemy, 0, 0));
        double plain = battle.applyDamage(enemy, new Damage(unit, enemy, DamageElement.FIRE, DamageType.NORMAL, 1000));
        double followUp = battle.applyAdditionalDamage(unit, enemy, DamageElement.FIRE, 1000, null, null);
        System.out.println("[1112] plain=" + plain + " followUp=" + followUp + " ratio=" + (followUp / plain));
        Assertions.assertEquals(1.5, followUp / plain, 1e-6, "a follow-up instance rises by the authored 50%");
    }

}
