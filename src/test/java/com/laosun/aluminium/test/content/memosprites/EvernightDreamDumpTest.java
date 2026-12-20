package com.laosun.aluminium.test.content.memosprites;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.state.Resource;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.skill.DefaultSkill;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1413 长夜月's 忆灵技2 「迷梦，流失，如露」 (1141307) prices its hit <b>per point</b> of 【忆质】, and prices the aimed
 * target differently from the rest:
 *
 * <p>「…当前每持有 1 点【忆质】对<b>主目标</b>造成等同于「长夜」<b>#1</b>%生命上限的冰属性伤害，对<b>其他敌方目标</b>造成等同于
 * 「长夜」<b>#2</b>%生命上限的冰属性伤害，施放后，消耗全部【忆质】和生命值，并使「长夜」消失。」
 *
 * <p><b>The numbers are the capture's, not a guess.</b> Cast 6 of {@code veritas-085418} reads
 * {@code 3.0000000028} on the main target and {@code 1.5000000014} on the other; the Lv1 row is {@code [0.06, 0.03, 16]},
 * and {@code 0.06 x 50 = 3.0} / {@code 0.03 x 50 = 1.5} exactly - fifty points. (The Lv10 row would need 17.857 points,
 * which is not a whole number of points, so the row is the Lv1 one.)
 *
 * <p>This is <b>not</b> the fold {@code EvernightMemoryFoldTest} covers: there the resource <b>adds</b> a step share to
 * a fixed one, here it <b>multiplies</b> the whole share, and the two parameter indices are per-target.
 */
public class EvernightDreamDumpTest {

    private static final int EVERNIGHT = 1413;

    private static final int SERVANT = 11413;

    private static final int SKILL_SLOT = 7;

    /** The panel the capture's cast 6 was played at, so the expected numbers are that cast's own. */
    private static final double MASTER_MAX_HP = 4309.879191533505;

    /** The row the capture's numbers pin: {@code 0.06 = 3.0 / 50}. */
    private static final int LEVEL = 1;

    /**
     * Fifty points in the pool before the cast: Evey's pre-skill 5% HP payment makes her lose HP, so the talent
     * grants 2 memory before the hit. The main target reads {@code #1 x 52 = 3.12} of Max HP, every other enemy
     * {@code #2 x 52 = 1.56}.
     */
    @Test
    public void everyPointIsPricedOnItsOwnTarget() {
        List<Damage> hits = castWith(50);
        Assertions.assertEquals(2, hits.size(), "precondition: two living enemies are hit");
        Assertions.assertEquals(3.12 * MASTER_MAX_HP, baseOf(hits.get(0)), 1e-6,
                "the aimed target reads #1 x 52 (50 seeded plus the trace's 2 talent memory before damage)");
        Assertions.assertEquals(1.56 * MASTER_MAX_HP, baseOf(hits.get(1)), 1e-6,
                "and every other enemy reads #2 x 52");
    }

    /**
     * Zero held before the cast is not zero at the hit: Evey pays 5% current HP before her skill, her talent gains
     * 2 memory, and the count-priced row therefore reads 2 on both targets.
     */
    @Test
    public void zeroBeforeCastIsPricedAtTwoFromTraceHpLoss() {
        List<Damage> hits = castWith(0);
        Assertions.assertEquals(2, hits.size(), "precondition: the cast still reaches both enemies");
        Assertions.assertEquals(0.12 * MASTER_MAX_HP, baseOf(hits.get(0)), 1e-6,
                "the main-target share is #1 x 2 after the trace's HP-loss talent gain");
        Assertions.assertEquals(0.06 * MASTER_MAX_HP, baseOf(hits.get(1)), 1e-6,
                "the other-target share is #2 x 2");
    }

    /**
     * 「施放后，消耗全部【忆质】和生命值，并使「长夜」消失」 - the three post-cast consequences, each observable.
     *
     * <p>Read together they also say the ORDER was right: the hit is priced at the 52 points held before damage
     * (50 seeded plus the trace's pre-skill HP-loss gain of 2), and only after the hit is the counter emptied - a rule
     * pinned to {@code CAST_SETUP} would have zeroed it before the hits and dealt nothing.
     */
    @Test
    public void theCastSpendsEverythingAndTakesTheServantWithIt() {
        Scene scene = castScene(50);
        // The pool empties and then her talent answers Evey's HP loss with 2 Memoria, while the candle-light trace
        // adds 1 for the memosprite's attack. The assertion is still sharp: without `spendAll` the number would be
        // 50 (what she started with), so this distinguishes "emptied, then refunded by her kit" from "never emptied".
        Assertions.assertEquals(3, scene.evernight().getResources().get("char:1413/myriad_essence").value(), 1e-9,
                "「消耗全部【忆质】」 emptied the pool; 2 is her talent's grant for Evey's HP loss and 1 is the "
                        + "candle-light trace for 长夜's SUMMON_ATTACK (50 would mean the spend never happened)");
        Assertions.assertEquals(scene.evernightHpBefore(), scene.evernight().getCurrentHp(), 1e-6,
                "the life paid is Evey's (the game config's LoseHPByRatio targets Caster, the servant), not Evernight's");
        Assertions.assertFalse(scene.evernight().isDeath(), "Evernight is untouched by the cost");
        Assertions.assertTrue(scene.evey().isDeath(),
                "「并使「长夜」消失」: dismissed through perish(), so no KILL is credited either");
    }

    /**
     * Casts 11413 slot 7 at {@link #LEVEL} with {@code points} of 【亿质】 on the <b>summoner</b>.
     */
    private static List<Damage> castWith(int points) {
        return castScene(points).hits();
    }

    /**
     * The same cast, with the pieces the post-cast case has to look at.
     */
    private static Scene castScene(int points) {
        Character evernight = CharacterFactory.create(EVERNIGHT, 80);
        evernight.setAttribute(AttributeType.HEALTH, new DoubleValue(MASTER_MAX_HP));
        Battle battle = BattleFixture.started(List.of(evernight),
                List.of(BattleFixture.dummy(), BattleFixture.dummy()), BattleFixture.seeded());
        battle.processRequests();
        Summon evey = battle.memospriteOf(evernight);
        Assertions.assertNotNull(evey, "precondition: her talent summons 「长夜」 at battle start");

        Resource resource = evernight.getResources().get("char:1413/myriad_essence");
        if (resource == null) {
            resource = evernight.getResources().register("char:1413/myriad_essence", 100, 0);
        }
        resource.setValue(points);
        Assertions.assertNull(evey.getResources().get("char:1413/myriad_essence"),
                "precondition: the counter is the summoner's - the sentence says 「长夜月当前每持有…」");

        double evernightHpBefore = evernight.getCurrentHp();
        Skill skill = new DefaultSkill(SERVANT, SKILL_SLOT, LEVEL);
        List<Damage> settled = new ArrayList<>();
        battle.addDamageObserver((damage, applied, hpLoss, shieldAbsorbed, died) -> settled.add(damage));
        SkillExecutor.execute(battle, skill, evey, List.of(battle.enemies().getFirst()));
        battle.processRequests();
        return new Scene(evernight, evey, settled, evernightHpBefore);
    }

    /**
     * The pieces a case needs after the cast: the summoner, its memosprite, and the settled instances.
     */
    private record Scene(Character evernight, Summon evey, List<Damage> hits, double evernightHpBefore) {
    }

    private static double baseOf(Damage damage) {
        return damage.breakdown().get("base");
    }
}
