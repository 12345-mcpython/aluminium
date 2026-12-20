package com.laosun.aluminium.test.content.characters.yaoguang;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.engine.Signal;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** 1502 talent: a real skill-point payment adds ONE extra 大吉大利 trigger; a waived skill pays none. */
public class YaoGuangSpentSkillPointTalentTest {
    private static final int WEARER = 1502;
    private static final int ALLY = 1002;

    @Test
    public void paidSkillAddsOneRiderAndOrdinaryAttackDoesNot() {
        Assertions.assertEquals(1, ridersAfter(SkillType.COMMON, false),
                "a basic attack does not consume a skill point: only the base rider");
        Assertions.assertEquals(2, ridersAfter(SkillType.SKILL, false),
                "a paid Skill triggers the base rider plus exactly one extra from 『本次攻击若消耗战技点』");
    }

    @Test
    public void waivedSkillDoesNotGetTheExtraRider() {
        Assertions.assertEquals(1, ridersAfter(SkillType.SKILL, true),
                "the skill category is still BPSKILL, but waiving its cost means no real skill point was spent");
    }

    @Test
    public void twoPaidRequestsQueuedTogetherEachConsumeTheirOwnPayment() {
        Character her = CharacterFactory.create(WEARER, 80);
        Character ally = CharacterFactory.create(ALLY, 80);
        her.getBuffManager().addBuff(new StateBuff("elation:certified_banger", 1));
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her, ally)),
                new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.alwaysRoll(0.999));
        battle.gainSkillPoint(5);
        int[] riders = {0};
        battle.addDamageObserver((damage, applied, loss, shield, died) -> {
            if (damage.getAttacker() == her && damage.getType() == DamageType.ELATION) {
                riders[0]++;
            }
        });
        battle.setCurrentMove(new Signal(ally));
        var skill = ally.getSkills().get(SkillType.SKILL);
        Assertions.assertTrue(battle.useSkill(skill, List.of(battle.enemyUnits().getFirst())));
        Assertions.assertTrue(battle.useSkill(skill, List.of(battle.enemyUnits().getFirst())));
        Assertions.assertEquals(2, 5 - battle.getSkillPoints(), "precondition: two real payments were queued");
        battle.processRequests();
        Assertions.assertEquals(4, riders[0],
                "each of the two paid casts has one base + one paid rider: an aggregated payment flag would yield 3");
    }

    private static int ridersAfter(SkillType slot, boolean waiveCost) {
        Character her = CharacterFactory.create(WEARER, 80);
        Character ally = CharacterFactory.create(ALLY, 80);
        her.getBuffManager().addBuff(new StateBuff("elation:certified_banger", 1));
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her, ally)),
                new ArrayList<>(List.of(BattleFixture.monster())), BattleFixture.alwaysRoll(0.999));
        battle.gainSkillPoint(5);
        int[] riders = {0};
        battle.addDamageObserver((damage, applied, loss, shield, died) -> {
            if (damage.getAttacker() == her && damage.getType() == DamageType.ELATION) {
                riders[0]++;
            }
        });
        var skill = ally.getSkills().get(slot);
        if (waiveCost) {
            ally.waiveSkillPointCost(skill.getSkillSlot());
        }
        int spBefore = battle.getSkillPoints();
        battle.setCurrentMove(new Signal(ally));
        boolean requested = battle.useSkill(skill, List.of(battle.enemyUnits().getFirst()));
        int spent = spBefore - battle.getSkillPoints();
        Assertions.assertTrue(requested, "precondition: the engine accepted the action");
        battle.processRequests();
        Assertions.assertEquals(waiveCost || slot == SkillType.COMMON ? 0 : 1, spent,
                "precondition: the fixture really proves whether this cast paid skill points");
        return riders[0];
    }
}
