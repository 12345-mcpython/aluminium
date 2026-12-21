package com.laosun.aluminium.test.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A RATCHET on "the number in the rule is a row of the skill table, typed by hand".
 *
 * <p><b>Why.</b> The corpus states magnitudes as literals that equal the skill row at <b>Lv10</b>, and pins every slot to
 * Lv10 through its {@code level_convention} rule. That is exact only while the slot stays at 10: an Eidolon that adds
 * levels (「战技等级+2」) moves the row and the literal does not follow. Measured 2026-10-31: 219 rules read this way.
 *
 * <p><b>What is left is the closure, not a count.</b> Every suspect must be on one of two lists: {@link #DECIDED}, where
 * the reason the literal is not a frozen row is recorded and checkable, or {@link #UNRESOLVED}, where the literal really
 * does freeze a row that moves with the level and is still to be read. A suspect on neither fails, a line whose suspect
 * disappeared fails too, and a line cannot be on both - so the two lists are the whole ratchet. A new rule should read
 * the row ({@code percent_from_skill_param}, {@code skill} + {@code damage_param}, or a {@code value} provider) instead
 * of restating its Lv10 cell.
 *
 * <p><b>How the scan decides "picked Lv10".</b> Only the four slots a rule can NAME are inspected (8/9/10/12 are the
 * enhanced rows and no SkillType reaches them, so a number matching one cannot be replaced by a row read at all), and
 * only columns with at least three values (a constant column is not the fault). A literal counts when it equals the Lv10
 * cell while differing from both the first and the last cell. Counters are not counted at all (see MAGNITUDE_OPS): "gain
 * 1 point" style counts only coincided with a Lv10 cell. ⚠ A file whose {@code level_convention} pins only SOME slots
 * still runs the others at Lv1, so a literal there is exact and a row read would silently drop it (measured on 1215: its
 * convention raises the TALENT only, so the Ultimate numbers must stay literal).
 */
public class HardcodedSkillRowRatchetTest {

    /**
     * Every suspect that is a DECIDED exception, each with the reason reading the row would be wrong or impossible.
     * The reason is always a fact a reader can check: an Eidolon / technique / trace parameter has no level axis, or
     * the column the scan matched belongs to a different clause of the skill, or the number is scaled by
     * {@code MODIFY_RULE effect_percent_scale} (item 27), or the caster is a summon with no row of its own.
     *
     * <p>Adding a line here means "this literal is not a frozen skill row, and here is why".
     */
    private static final Map<String, String> DECIDED = Map.ofEntries(
            Map.entry("1004 eidolon6_crit_against_a_slowed_target_with_the_skill MODIFY_ATTR percent=0.6",
                    "the document states 施放战技或终结技击中减速状态下的敌方目标时，造成伤害的暴击率提高30%，暴击伤害提高60%。; the column it matched (talent(4) #1 "
                            + "0.3/0.6/0.75) is a different clause: 击中处于减速状态的敌方目标时，额外造成1次等同于瓦尔特#1[i]%攻击力的虚数"),
            Map.entry("1004 eidolon6_crit_against_a_slowed_target_with_the_ultimate MODIFY_ATTR percent=0.6",
                    "the document states 施放战技或终结技击中减速状态下的敌方目标时，造成伤害的暴击率提高30%，暴击伤害提高60%。; the column it matched (talent(4) #1 "
                            + "0.3/0.6/0.75) is a different clause: 击中处于减速状态的敌方目标时，额外造成1次等同于瓦尔特#1[i]%攻击力的虚数"),
            Map.entry("1013 eidolon1_the_basic_punishes_a_hurt_target DAMAGE percent=0.4",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.5, 0.4]); the column it matched "
                            + "(talent(4) #2 0.25/0.4/0.475) is a different clause: 命值百分比小于等于#1[i]%时，黑塔发动追加攻击，对敌方全体造成等同于黑塔#2[i]%攻击力的冰属"),
            Map.entry("1013 technique_raises_her_attack_next_battle MODIFY_ATTR percent=0.4",
                    "a technique parameter with no level axis (使用秘技后，下一次战斗开始时黑塔攻击力提高40%，持续3回合。); the column it matched "
                            + "(talent(4) #2 0.25/0.4/0.475) is a different clause: 命值百分比小于等于#1[i]%时，黑塔发动追加攻击，对敌方全体造成等同于黑塔#2[i]%攻击力的冰属"),
            Map.entry("1101 eidolon2_speed_on_skill_target MODIFY_ATTR percent=0.3",
                    "an Eidolon parameter with no level axis (eidolons.json rank 2 param [0.3]); the column it matched "
                            + "(talent(4) #1 0.15/0.3/0.375) is a different clause: 施放普攻后，布洛妮娅的下一次行动提前#1[i]%。"),
            Map.entry("1106 eidolon6_extra_damage_on_a_debuffed_target DAMAGE percent=0.4",
                    "an Eidolon parameter with no level axis (eidolons.json rank 6 param [0.4]); the column it matched "
                            + "(ultra(3) #2 0.3/0.4/0.45) is a different clause: 同于佩拉#4[i]%攻击力的冰属性伤害。 【通解】状态下，敌方目标防御力降低#2[i]%，持续#3["),
            Map.entry("1108 talent_windtorn APPLY_DOT percent=0.52",
                    "the number IS talent(4) #2 0.2/0.52/0.65 (the clause: 化状态，持续#3[i]回合。 "
                            + "风化状态下，敌方目标每回合开始时受到等同于桑博#2[i]%攻击力的风属), but MODIFY_RULE effect_percent_scale multiplies a literal where a "
                            + "row share is ADDED (AGENT item 27), so reading the row would change the result"),
            Map.entry("1112 eidolon1_executed_on_debt_target MODIFY_ATTR percent=0.25",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.25, 2]); the column it matched "
                            + "(ultra(3) #2 0.125/0.25/0.3125) is a different clause: 使账账进入【涨幅惊人！】状态，伤害倍率提高#1[i]%，暴击伤害提高#2[i]%，且当陷入【"),
            Map.entry("1204 eidolon1_the_splash_grows_by_a_quarter DAMAGE percent=0.66",
                    "the number IS talent(4) #2 0.33/0.66/0.825 (the clause: "
                            + "]段攻击段数，行动时发动追加攻击，每段攻击对随机敌方单体造成等同于景元攻击力#2[i]%的雷属性伤害), but the caster is the summon and a skill / "
                            + "damage_param read resolves against the caster, which has no such row"),
            Map.entry("1204 the_lord_strikes_on_its_turn DAMAGE percent=0.66",
                    "the number IS talent(4) #2 0.33/0.66/0.825 (the clause: "
                            + "]段攻击段数，行动时发动追加攻击，每段攻击对随机敌方单体造成等同于景元攻击力#2[i]%的雷属性伤害), but the caster is the summon and a skill / "
                            + "damage_param read resolves against the caster, which has no such row"),
            Map.entry("1205 technique_opening_aoe DAMAGE percent=0.4",
                    "a technique parameter with no level axis (立即攻击敌人，进入战斗后消耗等同于刃生命上限20%的生命值，同时对敌方全体造成等同于刃生命上限40%的风属性伤害。…); "
                            + "the column it matched (skill(2) #4 0.12/0.4/0.54) is a different clause: 【地狱变】状态。 "
                            + "处于【地狱变】状态时无法施放战技，同时使自身造成的伤害提高#4[i]%，普攻【支离"),
            Map.entry("1209 eidolon1_extra_hit_on_a_frozen_target DAMAGE percent=0.6",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.6]); the column it matched "
                            + "(talent(4) #3 0.5/0.6/0.65) is a different clause: 自身提高#1[f1]%暴击率和#2[i]%暴击伤害。对敌方目标施放攻击后，有#3[i]%的固定概率发"),
            Map.entry("1215 eidolon2_skill MODIFY_ATTR percent=0.2",
                    "an Eidolon parameter with no level axis (eidolons.json rank 2 param [0.2, 1]); the column it matched "
                            + "(ultra(3) #3 0.15/0.2/0.225) is a different clause: 使指定我方单体速度提高，提高数值等同于寒鸦速度的#3[f1]%，并使该目"),
            Map.entry("1218 talent_ashen_roast_and_burn APPLY_DOT percent=1.8",
                    "the number IS talent(4) #6 0.9/1.8/2.25 (the clause: "
                            + "处于【烬煨】状态时，也会被视为同时陷入了灼烧状态，每回合开始时受到等同于椒丘#6[i]%攻击力的火属), but MODIFY_RULE effect_percent_scale multiplies a "
                            + "literal where a row share is ADDED (AGENT item 27), so reading the row would change the result"),
            Map.entry("1218 talent_ashen_roast_and_burn_at_eidolon_six APPLY_DOT percent=1.8",
                    "the number IS talent(4) #6 0.9/1.8/2.25 (the clause: "
                            + "处于【烬煨】状态时，也会被视为同时陷入了灼烧状态，每回合开始时受到等同于椒丘#6[i]%攻击力的火属), but MODIFY_RULE effect_percent_scale multiplies a "
                            + "literal where a row share is ADDED (AGENT item 27), so reading the row would change the result"),
            Map.entry("1224 eidolon1_she_is_faster_while_a_master_stands MODIFY_ATTR percent=0.1",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.1]); the column it matched "
                            + "(skill(2) #1 0.06/0.1/0.12) is a different clause: 使除自身以外的我方指定单体成为【师父】，【师父】的速度提高#1[f1]%。仅战技最"),
            Map.entry("1307 eidolon1_fire_resist_for_burn MODIFY_ATTR percent=0.25",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.25]); the column it matched "
                            + "(ultra(3) #3 0.15/0.25/0.3) is a different clause: 状态，持续#2[i]回合。 【揭露】状态下，敌方目标自身回合内受到的伤害提高#3[i]%，且当敌方目"),
            Map.entry("1307 eidolon1_physical_resist_for_bleed MODIFY_ATTR percent=0.25",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.25]); the column it matched "
                            + "(ultra(3) #3 0.15/0.25/0.3) is a different clause: 状态，持续#2[i]回合。 【揭露】状态下，敌方目标自身回合内受到的伤害提高#3[i]%，且当敌方目"),
            Map.entry("1307 eidolon1_thunder_resist_for_shock MODIFY_ATTR percent=0.25",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.25]); the column it matched "
                            + "(ultra(3) #3 0.15/0.25/0.3) is a different clause: 状态，持续#2[i]回合。 【揭露】状态下，敌方目标自身回合内受到的伤害提高#3[i]%，且当敌方目"),
            Map.entry("1307 eidolon1_wind_resist_for_windshear MODIFY_ATTR percent=0.25",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.25]); the column it matched "
                            + "(ultra(3) #3 0.15/0.25/0.3) is a different clause: 状态，持续#2[i]回合。 【揭露】状态下，敌方目标自身回合内受到的伤害提高#3[i]%，且当敌方目"),
            Map.entry("1308 eidolon6_ultimates_pierce_further MODIFY_ATTR percent=0.2",
                    "an Eidolon parameter with no level axis (eidolons.json rank 6 param [0.2]); the column it matched "
                            + "(talent(4) #2 0.1/0.2/0.25) is a different clause: 激活终结技。终结技期间可无视弱点属性削减敌方韧性，并使敌方全体全属性抗性降低#2[i]%，持续至终结"),
            Map.entry("1309 eidolon4_party_effect_resistance_while_concerto MODIFY_ATTR percent=0.5",
                    "an Eidolon parameter with no level axis (eidolons.json rank 4 param [0.5]); the column it matched "
                            + "(skill(2) #1 0.25/0.5/0.625) is a different clause: 使我方全体造成的伤害提高#1[i]%，持续#2["),
            Map.entry("1310 eidolon6_combustion_fire_penetration MODIFY_ATTR percent=0.2",
                    "an Eidolon parameter with no level axis (eidolons.json rank 6 param [0.2, 0.5]); the column it matched "
                            + "(ultra(3) #1 0.1/0.2/0.25) is a different clause: 身弱点击破效率提高#2[i]%、使敌方目标受到装甲「萨姆」造成的击破伤害提高#1[f1]%，持续至本"),
            Map.entry("1313 eidolon2_the_beatified_deal_more MODIFY_ATTR percent=0.3",
                    "an Eidolon parameter with no level axis (eidolons.json rank 2 param [0.3, 2]); the column it matched "
                            + "(ultra(3) #2 0.12/0.3/0.39) is a different clause: 目标及其召唤物成为【蒙福者】，【蒙福者】的暴击伤害提高，提高数值等同于星期日#2[f1]%暴击伤害+"),
            Map.entry("1313 technique_first_ally_ability_grants_the_share MODIFY_ATTR percent=0.5",
                    "a technique parameter with no level axis (…星期日首次对我方目标施放技能时，使目标造成的伤害提高50%，持续2回合。); the column it matched "
                            + "(skill(2) #4 0.25/0.5/0.625) is a different clause: 其造成的伤害提高#2[i]%，若目标拥有召唤物，则造成的伤害提高效果额外提高#4[i]%，持续#3["),
            Map.entry("1317 talent_break_damage_taken MODIFY_DAMAGE_TAKEN percent=0.5",
                    "the column it matched (talent(4) #5 0.25/0.5/0.625) is a different clause: "
                            + "弱点属性削减#4[i]点韧性，并消耗所有充能，每点充能使本次击破伤害倍率提高#5[i]%，并使无视弱 — but the rule quotes the document as 使敌方目标受到的击破伤害提高 "
                            + "0.5% while the effect is percent 0.5, so the unit is unverified"),
            Map.entry("1402 eidolon1_threaded_target_takes_more MODIFY_DAMAGE_TAKEN percent=0.15",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.15, 20]); the column it matched "
                            + "(ultra(3) #1 0.1/0.15/0.175) is a different clause: 至高之姿】状态下，阿格莱雅获得衣匠忆灵天赋的速度提高层数，每层使自身速度提高#1[f1]%，普通攻击"),
            Map.entry("1402 eidolon1_technique_thread_takes_more MODIFY_DAMAGE_TAKEN percent=0.15",
                    "the same rank-1 Eidolon parameter (eidolons.json rank 1 param [0.15, 20]); the column it matched "
                            + "(ultra(3) #1 0.1/0.15/0.175) is a different clause: the technique's thread vulnerability"),
            Map.entry("1402 eidolon6_her_joint_attack_thirty_percent BOOST_DAMAGE percent=0.3",
                    "an Eidolon parameter with no level axis (eidolons.json rank 6 param [0.2, 0.1, 0.3, 0.6]); the column "
                            + "it matched (talent(4) #1 0.12/0.3/0.39) is a different clause: the sixth Eidolon boosts 连携攻击 "
                            + "伤害, not the talent's 30% additional damage"),
            Map.entry("1402 eidolon6_garmentmaker_joint_attack_thirty_percent BOOST_DAMAGE percent=0.3",
                    "an Eidolon parameter with no level axis (eidolons.json rank 6 param [0.2, 0.1, 0.3, 0.6]); the column "
                            + "it matched (talent(4) #1 0.12/0.3/0.39) is a different clause: the sixth Eidolon boosts 连携攻击 "
                            + "伤害, not the talent's 30% additional damage"),
            Map.entry("1404 bloodfeud_survives_a_lethal_blow_and_ends HEAL percent=0.5",
                    "the document states 【血仇】状态期间，万敌**受到致命攻击时不会陷入无法战斗状态，但会清空充能退出【血仇】状态**并回复等同于自身 **50%** 生命上限的生命值; the column "
                            + "it matched (skill(2) #2 0.25/0.5/0.625) is a different clause: "
                            + "等同于万敌#1[i]%生命上限的虚数属性伤害，同时对其相邻目标造成等同于万敌#2[i]%生命上限的虚"),
            Map.entry("1404 eidolon6_enters_bloodfeud_at_once MODIFY_ATTR percent=0.5",
                    "the document states 进入战斗时立刻进入【血仇】状态且【弑神登神】所需的充能值降低至100点。 — its _note records: f: 血仇`，与天赋进状态那一条**逐字同形** "
                            + "✓：进入【血仇】就是「状态 + 它的 +50% 生命上限」两件事，只写状态会让 E6 的【血仇】比天赋的弱一半 ✗）。⚠ 天赋那条有; the column it matched (skill(2) #2 "
                            + "0.25/0.5/0.625) is a different clause: 等同于万敌#1[i]%生命上限的虚数属性伤害，同时对其相邻目标造成等同于万敌#2[i]%生命上限的虚"),
            Map.entry("1404 talent_enters_bloodfeud_at_a_hundred MODIFY_ATTR percent=0.5",
                    "the document states **充能达到 100 时消耗 100 点充能进入【血仇】状态**并回复等同于万敌 **15%** 生命上限的生命值，同时**行动提前 100%** — its "
                            + "_note records: 层拼法 ✗）。 ⭐ 2026-10-02：**状态内的生命上限** ✓（`HEALTH +50%` ✓ ⾋ `buff: \"血仇\"` 绑定 ✓）—— ⚠ **“防御力保持为 "
                            + "0”仍登记; the column it matched (skill(2) #2 0.25/0.5/0.625) is a different clause: "
                            + "等同于万敌#1[i]%生命上限的虚数属性伤害，同时对其相邻目标造成等同于万敌#2[i]%生命上限的虚"),
            Map.entry("1405 eidolon4_attack MODIFY_ATTR percent=0.3",
                    "an Eidolon parameter with no level axis (eidolons.json rank 4 param [0.3, 2, 2]); the column it matched "
                            + "(talent(4) #1 0.18/0.3/0.36) is a different clause: 方目标陷入【质性揭露】状态。那刻夏对处于【质性揭露】状态的目标造成的伤害提高#1[i]%，此外对其施"),
            Map.entry("1405 eidolon6_his_damage_is_one_point_three BOOST_DAMAGE percent=0.3",
                    "a conversion of the sentence (130 percent written as +30 percent); the column it matched (talent(4) #1 "
                            + "0.18/0.3/0.36) is a different clause: 方目标陷入【质性揭露】状态。那刻夏对处于【质性揭露】状态的目标造成的伤害提高#1[i]%，此外对其施"),
            Map.entry("1409 technique_heals_and_raises_max_hp HEAL amount=600.0",
                    "a technique parameter with no level axis (its _note records: `BATTLE_START` + 该条件 ✓。数值取 140907 "
                            + "的唯一一行（0.3/600/0.2/2）✓；生命上限走 `MODIFY_ATTR HEALTH`（与雨过天晴同一条路); the column it matched (ultra(3) #4 "
                            + "150/600/768.75) is a different clause: 回合数减1。处于【雨过天晴】状态时，我方全体目标生命上限提高#3[f1]%+#4[i]点。"),
            Map.entry("1409 technique_heals_and_raises_max_hp HEAL percent=0.3",
                    "a technique parameter with no level axis (its _note records: ，所以挂 `BATTLE_START` + 该条件 ✓。数值取 140907 "
                            + "的唯一一行（0.3/600/0.2/2）✓；生命上限走 `MODIFY_ATTR HEALTH`（与雨过天晴); the column it matched (ultra(3) #3 "
                            + "0.15/0.3/0.375) is a different clause: 每回合开始时持续回合数减1。处于【雨过天晴】状态时，我方全体目标生命上限提高#3[f1]%+#4[i"),
            Map.entry("1410 eidolon4_zone_lowers_all_resistance MODIFY_ATTR percent=0.2",
                    "an Eidolon parameter with no level axis (eidolons.json rank 4 param [0.2]); the column it matched "
                            + "(skill(2) #3 0.1/0.2/0.25) is a different clause: 有#2[i]%的基础概率使敌方全体受到的伤害提高#3[i]%，持续#4["),
            Map.entry("1413 talent_memosprite_damage_enemy_count_2 BOOST_DAMAGE percent=0.3",
                    "a conversion of the sentence (130 percent written as +30 percent); the column it matched (ultra(3) #4 "
                            + "0.15/0.3/0.375) is a different clause: 上限的冰属性伤害，并使长夜月进入【至暗之谜】状态，期间敌方全体受到的伤害提高#4[i]%，长夜月和忆"),
            Map.entry("1414 eidolon6_comrade_makes_every_enemy_take_more_damage MODIFY_DAMAGE_TAKEN percent=0.2",
                    "an Eidolon parameter with no level axis (eidolons.json rank 6 param [0.2, 3.3, 0.12]); the column it "
                            + "matched (skill #... ) is a different clause; this is 「使敌方全体受到的伤害提高20%」."),
            Map.entry("1414 eidolon6_technique_comrade_makes_every_enemy_take_more_damage MODIFY_DAMAGE_TAKEN percent=0.2",
                    "the same Eidolon-6 constant (eidolons.json rank 6 param #1 = 0.2) re-applied on the technique-granted "
                            + "Bondmate's BATTLE_START path; not a skill row."),
            Map.entry("1501 eidolon6_all_type_res_penetration MODIFY_ATTR percent=0.2",
                    "an Eidolon parameter with no level axis (eidolons.json 1501 rank 6 param [1, 40, 0.2]) - "
                            + "the clause is 「全属性抗性穿透提高20%」; the column it matched (talent(4) / ultra(3)) "
                            + "is a different clause, not this constant"),
            Map.entry("1502 eidolon1_elation_damage_ignores_part_of_defence MODIFY_ATTR percent=0.2",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.2, 40]); the column it matched "
                            + "(talent(4) #1 0.1/0.2/0.25) is a different clause: 使我方目标施放攻击后触发【大吉大利】效果，对随机1个击中的目标额外造成1次#1[f1]%的对应属性"),
            Map.entry("1503 eidolon1_raises_elation_at_4_elation_allies MODIFY_ATTR percent=0.6",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.1, 0.2, 0.6, 0.5, 2]); the column "
                            + "it matched (ultra(3) #2 0.3/0.6/0.75) is a different clause: "
                            + "若【美学底本】为「欢愉」命途，则强化为【行笔，幻造星月】，且攻击后，额外造成#2[i]%的冰属性欢愉"),
            Map.entry("1512 eidolon6_doubles_the_memosprites_skill_damage BOOST_DAMAGE percent=1.0",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.11, 0.0009999999, 1, 0.5]); the "
                            + "column it matched (skill(2) #1 0.5/1/1.25) is a different clause: "
                            + "晴空乐手」贝茜。若任意「晴空乐手」已在场，为其回复等同于「晴空乐手」生命上限#1[i]%的生命值，并"),
            Map.entry("8003 eidolon1_enhanced_basic_adds_defence_damage DAMAGE percent=0.5",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.25, 0.5]); the column it matched "
                            + "(skill(2) #1 0.4/0.5/0.55) is a different clause: 施放战技后，开拓者受到的伤害降低#1[i]%并叠加1层【"),
            Map.entry("8004 eidolon1_enhanced_basic_adds_defence_damage DAMAGE percent=0.5",
                    "an Eidolon parameter with no level axis (eidolons.json rank 1 param [0.25, 0.5]); the column it matched "
                            + "(skill(2) #1 0.4/0.5/0.55) is a different clause: 施放战技后，开拓者受到的伤害降低#1[i]%并叠加1层【"),
            Map.entry("8009 trace_quick_joy_step_1600 MODIFY_ATTR percent=0.3",
                    "a trace bracket, and traces are not leveled (…每超过200点攻击力…提高10.00%… — its _note records: 第 3 档（1600–1799 "
                            + "⇒ +30%）✓。); the column it matched (talent(4) #3 0.15/0.3/0.375) is a different clause: 量并获得#2[i]个笑点。 "
                            + "开拓者持有【好活当赏】时，战技对敌方全体额外造成#3[i]%的雷属性欢愉"),
            Map.entry("8009 trace_quick_joy_step_2000 MODIFY_ATTR percent=0.5",
                    "a trace bracket, and traces are not leveled (…每超过200点攻击力…提高10.00%… — its _note records: 第 5 档（2000–2199 "
                            + "⇒ +50%）✓。); the column it matched (ultra(3) #1 0.3/0.5/0.6) is a different clause: "
                            + "获得#6[i]个笑点，使指定我方单体暴击伤害提高#1[i]%，持续#2["),
            Map.entry("8010 trace_quick_joy_step_1600 MODIFY_ATTR percent=0.3",
                    "a trace bracket, and traces are not leveled (…每超过200点攻击力…提高10.00%… — its _note records: 第 3 档（1600–1799 "
                            + "⇒ +30%）✓。); the column it matched (talent(4) #3 0.15/0.3/0.375) is a different clause: 量并获得#2[i]个笑点。 "
                            + "开拓者持有【好活当赏】时，战技对敌方全体额外造成#3[i]%的雷属性欢愉"),
            Map.entry("8010 trace_quick_joy_step_2000 MODIFY_ATTR percent=0.5",
                    "a trace bracket, and traces are not leveled (…每超过200点攻击力…提高10.00%… — its _note records: 第 5 档（2000–2199 "
                            + "⇒ +50%）✓。); the column it matched (ultra(3) #1 0.3/0.5/0.6) is a different clause: "
                            + "获得#6[i]个笑点，使指定我方单体暴击伤害提高#1[i]%，持续#2[")
    );

    /**
     * Every suspect that is NOT decided: the document states the number and that number IS the skill's own parameter
     * at Lv10, so the literal freezes a row that moves with the level. Each line names the clause it matches.
     *
     * <p>This is the backlog the old {@code BASELINE} number hid: it counted these among the rest and called them a
     * ceiling. Reading the row is a CONTENT change, so they are listed here rather than silently excused - and the
     * list cannot rot, because {@link #theListsDoNotRot()} fails when a line stops being a suspect.
     */
    private static final Map<String, String> UNRESOLVED = Map.ofEntries(
            Map.entry("1101 skill_effect_2 MODIFY_ATTR percent=0.66",
                    "the document states 解除指定我方单体的1个负面效果，并使该目标立即行动，造成的伤害提高#1[i]%，持续#3[i]回合。 — its _note records: th on the "
                            + "aimed ally (`target: \"target\"`). ⚠ 0.66 is written here because MODIFY_ATTR takes a and that number IS "
                            + "skill(2) #1 0.33/0.66/0.825, whose clause reads 解除指定我方单体的1个负面效果，并使该目标立即行动，造成的伤害提高#1[i]%，持续#3[ — the "
                            + "literal freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1101 ult_party_attack MODIFY_ATTR percent=0.55",
                    "the document states 使我方全体攻击力提高55%…持续2回合 and that number IS ultra(3) #1 0.33/0.55/0.66, whose clause "
                            + "reads 使我方全体攻击力提高#1[i]%，同时提高等 — the literal freezes a row that moves with the level (max_level 15): read "
                            + "it, or record why not"),
            Map.entry("1101 ult_party_crit_damage MODIFY_ATTR percent=0.16",
                    "the document states 同时提高等同于布洛妮娅16.00%暴击伤害+20.00%的暴击伤害，持续2回合 and that number IS ultra(3) #2 "
                            + "0.12/0.16/0.18, whose clause reads 使我方全体攻击力提高#1[i]%，同时提高等同于布洛妮娅#2[f1]%暴击伤害+ — the literal freezes a row "
                            + "that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1109 talent_followup_against_burning DAMAGE percent=1.0",
                    "the document states 攻击处于灼烧状态的敌方目标时，追加1次等同于虎克100%攻击力的火属性附加伤害，并额外恢复5点能量。 and that number IS talent(4) #1 "
                            + "0.5/1/1.25, whose clause reads 攻击处于灼烧状态的敌方目标时，追加1次等同于虎克#1[i]%攻击力的火属 — the literal freezes a row that "
                            + "moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1112 numby_strikes_a_debt_marked_target DAMAGE percent=1.5",
                    "the document states …行动时发动追加攻击，对陷入【负债证明】状态下的敌方单体造成等同于托帕150%攻击力的火属性伤害。 and that number IS talent(4) #2 "
                            + "0.75/1.5/1.875, whose clause reads 点速度，行动时发动追加攻击，对陷入【负债证明】状态下的敌方单体造成等同于托帕#2[i]%攻击力的火属 — the literal "
                            + "freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1202 ult_energy_and_boost MODIFY_ATTR percent=0.5",
                    "the document states 为指定我方单体恢复50点能量，同时使目标造成的伤害提高50%，持续2回合。 and that number IS ultra(3) #3 0.2/0.5/0.65, "
                            + "whose clause reads 为指定我方单体恢复#1[i]点能量，同时使目标造成的伤害提高#3[i]%，持续#2[ — the literal freezes a row that moves "
                            + "with the level (max_level 15): read it, or record why not"),
            Map.entry("1210 eidolon6_the_firekiss_caps_at_four MODIFY_DAMAGE_TAKEN percent=0.07",
                    "the document states 使【吞火】的可叠加层数增加1层。 and that number IS talent(4) #4 0.04/0.07/0.085, whose clause reads "
                            + "#1[i]%的基础概率陷入【吞火】状态，【吞火】状态下敌方目标受到的伤害提高#4[f1]%，持续#5 — the literal freezes a row that moves with the level "
                            + "(max_level 15): read it, or record why not"),
            Map.entry("1210 talent_firekiss_on_burn_tick MODIFY_DAMAGE_TAKEN percent=0.07",
                    "the document states 桂乃芬在场时，敌方受到的灼烧状态触发伤害后，有100%的基础概率陷入【吞火】状态，【吞火】状态下敌方目标受到的伤害提高7.00%，持续3回合，最多叠加3层。 and "
                            + "that number IS talent(4) #4 0.04/0.07/0.085, whose clause reads "
                            + "#1[i]%的基础概率陷入【吞火】状态，【吞火】状态下敌方目标受到的伤害提高#4[f1]%，持续#5 — the literal freezes a row that moves with the level "
                            + "(max_level 15): read it, or record why not"),
            Map.entry("1215 ult_blessing MODIFY_ATTR percent=0.2",
                    "the document states 使指定我方单体速度提高，提高数值等同于寒鸦速度的20.00%，并使该目标攻击力提高60%，持续2回合。 and that number IS ultra(3) #3 "
                            + "0.15/0.2/0.225, whose clause reads 使指定我方单体速度提高，提高数值等同于寒鸦速度的#3[f1]%，并使该目 — the literal freezes a row that "
                            + "moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1215 ult_blessing MODIFY_ATTR percent=0.6",
                    "the document states 使指定我方单体速度提高，提高数值等同于寒鸦速度的20.00%，并使该目标攻击力提高60%，持续2回合。 and that number IS ultra(3) #1 "
                            + "0.36/0.6/0.72, whose clause reads 方单体速度提高，提高数值等同于寒鸦速度的#3[f1]%，并使该目标攻击力提高#1[i]%，持续#2[ — the literal "
                            + "freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1221 talent_counter_on_being_hit DAMAGE percent=1.2",
                    "the document states "
                            + "当云璃受到敌方目标攻击后，额外恢复15点能量，并立即向攻击者发起反击，对其造成等同于云璃120%攻击力的物理属性伤害，对其相邻目标造成等同于云璃60%攻击力的物理属性伤害。若不存在可反击的目标，则反击敌方随机目标。 "
                            + "and that number IS talent(4) #1 0.6/1.2/1.5, whose clause reads "
                            + "攻击后，额外恢复#3[i]点能量，并立即向攻击者发起反击，对其造成等同于云璃#1[i]%攻击力的物理 — the literal freezes a row that moves with the level "
                            + "(max_level 15): read it, or record why not"),
            Map.entry("1224 talent_seven_charges_empower_her MODIFY_ATTR percent=0.8",
                    "the document states 充能大于等于7点时，三月七立即行动，造成的伤害提高80%，普攻得到强化且无法施放战技。 and that number IS talent(4) #2 "
                            + "0.4/0.8/1, whose clause reads 得最多1点充能。 充能大于等于#1[i]点时，三月七立即行动，造成的伤害提高#2[i]%，普攻得到强 — the literal freezes a "
                            + "row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1301 battle_start MODIFY_DAMAGE_TAKEN percent=0.12",
                    "the document states …与处于特殊领域内的敌人进入战斗后，使敌方全体陷入【酩酊】状态，持续2回合，并对敌方全体造成等同于加拉赫50%攻击力的火属性伤害。 — its _note "
                            + "records: **2026-09-28 补齐**：同句前一半「【酩酊】使目标**受到的击破伤害**提高 12%」也已写出 —— 用 `MODIFY_DAMAGE_TAKEN` 的新可选字段 `dam "
                            + "and that number IS talent(4) #1 0.06/0.12/0.15, whose clause reads 【酩酊】使目标受到的击破伤害提高#1[f1]%。陷入【酩 — the "
                            + "literal freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1301 ult_tipsy MODIFY_DAMAGE_TAKEN percent=0.12",
                    "the document states 使敌方全体陷入【酩酊】状态，持续2回合，同时对敌方全体造成等同于加拉赫150%攻击力的火属性伤害… — its _note records: **2026-09-28 "
                            + "补齐**：同句前一半「【酩酊】使目标**受到的击破伤害**提高 12%」也已写出 —— 用 `MODIFY_DAMAGE_TAKEN` 的新可选字段 `dam and that number IS "
                            + "talent(4) #1 0.06/0.12/0.15, whose clause reads 【酩酊】使目标受到的击破伤害提高#1[f1]%。陷入【酩 — the literal freezes a row "
                            + "that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1303 skill_overtone_boosts_the_party_damage MODIFY_ATTR percent=0.32",
                    "the document states 当阮•梅拥有【弦外音】时，我方全体伤害提高32.00%… and that number IS skill(2) #1 0.16/0.32/0.4, whose "
                            + "clause reads 阮•梅每回合开始时持续回合数减1。当阮•梅拥有【弦外音】时，我方全体伤害提高#1[f1]%，弱点击破 — the literal freezes a row that moves "
                            + "with the level (max_level 15): read it, or record why not"),
            Map.entry("1303 ult_zone_all_type_res_pen MODIFY_ATTR percent=0.25",
                    "the document states 阮•梅展开结界，持续2回合，自身每回合开始时结界持续回合数减1。处于结界中时我方全体全属性抗性穿透提高25.00% and that number IS "
                            + "ultra(3) #1 0.15/0.25/0.3, whose clause reads 自身每回合开始时结界持续回合数减1。 处于结界中时我方全体全属性抗性穿透提高#1[f1]%，且攻击后 — the "
                            + "literal freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1304 eidolon4_raises_defence_and_adds_three_hits DAMAGE percent=0.25",
                    "the document states 触发天赋的追加攻击时，会先使砂金防御力提高40%，持续2回合，并使天赋的追加攻击额外增加3段攻击段数。 and that number IS talent(4) #3 "
                            + "0.125/0.25/0.3125, whose clause reads 金消耗7点充能发动#2[i]段追加攻击，每段攻击对随机敌方单体造成等同于砂金#3[i]%防御力的虚数 — the literal "
                            + "freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1304 talent_seven_points_fire_the_follow_up DAMAGE percent=0.25",
                    "the document states 【盲注】达到7点后，砂金消耗7点充能发动7段追加攻击，每段攻击对随机敌方单体造成等同于砂金25%防御力的虚数属性伤害，【盲注】上限10点。 and that "
                            + "number IS talent(4) #3 0.125/0.25/0.3125, whose clause reads "
                            + "金消耗7点充能发动#2[i]段追加攻击，每段攻击对随机敌方单体造成等同于砂金#3[i]%防御力的虚数 — the literal freezes a row that moves with the level "
                            + "(max_level 15): read it, or record why not"),
            Map.entry("1304 talent_wager_lifts_the_holders_effect_resistance MODIFY_ATTR percent=0.5",
                    "the document states 持有【坚垣筹码】的我方单体效果抵抗提高50.00%… and that number IS talent(4) #4 0.25/0.5/0.625, whose "
                            + "clause reads 持有【坚垣筹码】的我方单体效果抵抗提高#4[f1]%，并在受到 — the literal freezes a row that moves with the level "
                            + "(max_level 15): read it, or record why not"),
            Map.entry("1307 ult_epiphany_raises_damage_taken MODIFY_DAMAGE_TAKEN percent=0.25",
                    "the document states 【揭露】状态下，敌方目标自身回合内受到的伤害提高25%… and that number IS ultra(3) #3 0.15/0.25/0.3, whose "
                            + "clause reads 状态，持续#2[i]回合。 【揭露】状态下，敌方目标自身回合内受到的伤害提高#3[i]%，且当敌方目 — the literal freezes a row that moves "
                            + "with the level (max_level 15): read it, or record why not"),
            Map.entry("1308 ult_lowers_all_resistance_for_its_duration MODIFY_ATTR percent=0.2",
                    "the document states …终结技期间可无视弱点属性削减敌方韧性，并使敌方全体全属性抗性降低20%，持续至终结技结束。 and that number IS talent(4) #2 "
                            + "0.1/0.2/0.25, whose clause reads 激活终结技。终结技期间可无视弱点属性削减敌方韧性，并使敌方全体全属性抗性降低#2[i]%，持续至终结 — the literal "
                            + "freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1314 collector_attack_deals_extra DAMAGE percent=0.25",
                    "the document states 【收债人】施放攻击后，对每个击中的敌方目标造成1次等同于翡翠25%攻击力的量子属性附加伤害 and that number IS skill(2) #3 "
                            + "0.15/0.25/0.3, whose clause reads 4[i]回合。 【收债人】施放攻击后，对每个击中的敌方目标造成1次等同于翡翠#3[i]%攻击力的量子 — the literal "
                            + "freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1314 technique_fifteen_goods MODIFY_ATTR percent=0.024",
                    "the document states 进入战斗后…立即获得15层【当品】 — its _note records: nent` 同名 ❌ 不具名 ✓ ⇒ **后者替换前者** ✓ ⇒ 结果是\"当前层数 × "
                            + "2.4%\" ✓）。⚠ **登记（同文件）**：① 行迹「**绝当品**：天赋中**每层**【当品 and that number IS talent(4) #1 0.012/0.024/0.03, whose "
                            + "clause reads 发动天赋的追加攻击时立即获得#4[i]层【当品】，每层【当品】使暴击伤害提高#1[f1]%，最多叠加 — the literal freezes a row that moves "
                            + "with the level (max_level 15): read it, or record why not"),
            Map.entry("1314 trace_reverse_repo_one_goods MODIFY_ATTR percent=0.024",
                    "the document states 在敌方目标进入战斗时，翡翠获得1层【当品】 — its _note records: R CRIT_ATTACK scale: self_stacks:当品 "
                            + "percent: 0.024` ✓ —— **放在加层之后** ✓ ⇒ 读到的层数**包含刚加的这些** ✓；⭐ 这里 and that number IS talent(4) #1 "
                            + "0.012/0.024/0.03, whose clause reads 发动天赋的追加攻击时立即获得#4[i]层【当品】，每层【当品】使暴击伤害提高#1[f1]%，最多叠加 — the literal "
                            + "freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("1407 ult_opens_the_nether_realm MODIFY_ATTR percent=0.2",
                    "the document states 召唤忆灵死龙使其行动提前100%，同时展开境界【遗世冥域】，使敌方全体全属性抗性降低20%…死龙3个回合后或生命值为0时消失，同时解除境界【遗世冥域】。 and "
                            + "that number IS ultra(3) #4 0.1/0.2/0.25, whose clause reads "
                            + "死龙使其行动提前100%，同时展开境界【遗世冥域】，使敌方全体全属性抗性降低#4[i]%，若遐蝶持有 — the literal freezes a row that moves with the level "
                            + "(max_level 15): read it, or record why not"),
            Map.entry("1407 technique_wakes_the_dragon_and_opens_the_realm MODIFY_ATTR percent=0.2",
                    "the technique opens the same Netherland with all-type RES -20% for 3 turns; the 20% is not a "
                            + "technique-row slot (the technique row is Lv1 with [0.4, 0.5, 20, 0.3], whose 20 is a "
                            + "duration in seconds), so no level-varying value is frozen: the field's 20% is the same "
                            + "fixed clause as ult_opens_the_nether_realm and its ult(3) #4 row"),
            Map.entry("1502 skill_opens_the_zone MODIFY_ATTR percent=0.2",
                    "the document states 展开结界，持续3回合，自身每回合开始时结界持续回合数减1。 — its _note records: : "
                            + "「self_attr:ELATION_DAMAGE_BOOST」, percent: 0.2, turns: 3, target: 「all_allies」 }` ✓（`self_a and that "
                            + "number IS skill(2) #2 0.1/0.2/0.25, whose clause reads "
                            + "回合数减1。结界持续期间，我方全体目标欢愉度提高，提高数值等同于爻光欢愉度的#2[f1]%，且爻光施 — the literal freezes a row that moves with the level "
                            + "(max_level 15): read it, or record why not"),
            Map.entry("1506 p1506_talent_hidden_becomes_crit MODIFY_ATTR percent=0.004",
                    "the document states 每点【隐藏分】使暴击率提高 0.4%。暴击率达到 100% 后，其余每点【隐藏分】改为使暴击伤害提高 0.8%。 and that number IS "
                            + "talent(4) #4 0.002/0.004/0.005, whose clause reads 得笑点时，「银狼LV.999」获得等量【隐藏分】。每点【隐藏分】使暴击率提高#4[f2]%。暴击率达 — "
                            + "the literal freezes a row that moves with the level (max_level 15): read it, or record why not"),
            Map.entry("8001 eidolon6_talent_also_fires_on_kill MODIFY_ATTR percent=0.2",
                    "the document states 开拓者消灭敌方目标时，也会触发天赋。 — its _note records: 景的测试夹具**不启动战斗**（口径不生效 ⇒ 读行会读到第 1 行），见 AGENT "
                            + "§0.2 第 28 条。 and that number IS talent(4) #1 0.1/0.2/0.25, whose clause reads "
                            + "每次击破敌方目标的弱点后，攻击力提高#1[i]%，该效果最多 — the literal freezes a row that moves with the level (max_level 15): "
                            + "read it, or record why not"),
            Map.entry("8001 talent_atk_on_break MODIFY_ATTR percent=0.2",
                    "the document states 每次击破敌方目标的弱点后，攻击力提高20%，该效果最多叠加2层。 and that number IS talent(4) #1 0.1/0.2/0.25, whose "
                            + "clause reads 每次击破敌方目标的弱点后，攻击力提高#1[i]%，该效果最多 — the literal freezes a row that moves with the level "
                            + "(max_level 15): read it, or record why not"),
            Map.entry("8002 eidolon6_talent_also_fires_on_kill MODIFY_ATTR percent=0.2",
                    "the document states 开拓者消灭敌方目标时，也会触发天赋。 — its _note records: 景的测试夹具**不启动战斗**（口径不生效 ⇒ 读行会读到第 1 行），见 AGENT "
                            + "§0.2 第 28 条。 and that number IS talent(4) #1 0.1/0.2/0.25, whose clause reads "
                            + "每次击破敌方目标的弱点后，攻击力提高#1[i]%，该效果最多 — the literal freezes a row that moves with the level (max_level 15): "
                            + "read it, or record why not"),
            Map.entry("8002 talent_atk_on_break MODIFY_ATTR percent=0.2",
                    "the document states 每次击破敌方目标的弱点后，攻击力提高20%，该效果最多叠加2层。 and that number IS talent(4) #1 0.1/0.2/0.25, whose "
                            + "clause reads 每次击破敌方目标的弱点后，攻击力提高#1[i]%，该效果最多 — the literal freezes a row that moves with the level "
                            + "(max_level 15): read it, or record why not")
    );

    /**
     * The ops whose magnitude is a <b>share of the skill row</b>. Counters are deliberately absent: "gain 1 point of
     * 【气氛值】" or "remove 1 stack" is a COUNT, and a count that happens to equal a Lv10 cell (1 and 2 are everywhere)
     * is a coincidence, not a frozen row - reported, it would push a future reader to bind the counter to a column.
     */
    private static final Set<String> MAGNITUDE_OPS = Set.of(
            "DAMAGE", "HEAL", "SHIELD", "APPLY_DOT", "APPLY_REGEN", "MODIFY_ATTR", "MODIFY_DAMAGE_TAKEN",
            "BOOST_DAMAGE", "TICK_DOT", "APPLY_CONTROL");

    @Test
    public void everySuspectIsAccountedFor() throws Exception {
        List<String> unexplained = suspects().stream()
                .filter(each -> !DECIDED.containsKey(each) && !UNRESOLVED.containsKey(each)).sorted().toList();
        Assertions.assertTrue(unexplained.isEmpty(),
                "a rule froze a level-varying skill row and neither list says why: " + unexplained
                        + " - read the row (percent_from_skill_param / skill + damage_param / a value provider),"
                        + " or register it in DECIDED with the reason it is not a frozen row, or in UNRESOLVED");
    }

    @Test
    public void theListsDoNotRot() throws Exception {
        Set<String> found = Set.copyOf(suspects());
        List<String> stale = Stream.concat(DECIDED.keySet().stream(), UNRESOLVED.keySet().stream())
                .filter(each -> !found.contains(each)).sorted().toList();
        Assertions.assertTrue(stale.isEmpty(),
                "these registered lines are no longer suspects (renamed, deleted, or already reading the row): " + stale
                        + " - a list nobody prunes stops being a statement about the vocabulary");
    }

    @Test
    public void theTwoListsDoNotOverlap() {
        List<String> both = DECIDED.keySet().stream().filter(UNRESOLVED::containsKey).sorted().toList();
        Assertions.assertTrue(both.isEmpty(),
                "these lines claim to be both decided and unresolved: " + both
                        + " - a literal is either excused with a reason, or listed as still to read");
    }

    @Test
    public void theScanSeesTheCorpus() throws Exception {
        List<String> found = suspects();
        Assertions.assertFalse(found.isEmpty(),
                "the scan found no suspect at all - the paths or the JSON index moved");
        Assertions.assertTrue(found.size() >= 40,
                "the scan found only " + found.size() + " suspects, below any reading this guard has taken");
    }

    /**
     * Every literal in a rule's {@code do} that picks a Lv10 row of its character's skill table without saying where it
     * came from.
     *
     * @return {@code cid + " " + ruleId + " " + op + " " + field + "=" + literal}, one entry per frozen row
     * @throws Exception when skills.json, skill_traces.json or the character files cannot be read
     */
    private static List<String> suspects() throws Exception {
        JsonObject skills = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/skills.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        // A trace's numbers are NOT leveled, so a rule that restates one is exact - they must count as "from the data"
        // or every trace constant that happens to equal a skill cell would be reported (1101's 阵地 is one).
        JsonObject traces = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/skill_traces.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        List<String> suspects = new ArrayList<>();

        List<Path> files;
        try (var paths = Files.list(Path.of("src/main/resources/game/characters"))) {
            files = paths.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            String cid = file.getFileName().toString().replace(".json", "");
            JsonElement rows = skills.get(cid);
            if (rows == null || !rows.isJsonObject()) {
                continue;
            }
            JsonObject character;
            try {
                character = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (RuntimeException notAnObject) {
                continue;
            }
            JsonElement rules = character.get("rules");
            if (rules == null || !rules.isJsonArray()) {
                continue;
            }
            List<Column> moving = movingColumns(rows.getAsJsonObject());
            if (moving.isEmpty()) {
                continue;
            }
            for (JsonElement element : rules.getAsJsonArray()) {
                JsonObject rule = element.getAsJsonObject();
                JsonElement doList = rule.get("do");
                if (doList == null || !doList.isJsonArray()) {
                    continue;
                }
                for (JsonElement effectElement : doList.getAsJsonArray()) {
                    JsonObject effect = effectElement.getAsJsonObject();
                    String op = effect.has("op") ? effect.get("op").getAsString() : "";
                    if (!MAGNITUDE_OPS.contains(op) || readsTheRow(effect)) {
                        continue;
                    }
                    for (String field : List.of("percent", "amount")) {
                        JsonElement value = effect.get(field);
                        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                            continue;
                        }
                        double literal = value.getAsDouble();
                        for (Column column : moving) {
                            if (column.picksTheLv10Row(literal) && !traceStates(traces, cid, literal)) {
                                suspects.add(cid + " " + (rule.has("id") ? rule.get("id").getAsString() : "?")
                                        + " " + op + " " + field + "=" + literal);
                                break;
                            }
                        }
                    }
                }
            }
        }
        System.out.println("[skill-row-ratchet] suspects=" + suspects.size() + " decided=" + DECIDED.size() + " unresolved=" + UNRESOLVED.size());
        return suspects;
    }

    /** Whether one of this character's TRACES states this number (traces are not leveled, so restating one is exact). */
    private static boolean traceStates(JsonObject traces, String cid, double literal) {
        JsonElement entries = traces.get(cid);
        if (entries == null || !entries.isJsonArray()) {
            return false;
        }
        for (JsonElement entry : entries.getAsJsonArray()) {
            if (!entry.isJsonObject() || !entry.getAsJsonObject().has("param")) {
                continue;
            }
            JsonElement param = entry.getAsJsonObject().get("param");
            if (!param.isJsonArray()) {
                continue;
            }
            for (JsonElement value : param.getAsJsonArray()) {
                if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                        && Math.abs(value.getAsDouble() - literal) < 1e-9) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A field that already says where its number comes from needs no change. */
    private static boolean readsTheRow(JsonObject effect) {
        return effect.has("skill") || effect.has("damage_param") || effect.has("percent_from_skill_param")
                || effect.has("amount_from_skill_param") || effect.has("value");
    }

    private static List<Column> movingColumns(JsonObject rows) {
        List<Column> columns = new ArrayList<>();
        for (var entry : rows.entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            // Only the four slots a rule can NAME: 8/9/10/12 are the enhanced rows, and there is no SkillType that
            // reaches them, so a number that matches one cannot be replaced by a row-read share at all.
            if (!List.of("1", "2", "3", "4").contains(entry.getKey())) {
                continue;
            }
            JsonElement list = entry.getValue().getAsJsonObject().get("param_list");
            if (list == null || !list.isJsonArray()) {
                continue;
            }
            JsonArray table = list.getAsJsonArray();
            if (table.size() < 3 || !table.get(0).isJsonArray()) {
                continue;
            }
            int width = table.get(0).getAsJsonArray().size();
            for (int col = 0; col < width; col++) {
                List<Double> values = new ArrayList<>();
                for (JsonElement row : table) {
                    if (!row.isJsonArray() || row.getAsJsonArray().size() <= col) {
                        continue;
                    }
                    JsonElement cell = row.getAsJsonArray().get(col);
                    if (cell.isJsonPrimitive() && cell.getAsJsonPrimitive().isNumber()) {
                        values.add(cell.getAsDouble());
                    }
                }
                if (values.size() >= 3) {
                    columns.add(new Column(entry.getKey(), col + 1, values));
                }
            }
        }
        return columns;
    }

    /** One skill-table column, with the three rows that decide whether a literal "picked" Lv10. */
    private record Column(String slot, int number, List<Double> values) {

        boolean picksTheLv10Row(double literal) {
            double low = values.stream().mapToDouble(Double::doubleValue).min().orElse(0);
            double high = values.stream().mapToDouble(Double::doubleValue).max().orElse(0);
            if (high - low < 1e-9) {
                return false;                        // a constant column is not the fault
            }
            double at10 = values.get(Math.min(9, values.size() - 1));
            double first = values.get(0);
            double last = values.get(values.size() - 1);
            return Math.abs(at10 - literal) < 1e-9
                    && Math.abs(first - literal) > 1e-9
                    && Math.abs(last - literal) > 1e-9;
        }
    }
}
