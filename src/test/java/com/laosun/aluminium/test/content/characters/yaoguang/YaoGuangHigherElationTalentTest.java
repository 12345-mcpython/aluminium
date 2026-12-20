package com.laosun.aluminium.test.content.characters.yaoguang;

import com.laosun.aluminium.buff.StateBuff;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** 1502 talent: 大吉大利 takes the higher of the attacker's and Yaoguang's Elation degree, but only that factor. */
public class YaoGuangHigherElationTalentTest {
    private static final int WEARER = 1502;
    private static final int ALLY = 1101;

    @Test
    public void aLowerAttackerTakesYaoguangELationDegreeAndAHigherAttackerKeepsItsOwn() {
        Reading herHigher = talentBaseSettled(0.8, 0.2);
        Reading allyHigher = talentBaseSettled(0.8, 1.2);
        Assertions.assertTrue(herHigher.sum() > 0 && allyHigher.sum() > 0, "precondition: both rider instances settled");
        Assertions.assertEquals((1 + allyHigher.allyDegree()) / (1 + herHigher.herDegree()),
                allyHigher.sum() / herHigher.sum(), 1e-9,
                "attacker lower than Yaoguang uses HER higher degree; attacker higher keeps its own");
        Reading equalControl = talentBaseSettled(0.8, 0.8);
        Assertions.assertEquals((1 + equalControl.herDegree()) / (1 + herHigher.herDegree()),
                equalControl.sum() / herHigher.sum(), 1e-9,
                "with equal degrees the attacker's own value is used; there is no extra stacking");
    }

    private record Reading(double sum, double herDegree, double allyDegree) {
    }

    private static Reading talentBaseSettled(double herDegree, double allyDegree) {
        Character her = CharacterFactory.create(WEARER, 80);
        Character ally = CharacterFactory.create(ALLY, 80);
        her.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).base(herDegree);
        her.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
        ally.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).base(allyDegree);
        ally.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get();
        her.getBuffManager().addBuff(new StateBuff("elation:certified_banger", 1));
        Battle battle = BattleFixture.started(new ArrayList<>(List.of(her, ally)),
                new ArrayList<>(List.of(BattleFixture.dummy())), BattleFixture.alwaysRoll(0.999));
        double[] sum = {0};
        battle.addDamageObserver((damage, applied, hpLoss, shield, died) -> {
            if (damage.getAttacker() == her && damage.getType() == DamageType.ELATION) {
                sum[0] += damage.getSkillBaseValue();
            }
        });
        battle.castImmediate(ally.getSkills().get(SkillType.COMMON), ally,
                List.of(battle.enemyUnits().getFirst()));
        battle.processRequests();
        return new Reading(sum[0], her.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get(),
                ally.getAttribute(AttributeType.ELATION_DAMAGE_BOOST).get());
    }
}
