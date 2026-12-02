package com.laosun.aluminium.test.data;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.model.Skill;
import com.laosun.aluminium.data.SkillData;
import com.laosun.aluminium.enums.SkillEffectType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A skill's debuff base chance is read out of its description, and the plan's "it is the 3rd
 * {@code param_list} entry" is pinned as wrong.
 *
 * <p>The interesting number is <b>0.6</b> and <b>0.5</b> below: a rule that returned a constant, or
 * that read the wrong slot, cannot produce them. Himeko's technique is the trap that makes the plan's
 * index actively dangerous - index 3 there holds {@code 15} (a duration in seconds), which
 * {@code hitChance} would clamp to 1.0 and read as "always lands", i.e. a silent wrong answer rather
 * than a visible failure.
 */
public class DebuffChanceDataTest {

    /**
     * Five anchors, each read off the real description in {@code skills.json} - including the one
     * with an unusual layout ({@code 1108/} writes {@code 有#2%<u>固定概率</u>}, with no possessive
     * marker (no "of")) and the two that are not 100% and not at index 0.
     */
    @Test
    public void theChanceIsThePlaceholderNextToTheProbabilityWording() {
        // the wording that states a base chance: "有<unbreak>#1[i]%</unbreak>的<u>基础概率</u>" -> param[0] = 1
        Assertions.assertEquals(1.0, SkillData.init(1003, 7).debuffChance(1), 1e-9,
                "Himeko Incomplete Combustion (不完全燃烧): #1 → param_list[0]");
        // the same wording: "有<unbreak>#1[i]%</unbreak>的<u>基础概率</u>" -> param[0] = 1
        Assertions.assertEquals(1.0, SkillData.init(1004, 7).debuffChance(1), 1e-9,
                "Welt Gravitational Imprisonment (画地为牢): #1 → param_list[0]");
        // the fixed-chance wording: "有<unbreak>#2[i]%</unbreak><u>固定概率</u>" -> param[1] = 1 (no possessive marker, and NOT index 0)
        Assertions.assertEquals(1.0, SkillData.init(1108, 7).debuffChance(1), 1e-9,
                "Sampo Shining Bright (你最闪亮): #2 → param_list[1]; this is what proves the slot is read from the text");
        // the coloured form: "有<color=#f29e38ff><unbreak>#4[i]%</unbreak></color>的<u>基础概率</u>" -> param[3] = 0.6
        Assertions.assertEquals(0.6, SkillData.init(1006, 4).debuffChance(1), 1e-9,
                "Silver Wolf Waiting for Program Response (等待程序响应): #4 → param_list[3] = 0.6");
        // the coloured form again: "有<color=#f29e38ff><unbreak>#2[i]%</unbreak></color>的<u>基础概率</u>" -> param[1] = 0.5
        Assertions.assertEquals(0.5, SkillData.init(1307, 4).debuffChance(1), 1e-9,
                "Black Swan Loom of Fate's Caprice (无端命运的机杼): #2 → param_list[1] = 0.5 (the text names it twice, both #2)");
    }

    /**
     * The <b>level</b> decides which row is read - the anchors above are row 1, and this is the case that would have
     * stayed green while the reader ignored the level.
     *
     * <p>Note: {@code debuffChance()} used to take no level at all and read {@code param_list[0]} unconditionally.
     * 1004 Welt (瓦尔特)'s Bounce is the measurement: its chance is {@code 0.65} at row 1 and {@code 0.75} at row 10, so
     * a leveled read and a row-1 read cannot be confused.
     */
    @Test
    public void theLevelSelectsTheRow() {
        SkillData weltBounce = SkillData.init(1004, 2);
        Assertions.assertEquals(0.65, weltBounce.debuffChance(1), 1e-9, "row 1");
        Assertions.assertEquals(0.75, weltBounce.debuffChance(10), 1e-9, "row 10");
        Assertions.assertEquals(weltBounce.debuffChance(3), weltBounce.debuffChance(3), 1e-9,
                "the same level answers the same number twice");
        Assertions.assertNotEquals(weltBounce.debuffChance(1), weltBounce.debuffChance(10), 1e-9,
                "…and these two are different rows, so a reader that ignores the level cannot pass");
    }

    /**
     * The plan's index would have been silently wrong, so it is pinned the other way round: the value
     * that actually lives at {@code param_list[3]} for Himeko's technique is not a chance at all.
     */
    @Test
    public void thePlannedThirdEntryWouldHaveBeenNonsense() {
        SkillData himekoTechnique = SkillData.init(1003, 7);
        double plannedWrongValue = himekoTechnique.getSkills().getFirst().get(3);

        Assertions.assertEquals(15.0, plannedWrongValue, 1e-9,
                "the number the old plan would have read as a base chance (it is a duration in seconds)");
        Assertions.assertNotEquals(plannedWrongValue, himekoTechnique.debuffChance(1), 1e-9,
                "reading param_list[3] would report a 1500% base chance, which hitChance clamps to "
                        + "'always lands' -- a wrong answer that looks like a correct one");
    }

    /**
     * A skill whose text states no chance must report <b>no chance</b>, not a fabricated 1.0.
     *
     * <p>Boothill's [绝命对峙] applies its effect with no wording about probability at all, so there is
     * nothing to roll. Returning 1.0 would be indistinguishable from "the text said 100%", and that
     * difference matters as soon as a caller decides whether to roll dice.
     */
    @Test
    public void aSkillWhoseTextStatesNoChanceReportsNoChance() {
        Assertions.assertNull(SkillData.init(1315, 2).debuffChance(1),
                "Boothill Standoff (char:1315/deadly_standoff): the description states no probability, so there is nothing to read");
    }

    /**
     * The rule holds across <b>every</b> {@code Impair} skill in the data, not just the five anchors.
     *
     * <p>Two invariants, both measured rather than assumed: whatever is returned is a real chance
     * ({@code 0 < c <= 1}), and at least 14 of the 28 {@code Impair} skills state one. The second
     * number is the calibration's own coverage - if the textual rule regresses (say a future data
     * update rewords the base chance), this goes red instead of quietly answering {@code null} for skills
     * that state one.
     *
     * <p>The other half - "the skills that report nothing really state no chance" - is not asserted
     * here, because checking it would mean re-implementing the same textual rule inside the test and
     * would then pass no matter what the rule said. The five anchors above are what pins the rule.
     */
    @Test
    public void everyImpairSkillEitherStatesAChanceOrStatesNone() {
        List<String> statingAChance = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<Integer, Map<Integer, Skill>> byCid : Constant.SKILLS.entrySet()) {
            for (Integer slot : byCid.getValue().keySet()) {
                SkillData data = SkillData.init(byCid.getKey(), slot);
                if (data.getEffect() != SkillEffectType.IMPAIR) {
                    continue;
                }
                Double chance = data.debuffChance(1);
                if (chance == null) {
                    continue;
                }
                if (chance <= 0 || chance > 1) {
                    problems.add(byCid.getKey() + "/" + slot + " -> " + chance);
                }
                statingAChance.add(byCid.getKey() + "/" + slot);
            }
        }

        Assertions.assertTrue(problems.isEmpty(),
                "these Impair skills produced a chance outside (0, 1], which means the wrong slot was read: "
                        + problems);
        Assertions.assertTrue(statingAChance.size() >= 14,
                "the textual rule must keep working for at least the 14 Impair skills measured to state a "
                        + "chance, but only " + statingAChance.size() + " did: " + statingAChance);
    }
}
