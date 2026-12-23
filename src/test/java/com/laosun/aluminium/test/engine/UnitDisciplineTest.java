package com.laosun.aluminium.test.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The unit mistake that cost rounds 158-160, guarded.
 *
 * <p>`TriggerTable` resolves its numeric variables; {@code target_hp_percent} and {@code hp_percent} yield a FRACTION (the engine's own
 * comment for the latter spells {@code hp_percent <= 0.5}). Herta's file compared {@code target_hp_percent >= 50}, so the condition was
 * false for every damage instance and the rule was silently dead - which read as "BOOST_DAMAGE does nothing" for two rounds.
 *
 * <p>This test reads every shipped character file and fails on:
 * <ul>
 *   <li>a fraction-valued variable compared against a literal greater than 1 (the exact mistake);</li>
 *   <li>a numeric variable the engine does not resolve (a typo would be silently dead in the same way).</li>
 * </ul>
 */
public class UnitDisciplineTest {
    /**
     * {@code TriggerTable}'s numeric-variable switch (set at "hit_count" ... "from_skill_id").
     */
    private static final Set<String> KNOWN = Set.of(
            "hit_count", "hp_percent", "target_hp_percent", "target_debuff_count",
            "self_summon_count", "target_summon_count", "self_max_energy", "actor_max_energy", "self_energy_percent", "from_skill_id",
            // Added with the condition itself: the skill that produced a SETTLED damage. The discipline test mirrors TriggerTable switch, so a new
            // condition belongs in BOTH -- that is the fifth place a condition name lives (closed set, switch, this list, and the docs that describe them).
            "damage_skill_key",
            "target_hp_percent_before", "enemy_count", "ally_count",
            // 1514 艾莲 行迹 漫游模式: how many DISTINCT other allied units source a removable buff the owner carries.
            "other_ally_buff_source_count",
            // 「敌方目标当前韧性 ≥ 其上限的 50%」 (1214 雪衣 行迹 摧锋轴承): a bar FRACTION, so it belongs in FRACTION below as
            // well - the engine answers `stance / maxStance`, i.e. the same 0..1 scale as `hp_percent`.
            "target_toughness_percent",
            "skill_point_max",   // the team pool's cap, for light cone 23046 (a count, not a fraction)
            // The CURRENT count of that same pool, added with 1015 Archer: his trace asks 「若战技点大于等于 4 点」 and his
            // Skill leaves the loop when 「战技点不足以再次施放战技」 - both about the count, neither about the cap.
            "skill_point",
            // The owner's Eidolon rank. A COUNT of ranks (1..6), never a fraction: "eidolon >= 4" means four ranks, and
            // the rule-level `min_eidolon` field beside it uses the same unit. Added when 1503's Eidolon 4 doubling
            // needed the rank inside the clause's own conditions - a rule-level field alone left the two rules
            // byte-identical and the duplicate guard refused them.
            "eidolon",
            // The laugh points Elation damage is computed from - the merged snapshots of 【好活当赏】, as a COUNT.
            // Added with 1506 Silver Wolf LV.999's trace: 「施放欢愉技计入的笑点大于等于 20 个」. Distinct from
            // `self_resource:笑点`, which reads a POOL's value: the pool and the count differ whenever the pool has moved
            // since the state arrived, which is the case that state exists to describe.
            "counted_laughs",
            // 参演编号 of the rule's owner and of the event's actor (1505's trace 瞰众乐 compares the two). A COUNT,
            // never a fraction: the numbers are 104 / 116 / 120 / 144 / 146 / 156 / 999.
            "self_performance_order", "actor_performance_order",
            // Which SEGMENT of its cast a settled instance is (0-based; -1 when there is no instance). A COUNT, never a
            // fraction. Added with 1312 Misha trace 释放 - `hit_count` answers a different question (TARGETS).
            "hit_index",
            // How many of the TARGET's buffs a 「解除增益效果」 would really remove. A COUNT (0..n), never a fraction:
            // 「解除增益效果时」 asks whether there was at least one. Added with 1106 Pela's trace 追歼 and Eidolon 2.
            "target_buff_count",
            // The LOWEST HP share of the party's living characters -「队伍中有 HP% ≤ N 的角色」 (1222 Lingsha (灵砂) 行迹 遗爇).
            // A FRACTION, so it is in FRACTION below as well: writing `>= 60` here is the same mistake Herta's file made.
            "lowest_ally_hp_percent",
            // The lowest HP share among the enemies THIS attack hit - 1102 Seele's automatic Skill needs to ask
            // 「被攻击目标当前生命值百分比小于等于50%」 over the whole hit set, not just the main target. A FRACTION.
            "lowest_hit_enemy_hp_percent",
            // 「单次消耗自身生命值 / 单次受到攻击中累计损失的生命值 超过最大生命值的 25%」 (light cone 21038):
            // both answer a SHARE of Max HP (0..1), so both are in FRACTION below as well.
            "event_amount_percent",
            "hp_lost_this_action_percent",
            // The AMOUNT the triggering event carries, in that event's own unit (light cone 23039's 「若该效果消耗的
            // 生命值高于 500 点」). A COUNT, never a fraction - and on `RESOURCE_CHANGED` it is the counter's signed
            // DELTA, which is what 1505's reverse sync reads to tell a gain from a spend.
            "event_amount",
            "resource_overflow_amount",
            // Whether THIS cast actually paid skill points: a 1/0 flag, not a fraction. Added with 1502 talent
            // 「本次攻击若消耗战技点…」 - category BPSKILL cannot answer it because a waived Skill spends nothing.
            // The event actor's character id; a character id is a whole number, not a 0..1 share. Reader: 1505
            // slot29 opens its Energy Bank when Aha (1511) is the ULT_CAST actor.
            "actor_cid",
            // The rule owner's raw current HP, a point count (not a 0..1 percentage). Reader: 1507's Talent
            // pays its charge threshold only while current HP is greater than 1.
            "self_hp",
            "skill_point_spent_this_cast");

    /**
     * Of those, the ones that resolve to 0..1 rather than a count.
     */
    // self_energy_percent is a RATIO (current/max), so it joins the fraction family: any literal above 1 is refused.
    private static final Set<String> FRACTION = Set.of("hp_percent", "target_hp_percent", "target_hp_percent_before",
            "self_energy_percent", "target_toughness_percent", "lowest_ally_hp_percent", "lowest_hit_enemy_hp_percent",
            "event_amount_percent", "hp_lost_this_action_percent");

    private static final Pattern COMPARISON =
            Pattern.compile("^\\s*([a-z_]+)\\s*(>=|<=|>|<|==)\\s*(-?[0-9.]+)\\s*$");

    @Test
    public void noShippedConditionComparesAFractionAgainstAFractionlessNumber() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Path file : characterFiles()) {
            // Most character files are a rule ARRAY; 1003's root is an object carrying `resources` as well, so the rules are taken
            // from whichever shape the file uses (the guard found this on its first run).
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            JsonArray rules = root.isJsonArray() ? root.getAsJsonArray()
                    : root.getAsJsonObject().has("rules") && root.getAsJsonObject().get("rules").isJsonArray()
                    ? root.getAsJsonObject().getAsJsonArray("rules")
                    : new JsonArray();
            for (JsonElement element : rules) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject rule = element.getAsJsonObject();
                if (!rule.has("when") || !rule.get("when").isJsonArray()) {
                    continue;
                }
                String id = rule.has("id") ? rule.get("id").getAsString() : "(no id)";
                for (JsonElement condition : rule.getAsJsonArray("when")) {
                    // One `when` array holds both the DSL strings and structured predicate objects. The second half
                    // has no "variable <op> literal" text to discipline, so it is not this guard's subject.
                    if (!condition.isJsonPrimitive() || !condition.getAsJsonPrimitive().isString()) {
                        continue;
                    }
                    String clause = condition.getAsString();
                    Matcher matcher = COMPARISON.matcher(clause);
                    if (!matcher.matches()) {
                        continue;
                    }
                    String variable = matcher.group(1);
                    double literal = Double.parseDouble(matcher.group(3));
                    String where = file.getFileName() + " " + id + ": \"" + clause + "\"";
                    if (!KNOWN.contains(variable)) {
                        problems.add("unknown numeric variable -> " + where);
                    } else if (FRACTION.contains(variable) && literal > 1) {
                        problems.add("fraction compared against a literal above 1 -> " + where);
                    }
                }
            }
        }
        Assertions.assertTrue(problems.isEmpty(),
                "content must state its numbers in the engine's own units (see UnitDisciplineTest's javadoc): " + problems);
    }

    private static List<Path> characterFiles() throws IOException {
        Path dir = Path.of("src", "main", "resources", "game", "characters");
        Assertions.assertTrue(Files.isDirectory(dir), "character directory must exist: " + dir.toAbsolutePath());
        try (Stream<Path> stream = Files.list(dir)) {
            return stream.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }
}
