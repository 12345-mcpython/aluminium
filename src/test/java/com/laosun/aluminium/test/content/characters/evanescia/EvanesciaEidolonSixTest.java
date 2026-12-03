package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillExecutor;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TriggerSpecs;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 1505 绯英's Eidolon 6: 「绯英的【好活当赏】的持续时间增加 1 回合」 and 「绯英造成的欢愉伤害增笑 15%，每持有 100 点
 * 【好活当赏】额外增笑 2.00%，最高计入 1000 点【好活当赏】」, plus the Ultimate refund.
 *
 * <p>增笑 is {@code ELATION_DAMAGE_AMP} (the Elation formula reads {@code 1 + amp}); the count is HER banger counter, read
 * through a number provider because the clause is "per 100 points of a resource", not "per stack". The value is re-asserted
 * on every move of that counter - a modifier holds the number it was built with, so a snapshot taken at battle start would
 * freeze the 15% and never see a single point gained afterwards.
 */
public class EvanesciaEidolonSixTest {
    private static final int EVANESCIA = 1505;
    private static final int LEVEL = 80;
    private static final String GIFT = "elation:certified_banger";
    private static final String PUNCHLINE = "elation:punchline";

    /**
     * 星魂 6, first clause: 「绯英的【好活当赏】的持续时间增加 1 回合」, read on the STATE layer.
     *
     * <p>The gift is laid down by the Aha moment's close, so the case opens a real moment (an Elation cast), lets it
     * expire, and then counts how many of her own turn ends the state survives. One rank lower is the document's two
     * turns; the Eidolon adds the third.
     */
    @Test
    public void theSixthEidolonAddsATurnToTheGiftState() {
        Assertions.assertEquals(2, giftStateTurnsAt(5), "「持续 2 回合」: two of her own turn ends at E5");
        Assertions.assertEquals(3, giftStateTurnsAt(6), "「持续时间增加 1 回合」: the same state now survives a third");
    }

    /**
     * The same clause on the OTHER layer - the frozen laugh count, whose duration is a constructor argument.
     *
     * <p>⚠ Read separately from the state on purpose: the two layers could disagree, and a bonus that reached only the
     * state would leave the count expiring one turn earlier. The count is a share of the party pool, so the pool is
     * filled first: with an empty pool both "expired" and "counted zero" would read the same.
     */
    @Test
    public void theSixthEidolonAddsATurnEndToTheFrozenCount() {
        Assertions.assertEquals(3, frozenCountTurnEndsAt(5), "「持续 2 回合」 counted as turn ends at E5");
        Assertions.assertEquals(4, frozenCountTurnEndsAt(6), "「持续时间增加 1 回合」: the count survives one more turn end");
    }

    /** How many of her own turn ends the 【好活当赏】 state survives, opened through a real Aha moment. */
    private static int giftStateTurnsAt(int eidolon) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, eidolon);
        Battle battle = new Battle(List.of(evanescia), List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.startBattle();
        battle.processRequests();
        Skill elation = evanescia.getSkills().get(SkillType.ELATION_SKILL);
        Assertions.assertNotNull(elation, "precondition: she has an elation skill, which opens the moment");
        SkillExecutor.execute(battle, elation, evanescia, List.of(battle.enemies().get(0)));
        battle.processRequests();
        // The moment closes at the end of her turn, and THAT is where the gift is laid down.
        evanescia.getBuffManager().afterMove();
        battle.processRequests();
        Assertions.assertTrue(evanescia.getBuffManager().hasState(GIFT), "precondition: the moment paid her the gift");
        int turns = 0;
        while (turns < 10 && evanescia.getBuffManager().hasState(GIFT)) {
            evanescia.getBuffManager().afterMove();
            turns++;
        }
        return turns;
    }

    /** How many of her own turn ends the FROZEN COUNT survives, taken through the engine's own gain path. */
    private static int frozenCountTurnEndsAt(int eidolon) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, eidolon);
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(BattleFixture.monster()));
        battle.processRequests();
        battle.partyResource(PUNCHLINE).gain(60);
        // The gift as a GAIN of the resource: that path is where the count is frozen onto the holder.
        EffectSpec effect = new EffectSpec();
        TriggerSpecs.set(effect, "op", "GAIN_RESOURCE");
        TriggerSpecs.set(effect, "resource", GIFT);
        TriggerSpecs.set(effect, "amount", 1.0);
        TriggerSpecs.set(effect, "target", "self");
        TriggerSpec rule = TriggerSpecs.rule("TURN_START", List.of("actor == self"), effect);
        evanescia.setTriggerTable(new TriggerTable(EVANESCIA, List.of(rule)));
        battle.fire(TriggerPayload.Simple.of(TriggerEvent.TURN_START, evanescia, evanescia, 0, 0));
        battle.processRequests();
        Assertions.assertEquals(60, battle.laughSnapshotOf(evanescia),
                "precondition: the gain froze the party pool onto her");
        int turnEnds = 0;
        while (turnEnds < 10 && battle.laughSnapshotOf(evanescia) > 0) {
            battle.endTurnOf(evanescia);
            battle.processRequests();
            turnEnds++;
        }
        return turnEnds;
    }

    @Test
    public void theSixthEidolonRaisesAmpByFifteenPlusTwoPerHundred() {
        Assertions.assertEquals(0.0, ampAt(5, 0), 1e-9, "control: the clause is Eidolon 6");
        Assertions.assertEquals(0.15, ampAt(6, 0), 1e-9, "「增笑 15%」 with no 【好活当赏】 held");
        Assertions.assertEquals(0.17, ampAt(6, 100), 1e-9, "「每持有 100 点…额外增笑 2.00%」");
        Assertions.assertEquals(0.25, ampAt(6, 500), 1e-9, "five hundred points is five steps");
        Assertions.assertEquals(0.35, ampAt(6, 1200), 1e-9,
                "「最高计入 1000 点」 - twelve hundred points still pays ten steps");
    }

    /**
     * 星魂 6, third clause: 「进入战斗首次施放终结技后，为绯英固定恢复 120 点能量，该效果每再施放 4 次终结技可触发 1 次」.
     *
     * <p>The promise is about WHICH casts pay: the first, then every fourth after it (the 5th, the 9th...). Energy is
     * emptied before each event so the reading is the refund itself and not the bar's ceiling; the control is one rank
     * lower, where nothing pays.
     */
    @Test
    public void theSixthEidolonRefundsOnTheFirstThenEveryFourthUltimate() {
        Assertions.assertArrayEquals(new int[]{120, 0, 0, 0, 120, 0, 0, 0, 120}, refundsOnNineCasts(6),
                "「首次…每再施放 4 次终结技可触发 1 次」 - the 1st, 5th and 9th casts pay");
        Assertions.assertArrayEquals(new int[]{0, 0, 0, 0, 0, 0, 0, 0, 0}, refundsOnNineCasts(5),
                "control: the clause is Eidolon 6");
    }

    /** How much energy each of nine Ultimate events refunds, read one at a time with the bar emptied first. */
    private static int[] refundsOnNineCasts(int eidolon) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, eidolon);
        Enemy enemy = BattleFixture.monster();
        Battle battle = new Battle(List.of(evanescia), List.of(enemy), BattleFixture.alwaysRoll(1.0));
        battle.startBattle();
        battle.processRequests();
        int[] refunded = new int[9];
        for (int cast = 0; cast < refunded.length; cast++) {
            evanescia.setCurrentEnergy(0);
            // The tally is emptied first: two 120-point refunds would otherwise reach the 240 that makes 狐狸老师 strike,
            // and its own 10 energy would land in the reading below (that rule has its own judge).
            evanescia.getResources().spend("char:1505/accumulated_energy", evanescia.getResources().value("char:1505/accumulated_energy"));
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, evanescia, enemy, 0, 0));
            battle.processRequests();
            refunded[cast] = (int) Math.round(evanescia.getCurrentEnergy());
        }
        return refunded;
    }

    /** Her 增笑 panel after the battle has started with {@code banger} points credited and announced. */
    private static double ampAt(int eidolon, int banger) {
        Character evanescia = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, eidolon);
        Battle battle = BattleFixture.started(List.of(evanescia), List.of(BattleFixture.monster()));
        battle.processRequests();
        if (banger > 0) {
            // The counter itself, then the announcement the rules listen to (`RESOURCE_CHANGED` is fired by the ops that
            // move a counter, so a fixture that moves one by hand has to say so).
            evanescia.getResources().gain(GIFT, banger);
            battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, evanescia, GIFT, banger));
            battle.processRequests();
        }
        return evanescia.getAttribute(AttributeType.ELATION_DAMAGE_AMP).get();
    }
}
