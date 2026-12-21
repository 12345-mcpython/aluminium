package com.laosun.aluminium.utils;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.data.ExRanks;
import com.laosun.aluminium.data.Memosprites;
import com.laosun.aluminium.data.TriggerTables;
import com.laosun.aluminium.energy.EnergyProvider;
import com.laosun.aluminium.energy.NoConventionalEnergyProvider;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.equipment.RelicSuit;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.exceptions.CharacterException;
import com.laosun.aluminium.model.CharacterData;
import com.laosun.aluminium.model.ResourceSpec;
import com.laosun.aluminium.trigger.TriggerTable;
import it.unimi.dsi.fastutil.ints.Int2IntMap;

import java.util.Set;

/**
 * Character factory: build a real character with one call.
 *
 * <pre>{@code
 * Character jingYuan = CharacterFactory.create(1204, 80);
 * jingYuan.getElement();      // THUNDER
 * jingYuan.getPath();         // ERUDITION
 * jingYuan.getMaxEnergy();    // 130
 * jingYuan.getAggro(); // 5
 * }</pre>
 *
 * <p>It is essentially a thin wrapper around {@code Character.builder()} - the stat pipeline
 * (level scaling / light cone / relics / traces / extra bonuses) was already complete; what this class
 * adds is the character identity fields: element, path, aggro, max energy (see
 * {@code Character.Builder#build()}).
 *
 * <p>Division of labour with {@link Character#fromAttributes}: that one is the test/placeholder
 * entry point (no element, no path, max energy 0, all skills placeholders); this one is the real
 * character entry point. All new code uses this one.
 *
 * <p><b>Skill assembly is wired up</b>: a character built by {@code create()} carries
 * {@code DefaultSkill} with the real slot mapping (basic attack 1 / skill 2 / ultimate 3 /
 * talent 4); there is only one mapping table ({@code Constant.SKILL_SLOT}) and the assembly point is
 * {@code Character.Builder#build()} - see {@code Constant.SKILL_SLOT}. Map basic attack (6) / technique
 * are not installed here; they are attached by {@code Battle.startBattle()}.
 *
 * <p>Note: This class only handles character identity and resources and does not touch skill
 * multipliers: follow-up attacks/summons are not handled yet.
 */
public final class CharacterFactory {
    /**
     * Characters that go through stacks/special resources instead of conventional energy (the
     * "capabilities the engine does not have yet" bucket of the three-way split).
     *
     * <p>What they accumulate in the game is [追忆] (Reminiscence) / [新蕊] (New Bud) / [火种]
     * (Kindling) / points; conventional energy gain is meaningless for them. And {@code castUltra}
     * only looks at {@code currentEnergy >= maxEnergy}, so without blocking them they could fill the
     * bar by "getting hit" and fire an ultimate that should not exist (Acheron (黄泉) caps at 9).
     *
     * <p>Putting the check at the assembly point is explicitly allowed (the provider registry /
     * the assembly point are the only places where a cid may appear). Once the {@code Resource}
     * abstraction lands, this table evolves into a "character to resource implementation" registry.
     */
    private static final Set<Integer> SPECIAL_RESOURCE_CHARACTERS = Set.of(
            1220,   // Feixiao (飞霄): stacks (ultimate threshold 6, cap 12)
            1308,   // Acheron (黄泉): stacks (cap 9)
            1407,   // Castorice (遐蝶): [新蕊] (max_energy is null; there was never an energy bar)
            1408,   // Phainon (白厄): [火种] (cap 12)
            1415,   // Cyrene (昔涟): [追忆]
            1506,   // Silver Wolf LV.999 (银狼LV.999): the Elation (欢愉) system
            1511    // Aeon * Aha (星神★阿哈): [愿力] (8 unlocks the Ultimate, 3 more may overflow)
    );

    /**
     * The "not credited" provider shared by the characters above (stateless, so shareable).
     */
    private static final EnergyProvider NO_CONVENTIONAL_ENERGY = new NoConventionalEnergyProvider();

    private CharacterFactory() {
    }

    /**
     * Build a fully promoted real character.
     *
     * <p>"Fully promoted" means promoted up to the cap for the current level (Lv80 to promoted 6
     * times), which is exactly the {@code true} in
     * {@code LevelPromotionCalc.calcCharacterRate(level, true)}.
     * Jing Yuan (景元) Lv80 promoted HP is exactly = {@code 158.4 x .35 = 1164.24}, matching the game.
     *
     * @param cid   character id (see {@code character_data.json})
     * @param level level (1-80)
     * @return the real character
     * @throws CharacterException if the character does not exist
     */
    public static Character create(int cid, int level) {
        return create(cid, level, true);
    }

    /**
     * Build a real character.
     *
     * @param cid      character id
     * @param level    level (1-80)
     * @param promoted whether the character is promoted ({@code false} = not promoted, lower stat
     *                 sheet; for the difference between the two see
     *                 {@link LevelPromotionCalc#calcCharacterRate(int, boolean)})
     * @return the real character
     * @throws CharacterException if the character does not exist
     */
    public static Character create(int cid, int level, boolean promoted) {
        return create(cid, level, promoted, null);
    }

    /**
     * Builds a real character with a light cone.
     *
     * <p>The cone has to be supplied here rather than assigned afterwards: the stat-sheet pipeline
     * consumes it during {@code Character.Builder#build()} (the calculator takes the weapon as an
     * input), so {@code character.setWeapon(...)} on an already-built character would change the
     * field but not the sheet.
     *
     * @param cid      character id
     * @param level    level (1-80)
     * @param promoted whether the character is promoted
     * @param weapon   the light cone, or {@code null} for none
     * @return the real character
     * @throws CharacterException if the character does not exist
     */
    public static Character create(int cid, int level, boolean promoted, Weapon weapon) {
        return create(cid, level, promoted, weapon, null);
    }

    /**
     * Builds a real character with a light cone and a relic suit.
     *
     * <p>Both have to be supplied here rather than assigned afterwards, for the same reason as the cone
     * above: the stat-sheet pipeline consumes them during {@code Character.Builder#build()}. A suit handed
     * in here also carries its relic sets, so any 2-piece / 4-piece bonus it satisfies reaches the sheet
     * (see {@code RelicSuit.appendTo}).
     *
     * @param cid       character id
     * @param level     level (1-80)
     * @param promoted  whether the character is promoted
     * @param weapon    the light cone, or {@code null} for none
     * @param relicSuit the relic suit, or {@code null} for none (the character then wears nothing)
     * @return the real character
     * @throws CharacterException if the character does not exist
     */
    public static Character create(int cid, int level, boolean promoted, Weapon weapon, RelicSuit relicSuit) {
        return create(cid, level, promoted, weapon, relicSuit, 0);
    }

    /**
     * The same, reading the character row from a chosen data pack.
     *
     * @param data      the data pack
     * @param cid       character id
     * @param level     level (1-80)
     * @param promoted  whether the character is promoted
     * @param weapon    the light cone, or {@code null}
     * @param relicSuit the relic suit, or {@code null}
     * @return the character
     * @throws CharacterException if the character does not exist
     */
    public static Character create(GameData data, int cid, int level, boolean promoted, Weapon weapon,
                                   RelicSuit relicSuit) {
        return create(data, cid, level, promoted, weapon, relicSuit, 0);
    }

    /**
     * The full entry point: the same character, with a number of active Eidolon ranks (星魂).
     *
     * <p><b>Why the rank is a parameter here rather than a lookup.</b> This method is the assembly point - the
     * one place allowed to go from "which character" to "which rules" - and "which Eidolons are active" is
     * part of that question. The engine never resolves it from the cid, and a rule that belongs to an Eidolon
     * carries {@code min_eidolon} so the gate lives in the same file as the mechanic.
     *
     * @param eidolonRank how many ranks are active, {@code 0}-{@code Constant.EIDOLON_MAX_RANK} ({@code 0} = none)
     * @throws IllegalArgumentException when the rank is outside that range - a wrong rank is a content mistake,
     *                                  and silently clamping it would make an Eidolon quietly not exist
     */
    public static Character create(int cid, int level, boolean promoted, Weapon weapon, RelicSuit relicSuit,
                                   int eidolonRank) {
        return create(GameData.DEFAULT, cid, level, promoted, weapon, relicSuit, eidolonRank);
    }

    /**
     * The full entry point, also choosing whether the character wears the 奇缘星魂 (EX rank).
     *
     * <p>EX rank is independent of the ordinary Eidolon rank; its rules are merged from
     * {@code game/ex_ranks/<cid>.json} only for this assembly when {@code exRank} is true.
     */
    public static Character create(int cid, int level, boolean promoted, Weapon weapon, RelicSuit relicSuit,
                                   int eidolonRank, boolean exRank) {
        return create(GameData.DEFAULT, cid, level, promoted, weapon, relicSuit, eidolonRank, exRank);
    }

    /**
     * The same, reading the character's base row from a chosen data pack.
     *
     * <p>The pack currently supplies the character row; skills and traces still resolve through the
     * static tables (their data seam is a later cut).
     *
     * @param data the data pack
     * @return the character
     */
    public static Character create(GameData data, int cid, int level, boolean promoted, Weapon weapon,
                                   RelicSuit relicSuit, int eidolonRank) {
        return create(data, cid, level, promoted, weapon, relicSuit, eidolonRank, false);
    }

    /**
     * The same, with the optional 奇缘星魂 (EX rank) equipped for this assembly.
     *
     * @param exRank whether this character's EX-rank mechanics and kit are active
     */
    public static Character create(GameData data, int cid, int level, boolean promoted, Weapon weapon,
                                   RelicSuit relicSuit, int eidolonRank, boolean exRank) {
        if (eidolonRank < 0 || eidolonRank > Constant.EIDOLON_MAX_RANK) {
            throw new IllegalArgumentException(
                    "eidolonRank must be 0-" + Constant.EIDOLON_MAX_RANK + " (0 = no Eidolons), got "
                            + eidolonRank);
        }
        if (exRank && !ExRanks.exists(cid)) {
            throw new IllegalArgumentException(
                    "character " + cid + " has no EX rank to equip (data/ex_ranks.json has no row for it)");
        }
        boolean enhancedSkills = data.triggerTables().of(cid).isEnhancedSkills();
        Character.Builder builder = Character.builder().cid(cid).level(level).eidolonRank(eidolonRank)
                .exRank(exRank)
                .characterDataProvider(data.characters()::get)
                .skillTraces(data.skillTraces())
                .skills(data.skillsFor(cid, enhancedSkills));
        if (promoted) {
            builder = builder.isPromote();
        }
        if (weapon != null) {
            builder = builder.weapon(weapon);
        }
        if (relicSuit != null) {
            builder = builder.relicSuit(relicSuit);
        }
        // -: attach the character's data-driven mechanics. This is the assembly point -- the
        // one place allowed to go from "which character" to "which rules". Characters with no
        // file get the empty table, which is the normal state for the ones not data-ised yet.
        // Worn relic sets contribute their own rules on top (see `effectiveTriggerTable`).
        TriggerTable table = effectiveTriggerTable(data, cid, relicSuit);
        // A light cone's own abilities are rules of the same kind, so they merge here, at the same
        // assembly point as a relic set's -- one line, because the create method already receives the Weapon.
        if (weapon != null) {
            table = table.plus(data.weaponTriggerTables().of(weapon.getWid(), weapon.getRank()));
        }
        if (exRank) {
            table = requireReadableResources(cid, table.plus(TriggerTables.exRank(cid)));
        }
        builder = builder.triggerTable(table);
        Character character = builder.build();
        // the resources this character declares ("charge, cap 3 points"). Registered after the build
        // because the manager belongs to the combatant, and from the declaration rather than from the JSON
        // directly, so the cap a rule is gated on is the same number that was registered -- there is one
        // reader of the declaration (`requireReadableResources`), not two.
        for (ResourceSpec spec : table.resources()) {
            // A PARTY-scoped declaration is NOT registered per character: `ResourceManager.register` itself
            // refuses an unwired scope because "a party-level resource needs a PER-BATTLE owner", and `Battle` is that owner
            // (it registers these from the party's declarations at the start of the battle). Registering a copy here as well would
            // quietly give the declaring character a private counter and the shared one would read 0 -- measured, before this.
            if ("PARTY".equalsIgnoreCase(spec.scope() == null ? "" : spec.scope().trim())) {
                continue;
            }
            // The declared overflow rides along.
            character.getResources().register(spec.id(), spec.max(), spec.initial(),
                    spec.overflow() == null ? 0 : spec.overflow());
            if (Boolean.TRUE.equals(spec.paysSkillPoints())) {
                character.getResources().markSkillPointPayment(spec.id());
            }
        }
        // stack/special-resource characters: swap out conventional energy gain (otherwise they could fill the bar just by getting hit and fire an ultimate they should not have)
        if (SPECIAL_RESOURCE_CHARACTERS.contains(cid)) {
            character.setEnergyProvider(NO_CONVENTIONAL_ENERGY);
        }
        return character;
    }


    /**
     * The character's own trigger rules plus those of every relic set it wears enough pieces of.
     *
     * <p>A relic set's rules are the same kind of rule as a character's (same JSON shape, same ops,
     * same events - see {@link com.laosun.aluminium.data.RelicTriggerTables}), so "which set bonuses
     * are live" is a table merge rather than a second mechanism. This is the assembly point where the
     * merge happens: whoever builds the character decides, and the engine never looks a table up by
     * cid or by set id at battle time.
     *
     * <p>Composition rules, spelled out because they are the whole content of this method:
     * <ul>
     *   <li>No suit / a suit with no set ids to exactly the character's own table, so an unequipped
     *       character behaves precisely as it did before relic rules existed;</li>
     *   <li>Per set, the rules of the <b>highest threshold met</b> are used, and those already
     *       include the lower tiers ({@code RelicTriggerTables.Rules#at});</li>
     *   <li>A set with no rule file contributes nothing (most sets today - including the reference
     *       team's build, so no existing battle changes behaviour).</li>
     * </ul>
     *
     * @param data      the data pack
     * @param cid       the character id
     * @param relicSuit the worn suit, or {@code null}
     * @return the effective table; never {@code null}
     */
    private static TriggerTable effectiveTriggerTable(GameData data, int cid, RelicSuit relicSuit) {
        TriggerTable table = data.triggerTables().of(cid);
        if (relicSuit != null) {
            for (Int2IntMap.Entry worn : relicSuit.piecesPerSet().int2IntEntrySet()) {
                table = table.plus(data.relicTriggerTables().of(worn.getIntKey(), worn.getIntValue()));
            }
        }
        // ONE exit point, so the checks below cannot be skipped by a branch. It was written at both returns
        // first, and mutation testing showed the no-suit branch was then covered by nothing: a test that
        // exercises one path has to be exercising the only path.
        return requireReadableResources(cid, requireSummonable(cid, table));
    }

    /**
     * Counters the BATTLE owns, which no character declares.
     *
     * <p>「战技点」 is the first: it lives in {@code Battle.skillPointPolicy}, so a character cannot declare it and a
     * declaration would have to invent a cap the battle already knows. Content still spells it like any other counter, and
     * {@code TriggerInterpreter} routes the write to the battle.
     */
    private static final java.util.Set<String> BATTLE_OWNED_COUNTERS = java.util.Set.of("sys:skill_points");

    /**
     * Refuses a merged table that reads a resource this character never declares.
     *
     * <p><b>Why the check lives here</b>, exactly like {@link #requireSummonable}: {@code self_resource:<NAME>}
     * is read from the combatant's own {@code ResourceManager}, and a rule file cannot know its own cid - while a
     * <b>relic</b> rule is shared by every wearer. The assembly point is the first place that knows both the
     * character and the full set of rules it ends up with.
     *
     * <p><b>The failure being prevented.</b> An undeclared resource is not an error at any layer below:
     * {@code ResourceManager.gain} answers {@code 0} ("nothing credited") and {@code value} answers {@code 0}
     * ("empty"). So a rule that grants "charge" would fire and grant nothing, and a rule gated on
     * {@code self_resource:充能 >= 3} would compile, load, and never fire - the wrong answer with no symptom that
     * this project refuses. Checked at build time so the message arrives while the character is being created,
     * naming the resource and the file to declare it in, rather than never arriving at all.
     *
     * <p><b>Public on purpose</b> (same reason as {@code requireSummonable}): it is the one entry point for
     * "is this character's rule set satisfiable", and a test cannot otherwise reach it without shipping a
     * broken character file.
     *
     * @param cid   the character the table was merged for
     * @param table the effective (already merged) table
     * @return the same table, for chaining
     * @throws CharacterException when a rule reads or writes a resource that is not declared
     */
    public static TriggerTable requireReadableResources(int cid, TriggerTable table) {
        for (String referenced : table.referencedResources().stream().sorted().toList()) {
            // The BATTLE's own counters are not declared by a character, because no character owns them: the skill points
            // live in `Battle.skillPointPolicy`, and `TriggerInterpreter` reaches them through its own branch. Reader: 1506
            // Silver Wolf LV.999's 【爆爆爆炸蛋】 - 「恢复 2 个战技点」. Measured: nothing had ever gained or spent them, so
            // this exemption is where the name becomes reachable rather than a declaration nobody could honestly write.
            if (BATTLE_OWNED_COUNTERS.contains(referenced)) {
                continue;
            }
            boolean declared = table.resources().stream().anyMatch(spec -> spec.id().equals(referenced));
            if (!declared) {
                throw new CharacterException(
                        "Character " + cid + " has a rule that uses the resource \"" + referenced
                                + "\", which the character does not declare. Add it to the \"resources\" block "
                                + "of resources/game/characters/" + cid + ".json (e.g. { \"id\": \"" + referenced
                                + "\", \"max\": 3 }) — without a declaration every gain of it is silently "
                                + "credited as 0 and every read of it is 0, so the rule would do nothing and "
                                + "report nothing. ⚠ A relic-set rule may be the source: those are shared by "
                                + "every wearer, so this can only be checked here, at assembly.");
            }
        }
        return table;
    }

    /**
     * Refuses a merged table whose {@code SUMMON} rules this character could never satisfy.
     *
     * <p><b>Why the check lives here.</b> "summon a memosprite on entering battle" is only meaningful for a character with a
     * memosprite spec ({@code resources/game/memosprites/<cid>.json}), and a rule file cannot know its own cid:
     * {@link TriggerTable} is compiled from the file alone, and a <b>relic</b> rule is shared by every wearer.
     * The assembly point is the first place that knows both the character and the full set of rules it ends up
     * with, so it is the only place this can be caught at build time instead of in the middle of a battle.
     *
     * <p>The failure mode being prevented: the op would load, fire, and only then throw from inside
     * {@code SummonFactory} - during {@code startBattle}, with a message about a missing file arriving long
     * after the rule was written. Here the same message arrives when the character is built.
     *
     * <p><b>Public on purpose.</b> It is the one entry point for "is this character's rule set satisfiable",
     * and a test cannot otherwise reach it: the alternative would be shipping a character file that uses
     * {@code SUMMON} without a spec, which is precisely the broken state this refuses.
     *
     * @param cid   the character the table was merged for
     * @param table the effective (already merged) table
     * @return the same table, for chaining
     * @throws CharacterException when the table uses {@code SUMMON} and the character has no memosprite spec
     */
    public static TriggerTable requireSummonable(int cid, TriggerTable table) {
        if (table.usesOp("SUMMON") && !Memosprites.exists(cid)) {
            // A rule that marks its SUMMON `panel_less` needs NO spec: the entity inherits the character own attributes
            // (神君 / 阿哈 / 浮元). Everything else still demands one - that is the case this guard exists for.
            boolean panelLessOnly = true;
            int summonEffects = 0;
            for (com.laosun.aluminium.enums.TriggerEvent event : com.laosun.aluminium.enums.TriggerEvent.values()) {
                for (TriggerTable.CompiledRule rule : table.rulesFor(event)) {
                    for (com.laosun.aluminium.model.EffectSpec effect : rule.effects()) {
                        if (!"SUMMON".equalsIgnoreCase(effect.getOp())) {
                            continue;
                        }
                        summonEffects++;
                        if (!Boolean.TRUE.equals(effect.getPanelLess())) {
                            panelLessOnly = false;
                        }
                    }
                }
            }
            if (summonEffects > 0 && panelLessOnly) {
                return table;
            }
            throw new CharacterException(
                    "Character " + cid + " has a rule that uses the SUMMON op, but no memosprite spec: add "
                            + "resources/" + Memosprites.DIR + "/" + cid + ".json (or drop the rule). A "
                            + "relic-set rule may be the source -- those are shared by every wearer, so this "
                            + "can only be checked here, at assembly.");
        }
        return table;
    }

    /**
     * Whether this character goes through stacks/special resources (rather than conventional energy).
     *
     * <p>Gives the caller a "ask first, then wire up" hook, and also lets tests and the future
     * resource registry reuse the same table.
     */
    public static boolean usesSpecialResource(int cid) {
        return SPECIAL_RESOURCE_CHARACTERS.contains(cid);
    }

    /**
     * Whether the character exists (whether this id is in the data).
     *
     * <p>Gives the caller an "ask first, then build" hook, so it does not have to probe by catching
     * {@link CharacterException}.
     */
    public static boolean exists(int cid) {
        return exists(GameData.DEFAULT, cid);
    }

    /**
     * Whether the character exists in a chosen data pack.
     *
     * @param data the data pack
     * @param cid  the character id
     * @return whether the id is present
     */
    public static boolean exists(GameData data, int cid) {
        return data.characters().containsKey(cid);
    }

    /**
     * Get the raw character data (without computing the stat sheet).
     *
     * @param cid character id
     * @return the data row
     * @throws CharacterException if the character does not exist
     */
    public static CharacterData data(int cid) {
        return data(GameData.DEFAULT, cid);
    }

    /**
     * Get the raw character row from a chosen data pack.
     *
     * @param data the data pack
     * @param cid  the character id
     * @return the data row
     * @throws CharacterException if the character does not exist
     */
    public static CharacterData data(GameData data, int cid) {
        CharacterData row = data.characters().get(cid);
        if (row == null) {
            throw new CharacterException.CharacterNotFoundException(
                    String.format("Character '%s' not found", cid));
        }
        return row;
    }
}
