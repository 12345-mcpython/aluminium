package com.laosun.aluminium.model;

import com.google.gson.annotations.SerializedName;
import com.laosun.aluminium.enums.DamageElement;

import java.util.List;

/**
 * One row of an enemy action, either an old guessed entry from {@code enemy_skills.json} or a
 * sourced move in {@code game/enemy_kits.json}.
 *
 * <p>The old table predates the monster skill export and carries {@link #guessed()} multipliers.
 * A kit row instead reads a real {@code MonsterSkillConfig} skill: its skill id, trigger key,
 * element, packs and formation come from the raw row and its named ability tasks.
 *
 * @param id         skill id (unique; kept as the key for wiring up the real skill table later)
 * @param name       display name
 * @param element    damage element; {@code null} = use the monster's own {@code stance_type} (the
 *                   template's toughness attribute)
 * @param multiplier multiplier: {@code base = enemy attack  x  multiplier}
 * @param hits       number of <b>segments</b> (each settles independently and rolls crit
 *                   independently). Note: See the note below - this is <b>not</b> a target count.
 * @param damageType damage type string (see {@code DamageType.fromString}); {@code null} = normal
 * @param effect     skill shape ({@code SingleAttack} / {@code AoEAttack} / {@code Blast}, parsed by
 *                   {@code SkillEffectType.fromString}; {@code Bounce} redraws a victim per hit);
 *                   {@code null} = single target
 * @param guessed    whether the multiplier is a guessed value
 * @param triggerKey the game's trigger key for a sourced kit row
 * @param neighbourMultiplier a Blast neighbour's share, or {@code null} to use {@link #multiplier()}
 * @param sweep      {@code left}/{@code right} for a three-target sweep from that end, else {@code null}
 * @param packetMultipliers per-pack shares when they differ, else {@code null} for equal hits
 * @param nonDamaging     true for an action that is still cast and followed by its trigger rules but has no damage row;
 *                        its multiplier is zero and it never calls damage, toughness reduction or attack events
 *
 *                   <p>Note: <b>{@code hits} means segments here, not targets.</b> The plan for a future
 *                   enemy skill table gives its {@code hits} field the meaning "how many targets, 0 = all". The two must
 *                   not be merged silently: the shipped entries were written as segments (8013010 "Trampling Stomp" has
 *                   {@code hits: 2} and means two segments on one target), so reusing the name for a target count when
 *                   the real table lands would change every existing enemy's behaviour without a single test failing.
 *                   Target count is expressed by {@link #effect()} instead, which is additive and defaults to today's
 *                   behaviour.
 */
public record EnemySkillData(int id,
                             Translate name,
                             DamageElement element,
                             double multiplier,
                             int hits,
                             @SerializedName("damage_type") String damageType,
                             String effect,
                             boolean guessed,
                             @SerializedName("trigger_key") String triggerKey,
                             @SerializedName("neighbour_multiplier") Double neighbourMultiplier,
                             @SerializedName("sweep") String sweep,
                             @SerializedName("packet_multipliers") List<Double> packetMultipliers,
                             @SerializedName("non_damaging") Boolean nonDamaging) {
}
