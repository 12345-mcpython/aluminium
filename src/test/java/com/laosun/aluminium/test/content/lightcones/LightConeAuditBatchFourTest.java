package com.laosun.aluminium.test.content.lightcones;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.test.support.TestTurns;
import com.laosun.aluminium.test.support.LightConeFixture;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The fourth audit batch of light cones (20018-20024), each clause read as a BATTLE.
 *
 * <p>⚠⚠ <b>Three defects, all silent:</b>
 * <ul>
 *   <li><b>20018</b> spent its 「下一次普攻」 marker on the next damage of ANY kind (a Skill paid the rider). The marker now
 *       requires `from_skill COMMON` and is `permanent: true`, so only the next basic attack spends it; a Skill or Ultimate
 *       between the arming Skill and that basic no longer burns it.</li>
 *   <li><b>20020</b> had no gate on `ULT_CAST`, so a TEAMMATE's ultimate gave the wearer +24% attack (the third cone in this
 *       family: 20007's kill, 20013's skill, now this).</li>
 *   <li><b>20022</b> stated 「每层使造成的伤害提高 8%」 and had no modifier at all, and removed its stacks on `KILL` (a summon
 *       that is killed) instead of `SUMMON_LEFT` (a summon that leaves the field), and only from the wearer.</li>
 * </ul>
 */
public class LightConeAuditBatchFourTest {
    private static final int WEARER = 1002;
    private static final int ALLY = 1204;

    /**
     * 20018 匿影: skill, then a BASIC attack - the total rises against the same sequence without the cone. Skill, then a
     * SKILL - it does not (the marker may only be spent on a basic attack).
     */
    @Test
    public void coneTwoThousandEighteenPaysOnlyOnTheNextBasic() {
        double basicWith = totalAfter(20018, SkillType.SKILL, SkillType.COMMON);
        double basicBare = totalAfter(null, SkillType.SKILL, SkillType.COMMON);
        double skillWith = totalAfter(20018, SkillType.SKILL, SkillType.SKILL);
        double skillBare = totalAfter(null, SkillType.SKILL, SkillType.SKILL);
        System.out.println("[20018] 战技后接普攻: 有锥 " + basicWith + " vs 无锥 " + basicBare
                + " ; 战技后接战技: 有锥 " + skillWith + " vs 无锥 " + skillBare);
        Assertions.assertTrue(basicWith > basicBare * 1.05,
                "「下一次普攻…造成等同于自身 60% 攻击力的附加伤害」—— 第二次普攻的总伤害要明显变大");
        // The negative half: Skill -> Skill pays no ADDITIONAL damage. The total used to grow because the second Skill broke
        // the target and the break instance was counted; the break is not the cone's rider (see HiddenShadowTest).
        double skillRider = additionalDamageAfter(20018, SkillType.SKILL, SkillType.SKILL);
        System.out.println("[20018] 战技后接战技的附加伤害 " + skillRider);
        Assertions.assertEquals(0.0, skillRider, 1e-9, "「下一次普攻」才付，技能不付");
    }

    /**
     * 20018 匿影: the 「下一次普攻」 marker must survive an attack that does not re-arm it (the ultimate) and be
     * spent only by the next basic attack. The event bus calls an ultimate an attack too, so a lifetime of
     * `next_attack` burns the marker before the basic arrives.
     */
    @Test
    public void coneTwoThousandEighteenKeepsItsMarkerUntilTheNextBasic() {
        Fixture f = new Fixture(20018, false);
        String marker = "internal:20018/next_basic_pending";
        f.battle.castImmediate(f.wearer.getSkills().get(SkillType.SKILL), f.wearer,
                List.of(f.battle.enemyUnits().getFirst()));
        f.battle.processRequests();
        int afterSkill = f.wearer.getBuffManager().stacksOf(marker);
        f.wearer.setCurrentEnergy(f.wearer.getMaxEnergy());
        f.battle.castUltra(f.wearer, List.of(f.battle.enemyUnits().getFirst()));
        f.battle.processRequests();
        int afterUltimate = f.wearer.getBuffManager().stacksOf(marker);
        f.battle.castImmediate(f.wearer.getSkills().get(SkillType.COMMON), f.wearer,
                List.of(f.battle.enemyUnits().getFirst()));
        f.battle.processRequests();
        int afterBasic = f.wearer.getBuffManager().stacksOf(marker);
        System.out.println("[20018] marker after skill / ultimate / basic = " + afterSkill + " / "
                + afterUltimate + " / " + afterBasic);
        Assertions.assertAll("「施放战技后，使装备者的下一次普攻造成附加伤害」",
                () -> Assertions.assertEquals(1, afterSkill, "技能施放后标记挂上"),
                () -> Assertions.assertEquals(1, afterUltimate, "终结技不消耗「下一次普攻」的标记"),
                () -> Assertions.assertEquals(0, afterBasic, "普攻那一发消费标记"));
    }

    /**
     * 20019 调和: 「进入战斗时，我方全体速度提高 12 点，持续 1 回合」 - the points land, and the clock is the witness.
     */
    @Test
    public void coneTwoThousandNineteenRaisesEveryonesSpeedPoints() {
        Fixture f = new Fixture(20019, true);
        Fixture bare = new Fixture(null, true);
        for (int i = 0; i < 2; i++) {
            double delta = f.battle.characters().get(i).getAttribute(AttributeType.SPEED).get()
                    - bare.battle.characters().get(i).getAttribute(AttributeType.SPEED).get();
            System.out.println("[20019] " + f.battle.characters().get(i).getName() + " 速度增量 " + delta);
            Assertions.assertEquals(12.0, delta, 1e-9, "「我方全体…提高 12 **点**」（叠影 1）");
        }
        TestTurns.take(f.battle, f.wearer);
        double afterOneTurn = f.wearer.getAttribute(AttributeType.SPEED).get()
                - bare.wearer.getAttribute(AttributeType.SPEED).get();
        Assertions.assertEquals(12.0, afterOneTurn, 1e-9,
                "「持续 1 回合」就是她自己的第一个回合 —— 缺口已收（2026-10-31）：数据写 `turns: 2`，"
                        + "因为这条 buff 在开战前授予，第一个回合的开场边界会白花掉一回合");
        TestTurns.take(f.battle, f.wearer);
        Assertions.assertEquals(0.0, f.wearer.getAttribute(AttributeType.SPEED).get()
                - bare.wearer.getAttribute(AttributeType.SPEED).get(), 1e-9,
                "第二个回合起到期");
    }

    /**
     * 20020 睿见: her own ultimate raises attack by 24%; a teammate's does not.
     */
    @Test
    public void coneTwoThousandTwentyPaysOnlyForHerOwnUltimate() {
        double own = attackAfterUltimate(true);
        double teammate = attackAfterUltimate(false);
        System.out.println("[20020] 自己放终结技后的攻击增量 " + own + " ; 队友放终结技后 " + teammate);
        Assertions.assertTrue(own > 0, "「当装备者施放终结技时，攻击力提高 24%」");
        Assertions.assertEquals(0.0, teammate, 1e-9, "「当**装备者**施放」—— 队友的终结技不算");
    }

    /**
     * 20021 焚影: the FIRST summon pays 1 skill point and 12 energy; a second summon pays nothing.
     */
    @Test
    public void coneTwoThousandTwentyOnePaysOnTheFirstSummonOnly() {
        Fixture f = new Fixture(20021, false, 1409);
        f.wearer.setCurrentEnergy(0);
        int spBefore = f.battle.getSkillPoints();
        com.laosun.aluminium.entity.Summon summon = f.battle.summonServant(f.wearer);
        f.battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(com.laosun.aluminium.enums.TriggerEvent.SUMMONED, f.wearer, summon, 0, 0));
        int firstSp = f.battle.getSkillPoints() - spBefore;
        double firstEnergy = f.wearer.getCurrentEnergy();
        f.wearer.setCurrentEnergy(0);
        f.battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(com.laosun.aluminium.enums.TriggerEvent.SUMMONED, f.wearer, summon, 0, 0));
        double secondEnergy = f.wearer.getCurrentEnergy();
        System.out.println("[20021] 首次召唤: 战技点 +" + firstSp + "、能量 +" + firstEnergy
                + " ; 再次召唤: 能量 +" + secondEnergy);
        Assertions.assertEquals(1, firstSp, "「恢复 1 点战技点」");
        Assertions.assertEquals(12.0, firstEnergy, 1e-9, "「恢复自身 12 点能量」（叠影 1）");
        Assertions.assertEquals(0.0, secondEnergy, 1e-9, "「**首次**召唤忆灵时」—— 一次战斗只付一次");
    }

    /**
     * 20022 溯忆: a summon's turn start gives BOTH holders a layer, and the layer raises damage by 8%.
     */
    @Test
    public void coneTwoThousandTwentyTwoStacksMemorialOnTheSummonsTurn() {
        Fixture f = new Fixture(20022, false, 1409);
        com.laosun.aluminium.entity.Summon summon = f.battle.summonServant(f.wearer);
        double before = f.wearer.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        // ⚠ Fired as an event: the queue never gave the sprite a turn of its own in 40 steps, and the clause is about the
        // moment (「忆灵的回合开始时」), which is what `TURN_START` with the summon as actor is.
        f.battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(com.laosun.aluminium.enums.TriggerEvent.TURN_START, summon, summon, 0, 0));
        double afterOne = f.wearer.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        f.battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(com.laosun.aluminium.enums.TriggerEvent.TURN_START, summon, summon, 0, 0));
        double afterTwo = f.wearer.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
        System.out.println("[20022] 忆灵第 1 个回合后增伤 " + (afterOne - before)
                + " ; 第 2 个回合后 " + (afterTwo - before));
        Assertions.assertEquals(0.08, afterOne - before, 1e-9, "「每层使造成的伤害提高 8%」（第 1 层）");
        Assertions.assertEquals(0.16, afterTwo - before, 1e-9, "第 2 层累加（`max_stacks: 4`）");
    }

    // ==================================================================

    /**
     * The additional instance's own value, after casting {@code arm} and then {@code hit}.
     */
    private static double additionalDamageAfter(Integer cone, SkillType arm, SkillType hit) {
        Fixture f = new Fixture(cone, false);
        Battle battle = f.battle;
        battle.castImmediate(f.wearer.getSkills().get(arm), f.wearer, List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        battle.castImmediate(f.wearer.getSkills().get(hit), f.wearer, List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        return settled.stream()
                .filter(d -> d.getType() == com.laosun.aluminium.enums.DamageType.ADDITIONAL)
                .mapToDouble(d -> d.breakdown().get("base"))
                .sum();
    }

    /**
     * The total damage the wearer dealt over the two casts.
     */
    private static double totalAfter(Integer cone, SkillType first, SkillType second) {
        Fixture f = new Fixture(cone, false);
        Battle battle = f.battle;
        battle.castImmediate(f.wearer.getSkills().get(first), f.wearer, List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        battle.castImmediate(f.wearer.getSkills().get(second), f.wearer, List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        return settled.stream().mapToDouble(d -> d.breakdown().get("final")).sum();
    }

    private static double attackAfterUltimate(boolean wearerCasts) {
        Fixture f = new Fixture(20020, true);
        Character caster = wearerCasts ? f.wearer : f.ally;
        caster.setCurrentEnergy(caster.getMaxEnergy());
        double before = f.wearer.getAttribute(AttributeType.ATTACK).get();
        f.battle.castUltra(caster, List.of(f.battle.enemyUnits().getFirst()));
        f.battle.processRequests();
        return f.wearer.getAttribute(AttributeType.ATTACK).get() - before;
    }

    private static final class Fixture extends LightConeFixture {
        private Fixture(Integer cone, boolean withAlly) {
            this(cone, withAlly, WEARER);
        }

        private Fixture(Integer cone, boolean withAlly, int wearerId) {
            super(cone, withAlly, wearerId, ALLY, 1);
        }
    }
}
