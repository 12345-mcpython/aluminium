package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1505 绯英's three TRACES and the Eidolon that rides two of them.
 *
 * <p>The three trace params ([0.3, 1, 2, 4, 0.5] / [0.12, 3] / [0.5]) are skill-type trace rows: they carry no
 * {@code attribute} node, so nothing in {@code SkillTrace} applies them. Each clause is a rule of its own - the ones that
 * are written are pinned here, the ones that are not have a record in the character file.
 */
public class EvanesciaTracesTest {
    private static final int EVANESCIA = 1505;
    private static final int SPARKLE = 1513;
    private static final int LEVEL = 80;
    private static final String GIFT = "elation:certified_banger";
    private static final String LAUGHS = "elation:punchline";
    private static final String MOMENT = "elation:aha_instant";

    /**
     * 行迹 瞰众乐, first clause: 「绯英的暴击率提高 30%」.
     *
     * <p>The trace params are not attribute nodes, so before the rule this number was simply absent from the panel - the
     * measurement is the difference the battle's own start makes.
     */
    @Test
    public void theKanzhongleTraceRaisesHerCritChanceByThirty() {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL);
        double before = evanescia.getAttribute(AttributeType.CRIT_CHANCE).get();
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(BattleFixture.monster()));
        battle.processRequests();
        double after = evanescia.getAttribute(AttributeType.CRIT_CHANCE).get();
        System.out.println("[1505] crit chance " + before + " -> " + after);
        Assertions.assertEquals(before + 0.3, after, 1e-9,
                "「绯英的暴击率提高 30%」 - the trace's own param, not a panel entry");
    }

    /**
     * 星魂 2: 「触发行迹【瞰众乐】/行迹【开不败】的获得好活当赏效果时，额外获得等同于本次获得的 50%/100%」.
     *
     * <p>Measured on 开不败's half (the only conversion written): a four-instance gift ends, 开不败 pays 50% of it, and the
     * Eidolon adds 100% of THAT. The control is the same scene one rank lower.
     */
    @Test
    public void theSecondEidolonAddsAnotherHundredPercentOfTheOpenedGift() {
        Assertions.assertEquals(2, hersAfterAnEndedGift(0), "control: at E0 she takes 50% of four");
        Assertions.assertEquals(2, hersAfterAnEndedGift(1), "E1 moves the crit damage, not this clause");
        Assertions.assertEquals(4, hersAfterAnEndedGift(2),
                "「额外获得等同于本次获得的 100%」 - 2 more on top of the 2 the trace paid");
    }

    /** The gift scene of {@code GiftCarriesTheLaughsTest}, at the asked eidolon rank. @return what SHE gains */
    private static int hersAfterAnEndedGift(int eidolon) {
        Character sparkle = CharacterFactory.create(SPARKLE, LEVEL, false, null, null, 0);
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, eidolon);
        Enemy victim = BattleFixture.monster();
        Battle battle = new Battle(List.of(sparkle, evanescia), List.of(victim), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        battle.castImmediate(sparkle.getSkills().get(SkillType.SKILL), sparkle, List.of(victim));
        battle.processRequests();
        Assertions.assertEquals(4, battle.partyResourceValue(LAUGHS), "precondition: the skill grants four laughs");
        sparkle.getBuffManager().addBuff(new StateBuff(MOMENT, 1));
        advance(battle);
        Assertions.assertEquals(4, sparkle.getBuffManager().stacksOf(GIFT), "precondition: four instances on the ally");

        int before = evanescia.getResources().value(GIFT);
        sparkle.getBuffManager().removeState(GIFT);
        battle.processRequests();
        return evanescia.getResources().value(GIFT) - before;
    }

    private static void advance(Battle battle) {
        Signal signal = battle.queue().snapshot().stream()
                .filter(candidate -> candidate.getCanHit() == battle.allies().getFirst()).findFirst()
                .orElseThrow(() -> new AssertionError("precondition: a unit is in the queue"));
        battle.setCurrentMove(signal);
        battle.beforeMove();
        battle.afterMove();
        battle.processRequests();
    }
}
