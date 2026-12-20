package com.laosun.aluminium.test.content.characters.cipher;

import com.laosun.aluminium.buff.StatModifierBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 1406 Cipher, from her own file: the Patron reaction (with its per-turn limiter), the Skill's own attack share, and the
 * trace that scopes CRIT DMG to follow-up instances.
 *
 * <p>These were two small files in the same package; one class keeps the character together without changing any assertion.
 */
public class CipherTest {
    private static final int CIPHER = 1406;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    /**
     * Note: The reaction needs the Patron mark, and its 150% is compared with a hand-built 300% reference in the same pipeline.
     */
    @Test
    public void theReactionNeedsThePatronAndDealsItsShare() {
        double unmarked = reactionLoss(true, false);
        double marked = reactionLoss(true, true);
        double reference = reactionLoss(false, true);

        Assertions.assertEquals(0.0, unmarked, 1e-9,
                "「after 【char:1406/regular_customer】 (Patron) is attacked by another of our targets」 -- without the mark, nothing");
        Assertions.assertTrue(marked > 0, "with the mark, the follow-up lands");
        Assertions.assertEquals(0.5, marked / reference, 0.05,
                "150% against a hand-built 300% reference: " + marked + " vs " + reference);
    }

    /**
     * Note: "increases Cipher's ATK by 30%" -- a share of her own BASE attack.
     */
    @Test
    public void theSkillRaisesHerOwnAttack() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cipher, ally), List.of(enemy), fixed());
        double before = cipher.getAttribute(AttributeType.ATTACK).get();
        double base = cipher.getAttribute(AttributeType.ATTACK).baseValue();

        battle.castImmediate(cipher.getSkills().get(com.laosun.aluminium.enums.SkillType.SKILL), cipher, List.of(enemy));

        Assertions.assertEquals(base * 0.3, cipher.getAttribute(AttributeType.ATTACK).get() - before, base * 0.3 * 0.02,
                "「increases Cipher's ATK by 30%」 of the BASE: base " + base);
    }

    /**
     * 1406's trace "偷天换日"(1406103): "raise the CRIT DMG dealt by the talent's follow-up attacks by 100%".
     *
     * <p>A guaranteed crit (CRIT_CHANCE >= 1) rather than fixedCrit, which would bypass the crit zone and hide the modifier entirely.
     */
    @Test
    public void theRuleScopesCritDamageToFollowUpInstances() {
        Character unit = CharacterFactory.create(CIPHER, LEVEL);
        Enemy enemy = BattleFixture.monster();
        int seen = 0;
        for (var rule : unit.getTriggerTable().matching(TriggerEvent.DEALING_DAMAGE,
                new TriggerTable.TriggerContext(unit, unit, enemy, 0, 0))) {
            for (var effect : rule.effects()) {
                if ("MODIFY_ATTR".equals(effect.getOp()) && "CRIT_ATTACK".equals(effect.getAttribute())) {
                    seen++;
                    System.out.println("[1406] id=" + rule.id() + " scope=" + effect.getDamageType()
                            + " percent=" + effect.getPercent() + " instance=" + effect.getInstance());
                    Assertions.assertEquals("ADDITIONAL", effect.getDamageType(), "scoped to follow-up damage");
                    Assertions.assertEquals(1.0, effect.getPercent(), 1e-9, "the data row states 100%");
                    Assertions.assertTrue(Boolean.TRUE.equals(effect.getInstance()), "it belongs to the instance");
                }
            }
        }
        Assertions.assertEquals(1, seen, "exactly one such modifier");
    }

    @Test
    public void followUpCritDamageDoublesTheCritBonus() {
        Character unit = CharacterFactory.create(CIPHER, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(unit), List.of(enemy), BattleFixture.seeded());
        unit.getAttribute(AttributeType.CRIT_CHANCE)
                .addModifier(DoubleValue.Modifier.pure(2.0, DoubleValue.Modifier.ModifierSource.BUFF, 140601));
        Assertions.assertTrue(unit.getAttribute(AttributeType.CRIT_CHANCE).get() >= 1.0,
                "precondition: every hit crits");
        double normal = battle.applyDamage(enemy, new Damage(unit, enemy, DamageElement.QUANTUM, DamageType.NORMAL, 1000));
        double additional = battle.applyAdditionalDamage(unit, enemy, DamageElement.QUANTUM, 1000, null, null);
        System.out.println("[1406] normal=" + normal + " additional=" + additional + " ratio=" + (additional / normal));
        // MEASURED first, then pinned: with a guaranteed crit the factor is (1.5 + 1.0) / 1.5, i.e. the modifier
        // really is 100 PERCENTAGE POINTS of crit damage.
        Assertions.assertEquals(1.6666666667, additional / normal, 1e-6,
                "the follow-up instance crits for exactly 100 points more");
    }

    /**
     * Fires a teammate's attack at the enemy; optionally marks it first, optionally uses a hand-built 300% reference rule.
     */
    private static double reactionLoss(boolean shipped, boolean mark) {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        if (!shipped) {
            EffectSpec effect = new EffectSpec();
            TriggerSpecs.set(effect, "op", "DAMAGE");
            TriggerSpecs.set(effect, "scale", "self_attr:ATTACK");
            TriggerSpecs.set(effect, "percent", 3.0);
            TriggerSpecs.set(effect, "element", "Quantum");
            TriggerSpecs.set(effect, "target", "target");
            EffectSpec markEffect = new EffectSpec();
            TriggerSpecs.set(markEffect, "op", "APPLY_BUFF");
            TriggerSpecs.set(markEffect, "buff", "char:1406/regular_customer");
            TriggerSpecs.set(markEffect, "permanent", true);
            TriggerSpecs.set(markEffect, "target", "target");
            // Note: The reference must carry her presence aura too. Round 1040 shipped "while Cipher is on the field, the damage taken by all enemies is increased by
            // 40%", and this path REPLACES her whole trigger table -- so without this line the aura lands on the shipped
            // side only and the ratio drifts 0.5 -> 0. Same shape as the crit clause recorded below (round 242).
            EffectSpec aura = new EffectSpec();
            TriggerSpecs.set(aura, "op", "MODIFY_DAMAGE_TAKEN");
            TriggerSpecs.set(aura, "percent", 0.4);
            TriggerSpecs.set(aura, "permanent", true);
            TriggerSpecs.set(aura, "target", "all_enemies");
            cipher.setTriggerTable(new TriggerTable(CIPHER, List.of(
                    TriggerSpecs.rule(TriggerEvent.SKILL_CAST.name(), List.of("actor == self"), markEffect),
                    TriggerSpecs.rule(TriggerEvent.BATTLE_START.name(), List.of(), aura),
                    TriggerSpecs.rule(TriggerEvent.ALLY_ATTACK.name(),
                            List.of("actor is_other_ally", "target has_state char:1406/regular_customer"), effect))));
        }
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cipher, ally), List.of(enemy), fixed());
        if (mark) {
            // Applied directly in BOTH paths: casting the Skill would also raise her ATTACK by 30% (its own rule), and the reference cannot
            // reproduce that without reproducing the whole rule. One difference between the paths is the point.
            enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1406/regular_customer", 1, true));
        } else {
            // Since the talent's "no Patron on the field -> the highest-Max-HP enemy becomes one" landed, the shipped
            // path marks the enemy at battle start. This control is "no mark at all", so strip it.
            for (com.laosun.aluminium.buff.StateBuff buff : enemy.getBuffManager()
                    .allBuffsOf(com.laosun.aluminium.buff.StateBuff.class)) {
                if ("char:1406/regular_customer".equals(buff.getState())) {
                    enemy.getBuffManager().removeBuff(buff);
                }
            }
        }
        double before = enemy.getCurrentHp();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        return before - enemy.getCurrentHp();
    }

    /**
     * 战技: 「有 120% 的基础概率使指定敌方单体及其相邻目标陷入虚弱状态，造成的伤害降低 10%…」.
     *
     * <p>One cast aimed at the MIDDLE of three, with the roll pinned at 1.0: a plain 100% base chance would FAIL that roll,
     * so the three weakened targets also prove the stated chance is above 100%. The neighbours carry it through the
     * {@code adjacent_enemies} selector; her own +30% ATK is not a roll and lands regardless.
     */
    @Test
    public void theSkillWeakensTheTargetAndItsNeighboursAtOneHundredAndTwentyPercent() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        Enemy left = BattleFixture.dummy();
        Enemy centre = BattleFixture.dummy();
        Enemy right = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(left, centre, right), BattleFixture.alwaysRoll(0.85));
        battle.processRequests();
        // 20% effect RES against a 0.85 roll: 100% base gives 0.8 (fails), 120% gives 0.96 (passes). Her own effect hit
        // rate is zeroed so the arithmetic is the base chance's alone.
        for (Enemy enemy : List.of(left, centre, right)) {
            enemy.setAttribute(AttributeType.EFFECT_RESISTANCE, new DoubleValue(0.2));
        }
        cipher.setAttribute(AttributeType.EFFECT_HIT_RATE, new DoubleValue(0));
        double attackBefore = cipher.getAttribute(AttributeType.ATTACK).get();
        double baseAttack = cipher.getAttribute(AttributeType.ATTACK).baseValue();
        Assertions.assertTrue(battle.castImmediate(cipher.getSkills().get(
                com.laosun.aluminium.enums.SkillType.SKILL), cipher, List.of(centre)), "precondition: the Skill lands");
        battle.processRequests();
        Assertions.assertAll("「有120%的基础概率使指定敌方单体及其相邻目标陷入虚弱状态」",
                () -> Assertions.assertTrue(centre.getBuffManager().hasState("debuff:weakened"), "the aimed target"),
                () -> Assertions.assertTrue(left.getBuffManager().hasState("debuff:weakened"), "its left neighbour"),
                () -> Assertions.assertTrue(right.getBuffManager().hasState("debuff:weakened"), "its right neighbour"),
                () -> Assertions.assertEquals(baseAttack * 0.3,
                        cipher.getAttribute(AttributeType.ATTACK).get() - attackBefore, 1e-6,
                        "「使赛飞儿的攻击力提高30%」 - her own, not a roll"));
    }

    /**
     * 星魂 1, second sentence: 「施放天赋的追加攻击时，赛飞儿的攻击力提高 80%，持续 2 回合」.
     *
     * <p>Driven through the real path - the Patron is marked, an ally attacks, her talent answers with its follow-up, and
     * the follow-up's own {@code FOLLOW_UP} event raises her ATK by 80% of its base. At E0 nothing changes.
     */
    @Test
    public void theFirstEidolonRaisesHerAttackAfterTheTalentFollowUp() {
        Assertions.assertEquals(0.0, attackGainAfterTheTalentFollowUp(0), 1e-9, "control: the clause is Eidolon 1");
        Assertions.assertEquals(1.0, attackGainAfterTheTalentFollowUp(1), 1e-9,
                "「施放天赋的追加攻击时，攻击力提高 80%」 - 80% of her base ATK");
    }

    private static double attackGainAfterTheTalentFollowUp(int eidolon) {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setEidolonRank(eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cipher, ally), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.processRequests();
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff("char:1406/regular_customer", 1, true));
        double base = cipher.getAttribute(AttributeType.ATTACK).baseValue();
        double before = cipher.getAttribute(AttributeType.ATTACK).get();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.ALLY_ATTACK, ally, enemy, 1, 0));
        battle.processRequests();
        return (cipher.getAttribute(AttributeType.ATTACK).get() - before) / (base * 0.8);
    }

    /**
     * 星魂 2: 「…有 120% 的基础概率使其受到的伤害提高 30%」.
     *
     * <p>Two facts, one case: the zone lands when the roll passes, and the shipped rule really carries the stated 120%
     * base chance (read off the compiled effect, so deleting the field fails here). The range itself is the loader's
     * subject - {@code BaseChanceRangeTest} refuses 0 and 12 while accepting 1.2.
     */
    @Test
    public void theSecondEidolonRollsItsVulnerabilityAtOneHundredAndTwentyPercent() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setEidolonRank(2);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(enemy), BattleFixture.alwaysRoll(0.0));
        battle.processRequests();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.DEALING_DAMAGE, cipher, enemy, 0, 0));
        battle.processRequests();
        List<com.laosun.aluminium.model.EffectSpec> zones = new ArrayList<>();
        for (var rule : cipher.getTriggerTable().rulesFor(TriggerEvent.DEALING_DAMAGE)) {
            if ("eidolon2_damage_taken".equals(rule.id())) {
                for (var effect : rule.effects()) {
                    if ("MODIFY_DAMAGE_TAKEN".equals(effect.getOp())) {
                        zones.add(effect);
                    }
                }
            }
        }
        Assertions.assertAll("「120% 的基础概率使其受到的伤害提高 30%」",
                () -> Assertions.assertTrue(enemy.getBuffManager().allBuffsOf(
                        com.laosun.aluminium.buff.VulnerabilityBuff.class).size() >= 1,
                        "the zone lands"),
                () -> Assertions.assertEquals(1, zones.size(), "one zone effect is shipped"),
                () -> Assertions.assertEquals(1.2, zones.getFirst().getBaseChance(), 1e-12,
                        "the stated 120% base chance is really on the effect"));
    }

    /**
     * 天赋, first sentence: 「场上不存在陷入【老主顾】状态的敌方目标时，赛飞儿立即使当前场上生命上限最高的敌方单体目标成为【老主顾】」.
     *
     * <p>Three enemies at 10k / 20k / 30k Max HP, all full: the biggest starts as the Patron and nobody else does; after
     * it dies the next biggest takes over (the {@code KILL} half of the same standing sentence).
     */
    @Test
    public void theHighestHpEnemyBecomesThePatronWhenNoneIs() {
        String patron = "char:1406/regular_customer";
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        Enemy small = Enemy.fromAttributes("Small", 10000, 100, 100, 90);
        Enemy mid = Enemy.fromAttributes("Mid", 20000, 100, 100, 90);
        Enemy big = Enemy.fromAttributes("Big", 30000, 100, 100, 90);
        Battle battle = BattleFixture.started(List.of(cipher), List.of(small, mid, big), BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertAll("「生命上限最高的敌方单体目标成为【老主顾】」",
                () -> Assertions.assertTrue(big.getBuffManager().hasState(patron), "the biggest starts as the Patron"),
                () -> Assertions.assertFalse(mid.getBuffManager().hasState(patron)
                        || small.getBuffManager().hasState(patron), "and only it"));

        battle.applyTrueDamage(cipher, big, DamageElement.ICE, big.getCurrentHp() * 2);
        battle.processRequests();
        Assertions.assertTrue(big.isDeath(), "precondition: the Patron died");
        Assertions.assertTrue(mid.getBuffManager().hasState(patron),
                "「场上不存在…时，立即…」 - the next biggest takes over");
    }

    /**
     * The recorded share: 12% of every ally hit on the Patron, and 150% of that at E1 (「记录的伤害值为原记录值的 150%」).
     * Measured as the resource's value after one pinned 1000-damage event.
     */
    @Test
    public void theRecordedShareGrowsWithTheFirstEidolonAndTheTechnique() {
        RecordProbe base = recordedProbe(0, com.laosun.aluminium.enums.SkillCategory.BPSKILL);
        RecordProbe e1 = recordedProbe(1, com.laosun.aluminium.enums.SkillCategory.BPSKILL);
        Assertions.assertTrue(base.hpLost() > 0, "precondition: the hit takes real HP");
        Assertions.assertEquals(base.hpLost() * 0.12, base.recorded(), 1.5,
                "base: 12% of the actual HP lost");
        Assertions.assertEquals(e1.hpLost() * 0.18, e1.recorded(), 1.5,
                "E1: 「记录的伤害值为原记录值的 150%」 -> 18% of the actual HP lost");
    }

    /** 「非真实伤害」: true damage dealt to the Patron is not recorded. */
    @Test
    public void trueDamageIsNotRecorded() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        battle.applyTrueDamage(cipher, enemy, DamageElement.ICE, 1000);
        battle.processRequests();
        Assertions.assertEquals(0, cipher.getResources().value("char:1406/recorded_value"),
                "a TRUE-damage instance on the Patron is excluded from the record");
    }

    /** 「不记录溢出伤害」: a killing-sized hit records only the HP actually removed, not the settled overkill. */
    @Test
    public void overkillIsNotRecorded() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Enemy bystander = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(enemy, bystander), BattleFixture.seeded());
        battle.processRequests();
        for (Enemy e : List.of(enemy, bystander)) {
            for (com.laosun.aluminium.buff.StateBuff b : e.getBuffManager()
                    .allBuffsOf(com.laosun.aluminium.buff.StateBuff.class)) {
                if ("char:1406/regular_customer".equals(b.getState())) {
                    e.getBuffManager().removeBuff(b);
                }
            }
        }
        enemy.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff(
                "char:1406/regular_customer", 1, true));
        cipher.getResources().get("char:1406/recorded_value").setValue(0);
        enemy.takeDamage(enemy.getCurrentHp() - 501);
        double before = enemy.getCurrentHp();
        battle.applyAdditionalDamage(cipher, enemy, DamageElement.QUANTUM, 10000, null, null);
        battle.processRequests();
        double lost = before - enemy.getCurrentHp();
        Assertions.assertEquals(501, lost, 1e-6, "precondition: only 501 HP remained to be removed");
        Assertions.assertEquals(lost * 0.12, cipher.getResources().value("char:1406/recorded_value"), 1.5,
                "12% of the 501 actual HP loss; the rest of the 10000 settled hit is overflow and is not recorded");
    }

    /** 「三百侠盗」: non-true damage to an enemy that is not the Patron records 8% of actual HP loss. */
    @Test
    public void herThreeHundredBanditsTraceRecordsEightPercentOnOtherEnemies() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy patron = BattleFixture.dummy();
        Enemy other = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(cipher, ally), List.of(patron, other),
                BattleFixture.seeded());
        battle.processRequests();
        for (Enemy e : List.of(patron, other)) {
            for (com.laosun.aluminium.buff.StateBuff b : e.getBuffManager()
                    .allBuffsOf(com.laosun.aluminium.buff.StateBuff.class)) {
                if ("char:1406/regular_customer".equals(b.getState())) {
                    e.getBuffManager().removeBuff(b);
                }
            }
        }
        patron.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff(
                "char:1406/regular_customer", 1, true));
        cipher.getResources().get("char:1406/recorded_value").setValue(0);
        double before = other.getCurrentHp();
        battle.applyAdditionalDamage(ally, other, DamageElement.QUANTUM, 1000, null, null);
        battle.processRequests();
        double lost = before - other.getCurrentHp();
        Assertions.assertTrue(lost > 0, "precondition: the non-Patron enemy actually loses HP");
        Assertions.assertEquals(lost * 0.08, cipher.getResources().value("char:1406/recorded_value"), 1.5,
                "8% of the actual HP loss on a non-Patron target, recorded even though the ally dealt the damage");
    }

    @Test
    public void herFirstEidolonRaisesTheBanditsTraceFromEightToTwelvePercent() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setEidolonRank(1);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy patron = BattleFixture.dummy();
        Enemy other = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(cipher, ally), List.of(patron, other),
                BattleFixture.seeded());
        battle.processRequests();
        for (Enemy e : List.of(patron, other)) {
            for (com.laosun.aluminium.buff.StateBuff b : e.getBuffManager()
                    .allBuffsOf(com.laosun.aluminium.buff.StateBuff.class)) {
                if ("char:1406/regular_customer".equals(b.getState())) {
                    e.getBuffManager().removeBuff(b);
                }
            }
        }
        patron.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff(
                "char:1406/regular_customer", 1, true));
        cipher.getResources().get("char:1406/recorded_value").setValue(0);
        double before = other.getCurrentHp();
        battle.applyAdditionalDamage(ally, other, DamageElement.QUANTUM, 1000, null, null);
        battle.processRequests();
        double lost = before - other.getCurrentHp();
        Assertions.assertEquals(lost * 0.12, cipher.getResources().value("char:1406/recorded_value"), 1.5,
                "E1: bandits 8% x 150% = 12% of the actual HP loss");
    }

    /** Technique: its opening AoE triples the record gained from that damage (12% base + 200% more = 36%). */
    @Test
    public void herTechniqueOpeningDamageTriplesTheRecordGain() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(cipher), List.of(enemy), BattleFixture.seeded());
        List<Double> losses = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == cipher) {
                losses.add(hpLoss);
            }
        });
        battle.markTechniqueUsed(cipher);
        battle.startBattle();
        battle.processRequests();
        double lost = losses.stream().mapToDouble(Double::doubleValue).sum();
        Assertions.assertTrue(lost > 0, "precondition: the technique's opening AoE removes HP");
        Assertions.assertEquals(lost * 0.36, cipher.getResources().value("char:1406/recorded_value"), 2.0,
                "12% base + an extra 200% of that share (24%) on the technique damage = 36%");
    }

    /** Ultimate: 25% + 75% (split) of the recorded value as true damage, then the record is cleared. */
    @Test
    public void theUltimatePaysTrueDamageFromTheRecordedValueAndClearsIt() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        cipher.getResources().get("char:1406/recorded_value").setValue(1000);
        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        // Fire the ultimate event itself so the recorded value is exactly the seeded 1000 (a full cast would also
        // record 12% of the ultimate's ordinary damage before the true-damage rules run).
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(
                TriggerEvent.ULT_CAST, cipher, enemy, 1, 0, null, 3, 0, List.of(enemy)));
        battle.processRequests();
        List<Double> trues = settled.stream().filter(d -> d.getType() == DamageType.TRUE)
                .map(d -> d.breakdown().get("final")).sorted().toList();
        Assertions.assertEquals(List.of(250.0, 750.0), trues,
                "25% to the main target + 75% split among the ultimate's hit targets");
        Assertions.assertEquals(0, cipher.getResources().value("char:1406/recorded_value"),
                "「施放终结技后清空记录值」");
    }

    /** Wheel-light trace: Speed 140/170 raises CRIT Rate by 25%/50%. */
    @Test
    public void herSpeedTraceRaisesCritChanceAtTheTwoThresholds() {
        Assertions.assertEquals(0.0, critGainAtSpeed(100), 1e-9, "below 140: no CRIT Rate");
        Assertions.assertEquals(0.25, critGainAtSpeed(140), 1e-9, "at 140: +25% CRIT Rate");
        Assertions.assertEquals(0.50, critGainAtSpeed(170), 1e-9, "at 170: +50% CRIT Rate");
    }

    /** Eidolon 6: after the ultimate clears the record, 20% of the cleared value comes back. */
    @Test
    public void herSixthEidolonRefundsTwentyPercentOfTheClearedRecord() {
        Assertions.assertEquals(0, recordedAfterUltAtEidolon(5), "E5 control: nothing is refunded");
        Assertions.assertEquals(200, recordedAfterUltAtEidolon(6), "E6: 20% of the cleared 1000");
    }

    private static int recordedAfterUltAtEidolon(int eidolon) {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setEidolonRank(eidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        cipher.getResources().get("char:1406/recorded_value").setValue(1000);
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Cast.of(
                TriggerEvent.ULT_CAST, cipher, enemy, 1, 0, null, 3, 0, List.of(enemy)));
        battle.processRequests();
        return cipher.getResources().value("char:1406/recorded_value");
    }

    /** The first sentence of Eidolon 6 raises the talent's follow-up damage by 350%, i.e. x4.5. */
    @Test
    public void herSixthEidolonRaisesTheTalentFollowupDamageByThreeHundredFiftyPercent() {
        double e5 = largestCipherAdditionalFinal(5);
        double e6 = largestCipherAdditionalFinal(6);
        Assertions.assertTrue(e5 > 0, "precondition: an ADDITIONAL damage instance settles");
        Assertions.assertEquals(4.5, e6 / e5, 1e-6, "E6: 150% x (1 + 350%) = x4.5 the E5 talent follow-up");
    }

    private static double largestCipherAdditionalFinal(int eidolon) {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setEidolonRank(eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cipher, ally), List.of(enemy), fixed());
        battle.processRequests();
        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        battle.processRequests();
        return settled.stream()
                .filter(d -> d.getAttacker() == cipher && d.getType() == DamageType.ADDITIONAL)
                .mapToDouble(d -> d.breakdown().get("final")).max().orElse(0);
    }

    /** Eidolon 6: a FOLLOW_UP inside her talent-follow-up marker records an extra 16% of its settled amount. */
    @Test
    public void herSixthEidolonRecordsAnExtraSixteenPercentOfTheTalentFollowUp() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setEidolonRank(6);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        cipher.getResources().get("char:1406/recorded_value").setValue(0);
        cipher.getBuffManager().addBuff(new com.laosun.aluminium.buff.StateBuff(
                "internal:1406/e6_followup_marker", 1, true));
        double before = enemy.getCurrentHp();
        battle.applyAdditionalDamage(cipher, enemy, DamageElement.QUANTUM, 10000, null, null);
        battle.processRequests();
        double lost = before - enemy.getCurrentHp();
        Assertions.assertTrue(lost > 0, "precondition: the marked follow-up removes HP");
        Assertions.assertEquals(lost * 0.34, cipher.getResources().value("char:1406/recorded_value"), 2.0,
                "18% base + 16% extra both read the actual HP loss, not the larger settled number");
    }

    @Test
    public void theEidolonSixMarkerIsRemovedAfterTheTalentFollowUp() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setEidolonRank(6);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cipher, ally), List.of(enemy), fixed());
        battle.processRequests();
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        battle.processRequests();
        Assertions.assertFalse(cipher.getBuffManager().hasState("internal:1406/e6_followup_marker"),
                "the bracket is closed even after the nested FOLLOW_UP has fired");
        Assertions.assertTrue(cipher.getResources().value("char:1406/recorded_value") > 0,
                "the real Patron attack still records damage at E6");
    }

    private static double critGainAtSpeed(double speed) {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setAttribute(AttributeType.SPEED, new DoubleValue(speed));
        double before = cipher.getAttribute(AttributeType.CRIT_CHANCE).get();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        return cipher.getAttribute(AttributeType.CRIT_CHANCE).get() - before;
    }

    /** The CRIT Rate tier moves up or down at once when speed changes in battle, not at a later turn start. */
    @Test
    public void herSpeedTraceCritRateRefreshesWhenSpeedChanges() {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setAttribute(AttributeType.SPEED, new DoubleValue(100));
        double base = cipher.getAttribute(AttributeType.CRIT_CHANCE).get();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(BattleFixture.monster()),
                BattleFixture.seeded());
        battle.processRequests();
        Assertions.assertEquals(base, cipher.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-9);
        StatModifierBuff haste = StatModifierBuff.flatBuff(AttributeType.SPEED, 50, 2);
        cipher.getBuffManager().addBuff(haste);
        battle.processRequests();
        Assertions.assertEquals(base + 0.25, cipher.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-9,
                "a speed buff landing in the same turn refreshes up to the +25% tier immediately");
        cipher.getBuffManager().removeBuff(haste);
        battle.processRequests();
        Assertions.assertEquals(base, cipher.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-9,
                "losing the speed buff drops the tier back immediately");
        cipher.setAttribute(AttributeType.SPEED, new DoubleValue(170));
        battle.processRequests();
        Assertions.assertEquals(base + 0.50, cipher.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-9,
                "move up to +50%, replacing the lower tier rather than stacking to +75%");
        cipher.setAttribute(AttributeType.SPEED, new DoubleValue(100));
        battle.processRequests();
        Assertions.assertEquals(base, cipher.getAttribute(AttributeType.CRIT_CHANCE).get(), 1e-9,
                "dropping below 140 removes both buffs");
    }

    /** The same Wheel-light trace tiers also raise the recorded 12% share by 50%/100%. */
    @Test
    public void herSpeedTraceAlsoRaisesTheRecordedValue() {
        RecordProbe below = recordedAtSpeed(100);
        RecordProbe at140 = recordedAtSpeed(150);
        RecordProbe at170 = recordedAtSpeed(170);
        Assertions.assertTrue(below.hpLost() > 0, "precondition: real HP is lost");
        Assertions.assertEquals(below.hpLost() * 0.12, below.recorded(), 1.5, "below 140: only the base 12%");
        Assertions.assertEquals(at140.hpLost() * 0.18, at140.recorded(), 1.5, "at 140+: 12% + extra 6%");
        Assertions.assertEquals(at170.hpLost() * 0.24, at170.recorded(), 1.5, "at 170+: 12% + extra 12%");
    }

    /** Eidolon 1's 150% multiplies each record component (speed tiers, technique, bandits), not only the base 12%. */
    @Test
    public void herFirstEidolonMultipliesEveryRecordComponentByOnePointFive() {
        Character at150 = CharacterFactory.create(CIPHER, LEVEL);
        at150.setEidolonRank(1);
        at150.setAttribute(AttributeType.SPEED, new DoubleValue(150));
        RecordProbe speed140 = probeAfterAdditionalHit(at150);
        Assertions.assertEquals(speed140.hpLost() * 0.27, speed140.recorded(), 1.5,
                "E1 at speed 140+: base 18% + speed-extra 6% x 1.5 = 27%");
        Character at170 = CharacterFactory.create(CIPHER, LEVEL);
        at170.setEidolonRank(1);
        at170.setAttribute(AttributeType.SPEED, new DoubleValue(170));
        RecordProbe speed170 = probeAfterAdditionalHit(at170);
        Assertions.assertEquals(speed170.hpLost() * 0.36, speed170.recorded(), 1.5,
                "E1 at speed 170+: base 18% + speed-extra 12% x 1.5 = 36%");

        Character tech = CharacterFactory.create(CIPHER, LEVEL);
        tech.setEidolonRank(1);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = new Battle(List.of(tech), List.of(enemy), BattleFixture.seeded());
        List<Double> losses = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> {
            if (damage.getAttacker() == tech) {
                losses.add(hpLoss);
            }
        });
        battle.markTechniqueUsed(tech);
        battle.startBattle();
        battle.processRequests();
        double lost = losses.stream().mapToDouble(Double::doubleValue).sum();
        Assertions.assertEquals(lost * 0.54, tech.getResources().value("char:1406/recorded_value"), 2.0,
                "E1 technique: base 18% + technique-extra 24% x 1.5 = 54%");
    }

    /** Eidolon 4: after an ally attacks the Patron, Cipher adds one 50%-ATK Quantum additional-damage instance. */
    @Test
    public void herFourthEidolonAddsFiftyPercentQuantumDamageToThePatron() {
        Assertions.assertEquals(1, additionalPatronHitsByCipher(0),
                "E0: the Patron reaction's own talent instance is already tagged ADDITIONAL");
        Assertions.assertEquals(2, additionalPatronHitsByCipher(4),
                "E4: one more ADDITIONAL instance from Cipher (50% ATK Quantum)");
    }

    private static int additionalPatronHitsByCipher(int eidolon) {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setEidolonRank(eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Enemy enemy = BattleFixture.monster();
        Battle battle = BattleFixture.started(List.of(cipher, ally), List.of(enemy), fixed());
        battle.processRequests();
        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        battle.fire(com.laosun.aluminium.trigger.TriggerPayload.Simple.of(
                TriggerEvent.ALLY_ATTACK, ally, enemy, 0, 0));
        battle.processRequests();
        return (int) settled.stream()
                .filter(d -> d.getAttacker() == cipher && d.getType() == DamageType.ADDITIONAL)
                .count();
    }

    private record RecordProbe(int recorded, double hpLost) {
    }

    private static RecordProbe recordedAtSpeed(double speed) {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setAttribute(AttributeType.SPEED, new DoubleValue(speed));
        return probeAfterAdditionalHit(cipher);
    }

    private static RecordProbe recordedProbe(int eidolon, com.laosun.aluminium.enums.SkillCategory category) {
        Character cipher = CharacterFactory.create(CIPHER, LEVEL);
        cipher.setEidolonRank(eidolon);
        return probeAfterAdditionalHit(cipher);
    }

    private static RecordProbe probeAfterAdditionalHit(Character cipher) {
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(cipher), List.of(enemy), BattleFixture.seeded());
        battle.processRequests();
        double before = enemy.getCurrentHp();
        battle.applyAdditionalDamage(cipher, enemy, DamageElement.QUANTUM, 10000, null, null);
        battle.processRequests();
        return new RecordProbe(cipher.getResources().value("char:1406/recorded_value"), before - enemy.getCurrentHp());
    }

    /**
     * Note: Returns 1.0, i.e. NEVER crits. It used to return 0.0, which forced every hit to crit -- and that silently
     * coupled this test to 1406's follow-up attack crit-damage clause: the shipped path carries it, the hand-built reference (which REPLACES her
     * trigger table) does not, so the 150%/300% comparison drifted from 0.5 to 0.833 the moment that clause shipped. The test's subject is
     * the BASE SHARE, so measuring it without crits is both the minimal fix and the more honest reading.
     */
    private static Random fixed() {
        return BattleFixture.alwaysRoll(1.0);
    }
}
