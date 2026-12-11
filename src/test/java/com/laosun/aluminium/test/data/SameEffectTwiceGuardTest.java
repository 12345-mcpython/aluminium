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
 * misses a clause that was copied into a <em>different</em> rule — which is exactly how 1203's Eidolon 1 ended up in both
 * the talent and the technique, and how 1412's Eidolon 1 ended up in the Skill. Those copies carry the right number, the
 * right target and the right duration, so no number-reading judge can see them; only the shape of "this identical effect
 * is stated twice in one file" can.
 *
 * <p><b>Why a baseline instead of zero.</b> Twenty-seven shapes in the shipped corpus are <em>legitimate</em>: one effect with
 * two trigger events (break vs kill), one aura stated once for battle start and once for late arrivals, or two rules that
 * both read the same live counter. The baseline records them by name so a NEW duplicate fails while the known ones stay
 * documented.
 *
 * <p><b>What it reads, and what it deliberately does not.</b> The character directory only. The list used to name
 * {@code lightcones} and {@code relics} as well - neither name has ever existed, so this guard has read the characters
 * and nothing else since it was written, and nothing asserted that the scan saw anything, so a rename narrowed it
 * silently. {@link #theScanSeesTheDirectoryItNames()} pins that now.
 *
 * <p><b>Why the other two directories stay out.</b> Extending the scan is a content decision, not a mechanical one.
 * Measured: it surfaces 142 more shapes across 26 light-cone files and 15 more in the relic sets, against the 27 this
 * guard knows. Those are not 157 copy-paste bugs - a light cone routinely states one buff on several trigger rules
 * ({@code cone20001_heal_on_skill} and {@code cone20001_heal_on_ult} both sit on {@code CAST_SETUP} and differ only in
 * their {@code when}), and 93 of the 157 are on different events outright. Telling that idiom apart from a real copy
 * needs a finer rule than "the same effect key appears twice in one file", so the two directories stay out until
 * someone reviews them.
 */
public class SameEffectTwiceGuardTest {

    private static final Path ROOT = Path.of("src/main/resources/game");
    private static final List<String> DIRS = List.of("characters");

    /** Measured: 97 character files. Below this the scan has stopped seeing the directory. */
    private static final int FEWEST_FILES = 90;

    /**
     * The shapes that are legitimate, by "file :: effect" - measured on 2026-11-01 and reviewed one by one (see
     * this file's BASELINE list, one reason each).
     */
    private static final Map<String, Integer> BASELINE = Map.ofEntries(
            // 1211 白露：行迹「拥有【生息】的角色受到的伤害降低 10%」是**状态自带**的效果，而【生息】有**两个来源**
            // （终结技 ult_rebirth、秘技 technique_invigoration_for_the_whole_party）⇒ 同一条效果必须在两个触发点各给一次。
            // 这正是本类 javadoc 说的「one effect, two triggers」那一族：不是把某条从句抄进了错的规则。
            Map.entry("1211.json :: MODIFY_DAMAGE_TAKEN||-0.1|all_allies|2|false", 2),
            Map.entry("1217.json :: MODIFY_ATTR|SPEED|0.12|all_allies|-|true", 2),
            // 1507 千冶•刃：行迹【万淬心】令我方伤害 +50%，星魂 4 是「【万淬心】使我方伤害**额外**提高 50%」——
            // 两句各给一次、在游戏里是**相加**（全队 1.0），不是把一句抄进了错的规则。⚠ 两条都用 `coexist: true`，
            // 否则同名同类只留一条（那会少 50 个百分点）。
            Map.entry("1507.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.5|all_allies|-|true", 2),
            // 1004 瓦尔特：星魂 6「施放战技**或**终结技击中减速目标时…」—— 一句给了两个触发点，`from_category` 只收一个
            // 类别 ⇒ 两条规则各挂一支；效果必须完全相同（同样的 +30% 暴击率 / +60% 暴伤、同样 `instance: true`）。
            Map.entry("1004.json :: MODIFY_ATTR|CRIT_CHANCE|0.3|self|-|true", 2),
            Map.entry("1004.json :: MODIFY_ATTR|CRIT_ATTACK|0.6|self|-|true", 2),
            Map.entry("1301.json :: MODIFY_DAMAGE_TAKEN||0.12|all_enemies|2|false", 2),
            Map.entry("1314.json :: MODIFY_ATTR|CRIT_ATTACK|0.024|self|-|true", 2),
            Map.entry("1314.json :: MODIFY_ATTR|ATTACK|0.005|self|-|true", 3),
            Map.entry("1315.json :: MODIFY_ATTR|BREAKING_EFFECT|0.3|self|2|false", 2),
            Map.entry("1321.json :: MODIFY_ATTR|BREAKING_EFFECT|0.24|other_allies|3|false", 2),
            Map.entry("1408.json :: MODIFY_ATTR|ATTACK|0.5|self|-|true", 2),
            Map.entry("1408.json :: MODIFY_ATTR|CRIT_ATTACK|0.06|self|-|true", 6),
            Map.entry("1409.json :: MODIFY_ATTR|DAMAGE_PENETRATION|0.2|all_allies|-|true", 2),
            Map.entry("1504.json :: MODIFY_ATTR|CRIT_ATTACK|0.8|self|-|true", 2),
            Map.entry("1506.json :: MODIFY_DAMAGE_TAKEN||0.2|all_enemies|-|true", 2),
            Map.entry("1512.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.028|actor|1|false", 2),
            Map.entry("8001.json :: MODIFY_ATTR|ATTACK|0.2|self|-|true", 2),
            Map.entry("8002.json :: MODIFY_ATTR|ATTACK|0.2|self|-|true", 2),
            // 1405 那刻夏：星魂 6 说「留白的 2 种效果都会直接触发，不再依赖队伍数量」⇒ 同一条数值必须既有**带着 Path 条件**
            // 的那条、又有 **E6 无条件**的那条。这正是「one effect, two triggers」，不是抄错了规则。
            // 1210 桂乃芬：星魂 6 把【吞火】的层数上限从 3 提到 4 ⇒ 天赋那条必须有一个 **E6 变体**（max_eidolon: 5 与 min_eidolon: 6
            // 互斥，同一时刻只有一条生效）。两条的易伤形状相同，属于「one effect, two triggers」那一族。
            Map.entry("1210.json :: MODIFY_DAMAGE_TAKEN||0.07|target|3|false", 2),
            // 1110 玲可：战技的软嘲讽条件是「毁灭**或**存护」命途，而 DSL 的条件是 AND、没有「或」⇒ 必须拆成两条各管一个。
            // 同一条数值、两个触发条件，属于「one effect, two triggers」。
            Map.entry("1110.json :: MODIFY_ATTR|AGGRO_ADDED_RATIO|5|target|1|false", 2),
            Map.entry("1405.json :: MODIFY_ATTR|CRIT_ATTACK|1.4|self|-|true", 2),
            Map.entry("1405.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.5|all_allies|-|true", 2),
            // 1223 貊泽：秘技开场 +30% 伤害（2 回合）与星魂 4「施放终结技后 +30% 伤害（2 回合）」是**两句不同的话**，恰好数值相同；
            // 触发点不同（BATTLE_START vs ULT_CAST）、寿命来源也不同（一个来自秘技行，一个来自星魂 4 的参数）。
            Map.entry("1223.json :: MODIFY_ATTR|ALL_DAMAGE_TYPE_BOOST|0.3|self|2|false", 2),
            // 8003/8004 存护开拓者：星魂 6 的原句是「施放**强化普攻或终结技**后，防御力提高 10%，最多叠加 3 层」——
            // 两个触发点是**同一句话里的「或」**，而 DSL 的条件是 AND、没有「或」⇒ 必须拆成两条，数值当然相同。
            // 与 1110 玲可的软嘲讽（「毁灭或存护」）是同一族：one effect, two triggers。
            Map.entry("8003.json :: MODIFY_ATTR|DEFENCE|0.1|self|-|true", 2),
            Map.entry("8004.json :: MODIFY_ATTR|DEFENCE|0.1|self|-|true", 2),
            // 1205 刃：星魂 4 的一句话是「当前生命值百分比**从大于 50% 降低至小于等于 50%** 时，生命上限提高 20%」——
            // 引擎把「掉血」分成**两个通道**：受到伤害 = `HP_LOST`，自己付的血（战技的 30%）= `HP_CONSUMED`。
            // 句子不问原因，所以同一条效果必须挂两次；两条的 `when`（跨越那一对）逐字相同。属于 one effect, two triggers。
            // 1404 万敌：【血仇】有**两个入口**（天赋在 100 点充能时进、星魂 6 在开场进），而「进入【血仇】」就是
            // 「状态 + 它的 生命上限 +50%」两件事 —— 只写状态会让 E6 的那份弱一半。属于 one effect, two triggers。
            Map.entry("1404.json :: MODIFY_ATTR|HEALTH|0.5|self|-|true", 2),
            Map.entry("1205.json :: MODIFY_ATTR|HEALTH|0.2|self|-|true", 2));

    @Test
    public void noFileStatesTheSameNumericEffectInTwoRules() throws IOException {
        Map<String, Set<String>> shapes = new LinkedHashMap<>();
        List<Path> files = new ArrayList<>();
        for (String dir : DIRS) {
            files.addAll(filesIn(dir));
        }
        for (Path path : files) {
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
                    // The BASELINE is keyed by "file :: effect"; the rule ids are only for the failure message.
                    shapes.put(path.getFileName() + " :: " + entry.getKey(), entry.getValue());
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
    public void theScanSeesTheDirectoryItNames() throws IOException {
        int seen = 0;
        for (String dir : DIRS) {
            Assertions.assertTrue(Files.isDirectory(ROOT.resolve(dir)),
                    "this guard names " + dir + " but there is no such directory under " + ROOT
                            + " - a rename would silently narrow the scan instead of failing");
            seen += filesIn(dir).size();
        }
        Assertions.assertTrue(seen >= FEWEST_FILES,
                "precondition: the scan must see the files this guard reads (read " + seen + ")");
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
