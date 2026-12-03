package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.buff.VulnerabilityBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1505 绯英's 伙伴 【狐狸老师】 and the two clauses that hang on its attack:
 *
 * <ul>
 *   <li>天赋: 「累计获得 240 点能量时，消耗 240 点累计值，【狐狸老师】发动追加攻击对敌方全体造成等同于绯英 1.25% 攻击力的物理属性
 *       伤害，为绯英恢复 10 点能量」;</li>
 *   <li>行迹 行裁断: 「【狐狸老师】施放攻击时会额外对目标施加易伤，使其受到的伤害提高 12%，持续 3 回合」.</li>
 * </ul>
 *
 * <p>The second one is the reader that needed {@code SUMMON_ATTACK} to be raised by a RULE-delivered summon attack (and to
 * carry the hit set, since the follow-up is an area attack): before that it had no event at all.
 */
public class EvanesciaFoxTeacherTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final String TALLY = "char:1505/accumulated_energy";

    @Test
    public void theFoxTeacherStrikesWhenTheTallyReachesTwoForty() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        List<Enemy> foes = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            foes.add(BattleFixture.monster());
        }
        Battle battle = new Battle(List.of(evanescia), foes, BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        battle.processRequests();
        Assertions.assertEquals(1, battle.summonsOf(evanescia).size(),
                "「【狐狸老师】」 - a panel-less companion takes the field at battle start");

        double before = foes.stream().mapToDouble(Enemy::getCurrentHp).sum();
        double energyBefore = evanescia.getCurrentEnergy();

        // 「累计获得 240 点能量时」: the tally is filled by the energy event; the counter itself is read by the rule.
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ENERGY_GAINED, evanescia, foes.getFirst(), 1, 240));
        battle.processRequests();

        Assertions.assertTrue(foes.stream().allMatch(foe -> foe.getCurrentHp() < before / 3),
                "「对敌方全体造成…物理属性伤害」 - every enemy lost HP to the follow-up");
        Assertions.assertEquals(10, Math.round(evanescia.getCurrentEnergy() - energyBefore), 1e-9,
                "「为绯英恢复 10 点能量」");
        Assertions.assertEquals(10, evanescia.getResources().value(TALLY),
                "「消耗 240 点累计值」 - and the 10 energy it refunds counts toward the NEXT tally (「累计获得能量」 is any gain)");
    }

    /**
     * 行迹 行裁断, measured on the settled hit: every enemy the follow-up reached takes 12% more from the next hit.
     */
    @Test
    public void theFoxTeacherLeavesVulnerabilityOnEveryoneItHit() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        List<Enemy> foes = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            foes.add(BattleFixture.monster());
        }
        Battle battle = new Battle(List.of(evanescia), foes, BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        battle.processRequests();
        Enemy first = foes.getFirst();
        double plain = battle.applyDamage(first, new Damage(evanescia, first, DamageElement.PHYSICAL,
                DamageType.NORMAL, 1000));

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.ENERGY_GAINED, evanescia, first, 1, 240));
        battle.processRequests();

        for (Enemy foe : foes) {
            Assertions.assertEquals(1, foe.getBuffManager().allBuffsOf(VulnerabilityBuff.class).size(),
                    "「对目标施加易伤」 - every enemy the area follow-up hit carries one");
        }
        double vulnerable = battle.applyDamage(first, new Damage(evanescia, first, DamageElement.PHYSICAL,
                DamageType.NORMAL, 1000));
        Assertions.assertEquals(1.12, vulnerable / plain, 1e-6, "「受到的伤害提高 12%」");
    }
}
