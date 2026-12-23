package com.laosun.aluminium.model;

import com.google.gson.annotations.SerializedName;
import lombok.Getter;

import java.util.List;

/**
 * One entry of {@code data/skill_effects.json}: <b>how to read a non-damaging skill's
 * parameters</b>.
 *
 * <p>Why this table has to exist: {@code skills.json} carries a bare {@code param_list}, and the
 * meaning of each entry is written only in the skill's description prose. Measured, there is no
 * general convention - Natasha's heal is a percentage of <i>her</i> Max HP with the flat term at
 * index 3, Luocha's is a percentage of <b>ATK</b> with the flat term at index 1, Asta's speed buff
 * is a flat +36 and March th's is +6%. Guessing an index produces a wrong number that reports
 * nothing, so the table is generated and the engine only reads it.
 *
 * <p>Provenance is kept in {@link #getSource()} and {@link #getFormula()}: the parameter indices come
 * from the {@code #N} placeholders in the skill description (the number <i>is</i> the index), and the
 * scaling attribute is cross-checked against {@code ConfigAbility}'s {@code FormulaType} wherever one
 * exists. The generator <b>aborts</b> if the two disagree rather than writing a wrong value.
 */
@Getter
public class SkillEffectSpec {

    /**
     * {@code "Restore"} or {@code "Defence"} - the same vocabulary as {@code skill_effect}.
     */
    @SerializedName("effect")
    private String effect;

    /**
     * What the percentage scales off: {@code healer_max_hp}, {@code target_max_hp}, {@code atk},
     * {@code def}, {@code target_missing_hp}, {@code max_energy} or {@code base} (flat only).
     *
     * <p>{@code healer_*} means the caster's, {@code target_*} the recipient's - a distinction that
     * cannot be dropped: "of Natasha's Max HP" and "of their respective Max HP" look identical once
     * reduced to "Max HP", and mixing them up silently heals for the wrong amount.
     */
    @SerializedName("scale")
    private String scale;

    /**
     * Which parameter row entries to sum, and whether each is a percentage or a flat amount.
     */
    @SerializedName("params")
    private List<Param> params;

    /**
     * The parameter holding the duration, for effects that persist; {@code null} when there is none.
     */
    @SerializedName("turns_param")
    private Integer turnsParam;

    /**
     * The authoritative {@code ConfigAbility} formula this entry was cross-checked against.
     */
    @SerializedName("formula")
    private String formula;

    /**
     * The skill's damage <b>segments</b>, as fractions of its own multiplier row (「分裂比」).
     *
     * <p>Reader: 1002 Dan Heng (丹恒) - 「官方最大命中次数 2」 for his basic attack (0.45 + 0.55 of the row's
     * multiplier) and <b>4</b> for his Skill (0.30 + 0.15 + 0.15 + 0.40). The <b>total is unchanged</b> (the fractions sum
     * to 1), and that is the point: what changes is how many damage <b>instances</b> the cast settles - each with its own
     * crit roll and its own events, which is what 「战技造成的伤害<b>触发暴击时</b>」 counts in the game.
     *
     * <p>On a BLAST or AOE_ATTACK row the same fractions apply to <b>every target</b>, and the row's toughness is
     * divided by the same shares (readers: 1514's 151402 Blast, 1515's 151508/151510 AoE; the 4.8 capture shows
     * the main target's 400% as 0.4 x4 + 2.4 and the AoE's 60 toughness as 18 + 18 + 24).
     *
     * <p>Note: Absent means "one instance", which is every other skill's behaviour and the state before this field
     * existed. The data is generated from the ability config's segment table; only the rows that were derived are
     * listed, and a skill without an entry is not an approximation - it is the single-instance shape the whole engine
     * used before.
     */
    @SerializedName("segments")
    private List<Double> segments;

    /**
     * Who DEALS this row's damage, when it is not the caster: {@code "summon"}.
     *
     * <p>Reader: 1413's ultimate. Its ability ({@code Avatar_Evernight_00_Skill03_Servant_Damage}) states
     * {@code AttackProperty.AttackType = "Ultra"} - the ROW is the ultimate's - while its text says 「使忆灵「长夜」对敌方全体造成
     * 等同于「长夜」200%生命上限的…伤害」, so the HIT is the servant's. The recorded fight stamps those instances with the
     * servant as attacker, and the per-attacker bonuses ("长夜造成的伤害提高 60%", the zone's 24% rider) follow the attacker.
     *
     * <p>Absent = the caster deals it, which is every other row.
     */
    @SerializedName("executor")
    private String executor;
    /**
     * A row whose damage base is the SUM of several attribute-scaled terms («等同于刃 #2%攻击力+#4%生命上限»), each with its own
     * column for the centre and for the neighbours - or {@code null} for the ordinary reading (one attribute, one column).
     *
     * <p><b>Why.</b> {@code SkillData.damageBaseAttribute()} names ONE attribute, so a two-term row could only be settled by
     * inventing a second instance - which would crit twice. Readers: 1205 刃 (Blade)'s enhanced Basic (attack + Max HP), and the
     * same shape in his Ultimate.
     */
    @SerializedName("base_terms")
    private java.util.List<BaseTerm> baseTerms;

    /**
     * One term of a {@link #baseTerms} sum: {@code params[main] x attribute} for the centre, {@code params[adjacent] x attribute}
     * for the neighbours.
     */
    @lombok.Getter
    public static class BaseTerm {
        /**
         * Column pricing the centre; {@code null} = 0.
         */
        @SerializedName("main")
        private Integer main;

        /**
         * Column pricing the neighbours; {@code null} = the centre's column (both sides share one number).
         */
        @SerializedName("adjacent")
        private Integer adjacent;

        /**
         * The attribute the column is a percentage OF («攻击力» ⇒ ATTACK, «生命上限» ⇒ HEALTH).
         */
        @SerializedName("attribute")
        private String attribute;
        /**
         * A <b>resource</b> the column is a percentage of, for the terms whose base is not a panel number at all: 「#5% 本场战斗中
         * 累计已损失生命值」 (1205 Blade 刃's ultimate) names the counter her own rules keep, not an attribute.
         *
         * <p>{@code null} = this term reads {@link #attribute}.
         */
        @SerializedName("resource")
        private String resource;
        /**
         * Column capping the attribute's own value («最多计算 #7% 击破特攻» ⇒ the column of that 360%); {@code null} = no cap.
         */
        @SerializedName("cap")
        private Integer cap;
        /**
         * An optional second factor of the caster's own panel that scales this term, e.g. {@code "ATTACK"}.
         *
         * <p>Reader: 1501 Sparxie's Ultimate 「等同于火花（0.60*欢愉度+50.00%）攻击力」: the degree term reads the
         * ratio attribute {@code ELATION_DAMAGE_BOOST} but is a PERCENTAGE OF ATTACK. Without this factor the term
         * would add 0.6 x 0.28 absolute points instead of 0.6 x 0.28 x ATK, and the reported answer is the 50% only.
         */
        @SerializedName("multiply_by")
        private String multiplyBy;

    }

    /**
     * Which parameter prices the <b>MAIN target</b> of a blast, 0-based - or {@code null} for the ordinary reading, the first cell.
     *
     * <p><b>Why this exists.</b> The same interleaving that made {@link #adjacentParam} necessary can push the centre off the first
     * cell: 1407 遐蝶 (Castorice)'s Skill states "consumes #1% HP, deals #2% of Max HP... and #3% of Max HP to the neighbours", so
     * the centre is cell 2 and the first cell is a cost; 1505 绯英 (Feixiao)'s Skill likewise names #2 for the centre. Reading cell
     * 1 would charge both the cost and the main share as damage - a plausible wrong number with no symptom.
     *
     * <p>Absent = every other row, whose centre is the first cell.
     */
    @SerializedName("main_param")
    private Integer mainParam;

    /**
     * Which parameter prices a <b>blast's neighbours</b> (「对其相邻目标造成…」), 0-based - or {@code null} for the ordinary
     * reading, which is the SECOND cell.
     *
     * <p><b>Why this exists.</b> A blast row normally states the centre and the neighbour in the first two cells
     * ({@code [1.92, 0.96]}, where the second is exactly half the first), and the engine reads {@code params[1]}. Rows that
     * interleave another number break that: 1212 Jingliu (镜流)'s Ultimate is {@code [3, 1, 1.5, 1]} - #1 = 300% centre, #2 = 1
     * stack of 【朔望】, #3 = 150% neighbours - so the ordinary reading charged the neighbours 1.0 instead of 1.5. Measured
     * 2026-11-09 by {@code JingliuUltimateSplashTest}: the neighbours took 1/3 of the centre where the document says 1/2.
     *
     * <p>Absent = every other blast row, which is why this is an override and not a required column.
     */
    @SerializedName("adjacent_param")
    private Integer adjacentParam;


    /**
     * The damage <b>parts</b> one parameter row states, in the order the sentence settles them, each reaching its own
     * target shape - or {@code null} for the ordinary reading (the whole row is one shape, taken from
     * {@code skills.json}'s {@code skill_effect}).
     *
     * <p>Reader: 1415 Cyrene (昔涟)'s enhanced basic 「向着爱与明天♪」 (141508), whose sentence is 「对指定敌方单体造成等同于昔涟
     * #3% 生命上限的冰伤，<b>随后</b>对敌方全体造成等同于昔涟 #1% 生命上限的冰伤」 - two instances in one row, and the
     * description's own order is the settlement order. The row's {@code skill_effect} says {@code AoEAttack}, so without
     * this field it settles as one area hit and the single-target half is silently missing; the game's own max-hit column
     * says the row is two instances ({@code skill_max_hits.json}, {@code avatars.1415.Skill11 = 2}).
     *
     * <p>Note: The shares are not in this table - each part names a parameter of the row
     * ({@link DamagePart#getIndex()}), so a level change moves them with it and there is no second copy of the
     * multiplier.
     */
    @SerializedName("damage_parts")
    private List<DamagePart> damageParts;

    /**
     * A curated alias for a skill row whose extracted {@code param_list} is incomplete: read the parameter table
     * (and its Max HP / DEF / ATK base description) from this other data slot of the same character at the cast's
     * current effective level. Reader: 1507's enhanced Skill (slot 9) - the official Skill21 ability uses exactly
     * the same dynamic hashes for its Max-HP damage and HP cost as Skill02 (slot 2), while the extracted slot-9
     * row keeps only the [0.1] marker. The original row still supplies the skill's id, element and stance.
     */
    @SerializedName("param_slot")
    private Integer paramSlot;

    /**
     * Skill-row damage keeps its same multiplier row but settles as Elation damage (1506 enhanced Basic).
     */
    @SerializedName("damage_as_elation")
    private Boolean damageAsElation;

    /**
     * 「施放本技能不视为使用战技」: the cast still pays its own skill-point cost (and still grants its energy), but it
     * is not announced as a SKILL cast - no {@code SKILL_CAST} event fires and the payloads carry
     * {@code SkillCategory.UNSPECIFIED} instead of the row's declared {@code BPSKILL}.
     *
     * <p>Readers: 1501 Sparxie (火花)'s live-stream Skill and her repeated 【互动陷阱】 row (150102 / 150109).
     * The row's data still says {@code BPSKILL}; this curated flag is the exception the row itself states.
     */
    @SerializedName("not_a_skill")
    private Boolean notASkill;

    /**
     * A share that <b>grows with a resource</b>: 「每有 #3 点【X】，则额外造成 #2%」 - or {@code null} for the ordinary
     * fixed row share.
     *
     * <p>Reader: 11413/1, 长夜's 忆灵技1. The sentence names two more parameters than the ordinary row and the game
     * <b>folds the extra into the same instances</b> - the recorded fight's one cast reads 0.09 where the Lv8 row says
     * 0.06, i.e. {@code (10 / 4) x 0.12} added, not two extra hits. That is why this is a share modifier and not an
     * {@code ADD_DAMAGE} rule: extra instances would each roll their own crit and land their own events, and the game's
     * payload shows six instances, not twelve.
     *
     * <p>Whose resource: the row says 「长夜月当前每有…」 - the <b>summoner's</b>, read through the same "who owns this
     * sheet" rule the damage base uses ({@link com.laosun.aluminium.entity.CanHit#damageBase}).
     */
    @SerializedName("resource_share")
    private ResourceShare resourceShare;

    /**
     * A share that is a <b>count</b> of a resource rather than a fraction: 「当前每持有 1 点【X】对主目标造成 #1% 生命上限…，
     * 对其他敌方目标造成 #2%」.
     *
     * <p>Reader: 11413/7, 「迷梦，流失，如露」. Distinct from {@link #getResourceShare()} on purpose - that one <b>adds</b> a
     * step share to a fixed one (「每有 4 点额外造成 12%」), this one <b>multiplies</b> the whole share by how many points
     * are held, and prices the main target separately from the rest. The recorded fight's cast is 3.0 on the main and 1.5
     * on the other target = {@code 0.06 x 50} and {@code 0.03 x 50} at the Lv1 row, so the count and the two parameters
     * are all that is needed.
     */
    @SerializedName("per_resource_share")
    private PerResourceShare perResourceShare;

    /**
     * Conditions a cast of this skill must meet, spelled exactly as a rule's {@code when} is.
     *
     * <p><b>Why a skill needs this at all.</b> Most castability is the engine's own (energy, skill points, a turn);
     * but a sentence can gate a cast on a <b>resource</b>: 「长夜月的【忆质】大于等于 #3 点，且…时施放」 (1141307). Without a
     * spelling for it the cast simply happened with whatever the counter held, which for a per-point price means
     * "0 points, 0 damage" - a wrong number with no symptom.
     *
     * <p>Checked by {@code SkillCastability} at the one cast gate ({@code CastService.useSkill}); a failed condition
     * makes the cast be <b>refused</b>, exactly as an empty energy bar does.
     *
     * <p>Separately, {@link #getOncePerBattle()} states the castability that is a matter of history rather than of a
     * resource - 「单场战斗中只能施放 1 次」 (1415's ultimate, 141503): the first cast spends it, and no later one may
     * happen in the same battle.
     * <b>history</b> - the first cast spends it, and no later one may happen in the same battle.
     *
     * <p>Checked by {@code SkillCastability} and recorded by the battle when the cast is committed, so a refused cast
     * does not consume the single use.
     */
    @SerializedName("once_per_battle")
    private Boolean oncePerBattle;

    @SerializedName("castable_when")
    private List<String> castableWhen;

    /**
     * The parsed form of {@link #castableWhen}, filled on first use so a cast does not reparse its spelled conditions.
     * Not part of the JSON (Gson ignores the absence of a setter-free field).
     */
    @lombok.Setter
    private transient List<com.laosun.aluminium.trigger.TriggerTable.Condition> castableConditions;

    /**
     * {@code share = parameter[main or other] x (points held)}, both read at the cast's level.
     */
    @Getter
    public static class PerResourceShare {

        /**
         * The resource's id as the trigger tables spell it - 1413's 「**亿质**」.
         */
        @SerializedName("resource")
        private String resource;

        /**
         * Which parameter prices the <b>aimed</b> target (「对主目标… #1%」 ⇒ 0-based {@code 0}).
         */
        @SerializedName("main_param")
        private int mainParam;

        /**
         * Which parameter prices <b>every other</b> enemy (「对其他敌方目标… #2%」 ⇒ 0-based {@code 1}).
         */
        @SerializedName("other_param")
        private int otherParam;
    }

    /**
     * How a resource turns into extra share: {@code (held / step) x share}, both terms read from the same level row.
     */
    @Getter
    public static class ResourceShare {

        /**
         * The resource's id as the trigger tables spell it - 1413's 「**亿质**」 (the data's own spelling, not 「忆质」).
         */
        @SerializedName("resource")
        private String resource;

        /**
         * Which parameter is the divisor (「每有 #3 点」 ⇒ 0-based {@code 2}), read at the cast's level.
         */
        @SerializedName("step_param")
        private int stepParam;

        /**
         * Which parameter is the extra share (「额外造成 #2%」 ⇒ 0-based {@code 1}), read at the cast's level.
         */
        @SerializedName("share_param")
        private int shareParam;
    }

    /**
     * One damage part of a multi-part row: which shape it reaches, and which parameter of the row it takes.
     */
    @Getter
    public static class DamagePart {

        /**
         * The shape this part reaches, in the {@code skill_effect} vocabulary ({@code "SingleAttack"} /
         * {@code "AoEAttack"}) - the spelling {@link com.laosun.aluminium.enums.SkillEffectType#fromString} parses.
         */
        @SerializedName("shape")
        private String shape;

        /**
         * Index into the skill's parameter row, <b>0-based</b> like {@link Param#getIndex()} (the description writes
         * {@code #1}).
         */
        @SerializedName("index")
        private int index;

        /**
         * Shares of this part's own multiplier, when the part is dealt in several instances - {@code [0.3, 0.7]} reads as
         * "this part's share is split 30% / 70% over the same targets".
         *
         * <p>Reader: 1415's enhanced basic (slot 8) at Lv6, whose row is 0.30. The capture deals it as one 0.30 on the aimed
         * enemy, then 0.09 on every enemy, then 0.21 on every enemy - the area half split 30/70 - which is seven instances
         * against three enemies and three against one.
         *
         * <p>Absent / empty = one instance carrying the whole share, which is every row that existed before this field.
         */
        @SerializedName("ratios")
        private java.util.List<Double> ratios;

        /**
         * How many times this part's <b>whole</b> multiplier is settled - {@code 3} reads as "this cell's percentage, three
         * times at full value".
         *
         * <p><b>Why this is not {@link #ratios}.</b> {@code ratios} splits ONE total into pieces that add up to it: three
         * instances of a 0.2 cell give 0.07 each and still 0.2 in all. Some rows state the opposite - the cell is the
         * <b>per-hit</b> percentage and the game hits with it again and again. Reader: 1111 Luka (卢卡)'s enhanced basic
         * 「先使用【直冲拳】施放 3 段攻击，每段…20%…再使用【碎天拳】施放 1 段攻击…80%」, whose row is {@code [0.2, 0.8]}
         * at Lv6: three settlements of cell 0 and one of cell 1, i.e. 1.4x the row, not 1x. Shipping it as ratios would
         * make the enhanced punch deal a seventh of its documented damage - a wrong number with no symptom.
         *
         * <p>Absent / 1 = one settlement, which is every row that existed before this field.
         */
        @SerializedName("times")
        private Integer times;

        /**
         * Whether the combatant's {@code RAISE_SKILL_HITS} bonus applies to THIS part, or {@code false} for "the row's own
         * count is the whole story".
         *
         * <p><b>Why a part needs to opt in.</b> A multi-part row has one share per part, and a rule that raises "the
         * number of hits" means one of them: 1505's 行迹 瞰众乐 raises the ULTIMATE's 弹射次数 - the five random instances
         * of the second part - and must not touch the area part that opens the same cast. Applying the bonus to every part
         * would settle the area half twice over, which is a wrong number with no symptom.
         *
         * <p>Reader: 1505's Ultimate (slot 3), whose second part is {@code Bounce} with {@code times: 5}.
         */
        @SerializedName("bonus_hits")
        private Boolean bonusHits;

        /**
         * For an {@code AoEAttack} part whose stated total is divided evenly among the living enemies (1506's final
         * hit 「由敌方全体均分」). The divisor is sampled at each settlement, unlike a fixed {@code ratios} split.
         */
        @SerializedName("split")
        private Boolean split;
    }

    /**
     * Human-readable provenance. The engine never reads it.
     */
    @SerializedName("source")
    private String source;

    /**
     * One term of the effect: {@code raw = params[index]}, then either scaled or added flat.
     */
    @Getter
    public static class Param {

        /**
         * Index into the skill's parameter row (already 0-based: the description writes {@code #1}).
         */
        @SerializedName("index")
        private int index;

        /**
         * {@code "percent"} (multiply by the scale) or {@code "flat"} (add as-is).
         */
        @SerializedName("kind")
        private String kind;
    }
}
