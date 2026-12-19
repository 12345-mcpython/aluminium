package com.laosun.aluminium.test.content.characters.seele;

import com.laosun.aluminium.buff.StatModifierBuff;
import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.StubEnemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillCategory;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TestTurns;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1102 希儿's current (强化后) kit: the parts that changed with the enhancement and the Eidolon reworks.
 *
 * <p>See {@code SeeleClauseCoverageTest} for the older speed-stack / mark smoke tests and
 * {@code SeeleEidolonTest} for the level raises. This class pins the new mechanics: enhanced skill rows,
 * the three-turn Skill speed buff, the automatic Skill, the Resurgence extra turn and amplification,
 * the nightshade trace, Eidolon 1's defence ignore, Eidolon 6's true-damage rider / marked kill, and the
 * technique's guaranteed-crit Skill-row hit.
 */
public class SeeleCurrentKitTest {

    private static final int SEELE = 1102;
    private static final int LEVEL = 80;
    private static final String AMPLIFY = "char:1102/amplify";
    private static final String MARK = "char:1102/chaos_butterfly";
    private static final String PENDING = "internal:1102/resurgence_pending";
    private static final String RESURGENCE_TURN = "internal:1102/resurgence_turn";
    private static final String NIGHTSHADE = "char:1102/nightwalk";
    private static final String HASTE = "char:1102/haste";

    @Test
    public void theCurrentEnhancedSkillRowsAreLoaded() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Skill skill = seele.getSkills().get(SkillType.SKILL);
        Skill ultra = seele.getSkills().get(SkillType.ULTRA);
        Skill talent = seele.getSkills().get(SkillType.TALENT);

        Assertions.assertEquals(3.6,
                skill.getData().getSkills().get(seele.skillLevel(skill) - 1).getFirst(), 1e-9,
                "当前强化后战技行 1110202 的 Lv10 伤害份额是 360%，不是基座行的 220%");
        Assertions.assertEquals(7.2,
                ultra.getData().getSkills().get(seele.skillLevel(ultra) - 1).getFirst(), 1e-9,
                "当前强化后终结技行 1110203 的 Lv10 份额是 720%");
        List<Double> talentRow = talent.getData().getSkills().get(seele.skillLevel(talent) - 1);
        Assertions.assertEquals(0.8, talentRow.get(0), 1e-9, "强化后天赋的伤害提高是 80%");
        Assertions.assertEquals(3.0, talentRow.get(1), 1e-9, "强化后天赋的持续是 3 回合");
    }

    @Test
    public void theSkillSpeedBuffLastsThreeTurns() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Enemy enemy = giant(100_000);
        Battle battle = BattleFixture.started(List.of(seele), List.of(enemy), BattleFixture.alwaysRoll(0.99));
        double before = seele.getAttribute(AttributeType.SPEED).get();

        battle.castImmediate(seele.getSkills().get(SkillType.SKILL), seele, List.of(enemy));
        battle.processRequests();

        StatModifierBuff haste = seele.getBuffManager().activeBuffs().stream()
                .filter(buff -> buff instanceof StatModifierBuff stat
                        && stat.getAttribute() == AttributeType.SPEED && buff.remainingTurns() == 3)
                .map(StatModifierBuff.class::cast)
                .findFirst().orElse(null);
        Assertions.assertNotNull(haste, "强化后战技的加速持续 3 回合（不是旧版的 2 回合）");
        Assertions.assertTrue(seele.getAttribute(AttributeType.SPEED).get() > before,
                "「使希儿的速度提高25%」");
    }

    @Test
    public void theUltimateIsAmplifiedBeforeItsOwnDamage() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Enemy enemy = giant(10_000_000);
        Battle battle = BattleFixture.started(List.of(seele), List.of(enemy), BattleFixture.alwaysRoll(0.99));
        double[] total = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == seele && damage.getDefender() == enemy) {
                total[0] += applied;
            }
        });

        battle.castImmediate(seele.getSkills().get(SkillType.ULTRA), seele, List.of(enemy));
        battle.processRequests();

        Skill ultra = seele.getSkills().get(SkillType.ULTRA);
        double share = ultra.getData().getSkills().get(seele.skillLevel(ultra) - 1).getFirst();
        double attack = seele.getAttribute(AttributeType.ATTACK).get();
        double ultimateDamage = total[0];
        // Calibrate against a 1000-base quantum hit made AFTER the Ultimate: the amplification is still up, so
        // the two instances share every multiplier (enemy defence, level, the +80%). The Ultimate alone would be
        // 1.8x smaller if its CAST_SETUP amplification were not yet in force.
        double raw = battle.applyDamage(enemy, new Damage(seele, enemy, DamageElement.QUANTUM, DamageType.NORMAL, 1000));
        double expected = raw * (share * attack / 1000)
                * (1 + seele.getAttribute(AttributeType.ULTIMATE_DAMAGE_BOOST).get());
        Assertions.assertEquals(expected, ultimateDamage, Math.max(1e-6, expected * 1e-6),
                "终结技先进入增幅（+80%）再结算自己的伤害；若挂到 ULT_CAST 这一发就吃不到");
        Assertions.assertTrue(seele.getBuffManager().hasState(AMPLIFY),
                "终结技结束后增幅状态仍在；CAST_SETUP 是它落下的时机");
    }

    @Test
    public void theTechniqueHitIsGuaranteedCrit() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Enemy enemy = giant(10_000_000);
        Battle battle = new Battle(List.of(seele), List.of(enemy), BattleFixture.alwaysRoll(0.99));
        battle.markTechniqueUsed(seele);
        int[] hits = {0};
        boolean[] crit = {false};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == seele) {
                hits[0]++;
                crit[0] |= damage.isCrit();
            }
        });

        battle.startBattle();

        Assertions.assertTrue(hits[0] > 0, "秘技进入战斗时造成 1 次战技倍率的伤害");
        Assertions.assertTrue(crit[0], "「该伤害必定暴击」——普通骰子 0.99 也应被 crit_rate 1 压成暴击");
        Assertions.assertTrue(seele.getBuffManager().hasState(AMPLIFY),
                "秘技同一句还立即进入增幅状态");
    }

    @Test
    public void theTechniqueRewardsSkillRowDamageAtBothEidolonEnds() {
        double e0 = techniqueDamage(0);
        double e3 = techniqueDamage(3);
        Assertions.assertTrue(e0 > 0, "precondition: the technique hit lands");
        Assertions.assertTrue(e3 > e0, "E3 lifts the Skill row; the technique reads SKILL:0");
    }

    private static double techniqueDamage(int eidolon) {
        Character seele = CharacterFactory.create(SEELE, LEVEL, false, null, null, eidolon);
        Enemy enemy = giant(10_000_000);
        Battle battle = new Battle(List.of(seele), List.of(enemy), BattleFixture.alwaysRoll(0.99));
        battle.markTechniqueUsed(seele);
        double[] total = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == seele) {
                total[0] += applied;
            }
        });
        battle.startBattle();
        return total[0];
    }

    @Test
    public void theAutoCastHappensOncePerTurnAndNeedsNoSkillPointOrEnergy() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Character ally = CharacterFactory.create(1001, LEVEL);
        Enemy enemy = giant(100_000);
        Battle battle = BattleFixture.started(List.of(seele, ally), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));
        enemy.takeDamage(enemy.getMaxHp() * 0.6);
        int[] skillHits = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == seele && damage.getType() == DamageType.NORMAL) {
                skillHits[0]++;
            }
        });
        double energyBefore = seele.getCurrentEnergy();
        int skillPointsBefore = battle.getSkillPoints();

        allyAttack(battle, ally, enemy);
        int afterFirst = skillHits[0];
        Assertions.assertTrue(afterFirst > 0, "「我方目标攻击后…自动对其施放1次战技」");
        Assertions.assertTrue(seele.getBuffManager().hasState(HASTE),
                "自动战技走完整战技路径，连战技的速度 buff 也生效");
        Assertions.assertEquals(energyBefore, seele.getCurrentEnergy(), 1e-9,
                "「此次战技…不恢复能量」");
        Assertions.assertEquals(skillPointsBefore, battle.getSkillPoints(),
                "「此次战技不消耗战技点」");

        allyAttack(battle, ally, enemy);
        Assertions.assertEquals(afterFirst, skillHits[0],
                "「该效果每个回合最多触发1次」——希儿的回合还没重新开始");

        seele.tickTriggerCooldowns();
        allyAttack(battle, ally, enemy);
        Assertions.assertTrue(skillHits[0] > afterFirst,
                "「希儿回合开始时重置可触发次数」");
    }

    @Test
    public void theAutoCastSeesABlastNeighbourBelowHalf() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Character kafka = CharacterFactory.create(1005, LEVEL);
        Enemy left = giant(100_000);
        Enemy main = giant(100_000);
        Enemy right = giant(100_000);
        right.takeDamage(right.getMaxHp() * 0.6);
        Battle battle = BattleFixture.started(List.of(seele, kafka), List.of(left, main, right),
                BattleFixture.alwaysRoll(0.99));
        int[] onRight = {0};
        int[] onMain = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == seele && damage.getType() == DamageType.NORMAL) {
                if (damage.getDefender() == right) {
                    onRight[0]++;
                }
                if (damage.getDefender() == main) {
                    onMain[0]++;
                }
            }
        });

        battle.castImmediate(kafka.getSkills().get(SkillType.SKILL), kafka, List.of(main));
        battle.processRequests();

        Assertions.assertTrue(onRight[0] > 0,
                "卡芙卡的战技是 Blast；命中的相邻位右目标 40% → 希儿自动战技选它，而不是满血主目标");
        Assertions.assertEquals(0, onMain[0],
                "主目标 100% 不满足 50% 门槛；自动战技不应落在它身上");
    }

    @Test
    public void theAutoCastFallsBackToTheLowestHpEnemyWhenItsHitTargetDies() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Character ally = CharacterFactory.create(1001, LEVEL);
        Enemy victim = giant(100_000);
        Enemy other = giant(100_000);
        victim.takeDamage(victim.getMaxHp() - 1);
        other.takeDamage(other.getMaxHp() * 0.6);
        Battle battle = BattleFixture.started(List.of(seele, ally), List.of(victim, other),
                BattleFixture.alwaysRoll(0.99));
        int[] onOther = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == seele && damage.getDefender() == other) {
                onOther[0]++;
            }
        });

        allyAttack(battle, ally, victim);
        battle.processRequests();

        Assertions.assertTrue(victim.isDeath(), "precondition: the attacked target died");
        Assertions.assertTrue(onOther[0] > 0,
                "「若不存在可攻击的目标，则攻击生命值最低的敌方单体目标」——回落到另一个存活敌人");
    }

    @Test
    public void aKillGrantsAnExtraTurnAndAmplification() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Enemy victim = giant(100_000);
        Enemy survivor = giant(100_000);
        victim.takeDamage(victim.getMaxHp() - 1);
        Battle battle = BattleFixture.started(List.of(seele), List.of(victim, survivor),
                BattleFixture.alwaysRoll(0.99));

        battle.castImmediate(seele.getSkills().get(SkillType.COMMON), seele, List.of(victim));
        battle.processRequests();

        Assertions.assertTrue(seele.getBuffManager().hasState(AMPLIFY),
                "「立即获得1个额外回合并进入增幅状态」——同样来自普攻击杀");
        Assertions.assertSame(seele, battle.getExtraTurnActor(), "「立即获得1个额外回合」");
        Assertions.assertEquals(1.0, seele.getResources().value(PENDING), 1e-9,
                "待结算的【再现】额外回合数 +1");
        Assertions.assertEquals(1.3, seele.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "80% 增幅与夜行第一层 50% 必须在同一属性上共存（0.8 + 0.5 = 1.3）");
    }

    @Test
    public void aKillInsideTheResurgenceExtraTurnDoesNotTriggerItAgain() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Enemy enemy = giant(100_000);
        Battle battle = BattleFixture.started(List.of(seele), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));

        fireKill(battle, seele, enemy);
        Assertions.assertEquals(1.0, seele.getResources().value(PENDING), 1e-9,
                "precondition: first kill queues one Resurgence turn");
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.EXTRA_TURN_STARTED, seele, seele, 0, 0));
        battle.processRequests();
        Assertions.assertTrue(seele.getBuffManager().hasState(RESURGENCE_TURN), "the extra turn is marked");
        Assertions.assertEquals(0.0, seele.getResources().value(PENDING), 1e-9,
                "the pending count was consumed by the extra turn");

        fireKill(battle, seele, enemy);
        Assertions.assertEquals(0.0, seele.getResources().value(PENDING), 1e-9,
                "「若希儿在因天赋【再现】获得的额外回合中消灭敌方目标，此天赋不会生效」");
        Assertions.assertEquals(2, seele.getBuffManager().stacksOf(NIGHTSHADE),
                "夜行不是【再现】：它在同一回合仍然叠层");

        battle.fire(TriggerPayload.Simple.of(TriggerEvent.EXTRA_TURN_ENDED, seele, seele, 0, 0));
        battle.processRequests();
        Assertions.assertFalse(seele.getBuffManager().hasState(RESURGENCE_TURN), "the extra-turn mark is gone");
        fireKill(battle, seele, enemy);
        Assertions.assertEquals(1.0, seele.getResources().value(PENDING), 1e-9,
                "a normal turn's kill re-arms Resurgence");
    }

    private static void fireKill(Battle battle, Character seele, Enemy enemy) {
        battle.fire(TriggerPayload.Cast.of(TriggerEvent.KILL, seele, enemy, 0, 0,
                SkillCategory.NORMAL, 1, 0, List.of()));
        battle.processRequests();
    }

    @Test
    public void theNightshadeTraceStacksOnKills() {
        Character seele = CharacterFactory.create(SEELE, LEVEL);
        Enemy enemy = giant(100_000);
        Battle battle = BattleFixture.started(List.of(seele), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));

        for (int i = 0; i < 4; i++) {
            fireKill(battle, seele, enemy);
        }

        Assertions.assertEquals(3, seele.getBuffManager().stacksOf(NIGHTSHADE),
                "夜行「最多叠加3层」");
        Assertions.assertEquals(2.3, seele.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get(), 1e-9,
                "80% + 3×50% = 2.3；重复的 80% 不叠层，夜行也没被它顶掉");
    }

    @Test
    public void theLacerateTraceIsQuantumOnlyAndFollowsAmplification() {
        // Without amplification: after the first turn boundary both the state and its lifecycle gate have
        // been swept, and the trace must not leave its 25% penetration behind.
        Character plain = CharacterFactory.create(SEELE, LEVEL);
        Enemy plainEnemy = passiveTarget();
        Battle plainBattle = BattleFixture.started(List.of(plain), List.of(plainEnemy),
                BattleFixture.alwaysRoll(0.99));
        TestTurns.take(plainBattle, plain);
        Assertions.assertFalse(plain.getBuffManager().hasState(AMPLIFY), "precondition: no technique");
        Assertions.assertEquals(0.0, quantumPenetration(plain), 1e-9,
                "没有增幅时，割裂的量子穿透不应在回合边界后留下");

        // With amplification the state and the modifier are both present, and the trace is quantum-only.
        Character amplified = CharacterFactory.create(SEELE, LEVEL);
        Enemy amplifiedEnemy = passiveTarget();
        Battle amplifiedBattle = new Battle(List.of(amplified), List.of(amplifiedEnemy),
                BattleFixture.alwaysRoll(0.99));
        amplifiedBattle.markTechniqueUsed(amplified);
        amplifiedBattle.startBattle();
        Assertions.assertTrue(amplified.getBuffManager().hasState(AMPLIFY), "precondition: technique starts amplified");
        Assertions.assertEquals(0.25, quantumPenetration(amplified), 1e-9,
                "「增幅状态下希儿的量子属性抗性穿透提高20%」（当前强化行是 25%）");
        Assertions.assertEquals(0.0, amplified.getAttribute(AttributeType.DAMAGE_PENETRATION).get(), 1e-9,
                "割裂是量子专用穿透，不是全属性穿透");
        TestTurns.take(amplifiedBattle, amplified);
        Assertions.assertTrue(amplified.getBuffManager().hasState(AMPLIFY), "precondition: the 3-turn state survives one turn");
        Assertions.assertEquals(0.25, quantumPenetration(amplified), 1e-9, "the trace follows the live state");
        for (int i = 0; i < 4 && amplified.getBuffManager().hasState(AMPLIFY); i++) {
            TestTurns.take(amplifiedBattle, amplified);
        }
        Assertions.assertFalse(amplified.getBuffManager().hasState(AMPLIFY), "the amplification finally expired");
        // One more boundary: the while_state gate drops modifiers on the boundary after the state leaves.
        TestTurns.take(amplifiedBattle, amplified);
        Assertions.assertEquals(0.0, quantumPenetration(amplified), 1e-9,
                "增幅结束后，割裂的穿透被 while_state 门槛摘掉");
    }

    private static double quantumPenetration(Character character) {
        return character.getAttribute(AttributeType.DAMAGE_PENETRATION_QUANTUM).get();
    }

    @Test
    public void theAmplificationBoostFollowsTheTalentLevel() {
        Assertions.assertEquals(0.0, boostWithTechnique(false, 0), 1e-9,
                "没有增幅状态时，80% 修饰不在");
        Assertions.assertEquals(0.8, boostWithTechnique(true, 0), 1e-9,
                "Talent Lv10: 80%");
        Assertions.assertEquals(0.88, boostWithTechnique(true, 3), 1e-9,
                "E3's 天赋等级+2: Lv12 = 88%");
    }

    private static double boostWithTechnique(boolean technique, int eidolon) {
        Character seele = CharacterFactory.create(SEELE, LEVEL, false, null, null, eidolon);
        Enemy enemy = giant(10_000_000);
        Battle battle = new Battle(List.of(seele), List.of(enemy), BattleFixture.alwaysRoll(0.99));
        if (technique) {
            battle.markTechniqueUsed(seele);
        }
        battle.startBattle();
        return seele.getAttribute(AttributeType.ALL_DAMAGE_TYPE_BOOST).get();
    }

    @Test
    public void theFirstEidolonAddsDefenceIgnoreOnlyOnAWoundedTarget() {
        double e0 = damageWithEidolon(0, 0.7);
        double e1 = damageWithEidolon(1, 0.7);
        Assertions.assertTrue(e1 > e0,
                "强化后星魂 1 在 80% 以下目标上额外无视 20% 防御");
        Assertions.assertEquals(damageWithEidolon(0, 0.9), damageWithEidolon(1, 0.9), 1e-9,
                "目标在 90% 时条件不成立，星魂 1 不应生效");
    }

    private static double damageWithEidolon(int eidolon, double hpShare) {
        Character seele = CharacterFactory.create(SEELE, LEVEL, false, null, null, eidolon);
        Enemy enemy = StubEnemy.named("seele-defence").withHealth(100_000).withDefence(1000)
                .withToughness(0).build();
        Battle battle = BattleFixture.started(List.of(seele), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));
        enemy.takeDamage(enemy.getMaxHp() * (1 - hpShare));
        double before = enemy.getCurrentHp();
        battle.applyDamage(enemy, new Damage(seele, enemy, DamageElement.QUANTUM, DamageType.NORMAL, 1000));
        battle.processRequests();
        return before - enemy.getCurrentHp();
    }

    @Test
    public void theMarkRiderIsTrueDamageAndFiresOncePerAttack() {
        Character seele = CharacterFactory.create(SEELE, LEVEL, false, null, null, 6);
        Enemy enemy = giant(10_000_000);
        Battle battle = BattleFixture.started(List.of(seele), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));

        battle.castImmediate(seele.getSkills().get(SkillType.ULTRA), seele, List.of(enemy));
        battle.processRequests();
        Assertions.assertTrue(enemy.getBuffManager().hasState(MARK), "终结技后目标带【乱蝶】");
        StateBuff mark = enemy.getBuffManager().allBuffsOf(StateBuff.class).stream()
                .filter(buff -> MARK.equals(buff.getState())).findFirst().orElseThrow();
        Assertions.assertEquals(3, mark.remainingTurns(), "强化后【乱蝶】持续 3 回合");

        int[] trueInstances = {0};
        double[] trueDamage = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == seele && damage.getType() == DamageType.TRUE) {
                trueInstances[0]++;
                trueDamage[0] += applied;
            }
        });
        battle.castImmediate(seele.getSkills().get(SkillType.SKILL), seele, List.of(enemy));
        battle.processRequests();

        Skill ultra = seele.getSkills().get(SkillType.ULTRA);
        double share = ultra.getData().getSkills().get(seele.skillLevel(ultra) - 1).getFirst();
        double expected = seele.getAttribute(AttributeType.ATTACK).get() * share * 0.3;
        Assertions.assertEquals(1, trueInstances[0],
                "一次四段战技只会追加一次真实伤害（once_per_attack）");
        Assertions.assertEquals(expected, trueDamage[0], Math.max(1e-6, expected * 1e-6),
                "「等同于希儿本次终结技伤害30%的真实伤害」——本文件用当前终结技行的 30%（见 _gaps）");
    }

    @Test
    public void theMarkLastsThreeTurns() {
        Character seele = CharacterFactory.create(SEELE, LEVEL, false, null, null, 6);
        Enemy enemy = giant(10_000_000);
        Battle battle = BattleFixture.started(List.of(seele), List.of(enemy),
                BattleFixture.alwaysRoll(0.99));

        battle.castImmediate(seele.getSkills().get(SkillType.ULTRA), seele, List.of(enemy));
        battle.processRequests();

        Assertions.assertTrue(enemy.getBuffManager().hasState(MARK), "the Ultimate marks its target");
        StateBuff mark = enemy.getBuffManager().allBuffsOf(StateBuff.class).stream()
                .filter(buff -> MARK.equals(buff.getState())).findFirst().orElseThrow();
        Assertions.assertEquals(3, mark.remainingTurns(), "强化后【乱蝶】持续 3 回合");
    }

    @Test
    public void aMarkedEnemyKilledByAnyoneTriggersTheTalent() {
        Character seele = CharacterFactory.create(SEELE, LEVEL, false, null, null, 6);
        Character ally = CharacterFactory.create(1001, LEVEL);
        Enemy victim = giant(100_000);
        Enemy survivor = giant(100_000);
        victim.takeDamage(victim.getMaxHp() - 1);
        victim.getBuffManager().addBuff(new StateBuff(MARK, 3));
        Battle battle = BattleFixture.started(List.of(seele, ally), List.of(victim, survivor),
                BattleFixture.alwaysRoll(0.99));

        allyAttack(battle, ally, victim);
        battle.processRequests();

        Assertions.assertTrue(victim.isDeath(), "precondition: an ally killed the marked enemy");
        Assertions.assertTrue(seele.getBuffManager().hasState(AMPLIFY),
                "强化后星魂 6：任意单位消灭带【乱蝶】的敌人也触发希儿的天赋");
        Assertions.assertEquals(1.0, seele.getResources().value(PENDING), 1e-9,
                "the talent's extra turn is queued through its E6 path");
        Assertions.assertSame(seele, battle.getExtraTurnActor(), "希儿获得额外回合");
    }

    // ------------------------------------------------------------------

    private static Enemy giant(double health) {
        return StubEnemy.named("seele-dummy").withHealth(health).withDefence(0).withToughness(0).build();
    }

    private static Enemy passiveTarget() {
        return StubEnemy.named("seele-passive").withHealth(10_000_000).withDefence(0)
                .withToughness(0).withAttack(0).build();
    }

    private static void allyAttack(Battle battle, Character ally, Enemy target) {
        ally.getSkills().get(SkillType.COMMON).execute(battle, ally, List.of(target));
        battle.processRequests();
    }
}
