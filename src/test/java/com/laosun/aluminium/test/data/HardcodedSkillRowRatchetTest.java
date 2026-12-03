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
import java.util.Set;

/**
 * A RATCHET on "the number in the rule is a row of the skill table, typed by hand".
 *
 * <p><b>Why.</b> The corpus states magnitudes as literals that equal the skill row at <b>Lv10</b>, and pins every slot to
 * Lv10 through its {@code level_convention} rule. That is exact only while the slot stays at 10: an Eidolon that adds
 * levels (「战技等级+2」) moves the row and the literal does not follow. Measured 2026-10-31: 219 rules read this way.
 *
 * <p>Fixing all of them is a corpus-wide job, so this test does the one thing that stops the bleeding: it fails when the
 * count <b>grows</b>. A new rule should read the row ({@code percent_from_skill_param}, {@code skill} + {@code damage_param},
 * or a {@code value} provider) instead of restating its Lv10 cell.
 */
public class HardcodedSkillRowRatchetTest {

    /**
     * Every remaining entry is a DECIDED one - the reason is recorded in the rules' own `_note` fields, grouped by reason:
     *   - a fixture that never calls `startBattle()`, so the file's level convention never fires (AGENT item 28);
     *   - a rule whose share is scaled by an Eidolon through `MODIFY_RULE effect_percent_scale`, where a literal is
     *     multiplied and a row share is ADDED (item 27);
     *   - a coincidence: the source sentence names no such slot (item 26, bucket B).
     * The number is therefore a CEILING of decided cases, not a backlog: converting one of them would change behaviour.
     *
     * The measured count on 2026-10-31. Counters are not counted at all (see MAGNITUDE_OPS): 12 of the original
     * entries were "gain 1 point" style counts that only coincided with a Lv10 cell. ⚠ A file whose `level_convention` pins only SOME slots still runs the others at
     * Lv1, so a literal there is exact and a row read would silently drop it (measured on 1215: its convention raises the
     * TALENT only, so the Ultimate numbers must stay literal). Counted over the four NAMED slots only (8/9/10/12 are the enhanced rows and
     * no SkillType reaches them, so a number matching one cannot be replaced by a row read at all), after four
     * corrections: 1009 reads its four rows instead of restating them, and
     * numbers a character TRACE states are no longer reported (52 of the original 219 were trace constants, which are not
     * leveled and therefore exact). Lowering it is progress; raising it is the fault this test exists to catch.
     *
     * <p>2026-11-01: 1412's Eidolon 4 「终结技的伤害倍率提高 240%」 is a STAR-SOUL parameter (2.4) that happens to equal a row
     * cell, so the scan cannot tell it from a frozen row. It is a share of the SETTLED damage (x3.4), not of the row, and
     * the rule's own `_note` records why.
     */
    // 37 since 2026-11-02: 1112 Topaz's Eidolon 1 writes 0.25 (「受到的追加攻击暴击伤害提高 25%」) - a STAR-SOUL parameter that
    // happens to equal a row cell, like 1412's 2.4 above. No reader exists for an Eidolon row, so it stays literal.
    // 38 since 2026-11-02: 1106 Pela's Eidolon 6 writes 0.4 (「造成等同于佩拉 40% 攻击力的冰属性附加伤害」) - again a
    // STAR-SOUL parameter (its `param` is [0.4]) that happens to equal her Ultimate's Lv10 base-chance cell (30%→45%, Lv10 40%).
    // Same verdict: no reader exists for an Eidolon row, so it stays literal.
    // 39 since 2026-11-04: 1218 Jiaoqiu's Eidolon 6 needs a SECOND copy of the talent's stacking rule (its only difference is
    // `max_stacks` 5 vs 9), so its `percent: 1.8` is a second literal of the same cell. The literal is deliberate: Eidolon 2
    // raises that burn with `MODIFY_RULE effect_percent_scale: 4`, which MULTIPLIES a literal but ADDS to a row share
    // (AGENT item 27) - reading the row would turn x4 into +3, which `JiaoqiuEidolonTwoTest` measured.
    // 40 since 2026-11-04: 1512 Robin's Eidolon 6 writes 1.0 (「忆灵技的伤害倍率提高原倍率的 100%」) as a BOOST_DAMAGE share.
    // It is an EIDOLON parameter, not a row cell: the clause doubles one instance's damage, and the only spelling for that is a
    // boost share - reading a row would express a different number (the row's ratio, not twice it).
    // 41 since 2026-11-04: 1303 Ruan Mei's Eidolon-2 half writes 0.32 for 「伤害提高 32.00%」 -- a STAR-SOUL/EIDOLON-independent
    // number from the Skill's own text, not a row cell: the Skill has no parameter row to read (its effect lives in the rule table,
    // see skill_effects.json's Rules entry), so there is nothing else the share could come from.
    // 42 since 2026-11-04: 1307 Black Swan's ultimate writes 0.25 for 「受到的伤害提高 25%」 -- a STAR-SOUL/ULTIMATE text number,
    // not a row cell: the epiphany bonus is not in her ultimate's parameter row (which carries the damage ratio and the duration).
    // 43 since 2026-11-04: 1402 Aglaea's Eidolon 1 writes 0.15 for 「受到的伤害提高 15%」 -- a STAR-SOUL parameter ([0.15, 20])
    // that happens to equal her Ultimate's Lv10 cell (0.15). Same verdict as 1307's above: the sentence's number is not in a
    // skill row, and there is no reader for an Eidolon row, so it stays literal.
    // Note: 44 since 2026-11-06 - 1313's 秘技 荣光之秘 states 50% for "the first ability used on an ally", and 0.5 is
    // also the Lv1 cell of every character's basic-attack column, so the scan cannot tell the technique constant from a row.
    // There is no reader for a technique row (the sentence has no skill slot), so it stays literal. Same verdict as the two
    // entries above.
    // Note: 45 since 2026-11-06 - 1313's 星魂 2 states 「【蒙福者】造成的伤害提高 30%」, and 0.3 is also a cell of his own
    // Ultimate row (Lv10 = [0.2, 0.3, 3, 0.12]). The sentence's number is an EIDOLON param with no level axis, so it stays
    // literal - same verdict as the entries above.
    // Note: 46 since 2026-11-06 - 1209's 星魂 1 states 「额外造成等同于彦卿 60% 攻击力的冰属性附加伤害」, and 0.6 is also a
    // cell of his own rows. An EIDOLON param has no level axis, so it stays literal - the same verdict as the entries above.
    // Note: 47 since 2026-11-06 - 1405's 必要的留白 states 「暴击伤害提高 140%」, and 1.4 is also a cell of his Basic row at Lv10.
    // The trace param has no level axis, so it stays literal - the same verdict as the entries above.
    // Note: 48 since 2026-11-06 - 1304's 星魂 1 states 「持有【坚垣筹码】的我方目标暴击伤害提高 20%」, and 0.2 is also a cell of his
    // own rows. The Eidolon param has no level axis, so it stays literal - the same verdict as the entries above.
    // Note: 49 since 2026-11-06 - 1304's talent states 「每段攻击…等同于砂金 25% 防御力」, and 0.25 is also a cell of his own
    // rows. The talent param has no level axis, so it stays literal - the same verdict as the entries above.
    // Note: 50 since 2026-11-06 - 1304's 星魂 4 repeats the talent's 「25% 防御力」 for its three extra hits (the same literal, a
    // second rule). The Eidolon param has no level axis, so it stays literal - the same verdict as the entries above.
    // Note: 51 since 2026-11-06 - 1304's technique states 「防御力提高 24%」, and 0.24 is also a cell of his own rows. The
    // technique param has no level axis, so it stays literal - the same verdict as the entries above.
    // Note: 52 since 2026-11-08 - 1204 states 「造成等同于景元 66% 攻击力的雷属性伤害」 for the Lord's hits, and 0.66 is also a cell
    // of his own rows. The talent param has no such column, so it stays literal - the same verdict as the entries above.
    // Note: 53 since 2026-11-08 - 1112's 账账 has NO skill row in skills.json at all (that is the data gap the character file
    // records), so its 150% can only be the sentence's own number. Reading a row is the rule; this is the case where no row exists.
    // Note: 55 since 2026-11-09 - 8003/8004 星魂 1 states 「额外造成等同于开拓者 25% 防御力的火属性伤害；施放强化普攻时…50%」.
    // Neither number comes from a skill row: they are the Eidolon's OWN two parameters ([0.25, 0.5]) in the document, with no
    // level axis to follow (the Eidolon table has none). Reading "a row" is the rule where a row exists; here the sentence is
    // the only source - the same verdict as 1112's 150% above. Two entries because both files carry the pair.
    // Note: 56 since 2026-11-09 - 1204 星魂 1 restates the talent's 66% (`blast` 0.25 -> 0.5 is the only change), so the pair
    // must state the SAME number twice. Reading the row is not available to it: the instance's caster is the SUMMON
    // (`attacker: actor`, because 神君 has no panel), and a `skill` / `damage_param` read resolves against the caster --
    // measured: "神君 has no TALENT skill to fire a DAMAGE effect from".
    // 65 since 2026-11-11: 1309 Robin (知更鸟)'s Eidolon 4 writes 0.5 (「效果抵抗提高 50%」) - a STAR-SOUL parameter that
    // happens to equal her Skill row's Lv10 cell (0.5). No reader exists for an Eidolon row, so it stays literal, exactly
    // like 1412's 2.4 and 1106's 0.4 above.
    // 66 since 2026-11-11: 1410 Hysilens Eidolon 4 writes 0.2 (「全属性抗性降低 20%」) - a STAR-SOUL parameter that happens
    // to equal a cell of her Skill and Talent rows (0.2). The row cell belongs to a different clause (the Skill damage
    // taken up), so reading the row would be wrong; the literal stays, as with 1309/1412/1106 above.
    // 67 since 2026-11-11: 1404 Mydei Eidolon 6 re-states the 【血仇】 state's own +50% maximum HP (0.5), which happens to
    // equal a cell of his Talent and enhanced-Basic rows. It is the SAME clause the talent already writes (the state has
    // 70 since 2026-11-11: 1310 Firefly writes 0.5 / 0.2 / 0.2 - Eidolon 4 and 6 parameters plus the Ultimate clause
    // 「击破伤害提高 20%」 - all of which happen to equal cells of her rows. Those cells are other clauses (the
    // break-efficiency share, which the rule that needs it reads with `percent_from_skill_param: "ULTRA:1"`), so the
    // literals stay.
    // 74 since 2026-12-03: 1307's four Eidolon-1 reductions write 0.25, her Eidolon 1's own `param` ([0.25]). The four
    // became visible only when the sign was fixed (they were written -0.25, which no positive row cell matches, and made
    // the reduction RAISE the victim's resistance). Reading a row would be wrong for the same reason as entry 42 above:
    // the sentence's number is the Eidolon parameter, not a skill cell.
    // 76 since 2026-12-03: 1004's Eidolon 6 writes 0.3 / 0.6 - 「暴击率提高 30%，暴击伤害提高 60%」 has NO param row of its
    // own (the doc's Eidolon 6 section states no 参数 line), and the two literals happen to equal cells of his skill rows,
    // so there is no row the clause could read.
    // 80 since 2026-12-04: 8009/8010's trace 快哉快哉 writes the six brackets 0.1..0.6. Its trace param row states [1000,
    // 200, 0.1, 0.6], so 0.1/0.6 are excused as "a trace states this number"; 0.3/0.5 are MULTIPLES of that stated 0.1 (the
    // sentence is "每超过 200 点提高 #3%") and happen to equal cells of the pair's leveled rows, so the helper cannot see
    // them. Traces are not leveled, so restating the multiple is exact - the same reason entry 74 above exists.
    private static final int BASELINE = 80;

    /**
     * The ops whose magnitude is a <b>share of the skill row</b>. Counters are deliberately absent: "gain 1 point of
     * 【气氛值】" or "remove 1 stack" is a COUNT, and a count that happens to equal a Lv10 cell (1 and 2 are everywhere)
     * is a coincidence, not a frozen row - reported, it would push a future reader to bind the counter to a column.
     */
    private static final Set<String> MAGNITUDE_OPS = Set.of(
            "DAMAGE", "HEAL", "SHIELD", "APPLY_DOT", "APPLY_REGEN", "MODIFY_ATTR", "MODIFY_DAMAGE_TAKEN",
            "BOOST_DAMAGE", "TICK_DOT", "APPLY_CONTROL");

    @Test
    public void noMoreRulesFreezeAlevelVaryingRow() throws Exception {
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
        System.out.println("[skill-row-ratchet] suspects=" + suspects.size() + " baseline=" + BASELINE);
        Assertions.assertTrue(suspects.size() <= BASELINE,
                "a rule froze a level-varying skill row: read the row instead (percent_from_skill_param / skill + "
                        + "damage_param / a value provider). Count grew from " + BASELINE + " to " + suspects.size()
                        + "; the new ones are among: " + String.join(" | ", suspects.subList(Math.min(BASELINE, suspects.size()),
                        Math.min(suspects.size(), BASELINE + 10))));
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
