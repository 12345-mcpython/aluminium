package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * An {@code attack_type: ElationDamage} skill row is priced off the Elation level table, not the caster's ATK.
 *
 * <p>{@code 欢愉伤害 = 基础值(等级) × 欢愉倍率 × (1+欢愉度) × (1+增笑) × 笑点加成 × zones} - attack power plays no part.
 * Rule-driven instances state that with {@code scale: elation_base}; this case pins the same base on the skill-row
 * path (1505's slot 20, whose curated row reads one area share of 110% at Lv10).
 */
public class ElationSkillRowBaseTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;

    @Test
    public void anElationSkillRowIsPricedOffTheLevelTableNotAttack() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy enemy = durableEnemy();
        Battle battle = BattleFixture.battle(List.of(evanescia), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        evanescia.setTriggerTable(new TriggerTable(EVANESCIA, List.of()));
        battle.startBattle();
        battle.processRequests();

        // The level table is the whole base; neither 攻击力 nor a panel percentage belongs in it.
        double base = Constant.ELATION_BASIC_LEVEL_DAMAGE.get(LEVEL);
        Assertions.assertNotNull(base, "precondition: the loaded level table has a row for level " + LEVEL);
        Skill skill = evanescia.getSkills().get(SkillType.ELATION_SKILL);
        double share = skill.getData().getSkills().get(evanescia.skillLevel(skill) - 1).get(1);
        Assertions.assertEquals(1.1, share, 1e-9, "precondition: slot 20's level-10 row states #2 = 110%");
        // The panel's own Elation degree / amp / laugh factor still multiply the instance; only the BASE changes.
        double degree = evanescia.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
        double amp = evanescia.getAttribute(AttributeType.ELATION_DAMAGE_AMP).get();
        double laughFactor = battle.elationLaughMultiplier();
        double expected = base * share * (1 + degree) * (1 + amp) * laughFactor;

        List<Damage> seen = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hp, shield, died) -> seen.add(damage));
        battle.castImmediate(skill, evanescia, List.of(enemy));
        battle.processRequests();

        Assertions.assertEquals(1, seen.size(), "one enemy, one area instance");
        Assertions.assertEquals(DamageType.ELATION, seen.getFirst().getType(), "the row is Elation damage");
        double plain = seen.getFirst().getSkillBaseValue();
        System.out.println("[elation-row] level table " + base + " x " + share + " = " + expected
                + " (degree " + degree + ", amp " + amp + ", laugh x" + laughFactor
                + ") ; the skill row settled base " + plain);
        Assertions.assertEquals(expected, plain, 1e-6,
                "the row's base is 基础值(等级) x share - the old ATK-priced base would be a different number");

        // The negative half: raise ATK by 500% and cast again. The Elation base must not move.
        double attackBefore = evanescia.getAttribute(AttributeType.ATTACK).get();
        EffectSpec attackUp = TriggerSpecs.modifyAttr("ATTACK", 5.0, 999);
        evanescia.setTriggerTable(new TriggerTable(EVANESCIA,
                List.of(TriggerSpecs.rule("TURN_START", List.of("actor == self"), attackUp))));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, evanescia, evanescia, 0, 0));
        battle.processRequests();
        Assertions.assertTrue(evanescia.getAttribute(AttributeType.ATTACK).get() > attackBefore,
                "precondition: the attack buff really landed");
        seen.clear();
        battle.castImmediate(skill, evanescia, List.of(enemy));
        battle.processRequests();

        Assertions.assertEquals(1, seen.size(), "one enemy, one area instance");
        Assertions.assertEquals(plain, seen.getFirst().getSkillBaseValue(), 1e-6,
                "raising ATK by 500% must not move an Elation damage row's base");
    }

    private static Enemy durableEnemy() {
        Enemy enemy = BattleFixture.monster();
        enemy.setAttribute(AttributeType.HEALTH, new DoubleValue(50_000_000));
        enemy.heal(50_000_000);
        return enemy;
    }
}
