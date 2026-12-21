package com.laosun.aluminium.test.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The same numeric effect written into <b>two different rules</b> of one file.
 *
 * <p><b>What this catches that the other guards do not.</b> {@code ContentDuplicateGuardTest} compares whole rules, so it
 * misses a clause that was copied into a <em>different</em> rule - which is exactly how 1203 Eidolon 1 ended up in both
 * the talent and the technique, and how 1412 Eidolon 1 ended up in the Skill. Those copies carry the right number, the
 * right target and the right duration, so no number-reading judge can see them; only the shape of "this identical effect
 * is stated twice in one file" can.
 *
 * <p><b>Why a baseline instead of zero.</b> The shipped corpus states the same effect twice on purpose far more often
 * than it does by accident: one buff with two trigger events (skill against ultimate), one aura stated once for battle
 * start and once for later arrivals, one sentence whose "or" the DSL cannot express in a single rule. The baseline
 * records every such shape by name, with the reason above it, so a NEW duplicate fails while the known ones stay
 * documented.
 *
 * <p><b>What it reads.</b> Characters, light cones and relic sets. The list used to name {@code lightcones} and
 * {@code relics} as well - neither name has ever existed, so this guard read the characters and nothing else from the
 * day it was written, and nothing asserted that the scan saw anything, so a rename narrowed it in silence.
 * {@link #theScanSeesEveryDirectoryItNames()} pins each directory to a measured floor now, and
 * {@link #theScanCoversEveryDirectoryTheBaselineNames()} pins the other direction: a directory the baseline records
 * shapes in must still be scanned.
 *
 * <p><b>Why the other two directories are in.</b> Widening the scan surfaced 157 more shapes, 142 across 26 light-cone
 * files and 15 across 9 relic sets. They were reviewed one rule group at a time - 38 groups, because a cone states the
 * same buff on each of its five tiers, so one rule pair counts once per tier - and every one is legitimate. The
 * structural reason is measurable: of all 184 shapes, 183 sit on rules that differ in {@code on} or {@code when}, and the
 * last one differs in its eidolon gate, so no baselined pair is indistinguishable. That is the idiom this guard has to
 * tolerate, not the copy-paste it has to catch.
 */
public class SameEffectTwiceGuardTest {

    private static final Path ROOT = Path.of("src/main/resources/game");
    private static final List<String> DIRS = List.of("characters", "light_cones", "relic_sets");

    /**
     * Measured: 97 character files, 172 light cones, 64 relic sets. Below a floor the scan has stopped seeing that
     * directory.
     */
    private static final Map<String, Integer> FEWEST_FILES = Map.of(
            "characters", 90,
            "light_cones", 165,
            "relic_sets", 60);

    /**
     * The shapes that are legitimate, by "directory/file :: effect". Every entry was reviewed by hand and carries its
     * reason in the comment above it. The characters were measured on 2026-11-01; the light cones and the relic sets
     * were reviewed rule group by rule group when the scan was widened to them.
     */
    private static final Map<String, Integer> BASELINE = Map.ofEntries(
            // 1211 白露：行迹「拥有【生息】的角色受到的伤害降低 10%」是**状态自带**的效果，而【生息】有**两个来源**
            // （终结技 ult_rebirth、秘技 technique_invigoration_for_the_whole_party）⇒ 同一条效果必须在两个触发点各给一次。
            // 这正是本类 javadoc 说的「one effect, two triggers」那一族：不是把某条从句抄进了错的规则。
            Map.entry("characters/1211.json :: MODIFY_DAMAGE_TAKEN||-0.1|all_allies|2|false", 2),
            Map.entry("characters/1217.json :: MODIFY_ATTR|SPEED|0.12|all_allies|-|true", 2),
            // 1507: ult_zone_and_thousand_forgings gives the whole party +50% and
            // eidolon4_wan_cui_xin_another_fifty gives it another 50%, so the two layers add to 1.0 rather than
            // one clause having been copied into the wrong rule. Only the eidolon rule carries coexist: true -
            // it has to add to the zone layer instead of replacing it, so the zone layer must not carry it.
            Map.entry("characters/1507.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.5|all_allies|-|true", 2),
            // 1004 瓦尔特：星魂 6「施放战技**或**终结技击中减速目标时…」—— 一句给了两个触发点，`from_category` 只收一个
            // 类别 ⇒ 两条规则各挂一支；效果必须完全相同（同样的 +30% 暴击率 / +60% 暴伤、同样 `instance: true`）。
            Map.entry("characters/1004.json :: MODIFY_ATTR|CRIT_CHANCE|0.3|self|-|true", 2),
            Map.entry("characters/1004.json :: MODIFY_ATTR|CRIT_ATTACK|0.6|self|-|true", 2),
            Map.entry("characters/1301.json :: MODIFY_DAMAGE_TAKEN||0.12|all_enemies|2|false", 2),
            Map.entry("characters/1314.json :: MODIFY_ATTR|CRIT_ATTACK|0.024|self|-|true", 2),
            Map.entry("characters/1314.json :: MODIFY_ATTR|ATTACK|0.005|self|-|true", 3),
            Map.entry("characters/1315.json :: MODIFY_ATTR|BREAKING_EFFECT|0.3|self|2|false", 2),
            Map.entry("characters/1321.json :: MODIFY_ATTR|BREAKING_EFFECT|0.24|other_allies|3|false", 2),
            Map.entry("characters/1408.json :: MODIFY_ATTR|ATTACK|0.5|self|-|true", 2),
            Map.entry("characters/1408.json :: MODIFY_ATTR|CRIT_ATTACK|0.06|self|-|true", 6),
            // 1407 遐蝶：终结技与秘技都展开同一个境界【遗世冥域】，敌方全体全属性抗性降低 20% / 3 回合
            // 是同一句的两个触发点（ULT_CAST 与 BATTLE_START 的秘技），one effect, two triggers.
            Map.entry("characters/1407.json :: MODIFY_ATTR|RESISTANCE_REDUCTION|0.2|all_enemies|3|false", 2),
            // 1402 阿格莱雅：星魂 2「当阿格莱雅或衣匠行动时，使阿格莱雅与衣匠造成的伤害无视目标 14% 防御，最多 3 层」。
            // 「她行动」与「衣匠行动」是同一句话的两个触发点，而条件 DSL 没有析取 ⇒ 两条规则都要给阿格莱雅自己一层；
            // 衣匠那一层也由两个触发点各给一次（她行动给 summon，衣匠行动给 actor）。属于 one effect, two triggers。
            Map.entry("characters/1402.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.14|self|-|true", 2),
            // 1404 万敌：【血仇】的「防御力保持为0」要在两条不同的进入规则里各挂一次
            // （充满100自动进入 / E6战斗开始立即进入），one effect, two triggers.
            Map.entry("characters/1404.json :: MODIFY_ATTR|DEFENCE|-1.0|self|-|true", 2),
            // 1406 赛飞儿：行迹 神行宝鞋 的暴击率两档要在 BATTLE_START 初挂，并在之后每次 SPEED_CHANGED 按当前速度
            // 重新挂上（同值同buff）；初挂与刷新是同一效果的两个触发点，one effect, two triggers.
            Map.entry("characters/1406.json :: MODIFY_ATTR|CRIT_CHANCE|0.25|self|-|true", 2),
            Map.entry("characters/1406.json :: MODIFY_ATTR|CRIT_CHANCE|0.5|self|-|true", 2),
            // 1414 星魂6：同袍在场时全敌易伤+20%。战技建立同袍和秘技开场即带同袍两个入口都给同一效果，
            // buff 名相同故覆盖不叠层，one effect, two triggers.
            Map.entry("characters/1414.json :: MODIFY_DAMAGE_TAKEN||0.2|all_enemies|-|true", 2),
            // 1413 行迹 天黑黑：长夜月与长夜的暴击率+35% 是永久被动。BATTLE_START 对开场长夜挂一次，
            // 长夜在梦技后消失又被重新召唤时由 SUMMONED 的同值规则补回；先摘同名再挂，不叠加，
            // one effect, two triggers.
            Map.entry("characters/1413.json :: MODIFY_ATTR|CRIT_CHANCE|0.35|summon|-|true", 2),
            // 1413 星魂2：长夜月和长夜的暴击伤害+40% 是永久星魂增益。BATTLE_START 给开场长夜，
            // SUMMONED 给每次重新被召唤的长夜；先摘同名再挂，不叠加，one effect, two triggers.
            Map.entry("characters/1413.json :: MODIFY_ATTR|CRIT_ATTACK|0.4|summon|-|true", 2),
            Map.entry("characters/1409.json :: MODIFY_ATTR|DAMAGE_PENETRATION|0.2|all_allies|-|true", 2),
            // 1410 海瑟音：行迹「征服的剑旗」在战斗开始时展开与终结技相同的结界，所以两条减益要在
            // 开场与终结技两个触发点各给一次（one effect, two triggers）。
            Map.entry("characters/1410.json :: MODIFY_ATTR|ATTACK|-0.15|all_enemies|3|false", 2),
            Map.entry("characters/1410.json :: MODIFY_ATTR|DEFENCE|-0.25|all_enemies|3|false", 2),
            Map.entry("characters/1504.json :: MODIFY_ATTR|CRIT_ATTACK|0.8|self|-|true", 2),
            // 1221 云璃：行迹 真刚「施放反击时，云璃的攻击力提高30%，持续1回合」是**一句**，但反击有多个
            // 施放入口（无格挡的天赋反击、格挡替换的【勘破•灭】、格挡到期【勘破•斩】/灼毂替换的【勘破•灭】、
            // 星魂 6 的敌方技能触发、秘技开场【勘破•灭】）；每个入口的规则都要在伤害前加这同一个 +30%。
            // one effect, many triggers。
            Map.entry("characters/1221.json :: MODIFY_ATTR|ATTACK|0.3|self|1|false", 10),
            // 1221 星魂 2「发动反击造成伤害时无视敌方目标20%的防御力」覆盖两族反击：普通天赋反击（damage_type
            // TALENT）与【勘破•斩/灭】（from_category ULTRA）；一句、两个触发面，数值形状必须相同。
            Map.entry("characters/1221.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.2|self|-|true", 2),
            Map.entry("characters/1506.json :: MODIFY_DAMAGE_TAKEN||0.2|all_enemies|-|true", 2),
            Map.entry("characters/1512.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.028|actor|1|false", 2),
            Map.entry("characters/8001.json :: MODIFY_ATTR|ATTACK|0.2|self|-|true", 2),
            Map.entry("characters/8002.json :: MODIFY_ATTR|ATTACK|0.2|self|-|true", 2),
            // 1405 那刻夏：星魂 6 说「留白的 2 种效果都会直接触发，不再依赖队伍数量」⇒ 同一条数值必须既有**带着 Path 条件**
            // 的那条、又有 **E6 无条件**的那条。这正是「one effect, two triggers」，不是抄错了规则。
            // 1210 桂乃芬：星魂 6 把【吞火】的层数上限从 3 提到 4 ⇒ 天赋那条必须有一个 **E6 变体**（max_eidolon: 5 与 min_eidolon: 6
            // 互斥，同一时刻只有一条生效）。两条的易伤形状相同，属于「one effect, two triggers」那一族。
            Map.entry("characters/1210.json :: MODIFY_DAMAGE_TAKEN||0.07|target|3|false", 2),
            // 1110 玲可：战技的软嘲讽条件是「毁灭**或**存护」命途，而 DSL 的条件是 AND、没有「或」⇒ 必须拆成两条各管一个。
            // 同一条数值、两个触发条件，属于「one effect, two triggers」。
            Map.entry("characters/1110.json :: MODIFY_ATTR|AGGRO_ADDED_RATIO|5|target|1|false", 2),
            Map.entry("characters/1405.json :: MODIFY_ATTR|CRIT_ATTACK|1.4|self|-|true", 2),
            Map.entry("characters/1405.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.5|all_allies|-|true", 2),
            // 1223 貊泽：秘技开场 +30% 伤害（2 回合）与星魂 4「施放终结技后 +30% 伤害（2 回合）」是**两句不同的话**，恰好数值相同；
            // 触发点不同（BATTLE_START vs ULT_CAST）、寿命来源也不同（一个来自秘技行，一个来自星魂 4 的参数）。
            Map.entry("characters/1223.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.3|self|2|false", 2),
            // 8003/8004 存护开拓者：星魂 6 的原句是「施放**强化普攻或终结技**后，防御力提高 10%，最多叠加 3 层」——
            // 两个触发点是**同一句话里的「或」**，而 DSL 的条件是 AND、没有「或」⇒ 必须拆成两条，数值当然相同。
            // 与 1110 玲可的软嘲讽（「毁灭或存护」）是同一族：one effect, two triggers。
            Map.entry("characters/8003.json :: MODIFY_ATTR|DEFENCE|0.1|self|-|true", 2),
            Map.entry("characters/8004.json :: MODIFY_ATTR|DEFENCE|0.1|self|-|true", 2),
            // 1306 花火（强化后）：星魂1 的 +15% 速度同时写在「战斗开始时」与「施放战技时」两个入口；
            // 星魂6 的额外30%暴伤与随行10%全抗穿，则要各自在「施放战技时」与「施放终结技时扩散」两个入口出现。
            // 三组都是同一句效果、两个触发面（one effect, two triggers）。
            Map.entry("characters/1306.json :: MODIFY_ATTR|SPEED|0.15|self|2|false", 2),
            Map.entry("characters/1306.json :: MODIFY_ATTR|CRIT_ATTACK|0.3|all_allies|2|false", 2),
            Map.entry("characters/1306.json :: MODIFY_ATTR|DAMAGE_PENETRATION|0.1|all_allies|2|false", 2),
            // 1205 刃：星魂 4 的一句话是「当前生命值百分比**从大于 50% 降低至小于等于 50%** 时，生命上限提高 20%」——
            // 引擎把「掉血」分成**两个通道**：受到伤害 = `HP_LOST`，自己付的血（战技的 30%）= `HP_CONSUMED`。
            // 句子不问原因，所以同一条效果必须挂两次；两条的 `when`（跨越那一对）逐字相同。属于 one effect, two triggers。
            // 1404 万敌：【血仇】有**两个入口**（天赋在 100 点充能时进、星魂 6 在开场进），而「进入【血仇】」就是
            // 「状态 + 它的 生命上限 +50%」两件事 —— 只写状态会让 E6 的那份弱一半。属于 one effect, two triggers。
            Map.entry("characters/1404.json :: MODIFY_ATTR|HEALTH|0.5|self|-|true", 2),
            Map.entry("characters/1205.json :: MODIFY_ATTR|HEALTH|0.2|self|-|true", 2),

            // Light cones: 142 shapes across 26 rule groups, reviewed when the scan was widened. A cone states the
            // same buff on each of its five tiers, so one rule pair counts once per tier.

            // One heal stated on two cast kinds. Both rules sit on CAST_SETUP and differ only in from_skill (SKILL vs
            // ULTRA), because a DSL condition takes one category. The entries below are that same pair at the five
            // tiers of the cone.
            Map.entry("light_cones/20001.json :: MODIFY_ATTR|OUTGOING_HEALING_BOOST|0.12|self|-|false", 2),
            Map.entry("light_cones/20001.json :: MODIFY_ATTR|OUTGOING_HEALING_BOOST|0.15|self|-|false", 2),
            Map.entry("light_cones/20001.json :: MODIFY_ATTR|OUTGOING_HEALING_BOOST|0.18|self|-|false", 2),
            Map.entry("light_cones/20001.json :: MODIFY_ATTR|OUTGOING_HEALING_BOOST|0.21|self|-|false", 2),
            Map.entry("light_cones/20001.json :: MODIFY_ATTR|OUTGOING_HEALING_BOOST|0.24|self|-|false", 2),

            // The two sides of one threshold: RESOURCE_CHANGED with the counter at or above ten, and with it below
            // ten. The buff is the same on both sides, so the shape repeats once per tier.
            Map.entry("light_cones/20024.json :: MODIFY_ATTR|CRIT_ATTACK|0.2|self|-|true", 2),
            Map.entry("light_cones/20024.json :: MODIFY_ATTR|CRIT_ATTACK|0.25|self|-|true", 2),
            Map.entry("light_cones/20024.json :: MODIFY_ATTR|CRIT_ATTACK|0.3|self|-|true", 2),
            Map.entry("light_cones/20024.json :: MODIFY_ATTR|CRIT_ATTACK|0.35|self|-|true", 2),
            Map.entry("light_cones/20024.json :: MODIFY_ATTR|CRIT_ATTACK|0.4|self|-|true", 2),

            // Three cast kinds, three rules. from_category takes one value, so one sentence about stacking on any
            // attack becomes three rules that must state the same stack.
            Map.entry("light_cones/21005.json :: MODIFY_ATTR|ATTACK|0.12|self|-|true", 3),
            Map.entry("light_cones/21005.json :: MODIFY_ATTR|ATTACK|0.15|self|-|true", 3),
            Map.entry("light_cones/21005.json :: MODIFY_ATTR|ATTACK|0.18|self|-|true", 3),
            Map.entry("light_cones/21005.json :: MODIFY_ATTR|ATTACK|0.21|self|-|true", 3),
            Map.entry("light_cones/21005.json :: MODIFY_ATTR|ATTACK|0.24|self|-|true", 3),

            // One aura stated twice on purpose: at battle start, and again on the turn start of the wearer so that
            // later arrivals get it too. Three attributes at five tiers.
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ATTACK|0.1|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|CRIT_ATTACK|0.12|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.06|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ATTACK|0.125|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|CRIT_ATTACK|0.15|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.075|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ATTACK|0.15|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|CRIT_ATTACK|0.18|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.09|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ATTACK|0.175|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|CRIT_ATTACK|0.21|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.105|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ATTACK|0.2|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|CRIT_ATTACK|0.24|all_allies|-|true", 2),
            Map.entry("light_cones/21032.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.12|all_allies|-|true", 2),

            // A deliberate rewrite, not a copy. The note in the file says clearing the counter is not enough, so the
            // rule that expires the luck removes the stacks and then rewrites the same buff identity once more.
            Map.entry("light_cones/21037.json :: MODIFY_ATTR|CRIT_ATTACK|0.08|self|-|true", 2),

            // The engine splits lost HP into two channels, HP_LOST for damage taken and HP_CONSUMED for HP the unit
            // pays itself, and the sentence does not ask which. The same buff is therefore hung on both.
            Map.entry("light_cones/21038.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.25|self|2|false", 2),
            Map.entry("light_cones/21038.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.3125|self|2|false", 2),
            Map.entry("light_cones/21038.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.375|self|2|false", 2),
            Map.entry("light_cones/21038.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.4375|self|2|false", 2),
            Map.entry("light_cones/21038.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.5|self|2|false", 2),

            // One sentence with two conditions, defence down or slowed. Both rules carry instance: true, so the two
            // halves coexist instead of one replacing the other.
            Map.entry("light_cones/21044.json :: MODIFY_ATTR|CRIT_ATTACK|0.24|self|-|true", 2),
            Map.entry("light_cones/21044.json :: MODIFY_ATTR|CRIT_ATTACK|0.3|self|-|true", 2),
            Map.entry("light_cones/21044.json :: MODIFY_ATTR|CRIT_ATTACK|0.36|self|-|true", 2),
            Map.entry("light_cones/21044.json :: MODIFY_ATTR|CRIT_ATTACK|0.42|self|-|true", 2),
            Map.entry("light_cones/21044.json :: MODIFY_ATTR|CRIT_ATTACK|0.48|self|-|true", 2),

            // Two actors. The buff covers the damage of the wearer while a summon is out, and the damage of the summon
            // itself, so the condition names a different actor in each rule.
            Map.entry("light_cones/21052.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.24|self|-|true", 2),
            Map.entry("light_cones/21052.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.27|self|-|true", 2),
            Map.entry("light_cones/21052.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.3|self|-|true", 2),
            Map.entry("light_cones/21052.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.33|self|-|true", 2),
            Map.entry("light_cones/21052.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.36|self|-|true", 2),

            // Two different triggers, HP_LOST and HEALED, that grant the same crit buff.
            Map.entry("light_cones/22003.json :: MODIFY_ATTR|CRIT_ATTACK|0.18|self|2|false", 2),
            Map.entry("light_cones/22003.json :: MODIFY_ATTR|CRIT_ATTACK|0.225|self|2|false", 2),
            Map.entry("light_cones/22003.json :: MODIFY_ATTR|CRIT_ATTACK|0.27|self|2|false", 2),
            Map.entry("light_cones/22003.json :: MODIFY_ATTR|CRIT_ATTACK|0.315|self|2|false", 2),
            Map.entry("light_cones/22003.json :: MODIFY_ATTR|CRIT_ATTACK|0.36|self|2|false", 2),

            // The same memory buff for two trailblazer ids. The rules differ only in self_cid.
            Map.entry("light_cones/22006.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.08|all_allies|-|true", 2),
            Map.entry("light_cones/22006.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.1|all_allies|-|true", 2),
            Map.entry("light_cones/22006.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.12|all_allies|-|true", 2),
            Map.entry("light_cones/22006.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.14|all_allies|-|true", 2),
            Map.entry("light_cones/22006.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.16|all_allies|-|true", 2),

            // Two triggers for one buff: after a kill, and after being hit.
            Map.entry("light_cones/23002.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.24|self|1|false", 2),
            Map.entry("light_cones/23002.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.28|self|1|false", 2),
            Map.entry("light_cones/23002.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.32|self|1|false", 2),
            Map.entry("light_cones/23002.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.36|self|1|false", 2),
            Map.entry("light_cones/23002.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.4|self|1|false", 2),

            // The same mark from two cast kinds. The rules differ only in from_category.
            Map.entry("light_cones/23007.json :: MODIFY_DAMAGE_TAKEN||0.12|target|1|false", 2),
            Map.entry("light_cones/23007.json :: MODIFY_DAMAGE_TAKEN||0.14|target|1|false", 2),
            Map.entry("light_cones/23007.json :: MODIFY_DAMAGE_TAKEN||0.16|target|1|false", 2),
            Map.entry("light_cones/23007.json :: MODIFY_DAMAGE_TAKEN||0.18|target|1|false", 2),
            Map.entry("light_cones/23007.json :: MODIFY_DAMAGE_TAKEN||0.2|target|1|false", 2),

            // Two triggers for one buff: after being hit (TAKING_HIT), and after paying HP (HP_CONSUMED).
            Map.entry("light_cones/23009.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.24|self|-|false", 2),
            Map.entry("light_cones/23009.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.28|self|-|false", 2),
            Map.entry("light_cones/23009.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.32|self|-|false", 2),
            Map.entry("light_cones/23009.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.36|self|-|false", 2),
            Map.entry("light_cones/23009.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.4|self|-|false", 2),

            // One sentence over two cast kinds. The rules differ only in from_category, Normal against BPSkill.
            Map.entry("light_cones/23012.json :: MODIFY_ATTR|CRIT_CHANCE|0.36|self|1|false", 2),
            Map.entry("light_cones/23012.json :: MODIFY_ATTR|CRIT_CHANCE|0.42|self|1|false", 2),
            Map.entry("light_cones/23012.json :: MODIFY_ATTR|CRIT_CHANCE|0.48|self|1|false", 2),
            Map.entry("light_cones/23012.json :: MODIFY_ATTR|CRIT_CHANCE|0.54|self|1|false", 2),
            Map.entry("light_cones/23012.json :: MODIFY_ATTR|CRIT_CHANCE|0.6|self|1|false", 2),

            // A skill point that is gained and one that overflows are two different events, and both pay out the same
            // flame buff. Two attributes at five tiers.
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_CHANCE|0.1|other_allies|4|false", 2),
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_ATTACK|0.28|other_allies|4|false", 2),
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_CHANCE|0.11|other_allies|4|false", 2),
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_ATTACK|0.35|other_allies|4|false", 2),
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_CHANCE|0.12|other_allies|4|false", 2),
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_ATTACK|0.42|other_allies|4|false", 2),
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_CHANCE|0.13|other_allies|4|false", 2),
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_ATTACK|0.49|other_allies|4|false", 2),
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_CHANCE|0.14|other_allies|4|false", 2),
            Map.entry("light_cones/23021.json :: MODIFY_ATTR|CRIT_ATTACK|0.56|other_allies|4|false", 2),

            // Four status types, four rules. Each carries once_per_battle: true and the note in the file says the
            // trigger is once per status type, so the same attack buff is stated once per damage over time.
            Map.entry("light_cones/23022.json :: MODIFY_ATTR|ATTACK|0.05|self|-|true", 4),
            Map.entry("light_cones/23022.json :: MODIFY_ATTR|ATTACK|0.06|self|-|true", 4),
            Map.entry("light_cones/23022.json :: MODIFY_ATTR|ATTACK|0.07|self|-|true", 4),
            Map.entry("light_cones/23022.json :: MODIFY_ATTR|ATTACK|0.08|self|-|true", 4),
            Map.entry("light_cones/23022.json :: MODIFY_ATTR|ATTACK|0.09|self|-|true", 4),

            // Told apart by damage type rather than by event: the ultimate rule filters from_category, the follow-up
            // rules filter damage_type. The same defence ignore is stated on both.
            Map.entry("light_cones/23028.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.2|self|-|true", 2),
            Map.entry("light_cones/23028.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.24|self|-|true", 2),
            Map.entry("light_cones/23028.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.28|self|-|true", 2),
            Map.entry("light_cones/23028.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.32|self|-|true", 2),
            Map.entry("light_cones/23028.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.36|self|-|true", 2),

            // One chant for two cast kinds, SKILL_CAST and ULT_CAST.
            Map.entry("light_cones/23034.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.15|target|3|false", 2),
            Map.entry("light_cones/23034.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.1725|target|3|false", 2),
            Map.entry("light_cones/23034.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.195|target|3|false", 2),
            Map.entry("light_cones/23034.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.2175|target|3|false", 2),
            Map.entry("light_cones/23034.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.24|target|3|false", 2),

            // One buff stated at battle start and again after a follow-up attack.
            Map.entry("light_cones/23038.json :: MODIFY_ATTR|CRIT_ATTACK|0.48|all_allies|2|false", 2),
            Map.entry("light_cones/23038.json :: MODIFY_ATTR|CRIT_ATTACK|0.6|all_allies|2|false", 2),
            Map.entry("light_cones/23038.json :: MODIFY_ATTR|CRIT_ATTACK|0.72|all_allies|2|false", 2),
            Map.entry("light_cones/23038.json :: MODIFY_ATTR|CRIT_ATTACK|0.84|all_allies|2|false", 2),
            Map.entry("light_cones/23038.json :: MODIFY_ATTR|CRIT_ATTACK|0.96|all_allies|2|false", 2),

            // Two sources for one buff, the hit of the wearer and the hit of the summon, differing in the target the
            // condition names.
            Map.entry("light_cones/23040.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.3|self|2|false", 2),
            Map.entry("light_cones/23040.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.35|self|2|false", 2),
            Map.entry("light_cones/23040.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.4|self|2|false", 2),
            Map.entry("light_cones/23040.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.45|self|2|false", 2),
            Map.entry("light_cones/23040.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.5|self|2|false", 2),

            // The two sides of one speed threshold, SPEED below 170 and SPEED at or above 170, grant the same defence
            // down, so it has to be stated on both.
            Map.entry("light_cones/23043.json :: MODIFY_ATTR|DEFENCE|-0.24|all_enemies|2|false", 2),

            // Both rules carry the same buff id with max_stacks: 2, and the note in the file says the two modifiers
            // must add. The same attack value is therefore stated on both triggers.
            Map.entry("light_cones/23045.json :: MODIFY_ATTR|ATTACK|0.4|self|2|false", 2),
            Map.entry("light_cones/23045.json :: MODIFY_ATTR|ATTACK|0.5|self|2|false", 2),
            Map.entry("light_cones/23045.json :: MODIFY_ATTR|ATTACK|0.6|self|2|false", 2),
            Map.entry("light_cones/23045.json :: MODIFY_ATTR|ATTACK|0.7|self|2|false", 2),
            Map.entry("light_cones/23045.json :: MODIFY_ATTR|ATTACK|0.8|self|2|false", 2),

            // The shadow buff is granted at battle start and again on every fourth follow-up. Two attributes at five
            // tiers.
            Map.entry("light_cones/23056.json :: MODIFY_ATTR|ATTACK|0.4|self|3|false", 2),
            Map.entry("light_cones/23056.json :: MODIFY_DAMAGE_TAKEN||0.2|all_enemies|3|false", 2),
            Map.entry("light_cones/23056.json :: MODIFY_ATTR|ATTACK|0.5|self|3|false", 2),
            Map.entry("light_cones/23056.json :: MODIFY_DAMAGE_TAKEN||0.225|all_enemies|3|false", 2),
            Map.entry("light_cones/23056.json :: MODIFY_ATTR|ATTACK|0.6|self|3|false", 2),
            Map.entry("light_cones/23056.json :: MODIFY_DAMAGE_TAKEN||0.25|all_enemies|3|false", 2),
            Map.entry("light_cones/23056.json :: MODIFY_ATTR|ATTACK|0.7|self|3|false", 2),
            Map.entry("light_cones/23056.json :: MODIFY_DAMAGE_TAKEN||0.275|all_enemies|3|false", 2),
            Map.entry("light_cones/23056.json :: MODIFY_ATTR|ATTACK|0.8|self|3|false", 2),
            Map.entry("light_cones/23056.json :: MODIFY_DAMAGE_TAKEN||0.3|all_enemies|3|false", 2),

            // Both rules carry instance: true and the note in the file says this one stacks with the previous one, so
            // the same crit value is stated for the hit of the wearer and for the other source.
            Map.entry("light_cones/23059.json :: MODIFY_ATTR|CRIT_ATTACK|0.3|target|-|true", 2),
            Map.entry("light_cones/23059.json :: MODIFY_ATTR|CRIT_ATTACK|0.375|target|-|true", 2),
            Map.entry("light_cones/23059.json :: MODIFY_ATTR|CRIT_ATTACK|0.45|target|-|true", 2),
            Map.entry("light_cones/23059.json :: MODIFY_ATTR|CRIT_ATTACK|0.525|target|-|true", 2),
            Map.entry("light_cones/23059.json :: MODIFY_ATTR|CRIT_ATTACK|0.6|target|-|true", 2),

            // One buff at battle start and again after the ultimate.
            Map.entry("light_cones/23062.json :: MODIFY_ATTR|CRIT_ATTACK|0.24|all_allies|3|false", 2),
            Map.entry("light_cones/23062.json :: MODIFY_ATTR|CRIT_ATTACK|0.3|all_allies|3|false", 2),
            Map.entry("light_cones/23062.json :: MODIFY_ATTR|CRIT_ATTACK|0.36|all_allies|3|false", 2),
            Map.entry("light_cones/23062.json :: MODIFY_ATTR|CRIT_ATTACK|0.42|all_allies|3|false", 2),
            Map.entry("light_cones/23062.json :: MODIFY_ATTR|CRIT_ATTACK|0.48|all_allies|3|false", 2),

            // One elation buff for two cast kinds, the skill and the ultimate.
            Map.entry("light_cones/24006.json :: MODIFY_ATTR|ELATION_DAMAGE_BOOST|0.12|target|2|false", 2),
            Map.entry("light_cones/24006.json :: MODIFY_ATTR|ELATION_DAMAGE_BOOST|0.15|target|2|false", 2),
            Map.entry("light_cones/24006.json :: MODIFY_ATTR|ELATION_DAMAGE_BOOST|0.18|target|2|false", 2),
            Map.entry("light_cones/24006.json :: MODIFY_ATTR|ELATION_DAMAGE_BOOST|0.21|target|2|false", 2),
            Map.entry("light_cones/24006.json :: MODIFY_ATTR|ELATION_DAMAGE_BOOST|0.24|target|2|false", 2),

            // 23054: 「进入战斗或对我方目标施放终结技」 is one grant with two triggers; every tier repeats the party crit /
            // crit damage and the wearer's energy regen in both rules.
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_CHANCE|0.1|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_ATTACK|0.3|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.12|self|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_CHANCE|0.11|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_ATTACK|0.375|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.14|self|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_CHANCE|0.12|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_ATTACK|0.45|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.16|self|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_CHANCE|0.13|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_ATTACK|0.525|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.18|self|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_CHANCE|0.14|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|CRIT_ATTACK|0.6|all_allies|3|false", 2),
            Map.entry("light_cones/23054.json :: MODIFY_ATTR|ENERGY_REGENERATION_RATE|0.2|self|3|false", 2),

            // 22009: the Aha extra share is the same CRIT_ATTACK value as the two-Elation window at every tier; the
            // three- and four-window rules also meet at one value across ranks. Both modifiers must coexist.
            Map.entry("light_cones/22009.json :: MODIFY_ATTR|CRIT_ATTACK|0.12|self|-|true", 2),
            Map.entry("light_cones/22009.json :: MODIFY_ATTR|CRIT_ATTACK|0.14|self|-|true", 2),
            Map.entry("light_cones/22009.json :: MODIFY_ATTR|CRIT_ATTACK|0.16|self|-|true", 2),
            Map.entry("light_cones/22009.json :: MODIFY_ATTR|CRIT_ATTACK|0.18|self|-|true", 3),
            Map.entry("light_cones/22009.json :: MODIFY_ATTR|CRIT_ATTACK|0.2|self|-|true", 2),
            Map.entry("light_cones/22009.json :: MODIFY_ATTR|CRIT_ATTACK|0.24|self|-|true", 2),

            // 23029: the normal and the upgraded rule both state a damage-taken share at turns 2; the three middle
            // values are shared between the two rules across ranks.
            Map.entry("light_cones/23029.json :: MODIFY_DAMAGE_TAKEN||0.14|target|2|false", 2),
            Map.entry("light_cones/23029.json :: MODIFY_DAMAGE_TAKEN||0.16|target|2|false", 2),
            Map.entry("light_cones/23029.json :: MODIFY_DAMAGE_TAKEN||0.18|target|2|false", 2),

            // Relic sets: 15 shapes across 12 rule groups, reviewed when the scan was widened.

            // Two triggers for one stack: the attack of the wearer (ALLY_ATTACK), and being hurt (TAKING_HIT).
            Map.entry("relic_sets/105.json :: MODIFY_ATTR|ATTACK|0.05|self|-|true", 2),

            // Both rules carry instance: true and the note in the file says the two halves add, so the same ignore
            // value is stated for the plain case and for the quantum case.
            Map.entry("relic_sets/108.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.1|self|1|false", 2),

            // Two triggers for one buff: after being hit (TAKING_HIT), and after paying HP (HP_CONSUMED).
            Map.entry("relic_sets/113.json :: MODIFY_ATTR|CRIT_CHANCE|0.08|self|2|false", 2),

            // The empowered half is its own rule and the note in the file says it adds to the base one. Both rules
            // carry instance: true, so the same crit damage is stated twice at the two debuff value.
            Map.entry("relic_sets/117.json :: MODIFY_ATTR|CRIT_ATTACK|0.08|self|1|false", 2),

            // The empowered half is its own rule and the note in the file says it adds to the base one. Both rules
            // carry instance: true, so the same crit damage is stated twice at the four debuff value.
            Map.entry("relic_sets/117.json :: MODIFY_ATTR|CRIT_ATTACK|0.12|self|1|false", 2),

            // One buff for two cast kinds: the skill effect of the set and its ultimate effect.
            Map.entry("relic_sets/121.json :: MODIFY_ATTR|CRIT_ATTACK|0.18|target|2|false", 2),

            // One sentence over two cast kinds, the basic attack and the skill. Three effects, so three shapes.
            Map.entry("relic_sets/127.json :: MODIFY_ATTR|HEALTH|0.24|self|-|false", 2),
            Map.entry("relic_sets/127.json :: MODIFY_ATTR|HEALTH|0.24|summon|-|false", 2),
            Map.entry("relic_sets/127.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.15|all_allies|-|false", 2),

            // One buff stated at battle start and again on the skill, so the wearer keeps it after the opening. Two
            // attributes.
            Map.entry("relic_sets/131.json :: MODIFY_ATTR|SKILL_DAMAGE_BOOST|0.18|self|-|true", 2),
            Map.entry("relic_sets/131.json :: MODIFY_ATTR|ULTIMATE_DAMAGE_BOOST|0.18|self|-|true", 2),

            // One target buff for two cast kinds, the skill and the ultimate.
            Map.entry("relic_sets/133.json :: MODIFY_ATTR|ELATION_DAMAGE_BOOST|0.16|target|3|false", 2),

            // One party buff for two cast kinds, the skill and the ultimate, at the ten banger threshold.
            Map.entry("relic_sets/133.json :: MODIFY_ATTR|CRIT_ATTACK|0.12|all_allies|3|false", 2),

            // Four triggers in one threshold band: cast setup, skill point, skill and ultimate. All four have to state
            // the same crit damage.
            Map.entry("relic_sets/325.json :: MODIFY_ATTR|CRIT_ATTACK|0.2|self|-|true", 4),

            // The same four triggers in the other threshold band, at the higher value.
            Map.entry("relic_sets/325.json :: MODIFY_ATTR|CRIT_ATTACK|0.32|self|-|true", 4),

            // 129: 「装备者及其忆灵」 — a rule has one actor condition, so the wearer (actor == self) and their
            // memosprites (actor is_my_summon) each state both clauses. Same effect, two actor spellings.
            Map.entry("relic_sets/129.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.1|self|-|true", 2),
            Map.entry("relic_sets/129.json :: MODIFY_ATTR|DEFENCE_IGNORE|0.01|self|-|true", 2));

    @Test
    public void noFileStatesTheSameNumericEffectInTwoRules() throws IOException {
        Map<String, Set<String>> shapes = new LinkedHashMap<>();
        Map<Path, String> files = new LinkedHashMap<>();
        for (String dir : DIRS) {
            for (Path path : filesIn(dir)) {
                files.put(path, dir);
            }
        }
        for (Map.Entry<Path, String> file : files.entrySet()) {
            Path path = file.getKey();
            String dir = file.getValue();
            List<JsonObject> rules = new ArrayList<>();
            collect(JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)), rules);
            Map<String, Set<String>> byEffect = new LinkedHashMap<>();
            for (JsonObject rule : rules) {
                JsonElement effects = rule.get("do");
                if (effects == null || !effects.isJsonArray()) {
                    continue;
                }
                for (JsonElement effect : effects.getAsJsonArray()) {
                    JsonObject spec = effect.getAsJsonObject();
                    String op = spec.has("op") ? spec.get("op").getAsString() : "";
                    if (!"MODIFY_ATTR".equals(op) && !"MODIFY_DAMAGE_TAKEN".equals(op)) {
                        continue;
                    }
                    if (!spec.has("percent") || spec.get("percent").isJsonNull()) {
                        continue;
                    }
                    String key = op + "|" + text(spec, "attribute") + "|" + spec.get("percent").getAsString()
                            + "|" + target(spec) + "|" + text(spec, "turns", "-")
                            + "|" + (spec.has("permanent") && spec.get("permanent").getAsBoolean());
                    byEffect.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(text(rule, "id"));
                }
            }
            for (Map.Entry<String, Set<String>> entry : byEffect.entrySet()) {
                if (entry.getValue().size() > 1) {
                    // The BASELINE is keyed by "directory/file :: effect"; the rule ids are only for the message.
                    shapes.put(dir + "/" + path.getFileName() + " :: " + entry.getKey(), entry.getValue());
                }
            }
        }
        // A shape is expected only at its recorded COUNT: a third copy of a known shape is still a new copy-paste.
        List<String> unknown = new ArrayList<>();
        for (Map.Entry<String, Set<String>> entry : shapes.entrySet()) {
            Integer expected = BASELINE.get(entry.getKey());
            if (expected == null) {
                unknown.add(entry.getKey() + " <- " + String.join(", ", entry.getValue()));
            } else if (expected != entry.getValue().size()) {
                unknown.add(entry.getKey() + " (was " + expected + " rules, now " + entry.getValue().size()
                        + ": " + String.join(", ", entry.getValue()) + ")");
            }
        }
        System.out.println("[same-effect] shapes=" + shapes.size() + " baseline=" + BASELINE.size()
                + " new=" + unknown.size());
        Assertions.assertTrue(unknown.isEmpty(),
                "an identical numeric effect is stated in two rules of one file (a clause copied into the wrong rule - "
                        + "see 1203 and 1412, fixed 2026-11-01). New or changed: " + unknown
                        + ". If the shape is legitimate (one effect, two triggers), add it to BASELINE with a reason.");
    }

    @Test
    public void theScanSeesEveryDirectoryItNames() throws IOException {
        for (String dir : DIRS) {
            Assertions.assertTrue(Files.isDirectory(ROOT.resolve(dir)),
                    "this guard names " + dir + " but there is no such directory under " + ROOT
                            + " - a rename would silently narrow the scan instead of failing");
            Integer floor = FEWEST_FILES.get(dir);
            Assertions.assertNotNull(floor,
                    "every directory in DIRS needs a measured floor in FEWEST_FILES: " + dir);
            int seen = filesIn(dir).size();
            Assertions.assertTrue(seen >= floor,
                    "precondition: the scan must see the files of " + dir + " (read " + seen + ")");
        }
    }

    @Test
    public void theScanCoversEveryDirectoryTheBaselineNames() {
        Set<String> named = new LinkedHashSet<>();
        for (String key : BASELINE.keySet()) {
            named.add(key.substring(0, key.indexOf('/')));
        }
        for (String dir : named) {
            Assertions.assertTrue(DIRS.contains(dir),
                    "the baseline records shapes in " + dir + " but the scan does not read it - narrowing DIRS would "
                            + "silently turn those entries into dead ones");
        }
    }

    /**
     * The JSON files of one named directory, or an empty list when it does not exist.
     *
     * @param dir the directory name under the game root
     * @return its JSON files, without the underscore-prefixed registries, sorted
     * @throws IOException when the directory cannot be walked
     */
    private static List<Path> filesIn(String dir) throws IOException {
        Path start = ROOT.resolve(dir);
        if (!Files.isDirectory(start)) {
            return new ArrayList<>();
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(start)) {
            paths.filter(p -> p.toString().endsWith(".json"))
                    .filter(p -> !p.getFileName().toString().startsWith("_"))
                    .sorted()
                    .forEach(files::add);
        }
        return files;
    }

    private static void collect(JsonElement element, List<JsonObject> out) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(child -> collect(child, out));
            return;
        }
        if (!element.isJsonObject()) {
            return;
        }
        JsonObject object = element.getAsJsonObject();
        if (object.has("on") && object.has("do")) {
            out.add(object);
            return;
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            if (!"resources".equals(entry.getKey())) {
                collect(entry.getValue(), out);
            }
        }
    }

    private static String text(JsonObject object, String key) {
        return text(object, key, "");
    }

    private static String text(JsonObject object, String key, String fallback) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsString();
    }

    private static String target(JsonObject spec) {
        return spec.has("target") && !spec.get("target").isJsonNull() ? spec.get("target").getAsString() : "self";
    }
}
