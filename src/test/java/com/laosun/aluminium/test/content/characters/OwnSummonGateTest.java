package com.laosun.aluminium.test.content.characters;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.test.support.BattleFixture;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.trigger.TriggerTable.CompiledRule;
import com.laosun.aluminium.utils.CharacterFactory;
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

/**
 * The own-summon gates: a rule that acts when the character's OWN summon acts must not fire for another
 * character's summon. The gate is {@code actor is_my_summon}; the retained {@code actor is_summon} rules in the
 * target-side Ode files are deliberate - their caster is the teammate Cyrene's Demiurge, not the rule owner's
 * memosprite.
 *
 * <p>Each rule below is checked on the condition itself: the compiled rule's gate accepts the owner's summon and
 * rejects a second summon whose master is a different character.
 */
public class OwnSummonGateTest {

    private static final int LEVEL = 80;

    /**
     * Rules that deliberately accept ANY memosprite. The target-side Ode rules are triggered by the teammate
     * Cyrene's Demiurge, not by the rule owner's memosprite; 1512's guest rule watches a guest's summon; and
     * 8007/8008's Eidolon 2 asks for a memosprite that is explicitly NOT their own; 1415's 记忆的净子 trace hands
     * 【未来】 to a teammate's newly summoned memosprite and explicitly excludes her own Demiurge.
     */
    private static final Set<String> DELIBERATE_ANY_SUMMON_RULES = Set.of(
            "memosprite_ode_of_romance_marks_aglaea",
            "memosprite_ode_of_romance_raises_damage_and_pierces_defence",
            "memosprite_ode_of_romance_also_reaches_the_garmentmaker",
            "memosprite_ode_of_passage_makes_his_damage_ignore_defence",
            "memosprite_ode_advances_him_outside_bloodfeud",
            "memosprite_ode_commands_the_godslayer_in_bloodfeud",
            "memosprite_ode_dispels_his_control_debuffs",
            "memosprite_ode_marks_him_for_the_battle",
            "memosprite_ode_raises_his_crit_damage_for_this_cast",
            "memosprite_ode_of_reason_gives_a_point_and_advances_him",
            "memosprite_ode_of_reason_grants_true_knowledge",
            "memosprite_ode_of_trickery_raises_her_damage",
            "trick_ode_lowers_everyone_elses_defence",
            "trick_ode_lowers_the_patrons_defence",
            "memosprite_ode_of_sky_gives_her_energy",
            "memosprite_ode_of_ocean_marks_hysilens",
            "memosprite_ode_of_ocean_raises_her_damage",
            "memosprite_ode_of_law_raises_the_meritorious",
            "earth_ode_raises_the_bondmates_damage",
            "memosprite_ode_of_earth_marks_dan_heng",
            "memosprite_ode_of_genesis_also_reaches_his_memosprite",
            "memosprite_ode_of_genesis_raises_his_attack_and_crit",
            "guest_summon_attack_grants_vibes",
            "eidolon2_another_memosprite_pays_energy",
            "trace_memory_friends_give_a_new_memosprite_future",
            // 1413 行迹 烛火起：「长夜月或我方忆灵施放技能时」 - any allied memosprite, not only her own 长夜.
            "trace_candle_light_memosprite_skill_gains_energy_and_memory",
            // 1413 星魂1：「我方忆灵造成的伤害为原伤害的…」 - any allied memosprite; the companion conditions
            // `actor is_ally` and `!actor is_panel_less_summon` keep it to allied memosprites, not ordinary summons.
            "talent_memosprite_damage_enemy_count_4",
            "talent_memosprite_damage_enemy_count_3",
            "talent_memosprite_damage_enemy_count_2",
            "talent_memosprite_damage_enemy_count_1",
            // 1413 星魂4：「我方忆灵的弱点击破效率提高25%」 - any allied memosprite, guarded to memosprites by
            // `actor is_ally` and `!actor is_panel_less_summon`; it must apply on arrival, not only to her own Evey.
            "eidolon4_all_memosprites_raise_break_efficiency",
            // 1413 星魂6：「我方全体目标的全属性抗性穿透提高20%」 - the later-arrival counterpart excludes her
            // own Evey (handled by the own-summon refresh) and deliberately covers every other allied memosprite.
            "eidolon6_resistance_penetration_reaches_later_allies");

    private static final Map<Integer, List<String>> OWN_SUMMON_RULES = new LinkedHashMap<>();

    static {
        OWN_SUMMON_RULES.put(1112, List.of(
                "numby_strikes_a_debt_marked_target",
                "eidolon2_numby_attack_pays_energy",
                "eidolon4_numby_turn_advances_her",
                "technique_first_attack_pays_energy",
                "trace_technical_adjustment_pays_energy",
                "windfall_spends_an_attack",
                "windfall_ends_when_spent"));
        OWN_SUMMON_RULES.put(1204, List.of(
                "talent_after_the_lord_acts",
                "talent_every_extra_hit_adds_ten_speed",
                "talent_the_lord_resets_after_acting",
                "trace_formation_raises_the_lords_crit_damage",
                "the_lord_strikes_on_its_turn",
                "eidolon1_the_splash_grows_by_a_quarter",
                "eidolon4_every_lord_hit_pays_two_energy",
                "eidolon6_every_hit_adds_a_vulnerable_stack"));
        OWN_SUMMON_RULES.put(1222, List.of(
                "fuyuan_strikes_all_foes",
                "fuyuan_cleanses_and_heals",
                "eidolon4_fuyuan_mends_the_weakest",
                "eidolon6_fuyuan_adds_four_more_instances",
                "eidolon6_fuyuan_presence_lowers_resistance",
                "fuyuan_spends_an_action",
                "fuyuan_leaves_when_spent"));
        OWN_SUMMON_RULES.put(1402, List.of(
                "p1402_memosprite_speed_stack_on_threaded_hit",
                "p1402_eidolon4_the_cap_rises_by_one",
                "eidolon1_threaded_attack_pays_energy_for_the_garmentmaker",
                "eidolon2_a_layer_when_the_memosprite_acts"));
        OWN_SUMMON_RULES.put(1415, List.of(
                "summoned_clears_every_control",
                "after_it_casts_every_ongoing_effect_shortens_by_one",
                "memosprite_ode_marks_the_allies_it_buffs",
                "memosprite_ode_of_sky_stacks_hyacine_when_it_casts",
                "true_self_ode_extra_ice_hit",
                "true_self_ode_marks_cyrene"));
        OWN_SUMMON_RULES.put(1505, List.of(
                "trace_hang_cai_duan_vulnerability",
                "eidolon1_the_fox_grants_one_more_elation_cast"));
        OWN_SUMMON_RULES.put(1512, List.of(
                "eidolon1_pays_the_record_as_true_damage",
                "eidolon6_doubles_the_memosprites_skill_damage"));
    }

    @Test
    public void ownSummonGatesAdmitOnlyTheOwnersSummon() {
        for (Map.Entry<Integer, List<String>> group : OWN_SUMMON_RULES.entrySet()) {
            int ownerCid = group.getKey();
            int helperCid = ownerCid == 1512 ? 1402 : 1512;
            Character owner = CharacterFactory.create(ownerCid, LEVEL);
            Character helper = CharacterFactory.create(helperCid, LEVEL);
            Battle battle = BattleFixture.started(List.of(owner, helper),
                    List.of(BattleFixture.dummy()), BattleFixture.seeded());
            battle.processRequests();
            if (ownerCid == 1222) {
                // Lingsha's Fuyuan is the panel-less summon created by her Skill, not a memosprite.
                battle.castImmediate(owner.getSkills().get(SkillType.SKILL), owner,
                        List.of(battle.enemies().getFirst()));
                battle.processRequests();
            }
            Summon own = ensureSummon(battle, owner);
            Summon other = ensureSummon(battle, helper);
            Assertions.assertNotEquals(own.getMaster(), other.getMaster(),
                    "precondition: the two summons have different masters");

            for (String id : group.getValue()) {
                CompiledRule rule = findRule(owner, id);
                var gate = rule.conditions().stream()
                        .filter(c -> c.source().contains("is_my_summon"))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError(ownerCid + "/" + id
                                + " has no own-summon gate: " + rule.conditions()));
                Assertions.assertTrue(gate.test(context(owner, own, battle)),
                        ownerCid + "/" + id + " accepts the owner's own summon");
                Assertions.assertFalse(gate.test(context(owner, other, battle)),
                        ownerCid + "/" + id + " rejects another character's summon");
            }
        }
    }

    /**
     * Every remaining broad actor-summon gate is on the deliberate list above. Any new {@code actor is_summon}
     * gate is either an own-summon rule that should say {@code actor is_my_summon}, or a new intentional exception
     * that has to be reviewed and given a reason here.
     */
    @Test
    public void everyBroadActorSummonGateIsDeliberate() throws IOException {
        Path directory = Path.of("src", "main", "resources", "game", "characters");
        List<String> offenders = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int scanned = 0;
        try (var files = Files.list(directory)) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                String stem = name.endsWith(".json") ? name.substring(0, name.length() - 5) : "";
                if (stem.isEmpty() || !stem.chars().allMatch(java.lang.Character::isDigit)) {
                    continue;
                }
                JsonObject character = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                JsonElement rules = character.get("rules");
                if (rules == null || !rules.isJsonArray()) {
                    continue;
                }
                for (JsonElement each : rules.getAsJsonArray()) {
                    JsonObject rule = each.getAsJsonObject();
                    scanned++;
                    if (!usesBroadActorSummon(rule.get("when"))) {
                        continue;
                    }
                    String id = rule.get("id").getAsString();
                    seen.add(id);
                    if (!DELIBERATE_ANY_SUMMON_RULES.contains(id)) {
                        offenders.add(name + " :: " + id);
                    }
                }
            }
        }
        Assertions.assertTrue(scanned > 500, "the scan must see the shipped character rules (read " + scanned + ")");
        System.out.println("[own-summon] character rules scanned=" + scanned + " broad gates=" + seen.size()
                + " new=" + offenders.size());
        Assertions.assertEquals(List.of(), offenders,
                "a broad actor is_summon gate must be changed to is_my_summon or justified in the deliberate list: "
                        + offenders);
        Assertions.assertEquals(DELIBERATE_ANY_SUMMON_RULES, seen,
                "the deliberate list and the shipped broad gates have drifted apart");
    }

    private static boolean usesBroadActorSummon(JsonElement when) {
        if (when == null || when.isJsonNull()) {
            return false;
        }
        if (when.isJsonArray()) {
            for (JsonElement condition : when.getAsJsonArray()) {
                if (isBroadActorSummon(condition)) {
                    return true;
                }
            }
            return false;
        }
        return isBroadActorSummon(when);
    }

    private static boolean isBroadActorSummon(JsonElement condition) {
        if (condition == null || condition.isJsonNull()) {
            return false;
        }
        if (condition.isJsonPrimitive()) {
            return "actor is_summon".equals(condition.getAsString().trim());
        }
        if (!condition.isJsonObject()) {
            return false;
        }
        JsonObject object = condition.getAsJsonObject();
        if (!"entity".equals(object.has("type") ? object.get("type").getAsString() : "")
                || !"actor".equals(object.has("entity") ? object.get("entity").getAsString() : "")) {
            return false;
        }
        JsonElement json = object.get("json");
        if (json == null || !json.isJsonObject()) {
            return false;
        }
        JsonElement flag = json.getAsJsonObject().get("is_summon");
        return flag != null && flag.isJsonPrimitive() && flag.getAsBoolean();
    }

    private static TriggerTable.TriggerContext context(Character owner, Summon actor, Battle battle) {
        return new TriggerTable.TriggerContext(owner, actor, battle.enemies().getFirst(), 0, 0, null, battle, null);
    }

    private static CompiledRule findRule(Character owner, String id) {
        for (TriggerEvent event : TriggerEvent.values()) {
            for (CompiledRule rule : owner.getTriggerTable().rulesFor(event)) {
                if (id.equals(rule.id())) {
                    return rule;
                }
            }
        }
        throw new AssertionError("missing rule " + id + " on character " + owner.getCid());
    }

    private static Summon ensureSummon(Battle battle, Character master) {
        if (battle.summonsOf(master).isEmpty()) {
            Assertions.assertNotNull(battle.summonMemosprite(master),
                    "precondition: " + master.getCid() + " can put its memosprite on the field");
        }
        Assertions.assertFalse(battle.summonsOf(master).isEmpty(),
                "precondition: " + master.getCid() + " has a summon");
        return battle.summonsOf(master).getFirst();
    }
}
