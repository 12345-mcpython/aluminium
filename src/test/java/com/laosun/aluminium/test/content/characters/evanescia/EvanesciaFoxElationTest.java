package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1505 绯英 天赋 青春•韶华无限: 「【狐狸老师】的追加攻击可对敌方全体造成 <b>25%</b> 的物理属性欢愉伤害」 — the last of the
 * three Elation riders the talent states under 「当绯英持有【好活当赏】时」.
 *
 * <p><b>Why this was registered as blocked for so long.</b> The old `_gaps` said a rider written with
 * {@code attacker: "summon"} on {@code SUMMON_ATTACK} would <i>announce {@code SUMMON_ATTACK} again</i> (self-trigger), so
 * the attribution and the recursion guard had to be measured first. That claim is stale: {@code SUMMON_ATTACK} is
 * non-reentrant ({@code Battle.fireSummonAttackGuarded} / {@code fireGuarded} answer {@code 0} while
 * {@code summonAttackDepth > 0}), so the nested announcement is dropped. The instance count below is what pins it — a
 * self-triggering rider would settle <b>two</b> Elation instances per enemy.
 *
 * <p><b>What is pinned.</b> The shipped rule's own spelling (row, base, subject, type, scope), the settled instance
 * (exactly {@code 欢愉基础值(Lv80) × 25% × (1 + 欢愉度)}, one per enemy), and two negative halves: without
 * 【好活当赏】 the follow-up is the physical half alone, and an attack announced for 绯英 herself is not the fox's.
 */
public class EvanesciaFoxElationTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final String TALLY = "char:1505/accumulated_energy";
    private static final String GIFT = "elation:certified_banger";
    private static final String RULE = "the_fox_teachers_follow_up_also_deals_elation";
    /** 天赋行 #2 at the level this file pins the talent to (Lv10 = 0.25; Lv1 = 0.125). */
    private static final double ROW_SHARE = 0.25;

    /**
     * The shipped rule, read off the compiled table: a change to the row, the base, the subject or the type must not
     * pass silently (the behavioural halves below would still see "some extra damage").
     */
    @Test
    public void theShippedRuleStatesTheRowTheBaseTheSubjectAndTheScope() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        var rules = evanescia.getTriggerTable().rulesFor(TriggerEvent.SUMMON_ATTACK).stream()
                .filter(rule -> RULE.equals(rule.id())).toList();
        Assertions.assertEquals(1, rules.size(),
                "the fox's Elation rider is ONE rule on SUMMON_ATTACK");
        EffectSpec effect = rules.getFirst().effects().getFirst();
        System.out.println("[1505-fox] spec scale=" + effect.getScale()
                + " row=" + effect.getPercentFromSkillParam() + " attacker=" + effect.getAttacker()
                + " type=" + effect.getDamageType() + " element=" + effect.getElement()
                + " target=" + effect.getTarget());
        Assertions.assertEquals("TALENT:1", effect.getPercentFromSkillParam(),
                "「25%」 is the talent row's #2, read by level rather than a literal");
        Assertions.assertEquals("elation_base", effect.getScale(),
                "the Elation base (level table) - the formula carries no attack power");
        Assertions.assertEquals("summon", effect.getAttacker(),
                "「【狐狸老师】的追加攻击」 - the instance belongs to the fox");
        Assertions.assertEquals("ELATION", effect.getDamageType(), "「欢愉伤害」");
        Assertions.assertEquals("physical", effect.getElement(), "「物理属性」");
        Assertions.assertEquals("all_enemies", effect.getTarget(), "「对敌方全体」");
    }

    /**
     * The settled instance: one per living enemy, and exactly the formula the card states. The physical half of the
     * same follow-up (「等同于绯英 100% 攻击力的物理属性伤害」) is unchanged between the two arms, so the difference IS
     * the Elation instance.
     */
    @Test
    public void theFollowUpAddsOneElationInstancePerEnemyWhileSheHoldsTheGift() {
        Arm with = followUp(true);
        Arm without = followUp(false);
        double base = Constant.ELATION_BASIC_LEVEL_DAMAGE.get(LEVEL);
        double expected = base * ROW_SHARE * (1 + with.degree());
        System.out.println("[1505-fox] Elation base Lv" + LEVEL + "=" + base + " x " + ROW_SHARE + " x (1 + "
                + with.degree() + ") = " + expected + " ; measured per enemy "
                + (with.losses()[0] - without.losses()[0]));
        for (int i = 0; i < with.losses().length; i++) {
            Assertions.assertEquals(without.losses()[i], without.attack(), 1e-6,
                    "precondition: the follow-up's physical half is 100% of her attack, in both arms");
            Assertions.assertEquals(expected, with.losses()[i] - without.losses()[i], 1e-6,
                    "「25% 的物理属性欢愉伤害」 - exactly one Elation instance per enemy (a self-triggering rider "
                            + "would settle two, and a rider ordered after 行裁断 would carry the attack's own 12%)");
        }
    }

    /**
     * The negative half of 「当绯英持有【好活当赏】时」: with none held, the follow-up is the physical half alone.
     *
     * <p>⚠ The control is not "nothing happens" - the follow-up still strikes, and it refunds 10 Energy afterwards, which
     * the talent's energy sync answers. What the assertion rules out is an Elation instance at the moment of the attack.
     */
    @Test
    public void withoutTheGiftTheFollowUpIsThePhysicalHalfAlone() {
        Arm without = followUp(false);
        for (int i = 0; i < without.losses().length; i++) {
            Assertions.assertEquals(without.attack(), without.losses()[i], 1e-6,
                    "no 【好活当赏】 held: 「等同于绯英 100% 攻击力的物理属性伤害」 and nothing else");
        }
    }

    /**
     * The second negative half: the rider is the FOX's follow-up, so an attack announced for 绯英 herself carries none
     * of it - even while she holds 【好活当赏】. This is what `actor is_my_summon` buys.
     */
    @Test
    public void anAttackAnnouncedForHerselfIsNotTheFoxsFollowUp() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        Enemy foe = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(foe), BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        evanescia.getResources().gain(GIFT, 20);
        double before = foe.getCurrentHp();

        List<CanHit> hit = new ArrayList<>();
        hit.add(foe);
        battle.fireSummonAttack(evanescia, foe, hit);
        battle.processRequests();

        Assertions.assertEquals(before, foe.getCurrentHp(), 1e-9,
                "「【狐狸老师】的追加攻击」 - an attack announced for 绯英 herself settles no Elation instance");
    }

    /**
     * One arm of the measurement: the 240 tally filled, the follow-up fired, and every enemy's HP loss recorded.
     *
     * <p>⚠ The tally is moved through the resource store and the event is raised by hand: raising {@code ENERGY_GAINED}
     * instead would let the talent's own energy sync hand her 100 【好活当赏】, and the negative arm would stop being a
     * negative arm.
     */
    private static Arm followUp(boolean holdTheGifts) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        List<Enemy> foes = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            foes.add(BattleFixture.dummy());
        }
        // ⚠ `alwaysRoll(1.0)` = never crit: the two arms must differ by the rider alone, not by a critical hit.
        Battle battle = BattleFixture.started(List.of(evanescia), foes, BattleFixture.alwaysRoll(1.0));
        battle.processRequests();
        if (holdTheGifts) {
            evanescia.getResources().gain(GIFT, 20);
        }
        double[] before = new double[foes.size()];
        for (int i = 0; i < foes.size(); i++) {
            before[i] = foes.get(i).getCurrentHp();
        }
        evanescia.getResources().gain(TALLY, 240);
        battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, evanescia, TALLY, 240));
        battle.processRequests();
        double[] losses = new double[foes.size()];
        for (int i = 0; i < foes.size(); i++) {
            losses[i] = before[i] - foes.get(i).getCurrentHp();
        }
        return new Arm(losses, evanescia.getAttribute(AttributeType.ATTACK).get(),
                evanescia.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get());
    }

    /** One measured arm: what every enemy lost, plus the two panel values the expectation is computed from. */
    private record Arm(double[] losses, double attack, double degree) {
    }
}