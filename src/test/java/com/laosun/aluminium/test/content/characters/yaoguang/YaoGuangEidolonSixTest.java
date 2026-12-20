package com.laosun.aluminium.test.content.characters.yaoguang;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/** 1502 Yaoguang E6: all allies gain 25% Elation amp, and only her own Elation skill row multiplier is doubled. */
public class YaoGuangEidolonSixTest {
    private static final int WEARER = 1502;
    private static final int ALLY = 1002;
    private static final int LEVEL = 80;

    @Test
    public void eidolonSixRaisesEveryAlliesElationAmpByAFifth() {
        Scene e5 = scene(5);
        Scene e6 = scene(6);
        Assertions.assertEquals(0.25,
                e6.amp(0) - e5.amp(0), 1e-9,
                "E6 adds 25% Elation amp to Yaoguang herself");
        Assertions.assertEquals(0.25,
                e6.amp(1) - e5.amp(1), 1e-9,
                "and to every other ally, not only the wearer");
    }

    @Test
    public void eidolonSixDoublesOnlyHerElationSkillRowMultiplier() {
        Scene e5 = scene(5);
        Scene e6 = scene(6);
        Character her5 = e5.battle.characters().get(0);
        Character her6 = e6.battle.characters().get(0);
        Assertions.assertEquals(1.0,
                her5.skillMultiplier(her5.getSkills().get(SkillType.ELATION_SKILL), 1), 1e-9,
                "E5 has the base row multiplier");
        Assertions.assertEquals(2.0,
                her6.skillMultiplier(her6.getSkills().get(SkillType.ELATION_SKILL), 1), 1e-9,
                "「提高原倍率的100%」 doubles her Elation skill row, not a flat bonus to all her damage");
        Assertions.assertEquals(1.0,
                her6.skillMultiplier(her6.getSkills().get(SkillType.COMMON), 1), 1e-9,
                "her ordinary basic row is not raised");
    }

    private static Scene scene(int eidolon) {
        Character her = CharacterFactory.create(WEARER, LEVEL, false, null, null, eidolon);
        Character ally = CharacterFactory.create(ALLY, LEVEL);
        Battle battle = BattleFixture.started(List.of(her, ally),
                List.of(BattleFixture.monster()), BattleFixture.seeded());
        battle.processRequests();
        return new Scene(battle);
    }

    private record Scene(Battle battle) {
        double amp(int member) {
            var value = battle.characters().get(member).getAttribute(AttributeType.ELATION_DAMAGE_AMP);
            return value.get() - value.baseValue();
        }
    }
}
