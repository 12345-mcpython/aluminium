package com.laosun.aluminium.enums;

import lombok.Getter;

import java.util.Locale;
import java.util.Map;

/**
 * The damage type of one damage instance (basic attack / skill / ultimate / break / DOT / true damage…).
 *
 * <p>Two game rules live on the type itself as data, so callers never have to
 * remember them:
 * <ul>
 *   <li>{@link #isCrittable()} - break / super break / DOT / true damage never crit
 *   (break, super break, DOT and true damage get no crit stats); elation damage does get crit stats
 *   (HSR.md §6.4).</li>
 *   <li>{@link #isBoostable()} - break / super break / true damage are not boosted by
 *   the damage-bonus zone (break and true damage get no DMG boost), and elation damage is likewise
 *   unaffected by damage-increasing effects
 *   (HSR.md §6.5 / GLOSSARY).</li>
 * </ul>
 *
 * <p>{@link com.laosun.aluminium.damage.Damage.Area#applies(DamageType)} consumes
 * both flags, so a zone removes itself instead of relying on callers not to add it.
 *
 * <h2>Which values are actually used Note:</h2>
 *
 * <p>These enum values are laid out to spec, but the engine currently only uses some of them.
 * Do not assume that being declared means being wired up:
 *
 * <table>
 *   <caption>Which damage types the engine actually produces</caption>
 *   <tr><th>Type</th><th>Status</th></tr>
 *   <tr><td>{@link #NORMAL}</td><td>The only actual outlet of character skills - the data has
 *       no {@code damage_type} field (see the keys of {@code skills.json}), so skills/ultimates are
 *       recorded as {@code NORMAL} too.
 *       Note: There is currently no behavioral difference: the crittable and boostable flags of
 *       {@code NORMAL}/{@code SKILL}/{@code ULTRA} are identical, so for now it does not affect the
 *       numbers</td></tr>
 *   <tr><td>{@link #ADDITIONAL} / {@link #TRUE}</td><td>Additional damage / true damage</td></tr>
 *   <tr><td>{@link #BREAK} / {@link #SUPER_BREAK} / {@link #DOT}</td><td>Break / super break / DOT</td></tr>
 *   <tr><td>{@link #SKILL} / {@link #ULTRA}</td><td>0 references - cannot be distinguished
 *       until the skill data gains a {@code damage_type} (everything is {@code NORMAL} for now)</td></tr>
 *   <tr><td>{@link #EXTRA}</td><td>0 references - the "extra damage" in the spec, with no source</td></tr>
 *   <tr><td>{@link #TECHNIQUE}</td><td>0 references - technique damage; the technique itself is
 *       currently only attached in {@code Battle.startBattle()} and its effect is not
 *       implemented</td></tr>
 *   <tr><td>{@link #MEMORY}</td><td>0 references - memosprite damage, waiting on summon support</td></tr>
 *   <tr><td>{@link #ELATION}</td><td>0 references - the elation system; not even
 *       {@code elation_basic_level_damage.json} has been loaded yet</td></tr>
 * </table>
 */
@Getter
public enum DamageType {
    NORMAL("normal", true, true), SKILL("skill", true, true),
    ULTRA("ultra", true, true), ADDITIONAL("additional", true, true),
    // ⚠ A Talent's follow-up. It IS additional damage -- same crit/boost flags, same follow-up boost -- with the
    // difference that the engine can NAME it, which `ADDITIONAL` alone could not: a Talent's hit, a counter and an ultimate's
    // extra hits were indistinguishable to a screen. Stated here rather than inferred downstream, because the rule says so
    // (`SkillType.TALENT`) and inference was tried six times in the front end and broke a different case each time.
    TALENT("talent", true, true),
    BREAK("break", false, false), SUPER_BREAK("super_break", false, false),
    DOT("dot", false, true), EXTRA("extra", true, true),
    // The periodic damage attached by a weakness break. It is still "a DOT" for
    // `damage_is_dot` / `damage_type_is DOT`, but it takes neither the DMG-boost
    // bucket nor the fatigue zone (capture 20261224: raw x zones equals the game's
    // number without added_ratio or attacker_fatigue_ratio).
    BREAK_DOT("break_dot", false, false),
    // Maze Skill
    TECHNIQUE("technique", true, true), MEMORY("memory", true, true),
    ELATION("elation", true, false), TRUE("true", false, false);

    private final String name;
    private final boolean isCrittable;
    /**
     * Whether the damage-bonus zone applies to this type.
     */
    private final boolean isBoostable;

    private static final Map<String, DamageType> MP = Map.ofEntries(
            Map.entry("normal", NORMAL),
            Map.entry("skill", SKILL),
            Map.entry("ultra", ULTRA),
            Map.entry("additional", ADDITIONAL),
            Map.entry("talent", TALENT),
            Map.entry("break", BREAK),
            Map.entry("super_break", SUPER_BREAK),
            Map.entry("dot", DOT),
            Map.entry("extra", EXTRA),
            Map.entry("break_dot", BREAK_DOT),
            // Maze Skill
            Map.entry("technique", TECHNIQUE),
            Map.entry("memory", MEMORY),
            Map.entry("elation", ELATION),
            Map.entry("true", TRUE)
    );

    DamageType(String st, boolean crittable, boolean boostable) {
        isCrittable = crittable;
        isBoostable = boostable;
        name = st;
    }

    /**
     * Looks up a damage type by its {@link #name} string, case-insensitive.
     *
     * @param string the damage type name, e.g. {@code "break"}, {@code "SUPER_BREAK"}
     * @return the matching damage type
     * @throws IllegalArgumentException if no match is found
     */
    public static DamageType fromString(String string) {
        DamageType type = string == null ? null : MP.get(string.toLowerCase(Locale.ROOT));
        if (type == null) {
            throw new IllegalArgumentException("Unknown DamageType: " + string);
        }
        return type;
    }

    /**
     * Whether this type is periodic damage, including the damage over time a
     * weakness break applies. `damage_is_dot` and `damage_type_is DOT` read this:
     * a break's bleed is still ["持续伤害"] even though its zones differ from a
     * skill-applied DOT.
     */
    public boolean isDot() {
        return this == DOT || this == BREAK_DOT;
    }
}
