package com.laosun.aluminium.enums;

import com.google.gson.annotations.SerializedName;
import lombok.Getter;

import java.util.HashMap;
import java.util.Map;

/**
 * All character and equipment attribute types used in combat stat calculation.
 *
 * <p>Attributes fall into two categories:
 * <ul>
 *   <li><b>Base attributes</b> ({@code isPercent = false}): HEALTH, ATTACK, DEFENCE, SPEED -
 *   these have raw numeric values and can receive percentage-based bonuses via their
 *   corresponding PERCENT variants.</li>
 *   <li><b>Percent/rate attributes</b> ({@code isPercent = true}): all others - these
 *   represent ratios (e.g. CRIT_CHANCE is between 0 and 1) and are not affected by
 *   percentage-based bonus conversion.</li>
 * </ul>
 *
 * <p>In the internal attribute array built by {@link com.laosun.aluminium.utils.AttributeBuilder},
 * PERCENT-typed attributes are stored as {@code null} because their values are merged into
 * the corresponding base attribute's modifier list.
 */
@Getter
public enum AttributeType {
    @SerializedName("health") HEALTH("health", false),
    @SerializedName("defence") DEFENCE("defence", false),
    @SerializedName("attack") ATTACK("attack", false),
    @SerializedName("speed") SPEED("speed", false),
    // In the attribute calculate these are temporary value need be null.
    @SerializedName("health_percent") HEALTH_PERCENT("health_percent"),
    @SerializedName("defence_percent") DEFENCE_PERCENT("defence_percent"),
    @SerializedName("attack_percent") ATTACK_PERCENT("attack_percent"),
    @SerializedName("speed_percent") SPEED_PERCENT("speed_percent"),
    // end value

    @SerializedName("crit_chance") CRIT_CHANCE("crit_chance"),
    @SerializedName("crit_attack") CRIT_ATTACK("crit_attack"),
    /**
     * 「受到的**暴击伤害**提高 X%」 - the RECEIVING side of a critical hit. Distinct from {@link #CRIT_ATTACK} (the attacker's
     * own multiplier) and from the damage-taken zone (which scales the whole hit): a rule that says only CRITICAL hits hurt
     * more needs this number. 0 by default; {@code MODIFY_ATTR} writes it like any other attribute.
     */
    @SerializedName("crit_damage_taken") CRIT_DAMAGE_TAKEN("crit_damage_taken"),
    @SerializedName("effect_hit_rate") EFFECT_HIT_RATE("effect_hit_rate"),
    @SerializedName("effect_resistance") EFFECT_RESISTANCE("effect_resistance"),

    /**
     * 「虚弱」 - the ATTACKER's fatigue: the game multiplies the hit by {@code 1 - FATIGUE_RATIO}
     * ({@code FatigueRatio}, 0x540 in the game's formula). 0 by default, so a character that is never weakened carries no
     * extra zone.
     *
     * <p>Why an attribute rather than a buff: the game stores it on the attacker's damage formula, next to the crit numbers,
     * and a rule that says 「伤害降低 X%」 is a modifier on the unit - the same shape as every other boost here.
     */
    @SerializedName("fatigue_ratio") FATIGUE_RATIO("fatigue_ratio"),
    /**
     * The DEFENDER's floor for {@link #FATIGUE_RATIO}: the fatigue multiplier never drops below this
     * ({@code MinimumFatigueRatio}, 0x508). 0 means "no floor stated".
     */
    @SerializedName("minimum_fatigue_ratio") MINIMUM_FATIGUE_RATIO("minimum_fatigue_ratio"),

    @SerializedName("outgoing_healing_boost") OUTGOING_HEALING_BOOST("outgoing_healing_boost"),
    @SerializedName("heal_taken_ratio") HEAL_TAKEN_RATIO("heal_taken_ratio"),

    @SerializedName("breaking_effect") BREAKING_EFFECT("breaking_effect"),
    /**
     * How much a BREAK hit is worth.
     *
     * <p>A channel of its own because {@link DamageType#BREAK} is deliberately NOT boostable: the ordinary DMG
     * boost zone never touches break damage, so a sentence about break damage needs somewhere else to land. It
     * multiplies the break BASE (see {@code BreakDamageCalculator.build}), next to break effect.
     */
    @SerializedName("break_damage_boost") BREAK_DAMAGE_BOOST("break_damage_boost"),
    /**
     * How much less damage this unit TAKES, across every element (
     * "使我方全体的全属性抗性提高").
     *
     * <p>The victim-side twin of {@link #RESISTANCE_REDUCTION}: that one is stated on the ATTACKER and
     * lowers the target's resistance, this one is stated on the VICTIM and raises its own. Both feed the same
     * subtraction in the resistance zone, and neither is folded into penetration -- a negative resistance is
     * meant to be fully effective, which is why the zone's clamp must not swallow them.
     */
    @SerializedName("all_type_resistance") ALL_TYPE_RESISTANCE("all_type_resistance"),
    @SerializedName("energy_regeneration_rate") ENERGY_REGENERATION_RATE("energy_regeneration_rate"),

    @SerializedName("physical_damage_boost") PHYSICAL_DAMAGE_BOOST("physical_damage_boost"),
    @SerializedName("fire_damage_boost") FIRE_DAMAGE_BOOST("fire_damage_boost"),
    @SerializedName("ice_damage_boost") ICE_DAMAGE_BOOST("ice_damage_boost"),
    @SerializedName("thunder_damage_boost") THUNDER_DAMAGE_BOOST("thunder_damage_boost"),
    @SerializedName("wind_damage_boost") WIND_DAMAGE_BOOST("wind_damage_boost"),
    @SerializedName("quantum_damage_boost") QUANTUM_DAMAGE_BOOST("quantum_damage_boost"),
    @SerializedName("imaginary_damage_boost") IMAGINARY_DAMAGE_BOOST("imaginary_damage_boost"),

    @SerializedName("damage_penetration") DAMAGE_PENETRATION("damage_penetration"),
    @SerializedName("defence_ignore") DEFENCE_IGNORE("defence_ignore"),

    @SerializedName("all_damage_type_boost") ALL_DAMAGE_TYPE_BOOST("all_damage_type_boost"),

    /**
     * The game's {@code Level_FinalDamageAddedRatio} (damage-object field {@code 0x308}) - the <b>second</b>
     * additive factor of the DMG-boost chain, applied as its own multiplier after the element/all-type/DoT sum.
     *
     * <p>Why it is not folded into {@link #ALL_DAMAGE_TYPE_BOOST}: the game multiplies
     * {@code (1 + Σ元素增伤 + 全属性增伤 + DotDamageAddedRatio) × (1 + Level_FinalDamageAddedRatio)} - two separate
     * factors, so folding them would read a different number whenever both are non-zero
     * ({@code (1+0.2+0.3)=1.5} vs {@code 1.2×1.3=1.56}). See {@code HSR.md} §2.2 / §10.3.
     *
     * <p>Stored as the ratio's DELTA (0 = none), like every boost attribute here, so an unset attribute cannot
     * divide a hit by zero.
     */
    @SerializedName("final_damage_boost") FINAL_DAMAGE_BOOST("final_damage_boost"),
    /**
     * The game's {@code ComboDamageAddedRatio} (field {@code 0x250}) - the combo/co-op attack's own boost, applied
     * as its own multiplier after the crit zone (see {@code HSR.md} §10.3).
     *
     * <p>Neither the documents nor the data use it yet; it exists so that a sentence about it has a home, and so the
     * chain is complete rather than "the factors somebody happened to need".
     */
    @SerializedName("combo_damage_boost") COMBO_DAMAGE_BOOST("combo_damage_boost"),
    /**
     * The game's {@code BaseDamageMultiRatio} (field {@code 0x210}) - a <b>multiplier on the base damage</b> applied
     * after the crit zone, before the absorb subtraction.
     *
     * <p>Stored as a DELTA from 1 ({@code 0} = no change): the game's field is already the multiplier (default
     * {@code 1}), and storing it as-is would make every unset attribute multiply the hit by {@code 0}.
     */
    @SerializedName("base_damage_multi_ratio") BASE_DAMAGE_MULTI_RATIO("base_damage_multi_ratio"),
    /**
     * The defender's {@code Monster_DamageTakenRatio} (field {@code 0x6B0}) - "the monster takes more damage",
     * applied as its <b>own</b> multiplier <b>outside</b> the vulnerability cap.
     *
     * <p>Why it is separate: the capped vulnerability zone is {@code min(3.5, 1 + Σ单元易伤 + 全属性易伤)}, and the
     * game multiplies this ratio <i>after</i> that cap. Folding it in would silently lose any part above the cap.
     */
    @SerializedName("monster_damage_taken") MONSTER_DAMAGE_TAKEN("monster_damage_taken"),

    /**
     * The defender's per-element absorb - the game's {@code Defender_*Absorb} fields (e.g. {@code 0x678} for
     * physical). <b>Subtracted</b> from the settled damage after every multiplier, not multiplied into it
     * ({@code HSR.md} §2.2 "吸收是减法项").
     *
     * <p>Stored in damage units (the same units as the settled number), because that is what a subtraction can take.
     * No content sets it today, so nothing depends on a finer reading; the per-element split mirrors the game, where a
     * defender can absorb one element and not another.
     */
    @SerializedName("physical_damage_absorb") PHYSICAL_DAMAGE_ABSORB("physical_damage_absorb"),
    @SerializedName("fire_damage_absorb") FIRE_DAMAGE_ABSORB("fire_damage_absorb"),
    @SerializedName("ice_damage_absorb") ICE_DAMAGE_ABSORB("ice_damage_absorb"),
    @SerializedName("thunder_damage_absorb") THUNDER_DAMAGE_ABSORB("thunder_damage_absorb"),
    @SerializedName("wind_damage_absorb") WIND_DAMAGE_ABSORB("wind_damage_absorb"),
    @SerializedName("quantum_damage_absorb") QUANTUM_DAMAGE_ABSORB("quantum_damage_absorb"),
    @SerializedName("imaginary_damage_absorb") IMAGINARY_DAMAGE_ABSORB("imaginary_damage_absorb"),

    /**
     * Damage dealt by <b>follow-up attacks only</b> - i.e. by additional damage
     * ({@code DamageType.ADDITIONAL}), which is the engine's one representation of a follow-up.
     *
     * <p>It sits next to {@link #ALL_DAMAGE_TYPE_BOOST} rather than replacing it: set 115's 2-piece
     * ("Increases the DMG dealt by Follow-Up ATK by 20%") must boost follow-ups and nothing else, so a
     * rule that granted the all-type boost instead would silently buff basic attacks, skills and
     * ultimates too.
     *
     * <p>Applied in {@code Battle.assemble}'s DMG-boost zone, gated on the damage type.
     */
    @SerializedName("follow_up_damage_boost") FOLLOW_UP_DAMAGE_BOOST("follow_up_damage_boost"),
    /**
     * Damage dealt by a <b>memosprite</b> (忆灵) only -- the third sibling of
     * {@link #FOLLOW_UP_DAMAGE_BOOST} and {@link #BASIC_ATTACK_DAMAGE_BOOST}, for "装备者忆灵造成的暴击伤害额外提高 X%".
     *
     * <p>Note: Gated in {@code Battle.assemble} on `attacker == memospriteOf(summon.getMaster())`, NOT on {@code instanceof Summon}:
     * the documents distinguish a memosprite from an ordinary summon, and the loose test would raise a summon's damage under a sentence that
     * never mentions it.
     */
    @SerializedName("memosprite_damage_boost") MEMOSPRITE_DAMAGE_BOOST("memosprite_damage_boost"),

    @SerializedName("elation_damage_boost") ELATION_DAMAGE_BOOST("elation_damage_boost"),

    /**
     * 增笑 -- Elation damage's OWN amplifier, distinct from {@link #ELATION_DAMAGE_BOOST} (欢愉度).
     *
     * <p>The spec keeps them apart on purpose:
     * {@code 基础值 × 欢愉倍率 × (1+欢愉度) × (1+增笑) × (1+笑点×5/(笑点+240))} -- two separate factors, so a rule that
     * grants one must not be written as the other. The corpus glossary says the same: 增笑 is
     * "影响欢愉伤害的特殊效果，可额外提高造成的欢愉伤害".
     *
     * <p><b>No data column.</b> Measured: {@link #BY_GAME_PROPERTY}'s only Elation entry is
     * {@code ElationDamageAddedRatioBase} (the one above), and no game property mentions this concept. So a
     * character's own panel never carries it -- it arrives only from rules, like Pearl's Eidolon 2 (15%).
     */
    @SerializedName("elation_damage_amp") ELATION_DAMAGE_AMP("elation_damage_amp"),

    /**
     * Damage dealt by <b>basic attacks</b> only ("普攻造成的伤害提高 X%") - the basic-attack sibling of
     * {@link #FOLLOW_UP_DAMAGE_BOOST}.
     *
     * <p><b>Why a scoped attribute has to exist at all.</b> A basic attack and a skill are both
     * {@code DamageType.NORMAL}, so the damage <i>type</i> cannot tell them apart - which is why set 108's
     * "the DMG dealt by their Skill and Ultimate increases by 18%" had no way to be expressed. What can tell
     * them apart is the category of the cast that produced the instance
     * ({@code Damage.getCastCategory()}), and {@code Battle.assemble} reads it to pick one of these.
     *
     * <p>Note: <b>Appended at the end of the enum on purpose.</b> {@code CanHit} indexes its attribute array by
     * {@link #ordinal()}, so inserting these next to {@link #FOLLOW_UP_DAMAGE_BOOST} would renumber every
     * constant after it - a silent, whole-engine shift. New constants go at the bottom.
     */
    @SerializedName("basic_attack_damage_boost") BASIC_ATTACK_DAMAGE_BOOST("basic_attack_damage_boost"),

    /**
     * Damage dealt by <b>skills</b> only ("战技造成的伤害提高 X%"). See
     * {@link #BASIC_ATTACK_DAMAGE_BOOST} for why the scope needs its own attribute.
     */
    @SerializedName("skill_damage_boost") SKILL_DAMAGE_BOOST("skill_damage_boost"),

    /**
     * Damage dealt by <b>ultimates</b> only ("终结技造成的伤害提高 X%"). See
     * {@link #BASIC_ATTACK_DAMAGE_BOOST} for why the scope needs its own attribute.
     */
    @SerializedName("ultimate_damage_boost") ULTIMATE_DAMAGE_BOOST("ultimate_damage_boost"),
    /**
     * Damage-over-time only (322 Revelry by the Sea (逐火者的航迹), "使装备者造成的持续伤害额外提高 X%").
     *
     * <p>Note: <b>Appended, never inserted</b>: {@link #ordinal()} is part of the persisted attribute order (see the
     * warning above {@link #BASIC_ATTACK_DAMAGE_BOOST}), so a new scope goes at the end.
     *
     * <p>It is picked by the damage <b>type</b> in {@code Battle}'s assembly, exactly like
     * {@link #FOLLOW_UP_DAMAGE_BOOST} -- a DoT instance is {@code DamageType.DOT}, which the boost zone does
     * <b>not</b> skip (only break / super break / true damage are skipped), so the attribute reaches the instance.
     */
    @SerializedName("dot_damage_boost") DOT_DAMAGE_BOOST("dot_damage_boost"),

    /**
     * "使装备者<b>提供的护盾量</b>提高 X%" - the shield the <b>provider</b> creates absorbs more.
     *
     * <p><b>Whose attribute it is.</b> Unlike every other boost in this enum, it is not read from the dealer or the
     * victim but from the unit <i>granting</i> the shield: "装备者提供的" names the giver, and the same shield given
     * by somebody else is unaffected. That is why {@code Battle.grantShield} takes a provider and why the number is
     * snapshotted into the shield at grant time - a shield already standing does not grow when the giver later picks
     * up a boost.
     *
     * <p><b>Why it needed its own constant instead of reusing {@code MODIFY_ATTR} on an existing one.</b> There is no
     * other attribute that means "how much shield I make": {@code OUTGOING_HEALING_BOOST} is its healing twin, and
     * folding the two together would make "提供的护盾量提高" silently also strengthen heals.
     *
     * <p>Readers: relic 103 Knight of Purity Palace (净庭教宗的圣骑士) 4-piece (20%), relic 128 Self-Enshrouded Recluse (自匿星芒的隐士) 2-piece (10%) and 4-piece (12%), and a
     * light cone (12/15/18/21/24%). All four say "提供的护盾量" - the provider's side, never the receiver's; the
     * receiver-side spelling ("shield gained") has no reader in the corpus and is deliberately not modelled.
     *
     * <p>Note: <b>Appended, never inserted</b>: {@link #ordinal()} indexes every unit's attribute array (see the warning
     * above {@link #BASIC_ATTACK_DAMAGE_BOOST}).
     */
    @SerializedName("shield_boost") SHIELD_BOOST("shield_boost"),

    /**
     * "受到攻击的概率大幅提高" - the <b>soft</b> aggro weight, as a ratio added to the unit's own weight.
     *
     * <p><b>Why it is not {@code TauntBuff}.</b> A taunt is a hard constraint: while it is up, a single-target attack
     * can only pick the taunter. This is the other kind of thing - the same weighted draw, with this unit's weight
     * raised. Writing a taunt for "概率大幅提高" would replace a soft weight with a hard lock, i.e. a different
     * mechanic rather than a different number, which is why March 7th's Skill's third sentence stayed registered for so
     * long instead of being approximated.
     *
     * <p><b>Where the magnitude comes from - it is in the data, not invented.</b> The sentence states no number, but
     * 100102's {@code param_list} has <b>five</b> slots per level and the prose names only four
     * (#1 = DEF share 0.5, #2 = 3 turns, #3 = the 30% gate, #4 = the flat 60); the fifth is a constant <b>5</b>.
     * The game's own ability config for that Skill settles what it is: the shield modifier is attached with the
     * property <b>{@code AggroAddedRatio}</b> on the shield's owner, gated on {@code ByCompareHPRatio} against
     * param #3, where the {@code SuccessTaskList} (HP% >= 30%) carries that fifth value dynamically while the
     * {@code FailedTaskList} (HP% {@code <} 30%) pins it to <b>0</b> - the sentence's gate and its magnitude, one per branch.
     * {@code AggroAddedRatio} is a <i>ratio</i>, so 5 reads as  x (1 + 5) =  x 6 on the unit's weight
     * ({@code Battle.aggroOf}), which is what "大幅提高" means.
     *
     * <p>Note: <b>Appended, never inserted</b>: {@link #ordinal()} indexes every unit's attribute array (see the warning
     * above {@link #BASIC_ATTACK_DAMAGE_BOOST}).
     */
    @SerializedName("aggro_added_ratio") AGGRO_ADDED_RATIO("aggro_added_ratio"),

    /**
     * "使敌方全体<b>全属性抗性降低</b> X%" - the victim-side reduction of its own resistance, applied in the
     * damage pipeline beside penetration.
     *
     * <p><b>Why it is not {@link #DAMAGE_PENETRATION}.</b> Both lower the effective resistance, but the
     * difference shows below zero: penetration is the attacker's side and cannot "ignore" resistance the victim
     * does not have, while a reduction can drive the victim's resistance negative and the engine's own formula
     * already treats that as fully effective ({@code ResistArea.rate()}: {@code 1 - clamp(RES - pen, -1, 0.9)},
     * i.e. 0.1 to 2.0). Folding the two together would make "抗性降低" stop at zero and hand every attacker
     * penetration instead.
     *
     * <p><b>Readers - measured, not assumed.</b> Nineteen corpus documents say
     * "全属性抗性降低"; the engine-side ones are 1004, 1006, 1203, 1218, 1304, 1308, 1321, 1405, 140, 1410,
     * 1504 and 150 (plus 1222/1505, which have no engine file, and the light cone / stat entry documents). Before this constant
     * existed, <b>no</b> shipped file mentioned any resistance-reduction spelling at all.
     *
     * <p>Note: <b>Appended, never inserted</b>: {@link #ordinal()} indexes every unit's attribute array.
     */
    @SerializedName("resistance_reduction") RESISTANCE_REDUCTION("resistance_reduction"),
    /**
     * Per-element resistance reduction: 「处于风化…的敌方目标对应的**风**属性抗性降低 25%」 (1307 Eidolon 1).
     *
     * <p><b>Why one constant per element rather than a scope on {@link #RESISTANCE_REDUCTION}.</b> That one is read at a single
     * place ({@code DamageService}: `rawResist -= …`) where no element is in scope, and a scope field on the modifier would have to
     * be excluded from the ordinary sum or it would double count. Seven constants cost nothing - these are simply never written
     * unless a sentence asks - and that one read site picks the constant matching the instance's element.
     */
    @SerializedName("resistance_reduction_physical") RESISTANCE_REDUCTION_PHYSICAL("resistance_reduction_physical"),
    @SerializedName("resistance_reduction_fire") RESISTANCE_REDUCTION_FIRE("resistance_reduction_fire"),
    @SerializedName("resistance_reduction_ice") RESISTANCE_REDUCTION_ICE("resistance_reduction_ice"),
    @SerializedName("resistance_reduction_thunder") RESISTANCE_REDUCTION_THUNDER("resistance_reduction_thunder"),
    @SerializedName("resistance_reduction_wind") RESISTANCE_REDUCTION_WIND("resistance_reduction_wind"),
    @SerializedName("resistance_reduction_quantum") RESISTANCE_REDUCTION_QUANTUM("resistance_reduction_quantum"),
    @SerializedName("resistance_reduction_imaginary") RESISTANCE_REDUCTION_IMAGINARY("resistance_reduction_imaginary"),
    /**
     * Per-element <b>penetration</b>: 「自身与衣匠的**雷**属性抗性穿透提高 20%」 (1402 Eidolon 6).
     *
     * <p>The attacker-side twin of the per-element reductions above, and for the same reason: the one read site
     * ({@code DamageService}) has the instance's element in scope, so it can pick the constant that names it instead of
     * applying an all-type penetration the sentence never stated.
     */
    @SerializedName("damage_penetration_physical") DAMAGE_PENETRATION_PHYSICAL("damage_penetration_physical"),
    @SerializedName("damage_penetration_fire") DAMAGE_PENETRATION_FIRE("damage_penetration_fire"),
    @SerializedName("damage_penetration_ice") DAMAGE_PENETRATION_ICE("damage_penetration_ice"),
    @SerializedName("damage_penetration_thunder") DAMAGE_PENETRATION_THUNDER("damage_penetration_thunder"),
    @SerializedName("damage_penetration_wind") DAMAGE_PENETRATION_WIND("damage_penetration_wind"),
    @SerializedName("damage_penetration_quantum") DAMAGE_PENETRATION_QUANTUM("damage_penetration_quantum"),
    @SerializedName("damage_penetration_imaginary") DAMAGE_PENETRATION_IMAGINARY("damage_penetration_imaginary"),
    /**
     * 弱点击破效率: how much MORE toughness a hit takes off ({@code 0.2} = +20%). Reader: 1301 Gallagher (加拉赫) Eidolon 6
     * 「弱点击破效率提高 20%」.
     *
     * <p>A ratio attribute of its own rather than a reuse of {@link #BREAKING_EFFECT}: that one scales the break's
     * <b>damage</b>, while this one scales the <b>toughness</b> a hit removes. The two are separate numbers in the game
     * tables, and folding them would make every 「击破特攻」 bonus also shorten every bar.
     */
    @SerializedName("weakness_break_efficiency") WEAKNESS_BREAK_EFFICIENCY("weakness_break_efficiency"),
    /**
     * Multiplier for damage instances produced by an {@code ElationDamage} skill row (1502 Yaoguang E4: her
     * ultimate-queued Aha extra turn makes allies' Elation-skill damage 150% of its original value).
     *
     * <p>Deliberately its own attribute: {@code DamageType.ELATION} is unboostable, so the ordinary DMG-boost,
     * base-multiplier and final-boost zones skip it. This one is read only in {@code SkillExecutor.hit} for a real
     * {@code ELATION_DAMAGE} row, and multiplies the already fully-priced Elation instance as its own final factor.
     */
    @SerializedName("elation_skill_damage_boost") ELATION_SKILL_DAMAGE_BOOST("elation_skill_damage_boost"),
    /**
     * Multiplier for a skill row that keeps its ordinary ATK/row base but settles as ELATION through
     * {@code SkillEffectSpec.damage_as_elation}. Reader: 1506 enhanced basic's hidden-score ramp
     * 「每拥有60点隐藏分，强化普攻期间造成的伤害提高原伤害的15%，最多2层」 - the ordinary all-damage boost cannot
     * reach ELATION instances by design, so this converted-row-specific factor is applied at settlement.
     */
    @SerializedName("elation_converted_damage_boost") ELATION_CONVERTED_DAMAGE_BOOST("elation_converted_damage_boost");

    /**
     * The per-element penetration constant for {@code element}, or the all-type {@link #DAMAGE_PENETRATION} when the
     * element is unknown.
     */
    public static AttributeType penetrationFor(com.laosun.aluminium.enums.DamageElement element) {
        if (element == null) {
            return DAMAGE_PENETRATION;
        }
        return switch (element) {
            case PHYSICAL -> DAMAGE_PENETRATION_PHYSICAL;
            case FIRE -> DAMAGE_PENETRATION_FIRE;
            case ICE -> DAMAGE_PENETRATION_ICE;
            case THUNDER -> DAMAGE_PENETRATION_THUNDER;
            case WIND -> DAMAGE_PENETRATION_WIND;
            case QUANTUM -> DAMAGE_PENETRATION_QUANTUM;
            case IMAGINARY -> DAMAGE_PENETRATION_IMAGINARY;
        };
    }

    /**
     * The per-element resistance-reduction constant for {@code element}, or {@link #RESISTANCE_REDUCTION} when the element is
     * unknown - a null element falls back to the all-type constant, which is what the instance would have read anyway.
     */
    public static AttributeType resistanceReductionFor(com.laosun.aluminium.enums.DamageElement element) {
        if (element == null) {
            return RESISTANCE_REDUCTION;
        }
        return switch (element) {
            case PHYSICAL -> RESISTANCE_REDUCTION_PHYSICAL;
            case FIRE -> RESISTANCE_REDUCTION_FIRE;
            case ICE -> RESISTANCE_REDUCTION_ICE;
            case THUNDER -> RESISTANCE_REDUCTION_THUNDER;
            case WIND -> RESISTANCE_REDUCTION_WIND;
            case QUANTUM -> RESISTANCE_REDUCTION_QUANTUM;
            case IMAGINARY -> RESISTANCE_REDUCTION_IMAGINARY;
        };
    }

    /**
     * Whether this constant is one of the victim-side <b>reductions</b>, whose positive direction is the attribute's own name.
     *
     * <p>{@code DamageService} SUBTRACTS these from the victim's resistance, so a positive value means "the victim's
     * resistance is lower" - a debuff on the victim even though the number is positive. The role cannot be read off the sign
     * alone (a negative one would RAISE the resistance), which is why the modifier factory asks this question instead of
     * {@code percent < 0}. The all-type and the seven per-element constants are one family here: the sentence
     * 「风属性抗性降低 25%」 and the sentence 「全属性抗性降低 10%」 differ in scope, not in direction.
     */
    public boolean isResistanceReduction() {
        return this == RESISTANCE_REDUCTION || this == RESISTANCE_REDUCTION_PHYSICAL
                || this == RESISTANCE_REDUCTION_FIRE || this == RESISTANCE_REDUCTION_ICE
                || this == RESISTANCE_REDUCTION_THUNDER || this == RESISTANCE_REDUCTION_WIND
                || this == RESISTANCE_REDUCTION_QUANTUM || this == RESISTANCE_REDUCTION_IMAGINARY;
    }

    /**
     * Whether this is one of the attacker-side penetration attributes (all-type and the seven
     * per-element siblings). The instance-level slot of {@code MODIFY_ATTR} reads this family.
     */
    public boolean isPenetration() {
        return this == DAMAGE_PENETRATION || this == DAMAGE_PENETRATION_PHYSICAL
                || this == DAMAGE_PENETRATION_FIRE || this == DAMAGE_PENETRATION_ICE
                || this == DAMAGE_PENETRATION_THUNDER || this == DAMAGE_PENETRATION_WIND
                || this == DAMAGE_PENETRATION_QUANTUM || this == DAMAGE_PENETRATION_IMAGINARY;
    }

    private static final Map<String, AttributeType> BY_STRING = new HashMap<>();

    static {
        for (AttributeType type : values()) {
            BY_STRING.put(type.attributeString.toLowerCase(), type);
        }
    }

    /**
     * The string identifier used in JSON serialization and game data files.
     */
    public final String attributeString;
    /**
     * Whether this attribute represents a percentage/ratio rather than a raw value.
     * {@code true} for attributes like CRIT_CHANCE, DAMAGE_BOOST, etc.
     */
    public final boolean isPercent;

    private static final Map<DamageElement, AttributeType> BOOST_DAMAGE_MAPPING = Map.ofEntries(
            Map.entry(DamageElement.PHYSICAL, PHYSICAL_DAMAGE_BOOST),
            Map.entry(DamageElement.FIRE, FIRE_DAMAGE_BOOST),
            Map.entry(DamageElement.ICE, ICE_DAMAGE_BOOST),
            Map.entry(DamageElement.THUNDER, THUNDER_DAMAGE_BOOST),
            Map.entry(DamageElement.WIND, WIND_DAMAGE_BOOST),
            Map.entry(DamageElement.QUANTUM, QUANTUM_DAMAGE_BOOST),
            Map.entry(DamageElement.IMAGINARY, IMAGINARY_DAMAGE_BOOST)
    );

    public static AttributeType getBoostByElement(DamageElement elementType) {
        return BOOST_DAMAGE_MAPPING.get(elementType);
    }

    private static final Map<DamageElement, AttributeType> ABSORB_DAMAGE_MAPPING = Map.ofEntries(
            Map.entry(DamageElement.PHYSICAL, PHYSICAL_DAMAGE_ABSORB),
            Map.entry(DamageElement.FIRE, FIRE_DAMAGE_ABSORB),
            Map.entry(DamageElement.ICE, ICE_DAMAGE_ABSORB),
            Map.entry(DamageElement.THUNDER, THUNDER_DAMAGE_ABSORB),
            Map.entry(DamageElement.WIND, WIND_DAMAGE_ABSORB),
            Map.entry(DamageElement.QUANTUM, QUANTUM_DAMAGE_ABSORB),
            Map.entry(DamageElement.IMAGINARY, IMAGINARY_DAMAGE_ABSORB)
    );

    /**
     * The absorb attribute for one element ({@code null} for a null element), the mirror of
     * {@link #getBoostByElement}.
     */
    public static AttributeType getAbsorbByElement(DamageElement elementType) {
        return elementType == null ? null : ABSORB_DAMAGE_MAPPING.get(elementType);
    }

    /**
     * The game's own property vocabulary ({@code relic_sets.json}'s {@code properties[].type},
     * {@code RelicMainAffixConfig.Property}, {@code RelicSubAffixConfig.Property}, …) mapped to the
     * attribute it modifies.
     *
     * <p><b>Where this table comes from - it is not invented here.</b> The generator that produces
     * {@code main_attribute.json} / {@code sub_attribute.json} / {@code relic_sets.json} keeps one
     * {@code inner_outer_mapping} dictionary for exactly this translation; that dictionary is why the
     * generated affix files are keyed by {@code attack_percent} / {@code crit_chance} instead of by
     * {@code AttackAddedRatio} / {@code CriticalChanceBase}. Relic sets are the one place where the raw
     * game token survives into the JSON (the generator takes the property name straight out of the
     * obfuscated {@code PropertyList} entries and cannot pass it through the dictionary), so the engine
     * has to carry the same dictionary itself. Every value here is that generator table, verbatim.
     *
     * <p>Deliberately <b>not</b> derived from {@link #attributeString}: a name that merely "looks like" an
     * attribute (say {@code AttackAddedRatio} to {@code ATTACK}) is wrong - it means {@code attack_percent},
     * not flat attack - and silently mis-mapping one property is worse than failing.
     */
    private static final Map<String, AttributeType> BY_GAME_PROPERTY = Map.ofEntries(
            Map.entry("HPDelta", HEALTH),
            Map.entry("AttackDelta", ATTACK),
            Map.entry("DefenceDelta", DEFENCE),
            Map.entry("SpeedDelta", SPEED),
            Map.entry("BaseSpeed", SPEED),
            Map.entry("HPAddedRatio", HEALTH_PERCENT),
            Map.entry("AttackAddedRatio", ATTACK_PERCENT),
            Map.entry("DefenceAddedRatio", DEFENCE_PERCENT),
            Map.entry("SpeedAddedRatio", SPEED_PERCENT),
            Map.entry("CriticalChanceBase", CRIT_CHANCE),
            Map.entry("CriticalDamageBase", CRIT_ATTACK),
            Map.entry("StatusProbabilityBase", EFFECT_HIT_RATE),
            Map.entry("StatusResistanceBase", EFFECT_RESISTANCE),
            Map.entry("BreakDamageAddedRatioBase", BREAKING_EFFECT),
            Map.entry("SPRatioBase", ENERGY_REGENERATION_RATE),
            Map.entry("HealRatioBase", OUTGOING_HEALING_BOOST),
            Map.entry("HealTakenRatio", HEAL_TAKEN_RATIO),
            Map.entry("PhysicalAddedRatio", PHYSICAL_DAMAGE_BOOST),
            Map.entry("FireAddedRatio", FIRE_DAMAGE_BOOST),
            Map.entry("IceAddedRatio", ICE_DAMAGE_BOOST),
            Map.entry("ThunderAddedRatio", THUNDER_DAMAGE_BOOST),
            Map.entry("WindAddedRatio", WIND_DAMAGE_BOOST),
            Map.entry("QuantumAddedRatio", QUANTUM_DAMAGE_BOOST),
            Map.entry("ImaginaryAddedRatio", IMAGINARY_DAMAGE_BOOST),
            Map.entry("AllDamageTypeAddedRatio", ALL_DAMAGE_TYPE_BOOST),
            Map.entry("ElationDamageAddedRatioBase", ELATION_DAMAGE_BOOST)
    );

    /**
     * Resolves a game property name (e.g. {@code AttackAddedRatio}) to its attribute.
     *
     * <p><b>Fails loudly on purpose.</b> A property the engine cannot map used to mean "this set bonus is
     * quietly dropped", which is invisible: the only symptom is a character being a few percent weaker
     * than the game. Throwing with the offending name turns that into a bug report.
     *
     * @param gameProperty the property name exactly as the game data spells it (e.g. {@code CriticalChanceBase})
     * @return the attribute that property modifies
     * @throws IllegalArgumentException when the name is null or is not in the game vocabulary
     */
    public static AttributeType fromGameProperty(String gameProperty) {
        if (gameProperty == null) {
            throw new IllegalArgumentException("Unknown game property name: null");
        }
        AttributeType type = BY_GAME_PROPERTY.get(gameProperty.trim());
        if (type == null) {
            throw new IllegalArgumentException("Unknown game property name: '" + gameProperty
                    + "' — add it to AttributeType.BY_GAME_PROPERTY instead of skipping it");
        }
        return type;
    }

    AttributeType(String string) {
        this(string, true);
    }

    AttributeType(String string, boolean isPercent) {
        attributeString = string;
        this.isPercent = isPercent;
    }

    /**
     * Looks up an attribute type by its string identifier (case-insensitive).
     *
     * @param string the attribute string, e.g. "health", "crit_chance"
     * @return the matching {@code AttributeType}
     * @throws IllegalArgumentException if no match is found
     */
    public static AttributeType fromString(String string) {
        if (string == null) {
            throw new IllegalArgumentException("Unknown AttributeType: null");
        }
        AttributeType type = BY_STRING.get(string.trim().toLowerCase());
        if (type == null) {
            throw new IllegalArgumentException("Unknown AttributeType: " + string);
        }
        return type;
    }

    /**
     * Whether this is one of the four {@code *_PERCENT} variants, which exist only as
     * {@link com.laosun.aluminium.utils.AttributeBuilder} input keys.
     *
     * <p>They are <b>not</b> runtime attributes: the builder folds each one into its base
     * attribute's modifier list and then stores the variant slot as {@code null}, which is why
     * {@link com.laosun.aluminium.entity.CanHit#getAttribute(AttributeType)} returns {@code null}
     * for them. So a buff must never target one - it would look like it worked and change nothing.
     *
     * <p>Note this is <b>not</b> the same question as {@link #isPercent}: that one is about the
     * value's units ({@code CRIT_CHANCE} and the damage-boost family are ratios too, and they are
     * perfectly valid buff targets). Only these four are unusable.
     */
    public boolean isPercentVariant() {
        return this == HEALTH_PERCENT || this == DEFENCE_PERCENT
                || this == ATTACK_PERCENT || this == SPEED_PERCENT;
    }
}
