package com.laosun.aluminium.test.content.characters.aglaea;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.battle.AutoPolicy;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1402 阿格莱雅's two memosprite passives that the engine CAN answer for, because it emits the events:
 * 「衣匠被召唤时，使自身行动提前 100%」 (忆灵技能 3) and 「衣匠消失时，使阿格莱雅恢复 20 点能量」 (忆灵技能 4).
 *
 * <p>They live in HER file because a trigger table belongs to a character; the executor is the Garmentmaker (衣匠), which
 * is the same split {@code memosprite_ode_of_romance_*} already uses on this file.
 */
public class AglaeaMemospritesTest {
    private static final int AGLAEA = 1402;
    private static final int LEVEL = 80;

    /**
     * The memosprite's <b>ATTACK</b> is hers: tbgd's servant config says {@code "SyncPropertyExceptList"} carries only the
     * Speed entries, so every other property - attack included - is synced from the summoner. Measured 2026-11-04, and it
     * is what 「衣匠造成相当于其自身 200% 攻击力的伤害」 needs in order to read a number at all.
     */
    @Test
    public void theMemoSpriteFightsWithHerAttack() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();

        double hers = aglaea.getAttribute(com.laosun.aluminium.enums.AttributeType.ATTACK).get();
        Assertions.assertEquals(hers, garmentmaker.getAttribute(com.laosun.aluminium.enums.AttributeType.ATTACK).get(), 1e-9,
                "the servant syncs every property except speed, so its ATTACK is the summoner's");
        Assertions.assertEquals(hers,
                garmentmaker.damageBase(com.laosun.aluminium.enums.AttributeType.ATTACK), 1e-9,
                "and `damageBase` reads the same number the damage path would use");
    }

    /**
     * 「行动提前 100%」 is observable as a position: right after it is summoned, the Garmentmaker (衣匠) is what the
     * action order would play next. Without the advance a 35%-of-her-SPD memosprite would be behind her.
     */
    @Test
    public void theSpeedingSummerPutsItAtTheFront() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));

        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();

        Assertions.assertSame(garmentmaker, battle.queue().peekNext(),
                "「衣匠被召唤时，使自身行动提前 100%」 — it is next in the action order");
        Assertions.assertNotSame(aglaea, battle.queue().peekNext(), "and it is the memosprite, not her");
    }

    /**
     * 忆灵技能 1「刺纹之陷」: 「对敌方单体造成等同于「衣匠」110% 攻击力的雷属性伤害，对其相邻目标造成 66% 攻击力的雷属性伤害」.
     *
     * <p>The two shares are the whole clause - one multiplier would over-hit every neighbour - so the test compares the
     * aimed enemy's loss against a neighbour's on identical monsters, where the ratio is exactly 110/66 whatever the
     * defence and crit zones do to both sides. The spec states the Lv10 row (1.54 / 0.924), which is the same ratio.
     */
    @Test
    public void theMemospriteBlastHitsTheNeighboursForLess() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy left = BattleFixture.monster();
        Enemy aimed = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(left, aimed, right), BattleFixture.alwaysRoll(0.0));
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();

        double leftBefore = left.getCurrentHp();
        double aimedBefore = aimed.getCurrentHp();
        double rightBefore = right.getCurrentHp();
        var attack = garmentmaker.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON);
        Assertions.assertNotNull(attack, "the spec states an attack (忆灵技能 1)");
        attack.execute(battle, garmentmaker, List.of(aimed));
        battle.processRequests();

        double aimedLost = aimedBefore - aimed.getCurrentHp();
        double leftLost = leftBefore - left.getCurrentHp();
        double rightLost = rightBefore - right.getCurrentHp();
        Assertions.assertTrue(aimedLost > 0, "the aimed enemy was hit: " + aimedLost);
        Assertions.assertEquals(1.1 / 0.66, aimedLost / leftLost, 1e-6,
                "「单体 110%、相邻 66%」 — the aimed enemy takes exactly the stated ratio more: "
                        + aimedLost + " vs " + leftLost);
        Assertions.assertEquals(leftLost, rightLost, 1e-9, "both neighbours took the same share");
    }

    /**
     * 「衣匠消失时，使阿格莱雅恢复 20 点能量」: the energy is paid by the <b>SUMMON_LEFT</b> event, i.e. when the
     * memosprite is gone - which is why the rule cannot look the memosprite up at that moment.
     */
    @Test
    public void theBloomPaysTwentyWhenItLeaves() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        // A teammate delivers the killing blow: a kill credits KILL energy to the ATTACKER, so letting HER do it would
        // mix 5 unexplained points into the reading. Measured 2026-11-04: hers read 25, a teammate's leaves exactly 20.
        Character ally = CharacterFactory.create(1001, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea, ally), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();
        double before = aglaea.getCurrentEnergy();

        battle.applyDamage(garmentmaker,
                new Damage(ally, garmentmaker, DamageElement.THUNDER, DamageType.NORMAL, 1_000_000));
        battle.processRequests();

        Assertions.assertTrue(garmentmaker.isDeath(), "precondition: the memosprite is gone");
        Assertions.assertEquals(20.0, aglaea.getCurrentEnergy() - before, 1e-9,
                "「衣匠消失时，使阿格莱雅恢复 20 点能量」");
    }

    /**
     * 忆灵技能 2's stacking half:「攻击处于【间隙织线】状态的敌人后，使自身的速度提高 55 点，最多叠加 6 层」.
     *
     * <p>The clause is one modifier on the MEMOSPRITE reading its own skill row's Lv10 cell (63.8; the prose quotes the
     * Lv6 55). Two controls: a hit on an enemy that is not threaded adds nothing (the condition is the whole trigger),
     * and a seventh attack at the cap adds nothing.
     */
    @Test
    public void theMemospriteStacksSpeedOnlyOnAThreadedHit() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();
        double base = garmentmaker.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get();

        fireSummonAttack(battle, garmentmaker, enemy);
        Assertions.assertEquals(base, garmentmaker.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get(), 1e-9,
                "「攻击处于【char:1402/gap_thread】状态的敌人后」 — an unthreaded target adds no stack");

        for (int hit = 0; hit < 6; hit++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1402/gap_thread", 5));
            fireSummonAttack(battle, garmentmaker, enemy);
        }
        double capped = garmentmaker.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get();
        Assertions.assertEquals(base + 6 * 55, capped, 1e-6,
                "six stacked layers of the Lv6 cell (55): " + base + " -> " + capped);

        fireSummonAttack(battle, garmentmaker, enemy);
        Assertions.assertEquals(capped, garmentmaker.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get(), 1e-9,
                "「该效果最多叠加 6 层」");
    }

    private static void fireSummonAttack(Battle battle, Summon summon, Enemy victim) {
        summon.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON)
                .execute(battle, summon, List.of(victim));
        battle.processRequests();
    }

    /**
     * 忆灵技能 2「行动时自动施放【刺纹之陷】，优先攻击处于【间隙织线】状态下的敌人」: the auto-policy's target choice
     * reads the stored {@code target_preference} and picks the threaded enemy even when it is not the weighted roll's
     * first candidate.
     */
    @Test
    public void theMemospritePrefersTheThreadedEnemy() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy left = BattleFixture.monster();
        Enemy aimed = BattleFixture.monster();
        Enemy right = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(left, aimed, right), BattleFixture.seeded());
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();
        aimed.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1402/gap_thread", 5));

        var decision = new AutoPolicy().choose(battle, garmentmaker);
        Assertions.assertNotNull(decision, "the memosprite has an action");
        Assertions.assertSame(aimed, decision.targets().getFirst(),
                "「优先攻击处于【间隙织线】状态下的敌人」 — the preferred target is the main target");
        Assertions.assertSame(garmentmaker.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON),
                decision.skill(), "the automatic cast is 【刺纹之陷】 (its COMMON attack)");
    }

    /**
     * 「倒计时存在期间再次施放终结技将重置倒计时」: the old countdown is removed before the new one is placed, so the
     * action order holds ONE countdown and its full action value is restored.
     */
    @Test
    public void theUltimateReplacesTheCountdown() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.castImmediate(aglaea.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                aglaea, List.of(enemy));
        battle.processRequests();
        Assertions.assertEquals(1, battle.countdownsOf(aglaea).size());
        var first = battle.countdownsOf(aglaea).getFirst();
        double fullTime = battle.queue().nextActionTimeOf(first);
        battle.queue().advanceActionByPercent(first, 0.5);
        Assertions.assertTrue(battle.queue().nextActionTimeOf(first) < fullTime,
                "precondition: the first countdown was pulled closer");

        battle.castImmediate(aglaea.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                aglaea, List.of(enemy));
        battle.processRequests();

        Assertions.assertEquals(1, battle.countdownsOf(aglaea).size(),
                "「重置倒计时」 — still exactly one countdown, not a second one");
        var second = battle.countdownsOf(aglaea).getFirst();
        Assertions.assertNotSame(first, second, "a fresh countdown replaces the old one");
        Assertions.assertEquals(fullTime, battle.queue().nextActionTimeOf(second), 1e-6,
                "its action value is back at the full cycle");
    }

    /** 星魂 3 also raises the memosprite's talent row, so the speed stack reads 57.2 (Lv7) instead of 55 (Lv6). */
    @Test
    public void theMemospriteSpeedStackFollowsTheThirdEidolon() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL, false, null, null, 3);
        Enemy enemy = BattleFixture.monster();
        enemy.setAttribute(com.laosun.aluminium.enums.AttributeType.HEALTH,
                new com.laosun.aluminium.model.DoubleValue(100_000));
        enemy.heal(100_000);
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();
        double before = garmentmaker.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get();
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1402/gap_thread", 5));

        fireSummonAttack(battle, garmentmaker, enemy);

        Assertions.assertEquals(57.2,
                garmentmaker.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get() - before, 1e-6,
                "忆灵技能 3 (slot 3) is Lv7 at E3, whose first cell is 57.2");
    }

    /** 星魂 4's cap raise replaces the base rule, so one memosprite hit still adds exactly one layer (up to 7). */
    @Test
    public void theEidolonFourCapIsOneLayerPerMemospriteAttack() {
        Assertions.assertEquals(6, memospriteStacksAfter(3, 7), "E3 caps the memosprite's own speed stacks at 6");
        Assertions.assertEquals(1, memospriteStacksAfter(4, 1), "E4 does not double-add on the first attack");
        Assertions.assertEquals(7, memospriteStacksAfter(4, 8), "E4 raises the single-layer cap to 7");
    }

    /**
     * The Garmentmaker's half of 【孤锋千吻】 is a 连携攻击 and therefore also stacks its own 【匠躯】. At E4 Aglaea's
     * own half also grants a layer, so one joint attack yields two.
     */
    @Test
    public void theMemospriteJointAttackStacksSpeed() {
        Assertions.assertEquals(1, stacksAfterJointAttack(0),
                "E0: only the Garmentmaker's joint half stacks (Aglaea's half grants nothing before E4)");
        Assertions.assertEquals(2, stacksAfterJointAttack(4),
                "E4: Aglaea's half AND the Garmentmaker's joint half each grant one");
    }

    private static int memospriteStacksAfter(int eidolon, int attacks) {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.monster();
        enemy.setAttribute(com.laosun.aluminium.enums.AttributeType.HEALTH,
                new com.laosun.aluminium.model.DoubleValue(100_000));
        enemy.heal(100_000);
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();
        for (int i = 0; i < attacks; i++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1402/gap_thread", 5));
            fireSummonAttack(battle, garmentmaker, enemy);
        }
        return garmentmaker.getBuffManager().stacksOf("char:1402/artisan_body");
    }

    private static int stacksAfterJointAttack(int eidolon) {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.monster();
        enemy.setAttribute(com.laosun.aluminium.enums.AttributeType.HEALTH,
                new com.laosun.aluminium.model.DoubleValue(100_000));
        enemy.heal(100_000);
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.castImmediate(aglaea.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                aglaea, List.of(enemy));
        battle.processRequests();
        Summon garmentmaker = battle.summonOf(aglaea);
        Assertions.assertNotNull(garmentmaker, "precondition: the Ultimate summoned it");
        battle.castImmediate(aglaea.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON),
                aglaea, List.of(enemy));
        battle.processRequests();
        return garmentmaker.getBuffManager().stacksOf("char:1402/artisan_body");
    }

    /**
     * 【至高之姿】:「获得衣匠忆灵天赋的速度提高层数，每层使自身速度提高 15%」 - and the layers keep arriving while the stance
     * holds, so the share must be read **live**: the same buff, no re-cast, and her SPD moves when the memosprite stacks.
     */
    @Test
    public void theStanceSpeedFollowsTheLayersLive() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        double base = aglaea.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get();

        battle.castImmediate(aglaea.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA),
                aglaea, List.of(enemy));
        battle.processRequests();
        Summon garmentmaker = battle.summonOf(aglaea);
        Assertions.assertNotNull(garmentmaker, "precondition: the stance brought the memosprite out");
        Assertions.assertEquals(base, aglaea.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get(), 1e-9,
                "no 【char:1402/artisan_body】 layers yet, so no speed");

        for (int layer = 1; layer <= 3; layer++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1402/gap_thread", 5));
            fireSummonAttack(battle, garmentmaker, enemy);
            Assertions.assertEquals(base * (1 + 0.15 * layer),
                    aglaea.getAttribute(com.laosun.aluminium.enums.AttributeType.SPEED).get(), 1e-6,
                    "layer " + layer + " raises her speed without re-casting the Ultimate");
        }
    }

    /**
     * 星魂 4:「忆灵天赋的速度提高效果层数上限提高 1 层」+「阿格莱雅施放攻击后也能使衣匠获得该效果」.
     *
     * <p>Both halves in one case because they are one sentence: her OWN attack grants the layer (the memosprite's attacks
     * already do), and the cap is seven rather than six. The E3 control states the other side of the first half.
     */
    @Test
    public void theEidolonFourCapAndHerOwnAttacks() {
        Assertions.assertEquals(7, layersAfterHerAttack(4), "E4: her own attack on a threaded enemy stacks it, up to 7");
        Assertions.assertEquals(0, layersAfterHerAttack(3), "E3: her attack grants nothing (the sentence is the Eidolon's)");
    }

    /** How many 【匠躯】 layers the memosprite reaches from her own attacks alone, at the given Eidolon rank. */
    private static int layersAfterHerAttack(int eidolon) {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.monster();
        enemy.setAttribute(com.laosun.aluminium.enums.AttributeType.HEALTH,
                new com.laosun.aluminium.model.DoubleValue(100_000));
        enemy.heal(100_000);
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();
        for (int hit = 0; hit < 9; hit++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1402/gap_thread", 5));
            battle.castImmediate(aglaea.getSkills().get(com.laosun.aluminium.enums.SkillType.COMMON),
                    aglaea, List.of(enemy));
            battle.processRequests();
        }
        return garmentmaker.getBuffManager().stacksOf("char:1402/artisan_body");
    }

    /**
     * 行迹 织运之竭:「衣匠消失时，忆灵天赋的速度提高层数最多保留 1 层，衣匠再次被召唤时获得对应层数的速度提高效果」.
     *
     * <p>The layer count is two when it leaves, so 「最多保留 1 层」 is visible as the drop from two to one on the replacement:
     * a rule that copied the whole counter would come back with two and pass any test that only checked "more than zero".
     */
    @Test
    public void theKeptLayerComesBackOnTheNextSummon() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        Summon first = battle.summonMemosprite(aglaea);
        battle.processRequests();
        for (int layer = 0; layer < 2; layer++) {
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1402/gap_thread", 5));
            fireSummonAttack(battle, first, enemy);
        }
        Assertions.assertEquals(2, first.getBuffManager().stacksOf("char:1402/artisan_body"), "precondition: two layers before it leaves");

        // It leaves: the trace files "one layer kept" on her.
        battle.applyDamage(first, new Damage(enemy, first, DamageElement.THUNDER, DamageType.NORMAL, 1_000_000));
        battle.processRequests();
        Assertions.assertTrue(first.isDeath(), "precondition: the memosprite is gone");
        Assertions.assertEquals(1, aglaea.getBuffManager().stacksOf("internal:1402/weave_depletion_kept"),
                "「最多保留 1 层」 — two layers leave, one is kept");

        Summon second = battle.summonMemosprite(aglaea);
        battle.processRequests();
        Assertions.assertEquals(1, second.getBuffManager().stacksOf("char:1402/artisan_body"),
                "「衣匠再次被召唤时获得对应层数」 — the replacement starts with the kept layer, not with two");
    }

    /**
     * 「行动序列上出现倒计时，倒计时固定拥有 100 速度…回合开始时使衣匠自毁」.
     *
     * <p>The countdown is a real unit on the order, so the assertion is about the timeline: let the battle run, and the
     * first thing the countdown's turn does is dismiss the memosprite — which also ends the stance, because that state is
     * anchored to it.
     */
    @Test
    public void theCountdownDestroysTheGarmentmaker() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.castImmediate(aglaea.getSkills().get(com.laosun.aluminium.enums.SkillType.ULTRA), aglaea, List.of(enemy));
        battle.processRequests();
        Summon garmentmaker = battle.summonOf(aglaea);
        Assertions.assertNotNull(garmentmaker, "precondition: the Ultimate brought it out");
        Assertions.assertTrue(aglaea.getBuffManager().hasState("char:1402/supreme_posture"), "precondition: the stance is on");
        Assertions.assertEquals(1, battle.countdownsOf(aglaea).size(),
                "「行动序列上出现倒计时」 — placed by her");
        var countdown = battle.countdownsOf(aglaea).getFirst();

        // Its turn: the engine announces COUNTDOWN_TURN for it, and the rule answers by dismissing the memosprite. Fired
        // directly rather than by stepping the queue, because this test is about the ANSWER - whether the countdown
        // reaches its turn at all is the action order's job (BladeZoneDelayTest reads that side).
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                com.laosun.aluminium.enums.TriggerEvent.COUNTDOWN_TURN, countdown, null, 0, 0));
        battle.processRequests();
        Assertions.assertTrue(garmentmaker.isDeath(), "「回合开始时使衣匠自毁」 — the countdown's turn dismissed it");
        Assertions.assertFalse(aglaea.getBuffManager().hasState("char:1402/supreme_posture"),
                "「衣匠消失时阿格莱雅解除【char:1402/supreme_posture】状态」 — the state went with it");    }
    @Test
    public void theGarmentmakerShrugsOffControl() {
        Character aglaea = CharacterFactory.create(AGLAEA, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(aglaea), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        Summon garmentmaker = battle.summonMemosprite(aglaea);
        battle.processRequests();

        double resist = garmentmaker.getBuffManager().activeBuffs().stream()
                .filter(buff -> buff instanceof com.laosun.aluminium.buff.ClassResistBuff)
                .mapToDouble(buff -> ((com.laosun.aluminium.buff.ClassResistBuff) buff).getPercent())
                .max().orElse(0);
        Assertions.assertEquals(1.0, resist, 1e-9,
                "「衣匠免疫控制类负面状态」 — percent 1.0 is immunity in this engine");
    }
}
