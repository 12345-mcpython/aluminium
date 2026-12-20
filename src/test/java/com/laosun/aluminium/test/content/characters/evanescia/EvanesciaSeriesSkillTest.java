package com.laosun.aluminium.test.content.characters.evanescia;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.test.support.TestTurns;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * 1505 Evanescia's Aha-granted series skill 欢愉万相★书中折花 (150529, data slot 29).
 *
 * <p>The rows are the official {@code AvatarSeriesSkill}/{@code skills.json} rows: Lv1 [0.75, 0.1, 60, 480],
 * Lv2 [1.5, 0.24, 240, 480]. Lv1 is available with Aha (1511) at E0/E1 and Lv2 with his second Eidolon. The four
 * sentences are tested from the bottom up: the level moves the defence-ignore share and the energy-bank ceiling,
 * the bank refills after an Ultimate without running through ENERGY_GAINED, and the accumulated Gift threshold
 * arms exactly one next Ultimate's damage multiplier.
 */
public class EvanesciaSeriesSkillTest {
    private static final int EVANESCIA = 1505;
    private static final int AHA = 1511;
    private static final int LEVEL = 80;
    private static final String ELATION_ALL = "char:1511/elation_all";
    private static final String WILL = "char:1511/will";
    private static final String GIFT = "elation:certified_banger";
    private static final String TALLY = "char:1505/pages_to_petals_tally";
    private static final String READY = "char:1505/pages_to_petals_ready";
    private static final String ACTIVE = "char:1505/pages_to_petals_active";

    /**
     * Lv1 with Aha E0/E1, Lv2 with Aha E2. Measured where the share is actually read: on Evanescia's DEFENCE_IGNORE
     * during her own CAST_SETUP→DEALING_DAMAGE, with no Eidolon of her own.
     */
    @Test
    public void theLevelFollowsAhasEidolonAndTheDefenceIgnoreShareMovesWithIt() {
        Assertions.assertAll("槽29 Lv1 = 10% 防御无视；阿哈2魂升到 Lv2 = 24%",
                () -> Assertions.assertEquals(0.10, defenceIgnoreWhileCasting(0, 0), 1e-9, "Aha E0 → row 1"),
                () -> Assertions.assertEquals(0.10, defenceIgnoreWhileCasting(1, 0), 1e-9, "Aha E1 still row 1"),
                () -> Assertions.assertEquals(0.24, defenceIgnoreWhileCasting(2, 0), 1e-9, "Aha E2 → row 2"),
                () -> Assertions.assertEquals(0.39, defenceIgnoreWhileCasting(2, 4), 1e-9,
                        "row2 0.24 coexists with Evanescia E4's permanent 0.15"));
    }

    /**
     * Without Aha's 欢愉万相 the slot is not active: the share is 0, and only her own Eidolon 4 (0.15) shows.
     */
    @Test
    public void withoutAhasElationAllStateTheSeriesSkillDoesNothing() {
        Fixture f = fixture(2, 0);
        Assertions.assertFalse(f.aha.getBuffManager().hasState(ELATION_ALL), "precondition: Aha has not cast");
        Assertions.assertEquals(0.0, defenceIgnoreDuringNextCast(f), 1e-9,
                "no ascension state → no series-skill DEFENCE_IGNORE");
    }

    @Test
    public void theOverflowBankCeilingIsSixtyAtLevelOneAndTwoFortyAtLevelTwo() {
        Fixture first = fixture(0, 0);
        Assertions.assertEquals(0.0, first.evanescia.getEnergyBankCap(), 1e-9, "precondition: no bank before ascension");
        castAhasUltimate(first);
        Assertions.assertEquals(60.0, first.evanescia.getEnergyBankCap(), 1e-9, "Lv1 #3 = 60");

        Fixture second = fixture(2, 0);
        castAhasUltimate(second);
        Assertions.assertEquals(240.0, second.evanescia.getEnergyBankCap(), 1e-9, "Lv2 #3 = 240");
    }

    /**
     * The bank stores overflow, the Ultimate empties it back into the bar, and that return does not become
     * 【好活当赏】 through the ENERGY_GAINED mirror. When 欢愉万相 ends the allowance and the stored amount close.
     */
    @Test
    public void theBankStoresOverflowRefillsAfterTheUltimateWithoutBuyingGiftsThenCloses() {
        Fixture f = fixture(0, 0);
        castAhasUltimate(f);
        Character ev = f.evanescia;
        ev.setCurrentEnergy(ev.getMaxEnergy());
        ev.gainEnergy(1000); // a direct gain: fills only the bank, never fires ENERGY_GAINED
        double banked = ev.getBankedEnergy();
        System.out.println("[1505-series] bank cap=" + ev.getEnergyBankCap() + " banked=" + banked
                + " maxEnergy=" + ev.getMaxEnergy());
        Assertions.assertEquals(60.0, banked, 1e-9, "the Lv1 bank stops at its 60-point ceiling");
        int giftsBefore = ev.getResources().value(GIFT);

        Assertions.assertTrue(f.battle.castUltra(ev, new ArrayList<>(f.battle.enemies())), "the Ultimate is cast");
        f.battle.processRequests();

        Assertions.assertEquals(0.0, ev.getBankedEnergy(), 1e-9, "施放终结技后清空");
        Assertions.assertEquals(Math.min(banked, ev.getMaxEnergy()) + 5, ev.getCurrentEnergy(), 1e-6,
                "并恢复相应的能量值（另外的5点是终结技行自己的 SPBase，正常入账）");
        Assertions.assertEquals(giftsBefore + 5, ev.getResources().value(GIFT),
                "银行返还的60点不经过 ENERGY_GAINED、不买【好活当赏】；只多了终结技自身5点能量所镜像的5点");

        ev.setCurrentEnergy(ev.getMaxEnergy());
        ev.gainEnergy(1000);
        Assertions.assertEquals(60.0, ev.getBankedEnergy(), 1e-9, "precondition: the next bank again holds 60");
        f.battle.fireStateEnded(f.aha, ELATION_ALL);
        f.battle.processRequests();
        Assertions.assertAll("【欢愉万相】结束 → 升格窗口关闭",
                () -> Assertions.assertEquals(0.0, ev.getEnergyBankCap(), 1e-9, "the allowance returns to zero"),
                () -> Assertions.assertEquals(0.0, ev.getBankedEnergy(), 1e-9, "and the stored overflow is trimmed"));
    }

    /**
     * The four-hundred-and-eighty threshold: below it nothing is armed; the last point arms one next Ultimate;
     * further gains while armed cannot stack another. The next Ultimate (and only it) multiplies both its own
     * physical multiplier and its Talent Elation riders by 1 + slot29 #1.
     */
    @Test
    public void fourEightyArmsOneNextUltimateForItsNormalAndElationDamage() {
        for (int ahaEidolon : new int[]{0, 2}) {
            double factor = ahaEidolon == 2 ? 2.5 : 1.75;
            Fixture control = fixture(ahaEidolon, 0);
            gainGiftsBeforeAscension(control, 480);
            castAhasUltimate(control);
            Assertions.assertFalse(control.evanescia.getBuffManager().hasState(READY),
                    "gifts gained before ascension are not 绝活共赏 and arm nothing");
            Assertions.assertEquals(0, control.evanescia.getResources().value(TALLY), "no tally before ascension");
            double[] plain = castEvanesciasUltimate(control);

            Fixture armed = fixture(ahaEidolon, 0);
            castAhasUltimate(armed);
            gainGifts(armed, 479);
            Assertions.assertFalse(armed.evanescia.getBuffManager().hasState(READY),
                    "479 does not reach the threshold");
            gainGifts(armed, 1);
            Assertions.assertAll("累计480点【绝活共赏】→ ready（不叠加）",
                    () -> Assertions.assertTrue(armed.evanescia.getBuffManager().hasState(READY), "480 arms the next Ultimate"),
                    () -> Assertions.assertEquals(0, armed.evanescia.getResources().value(TALLY), "the 480 tally is spent"));
            gainGifts(armed, 480);
            Assertions.assertFalse(armed.evanescia.getResources().get(TALLY).exactValue() > 0,
                    "while armed no second charge is accumulated (无法叠加)");
            // The extra gain for the non-stacking check may have produced different gift counts; line the panels up so
            // the only difference between the two casts is the armed Ultimate.
            armed.evanescia.getResources().get(GIFT).setExactValue(500);
            control.evanescia.getResources().get(GIFT).setExactValue(500);
            armed.evanescia.getResources().get(TALLY).setExactValue(0);
            double[] boosted = castEvanesciasUltimate(armed);
            System.out.println("[1505-series] Aha E" + ahaEidolon + " plain normal=" + plain[0] + " elation=" + plain[1]
                    + " boosted normal=" + boosted[0] + " elation=" + boosted[1]);
            Assertions.assertAll("下一次终结技的本体倍率与本次天赋欢愉伤害倍率 × (1 + 槽29 #1)",
                    () -> Assertions.assertTrue(plain[0] > 0 && plain[1] > 0, "precondition: both damage classes landed"),
                    () -> Assertions.assertEquals(factor, boosted[0] / plain[0], 1e-6,
                            "终结技本体的（物理）伤害倍率提高原倍率的 " + (factor - 1) * 100 + "%"),
                    () -> Assertions.assertEquals(factor, boosted[1] / plain[1], 1e-6,
                            "本次终结技通过天赋造成的欢愉伤害倍率也提高同样倍数"),
                    () -> Assertions.assertFalse(armed.evanescia.getBuffManager().hasState(READY), "ready is consumed"),
                    () -> Assertions.assertFalse(armed.evanescia.getBuffManager().hasState(ACTIVE),
                            "active is taken off when the Ultimate finishes"));

            double[] next = castEvanesciasUltimate(armed);
            Assertions.assertAll("一次强化只作用于那一次终结技",
                    () -> Assertions.assertEquals(plain[0], next[0], 1e-6, "the following Ultimate's normal damage is unboosted"),
                    () -> Assertions.assertEquals(plain[1], next[1], 1e-6, "and its Talent Elation riders are unboosted"));
        }
    }

    // ==================================================================

    private record Fixture(Character evanescia, Character aha, Enemy enemy, Battle battle) {
    }

    private static Fixture fixture(int ahaEidolon, int evanesciaEidolon) {
        Character ev = CharacterFactory.create(EVANESCIA, LEVEL, false, null, null, evanesciaEidolon);
        Character aha = CharacterFactory.create(AHA, LEVEL, false, null, null, ahaEidolon);
        Enemy enemy = BattleFixture.dummy();
        Battle battle = BattleFixture.started(List.of(ev, aha), List.of(enemy), BattleFixture.alwaysRoll(0.9999));
        battle.processRequests();
        // Aha's battle-start extra turn is pending from BATTLE_START; let him take it so the Ultimate gate is no longer
        // reserved for him when the test casts Evanescia's Ultimate (AhaUltimateTest / AhaTechniqueTest cover his turn).
        if (battle.getExtraTurnActor() == aha) {
            TestTurns.take(battle, aha);
            Assertions.assertNull(battle.getExtraTurnActor(), "precondition: Aha's extra turn is finished");
        }
        return new Fixture(ev, aha, enemy, battle);
    }

    private static void castAhasUltimate(Fixture f) {
        // The Aha ultimate's own cast is pinned by AhaUltimateTest. Here it is the trigger that opens 欢愉万相;
        // firing ULT_CAST with Aha as actor avoids his ADVANCE putting him into the pending extra-turn slot, which
        // would block every other unit's Ultimate in this fixture.
        f.aha.getResources().gain(WILL, 8);
        f.battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, f.aha, WILL, 8));
        f.battle.fire(TriggerPayload.Simple.of(TriggerEvent.ULT_CAST, f.aha, f.enemy, 0, 0));
        f.battle.processRequests();
        Assertions.assertTrue(f.aha.getBuffManager().hasState(ELATION_ALL), "欢愉万相 is active");
    }

    private static void gainGifts(Fixture f, int amount) {
        f.evanescia.getResources().gain(GIFT, amount);
        f.battle.fire(TriggerPayload.ResourceChanged.of(TriggerEvent.RESOURCE_CHANGED, f.evanescia, GIFT, amount));
        f.battle.processRequests();
    }

    /** Gifts credited before Aha's state exists: they are 好活当赏, not ascended 绝活共赏. */
    private static void gainGiftsBeforeAscension(Fixture f, int amount) {
        Assertions.assertFalse(f.aha.getBuffManager().hasState(ELATION_ALL), "precondition: not ascended yet");
        gainGifts(f, amount);
        f.evanescia.getResources().get(GIFT).setExactValue(amount);
        f.evanescia.getResources().get(TALLY).setExactValue(0);
    }

    private static double defenceIgnoreWhileCasting(int ahaEidolon, int evanesciaEidolon) {
        Fixture f = fixture(ahaEidolon, evanesciaEidolon);
        double before = f.evanescia.getAttribute(com.laosun.aluminium.enums.AttributeType.DEFENCE_IGNORE).get();
        castAhasUltimate(f);
        Assertions.assertEquals(evanesciaEidolon == 4 ? 0.15 : 0.0, before, 1e-9,
                "precondition: before ascension only her own E4 passive, if any, is present");
        return defenceIgnoreDuringNextCast(f);
    }

    private static double defenceIgnoreDuringNextCast(Fixture f) {
        double[] seen = {Double.NaN};
        f.battle.addDamageObserver((damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == f.evanescia) {
                seen[0] = f.evanescia.getAttribute(com.laosun.aluminium.enums.AttributeType.DEFENCE_IGNORE).get();
            }
        });
        f.battle.castImmediate(f.evanescia.getSkills().get(SkillType.COMMON), f.evanescia, List.of(f.enemy));
        f.battle.processRequests();
        Assertions.assertFalse(Double.isNaN(seen[0]), "precondition: the Basic attack settled");
        return seen[0];
    }

    /**
     * Casts Evanescia's Ultimate and returns { NORMAL damage, ELATION damage } as the damage engine actually settled.
     */
    private static double[] castEvanesciasUltimate(Fixture f) {
        List<Damage> settled = new ArrayList<>();
        Battle.DamageObserver observer = (damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == f.evanescia) {
                settled.add(damage);
            }
        };
        f.battle.addDamageObserver(observer);
        f.evanescia.setCurrentEnergy(f.evanescia.getMaxEnergy());
        Assertions.assertTrue(f.battle.castUltra(f.evanescia, new ArrayList<>(f.battle.enemies())),
                "Evanescia casts her Ultimate");
        f.battle.processRequests();
        f.battle.removeDamageObserver(observer);
        double normal = settled.stream().filter(d -> d.getType() == DamageType.NORMAL)
                .mapToDouble(d -> d.breakdown().get("final")).sum();
        double elation = settled.stream().filter(d -> d.getType() == DamageType.ELATION)
                .mapToDouble(d -> d.breakdown().get("final")).sum();
        return new double[]{normal, elation};
    }
}
