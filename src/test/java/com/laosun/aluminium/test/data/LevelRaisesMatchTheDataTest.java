package com.laosun.aluminium.test.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every {@code RAISE_SKILL_LEVEL} in a character file must match a {@code skill_add_level} row of that Eidolon - and the
 * row must belong to the right unit: the character's own slot ({@code cid*100 + slot}), or, for {@code memosprite: true},
 * the memosprite's row ({@code 1 + cid + two-digit slot}). A MEMOSPRITE row must never be mapped onto an owner slot.
 *
 * <p><b>Both directions.</b> A written raise must match a data row, and every data row the engine can raise must be
 * written: a MISSING raise is the same defect from the player side (a level that never rises). The one deliberate
 * exception is ENHANCED_BASIC, whose replacement row inherits the base slot level and must not be raised twice.
 *
 * <p><b>What it caught.</b> The first run found 29 mismatches across the corpus. Most were the SAME defect - a
 * memosprite row ({@code 18xxx} / {@code 11xxx} / {@code 14xxx} ...) mapped onto an owner slot, which silently hands
 * out a level of the wrong skill (8007's Eidolon 3 gave a free Ultimate level out of Mem's skill row {@code 1800703}).
 * All of them are fixed.
 *
 * <p><b>And what hid for longer: the family was selected by rule NAME.</b> This case used to look only at rules whose id
 * starts with {@code eidolon} and ends with {@code _levels}, so every raise spelled any other way was never compared
 * with the data at all - 1506's own {@code p1506_e3_raises_skill_levels} among them, whose Eidolon 3 was missing the
 * {@code ELATION_EXTRA} raise its data row states. The family is now read off the op an effect states, which is what
 * this case was always about, and {@link #FEWEST_RAISE_RULES} keeps a name-shaped filter from coming back.
 *
 * <p><b>Why a named list rather than a count.</b> A count cannot say WHICH mismatch is the reviewed one, so a second
 * defect can hide behind the first. Every problem the corpus still carries is named in {@link #KNOWN} by rule, and
 * anything outside that list fails.
 */
public class LevelRaisesMatchTheDataTest {

    /** The engine's slot for each SkillType ({@code Constant.SKILL_SLOT}). */
    private static final Map<String, Integer> SLOTS = Map.of(
            "COMMON", 1, "SKILL", 2, "ULTRA", 3, "TALENT", 4, "MAZE", 6, "TECHNIQUE", 7,
            "ENHANCED_BASIC", 8, "ELATION_SKILL", 20, "ELATION_EXTRA", 21);

    /**
     * The rules whose raises do not match the data today, named so a NEW one fails while the reviewed ones stay
     * documented. Each entry is a rule key ({@code <cid> <id>}), the prefix every problem of that rule starts with.
     *
     * <p>Empty. Its last entry was 1503's Eidolon 3, which raised {@code ELATION_EXTRA} - a slot its own data does not
     * carry, since {@code SkillType} records slot 21 as carried by 1506 and 1513 only - while the two corpus rows it was
     * reaching for were already covered by that rule's {@code COMMON} raise and by the ENHANCED_BASIC exemption.
     *
     * <p>An entry that no longer matches anything is a defect of its own, so this case refuses a stale one: a list that
     * can only grow is a list nobody reads, and the next real regression would hide behind the entry it was filed under.
     */
    private static final Set<String> KNOWN = Set.of(
            // Not a character Eidolon raise: 1505's AvatarSeriesSkill 150529 is unlocked at Lv2 by AHA's second
            // Eidolon (AvatarSeriesSkill.json: UnlockCondition AvatarEidolon 1511.2), so it raises slot 29 though
            // 1505's own skill_add_level rows do not mention 150529. The level is still read from the data row.
            "1505 pages_to_petals_level_follows_aha",
            // The same AvatarSeriesSkill unlock on its owner: 1511's own 151129 has Lv1/Lv2 rows and E2 unlocks
            // Lv2 through the series-skill unlock, not through a 151102 skill_add_level row.
            "1511 eidolon2_raises_the_ascension_series_skill");

    /**
     * A floor on how many rules carry a raise, so a filter that quietly drops rules cannot make this case vacuous.
     *
     * <p>Every character file states one raise rule per Eidolon 3 and one per Eidolon 5, so the corpus is one pair per
     * file; the floor sits just under that, and above what the old name-shaped filter read.
     */
    private static final int FEWEST_RAISE_RULES = 190;

    @Test
    public void everyRaiseMatchesTheDataRowOfThatEidolon() {
        Map<Integer, Map<Integer, Integer>> addLevels = addLevelsByRank();
        List<String> problems = new ArrayList<>();
        int examined = 0;
        for (Path file : characterFiles()) {
            int cid = Integer.parseInt(file.getFileName().toString().replace(".json", ""));
            JsonObject root;
            try {
                root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception broken) {
                problems.add(cid + ": unreadable " + broken.getMessage());
                continue;
            }
            JsonArray rules = root.has("rules") ? root.getAsJsonArray("rules") : new JsonArray();
            for (JsonElement element : rules) {
                JsonObject rule = element.getAsJsonObject();
                String id = rule.has("id") ? rule.get("id").getAsString() : "";
                JsonArray effects = rule.has("do") ? rule.getAsJsonArray("do") : new JsonArray();
                if (!raisesAnyLevel(effects)) {
                    continue;
                }
                examined++;
                int eidolon = rule.has("min_eidolon") ? rule.get("min_eidolon").getAsInt() : 0;
                Map<Integer, Integer> rows = addLevels.getOrDefault(cid * 100 + eidolon, Map.of());
                java.util.Set<String> raisedSkills = new java.util.HashSet<>();
                java.util.Set<Integer> raisedMemospriteSlots = new java.util.HashSet<>();
                java.util.Set<Integer> raisedCharacterDataSlots = new java.util.HashSet<>();
                for (JsonElement effectElement : effects) {
                    JsonObject effect = effectElement.getAsJsonObject();
                    if (!"RAISE_SKILL_LEVEL".equals(effect.has("op") ? effect.get("op").getAsString() : "")) {
                        continue;
                    }
                    int stated = effect.has("amount") ? effect.get("amount").getAsInt() : 0;
                    boolean memospriteRaise = effect.has("memosprite") && effect.get("memosprite").getAsBoolean();
                    if (!memospriteRaise && effect.has("skill_id") && !effect.has("skills") && !effect.has("skill")) {
                        int dataSlot = effect.get("skill_id").getAsInt();
                        raisedCharacterDataSlots.add(dataSlot);
                        int row = cid * 100 + dataSlot;
                        Integer amount = rows.get(row);
                        if (amount == null) {
                            problems.add(cid + " " + id + " raises character data slot " + dataSlot
                                    + " but the data has no " + row + " in skill_add_level");
                        } else if (amount != stated) {
                            problems.add(cid + " " + id + " raises character data slot " + dataSlot + " by "
                                    + stated + " but the data says " + amount);
                        }
                        continue;
                    }
                    if (effect.has("memosprite") && effect.get("memosprite").getAsBoolean()) {
                        // The memosprite rows are NOT `1 + owner + slot`: the 8007/8008 pair shares one Mem, so both
                        // files raise 18007xx. Match by suffix among rows outside the owner-prefix instead.
                        int skillId = effect.has("skill_id") ? effect.get("skill_id").getAsInt() : 0;
                        raisedMemospriteSlots.add(skillId);
                        boolean matched = rows.entrySet().stream().anyMatch(row ->
                                row.getKey() % 100 == skillId && row.getKey() / 100 != cid && row.getValue() == stated);
                        if (!matched) {
                            problems.add(cid + " " + id + " raises memosprite skill " + skillId + " by " + stated
                                    + " but no memosprite row says so (rows: " + rows.keySet() + ")");
                        }
                        continue;
                    }
                    List<String> named = new ArrayList<>();
                    if (effect.has("skills")) {
                        for (JsonElement skillName : effect.getAsJsonArray("skills")) {
                            named.add(skillName.getAsString());
                        }
                    } else {
                        named.add(effect.has("skill") ? effect.get("skill").getAsString() : "");
                    }
                    for (String skill : named) {
                        Integer slot = SLOTS.get(skill);
                        if (slot == null) {
                            problems.add(cid + " " + id + ": unknown skill \"" + skill + "\"");
                            continue;
                        }
                        raisedSkills.add(skill);
                        int row = cid * 100 + slot;
                        Integer amount = rows.get(row);
                        if (amount == null) {
                            problems.add(cid + " " + id + " raises " + skill + " but the data has no " + row
                                    + " in skill_add_level (rows: " + rows.keySet() + ")");
                        } else if (amount != stated) {
                            problems.add(cid + " " + id + " raises " + skill + " by " + stated
                                    + " but the data says " + amount);
                        }
                    }
                }
                // The other direction: every data row the engine CAN raise must be raised. A missing row is the same
                // defect as a wrong one from the player's side (a level that never rises), and the shipped files had both.
                for (var row : rows.entrySet()) {
                    int rowId = row.getKey();
                    int amount = row.getValue();
                    if (rowId / 100 != cid) {
                        int suffix = rowId % 100;
                        if (!raisedMemospriteSlots.contains(suffix)) {
                            problems.add(cid + " " + id + " does not raise memosprite skill " + suffix + " (+" + amount
                                    + " in the data)");
                        }
                        continue;
                    }
                    int slot = rowId % 100;
                    if (raisedCharacterDataSlots.contains(slot)) {
                        continue;
                    }
                    String skill = SLOTS.entrySet().stream()
                            .filter(entry -> entry.getValue() == slot)
                            .map(Map.Entry::getKey).findFirst().orElse(null);
                    // ENHANCED_BASIC is deliberately NOT raised on its own: the replacement row inherits the base
                    // slot level (1402 document says so, and its note records the same convention), so a separate
                    // raise would double-count.
                    if ("ENHANCED_BASIC".equals(skill)) {
                        continue;
                    }
                    if (skill != null && !raisedSkills.contains(skill)) {
                        problems.add(cid + " " + id + " does not raise " + skill + " (+" + amount + " in the data)");
                    }
                }
            }
        }
        List<String> unknown = new ArrayList<>();
        Set<String> matched = new java.util.LinkedHashSet<>();
        for (String problem : problems) {
            String reviewed = null;
            for (String rule : KNOWN) {
                if (problem.startsWith(rule + " ")) {
                    reviewed = rule;
                    break;
                }
            }
            if (reviewed == null) {
                unknown.add(problem);
            } else {
                matched.add(reviewed);
            }
        }
        System.out.println("[level-raises] rules=" + examined + " mismatches=" + problems.size()
                + " known=" + KNOWN.size() + " new=" + unknown.size());
        for (String problem : problems) {
            System.out.println("[level-raises] " + problem);
        }
        Assertions.assertTrue(examined >= FEWEST_RAISE_RULES,
                "only " + examined + " rules carry a RAISE_SKILL_LEVEL, fewer than the floor of " + FEWEST_RAISE_RULES
                        + "; selecting the family by rule NAME instead of by the op an effect states reads fewer, and "
                        + "this case would then compare almost nothing");
        Assertions.assertEquals(List.of(), unknown,
                "level raises that do not match the data - a NEW one was introduced:\n  "
                        + String.join("\n  ", unknown));
        Assertions.assertEquals(new java.util.TreeSet<>(KNOWN), new java.util.TreeSet<>(matched),
                "a KNOWN entry no longer matches any problem, so it is stale: delete the line, or the rule it named "
                        + "changed and the entry is hiding what replaced it");
    }

    /**
     * Does this effect list carry a {@code RAISE_SKILL_LEVEL} at all? The family is read off the op, not off the rule's
     * name: several rules in the corpus spell their raise some other way, and the name-shaped filter skipped every one.
     */
    private static boolean raisesAnyLevel(JsonArray effects) {
        for (JsonElement element : effects) {
            JsonObject effect = element.getAsJsonObject();
            if ("RAISE_SKILL_LEVEL".equals(effect.has("op") ? effect.get("op").getAsString() : "")) {
                return true;
            }
        }
        return false;
    }

    /** rank id -> (skill row id -> amount), out of {@code eidolons.json}'s {@code skill_add_level}. */
    private static Map<Integer, Map<Integer, Integer>> addLevelsByRank() {
        Map<Integer, Map<Integer, Integer>> out = new HashMap<>();
        JsonObject all = read("/data/eidolons.json").getAsJsonObject();
        for (String cid : all.keySet()) {
            JsonObject ranks = all.getAsJsonObject(cid);
            for (String rankKey : ranks.keySet()) {
                JsonObject rank = ranks.getAsJsonObject(rankKey);
                int rankId = rank.has("rank_id") ? rank.get("rank_id").getAsInt() : 0;
                Map<Integer, Integer> rows = new HashMap<>();
                if (rank.has("skill_add_level")) {
                    JsonObject add = rank.getAsJsonObject("skill_add_level");
                    for (String row : add.keySet()) {
                        rows.put(Integer.parseInt(row), add.get(row).getAsInt());
                    }
                }
                out.put(rankId, rows);
            }
        }
        return out;
    }

    private static List<Path> characterFiles() {
        try {
            Path dir = Path.of("src", "main", "resources", "game", "characters");
            try (var stream = Files.list(dir)) {
                return stream.filter(path -> path.toString().endsWith(".json")).toList();
            }
        } catch (Exception unreadable) {
            throw new AssertionError("cannot list the character files", unreadable);
        }
    }

    private static JsonElement read(String resource) {
        try (InputStream in = LevelRaisesMatchTheDataTest.class.getResourceAsStream(resource)) {
            Assertions.assertNotNull(in, "missing resource " + resource);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception broken) {
            throw new AssertionError("cannot read " + resource, broken);
        }
    }
}
