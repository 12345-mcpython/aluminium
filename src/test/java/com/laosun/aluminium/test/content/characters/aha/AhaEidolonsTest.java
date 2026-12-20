package com.laosun.aluminium.test.content.characters.aha;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.port.BattlePort;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * 星神★阿哈 (1511) 星魂 2 与 4.
 *
 * <p>E2 raises the self series skill 151129 from Lv1 to Lv2, so the Ultimate's CRIT Rate and DEF ignore move from
 * 12%/30% to 20%/60%. E4 raises only the Elation-skill TRUE damage rider by a quarter, and lets Aha's own Elation
 * damage fold teammates' frozen 【好活当赏】 counts once more.
 */
public class AhaEidolonsTest {

    private static final int LEVEL = 80;
    private static final int AHA = 1511;
    private static final int ALLY = 1001;
    private static final String AHA_DAMAGE = "elation:aha_damage";
    private static final String WILL = "char:1511/will";

    @Test
    public void theSecondEidolonRaisesTheAscensionSkillsCritAndDefenceIgnore() {
        Run e1 = new Run(1);
        e1.castUltimate();
        Run e2 = new Run(2);
        e2.castUltimate();

        Assertions.assertEquals(0.12, e1.critGain(), 1e-9, "E1 reads Lv1 row for CRIT Rate (+12%)");
        Assertions.assertEquals(0.30, e1.ignoreGain(), 1e-9, "E1 reads Lv1 row for DEF ignore (+30%)");
        Assertions.assertEquals(0.20, e2.critGain(), 1e-9, "E2 raises slot 29 to Lv2 (+20% CRIT Rate)");
        Assertions.assertEquals(0.60, e2.ignoreGain(), 1e-9, "E2 raises slot 29 to Lv2 (+60% DEF ignore)");
    }

    @Test
    public void theFourthEidolonRaisesTheTrueDamageRiderByAQuarter() {
        double e3 = trueDamageAt(3);
        double e4 = trueDamageAt(4);

        Assertions.assertTrue(e3 > 0, "precondition: the true-damage rider settled");
        Assertions.assertEquals(1.25, e4 / e3, 1e-9,
                "「真实伤害倍率提高原倍率的25%」 is a relative ×1.25 on the rider share");
    }

    @Test
    public void theFourthEidolonAddsTeammatesFrozenGiftsOnlyToAhasElationDamage() {
        Run e3 = new Run(3);
        e3.freezeGifts(30, 20);
        double physical3 = e3.elationSkillDamage();

        Run e4 = new Run(4);
        e4.freezeGifts(30, 20);
        double physical4 = e4.elationSkillDamage();

        double expected = BattlePort.laughCurve(30 + 20 + 20) / BattlePort.laughCurve(30 + 20);
        Assertions.assertTrue(expected > 1, "precondition: teammate gift changes the laugh curve");
        Assertions.assertEquals(expected, physical4 / physical3, 1e-9,
                "Aha's own 30 + ally's 20 are the ordinary merged count; E4 adds the ally's 20 again");
    }

    private static double trueDamageAt(int eidolon) {
        Run run = new Run(eidolon);
        run.battle.partyResource(AHA_DAMAGE).gain(1000);
        run.castElationSkill();
        return run.trueDamage;
    }

    private static final class Run {
        private final Character aha;
        private final Character ally;
        private final Battle battle;
        private final Enemy enemy;
        private double trueDamage;
        private double elationDamage;
        private double critBefore;
        private double ignoreBefore;

        private Run(int eidolon) {
            aha = CharacterFactory.create(AHA, LEVEL);
            aha.setEidolonRank(eidolon);
            ally = CharacterFactory.create(ALLY, LEVEL);
            enemy = BattleFixture.dummy();
            battle = BattleFixture.started(List.of(aha, ally), List.of(enemy), BattleFixture.seeded());
            battle.processRequests();
            battle.addDamageObserver((Damage damage, double applied, double hpLost, double shield, boolean died) -> {
                if (damage.getAttacker() != aha) {
                    return;
                }
                if (damage.getType() == DamageType.TRUE) {
                    trueDamage += applied;
                } else if (damage.getType() == DamageType.ELATION) {
                    elationDamage += applied;
                }
            });
        }

        private void gainWill(int amount) {
            aha.getResources().gain(WILL, amount);
            battle.fire(TriggerPayload.Simple.of(TriggerEvent.RESOURCE_CHANGED, aha, aha, amount, 0));
            battle.processRequests();
        }

        private void castUltimate() {
            gainWill(8);
            critBefore = aha.getAttribute(AttributeType.CRIT_CHANCE).get();
            ignoreBefore = aha.getAttribute(AttributeType.DEFENCE_IGNORE).get();
            Assertions.assertTrue(battle.castUltra(aha, List.of(enemy)), "precondition: the will gate opens the Ultimate");
            battle.processRequests();
        }

        private double critGain() {
            return aha.getAttribute(AttributeType.CRIT_CHANCE).get() - critBefore;
        }

        private double ignoreGain() {
            return aha.getAttribute(AttributeType.DEFENCE_IGNORE).get() - ignoreBefore;
        }

        private void freezeGifts(int own, int teammate) {
            battle.noteElationGift(aha, own, 2);
            battle.noteElationGift(ally, teammate, 2);
        }

        private void castElationSkill() {
            battle.castImmediate(aha.getSkills().get(SkillType.ELATION_SKILL), aha, List.of(enemy));
            battle.processRequests();
        }

        private double elationSkillDamage() {
            castElationSkill();
            Assertions.assertTrue(elationDamage > 0, "precondition: the Elation damage row settled");
            return elationDamage;
        }
    }
}
