package com.laosun.aluminium.test.engine;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.data.SkillEffects;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.model.SkillEffectSpec;
import com.laosun.aluminium.skill.DefaultSkill;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The Elation-damage rows whose columns do not match 8009/8010's {@code [hits, per-hit share, final share]} layout.
 *
 * <p>The automatic {@code ElationDamage} reading takes column 0 as the number of hits and column 1 as the share.
 * 1501's row is {@code [per-hit share, area share, hit count, ...]}, 1502's is
 * {@code [unused, area share, debuff%, turns, hit count, per-hit share]} and 1506's enhanced row is
 * {@code [per-hit share, hit count]}; read automatically each gives a plausible wrong number. Curated
 * {@code damage_parts} entries make the engine read them as the text states.
 */
public class ElationDamageRowCuratedTest {
    private static final int LEVEL = 80;

    @Test
    public void theCuratedRowsNameEveryPartTheTextStates() {
        assertParts(1501, 20, "AoEAttack", 1, "Bounce", 0, 20);
        assertParts(1502, 20, "AoEAttack", 1, "Bounce", 5, 5);
        assertParts(1506, 21, "Bounce", 0, null, 0, 6);
    }

    @Test
    public void sparklesRowSettlesOneAreaHitThenTwentyHitsAtOneQuarterShare() {
        CastResult cast = cast(1501, SkillType.ELATION_SKILL, 3);
        assertHits(1501, cast, 3, 0.5, 20, 0.25);
    }

    @Test
    public void yaoguangsRowSettlesOneAreaHitThenFiveHitsAtOneFifthShare() {
        CastResult cast = cast(1502, SkillType.ELATION_SKILL, 3);
        assertHits(1502, cast, 3, 1.0, 5, 0.2);
    }

    @Test
    public void silverWolfsEnhancedDemoSettlesSixHitsAtOneHundredTwelveAndAHalfPercent() {
        CastResult cast = cast(1506, SkillType.ELATION_EXTRA, 3);
        assertHits(1506, cast, 0, 0, 6, 1.125);
    }

    @Test
    public void aventurinesRowDrawsEachOfItsTenExtraHitsAtRandom() {
        CastResult base = cast(1513, SkillType.ELATION_SKILL, 3);
        assertHits(1513, base, 3, 0.6, 10, 0.18);
        CastResult enhanced = cast(1513, SkillType.ELATION_EXTRA, 3);
        assertHits(1513, enhanced, 3, 0.6, 10, 0.18);
    }

    // ==================================================================

    private static void assertParts(int cid, int slot, String firstShape, int firstIndex,
                                    String secondShape, int secondIndex, int times) {
        SkillEffectSpec spec = SkillEffects.forSkill(new DefaultSkill(cid, slot, LEVEL));
        Assertions.assertNotNull(spec, cid + "/" + slot + " must have a curated row");
        List<SkillEffectSpec.DamagePart> parts = spec.getDamageParts();
        Assertions.assertNotNull(parts, cid + "/" + slot + " must state damage_parts");
        Assertions.assertEquals(secondShape == null ? 1 : 2, parts.size(), cid + ": number of parts");
        Assertions.assertEquals(firstShape, parts.getFirst().getShape(), cid + ": first part shape");
        Assertions.assertEquals(firstIndex, parts.getFirst().getIndex(), cid + ": first part column");
        if (secondShape != null) {
            SkillEffectSpec.DamagePart second = parts.get(1);
            Assertions.assertEquals(secondShape, second.getShape(), cid + ": second part shape");
            Assertions.assertEquals(secondIndex, second.getIndex(), cid + ": second part column");
            Assertions.assertEquals(times, second.getTimes(), cid + ": second part repetitions");
        } else {
            Assertions.assertEquals(times, parts.getFirst().getTimes(), cid + ": repetitions");
        }
    }

    /**
     * Casts through the real skill entry against durable enemies with her trigger table removed during the cast,
     * then returns the ELATION instances only (break damage is not an Elation instance).
     */
    private record CastResult(List<Damage> hits, double factor) {
    }

    private static CastResult cast(int cid, SkillType type, int enemies) {
        List<Enemy> foes = new ArrayList<>();
        for (int i = 0; i < enemies; i++) {
            Enemy foe = BattleFixture.monster();
            foe.setAttribute(AttributeType.HEALTH, new DoubleValue(50_000_000));
            foe.heal(50_000_000);
            foes.add(foe);
        }
        Character caster = CharacterFactory.create(cid, LEVEL);
        Battle battle = BattleFixture.started(List.of(caster), foes, fixedNoCrit());
        battle.processRequests();
        caster.setTriggerTable(TriggerTable.EMPTY);

        double base = Constant.ELATION_BASIC_LEVEL_DAMAGE.get(LEVEL);
        double degree = caster.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
        double amp = caster.getAttribute(AttributeType.ELATION_DAMAGE_AMP).get();
        double laugh = battle.elationLaughMultiplier();
        List<Damage> seen = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hp, shield, died) -> seen.add(damage));
        Skill skill = caster.getSkills().get(type);
        battle.castImmediate(skill, caster, List.of(foes.getFirst()));
        battle.processRequests();

        List<Damage> elation = new ArrayList<>();
        for (Damage damage : seen) {
            if (damage.getType() == DamageType.ELATION) {
                elation.add(damage);
            }
        }
        double factor = base * (1 + degree) * (1 + amp) * laugh;
        return new CastResult(elation, factor);
    }

    private static void assertHits(int cid, CastResult cast, int bigCount, double bigShare,
                                   int smallCount, double smallShare) {
        List<Damage> hits = cast.hits();
        double factor = cast.factor();
        System.out.println("[elation-curated] " + cid + ": " + hits.size() + " ELATION instances; factor "
                + factor);
        int big = 0;
        int small = 0;
        Map<Enemy, Integer> smallByEnemy = new IdentityHashMap<>();
        for (Damage hit : hits) {
            double share = hit.getSkillBaseValue() / factor;
            if (Math.abs(share - bigShare) < 1e-6) {
                big++;
            } else if (Math.abs(share - smallShare) < 1e-6) {
                small++;
                if (hit.getDefender() instanceof Enemy enemy) {
                    smallByEnemy.merge(enemy, 1, Integer::sum);
                }
            } else {
                Assertions.fail(cid + ": unexpected Elation instance at share " + share
                        + " (base " + hit.getSkillBaseValue() + ")");
            }
        }
        Assertions.assertEquals(bigCount, big, cid + ": instances at the area share " + bigShare);
        Assertions.assertEquals(smallCount, small, cid + ": instances at the per-hit share " + smallShare);
        if (smallCount >= 5) {
            Assertions.assertTrue(smallByEnemy.size() >= 2,
                    cid + ": random hits must not all be forced onto the aimed target; got " + smallByEnemy);
        }
    }

    private static Random fixedNoCrit() {
        return new Random(0) {
            @Override
            public double nextDouble() {
                return 1.0;
            }
        };
    }
}
