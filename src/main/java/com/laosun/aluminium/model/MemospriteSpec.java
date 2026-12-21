package com.laosun.aluminium.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * A character's memosprite (Memosprite, 忆灵) as data: its name, and how its panel is <b>derived from its
 * summoner</b>.
 *
 * <p>Loaded from {@code resources/game/memosprites/<ownerCid>.json} by {@link com.laosun.aluminium.data.Memosprites}.
 *
 * <h2>Why the panel is stated as an inheritance rather than as numbers</h2>
 * Every memosprite in the documents is described that way, and the ratios differ per character:
 *
 * <pre>
 * 1402 Aglaea (阿格莱雅) - Garmentmaker (衣匠)   "speed equal to #1[i]% of Aglaea (阿格莱雅)'s speed, and Max HP equal to #2[i]% of Aglaea (阿格莱雅)'s Max HP + #3[i]"
 * 1413 Evernight (长夜月)   - "长夜" "initially has #1[i] speed, and its Max HP is #2[i]% of Evernight (长夜月)'s"
 * 1512 Robin (知更鸟)-晴歌 - Summer Songbirds (晴空乐手) "Max HP equal to #1[i]% of ...'s Max HP and speed equal to #2[i]% of ...'s speed"
 * 800/8 Trailblazer (开拓者) - Mem (迷迷) "initially has #1[i] speed and Max HP equal to #2[i]% of the Trailblazer (开拓者)'s Max HP + #3[i]"
 * </pre>
 *
 * <p>So a memosprite's panel is <b>not</b> a stat block of its own - it is a function of the summoner's
 * current sheet. Writing absolute numbers would be wrong for every level, every light cone and every relic
 * the summoner wears, and it would go stale the moment any of them changed.
 *
 * <p>Note: A panel entry <b>replaces</b> the attribute: nothing this file does not mention is inherited. An
 * attribute left out stays at {@code AttributeBuilder}'s default of 0 - which is why {@code HEALTH} and
 * {@code SPEED} are required (see {@code Memosprites.validate}): 0 max HP is a unit that dies to a tick, and
 * 0 speed is a unit the action bar cannot schedule. The other columns (ATTACK, DEFENCE, the resistances)
 * have no number in any document and no memosprite stat table in this data set, so they are deliberately
 * left at 0 and registered as a gap rather than guessed at.
 *
 * <p><b>Health-percentage link.</b> {@code health_link: true} means the memosprite's current-HP percentage follows
 * its summoner's instead of living independently: when the summoner's current or maximum HP changes, the memosprite
 * is re-synced against the same percentage when its HP is read. The write is direct, so it is neither a heal nor a
 * damage instance and fires no {@code HEALED} / {@code HP_LOST} event (1415 Cyrene (昔涟)'s 德谬歌 (Demiurge), skill 3
 * 「昔涟的生命值百分比变化时，德谬歌的生命值百分比也会相应变化」).
 *
 * <p><b>Out-of-Bounds.</b> {@code out_of_bounds: true} is 1415 skill 3's 「界外」: while the memosprite is on the field,
 * our side and the enemy cannot actively select it. The engine attaches the existing {@code untargetable} flag to the
 * summon, so active target selection (auto-policy opponent/side lists, explicit skill target selection and enemy AOE
 * expansion) skips it. Rules that explicitly name the memosprite are not active selection and still apply.
 *
 * @param name             the memosprite's name as the text writes it (e.g. the Garmentmaker (衣匠))
 * @param source           where the panel numbers come from - the document and rule, with the placeholders and the
 *                         parameter list, so a number can be traced back
 * @param note             free-form note for the next reader (may be absent)
 * @param panel            one entry per attribute this memosprite takes from its summoner
 * @param attack           the memosprite's own attack, or {@code null} when no document states one
 * @param aggro            the servant's aggro (仇恨) weight, or {@code null} to leave the engine's regular tier (100). Every
 *                         document that describes a servant states one ("ServantID 11413 - 仇恨: 125"), so {@code null}
 *                         means "no document says", not "it is an ordinary unit"
 * @param healthLink       whether the memosprite's current-HP percentage follows its summoner's, or {@code null}/false for
 *                         an independent HP bar
 * @param outOfBounds      whether this memosprite is Out-of-Bounds (界外): our side and the enemy cannot actively select
 *                         it as a target while it is on the field
 * @param targetPreference states an automatically acting memosprite prefers as targets (1402's 「优先攻击处于
 *                         【间隙织线】状态的敌人」), or {@code null}/empty for the ordinary aggro draw
 */
public record MemospriteSpec(@SerializedName("name") String name,
                             @SerializedName("source") String source,
                             @SerializedName("note") String note,
                             @SerializedName("panel") List<Panel> panel,
                             @SerializedName("attack") Attack attack,
                             @SerializedName("aggro") Double aggro,
                             @SerializedName("servant_id") Integer servantId,
                             @SerializedName("skills") List<SkillRow> skills,
        /*
         * Resources this summon DECLARES (1141526's [故事], which the sentence puts on the memosprite).
         *
         * <p>Without a declaration site, a `GAIN_RESOURCE` aimed at a summon is accepted by the loader and then silently grants nothing -- measured.
         */
                             @SerializedName("resources") List<com.laosun.aluminium.model.ResourceSpec> resources,
                             @SerializedName("health_link") Boolean healthLink,
                             @SerializedName("out_of_bounds") Boolean outOfBounds,
                             @SerializedName("target_preference") List<String> targetPreference) {

    /**
     * One Memosprite skill (忆灵技能) of this memosprite, as the game states it: a SLOT and the level its row is read at.
     *
     * <p>Note: Why these two numbers are enough: the engine addresses a skill by `(cid, slot)`, and a memosprite's cid IS its
     * `ServantID` ("ServantID 11415"). Both facts were measured -- `SkillEffects.forSkill` keys on
     * `skill.getCid()` and `skill.getSkillSlot()`, and `DefaultSkill(cid, slot, level)` is the one implementation.
     * Note: `skills.json` need not carry a row for it: {@code SkillData} hands back a placeholder for an id the data lacks, which is
     * why a skill whose work is done by the rule table (`"effect": "Rules"`) can exist without parameters.
     */
    public record SkillRow(@SerializedName("slot") Integer slot, @SerializedName("level") Integer level) {
    }

    /**
     * A parameter of one skill row of the summoner, used by a panel entry whose numbers move with that skill's
     * level. Reader: 1402's memosprite Max HP is the TALENT row's percent and flat cells at the current talent
     * level, so E5's 「天赋等级+2」 moves the memosprite's Max HP.
     *
     * @param skill a {@link com.laosun.aluminium.enums.SkillType} name of the summoner
     * @param index the 0-based parameter index in that row
     */
    public record ParamRef(@SerializedName("skill") String skill, @SerializedName("index") Integer index) {
    }

    /**
     * A spec with a panel and <b>no attack</b> - the ordinary case, since a document states an attack for
     * only some memosprites.
     */
    public MemospriteSpec(String name, String source, String note, List<Panel> panel) {
        this(name, source, note, panel, null, null, null, null, null, null, null, null);
    }

    /**
     * The same, with an attack and no aggro - the shape most specs have.
     */
    public MemospriteSpec(String name, String source, String note, List<Panel> panel, Attack attack) {
        this(name, source, note, panel, attack, null, null, null, null, null, null, null);
    }

    /**
     * The original six, before the servant id and its skill rows existed -- kept so every existing caller still compiles.
     */
    public MemospriteSpec(String name, String source, String note, List<Panel> panel, Attack attack, Double aggro) {
        this(name, source, note, panel, attack, aggro, null, null, null, null, null, null);
    }

    /**
     * The full pre-link shape, kept for callers that build a spec without the health link.
     */
    public MemospriteSpec(String name, String source, String note, List<Panel> panel, Attack attack, Double aggro,
                          Integer servantId, List<SkillRow> skills, List<ResourceSpec> resources) {
        this(name, source, note, panel, attack, aggro, servantId, skills, resources, null, null, null);
    }

    /**
     * The full health-link shape, kept for callers that build a spec without the Out-of-Bounds flag.
     */
    public MemospriteSpec(String name, String source, String note, List<Panel> panel, Attack attack, Double aggro,
                          Integer servantId, List<SkillRow> skills, List<ResourceSpec> resources, Boolean healthLink) {
        this(name, source, note, panel, attack, aggro, servantId, skills, resources, healthLink, null, null);
    }

    /**
     * The full pre-target-preference shape, kept for callers that build a spec with the Out-of-Bounds flag.
     */
    public MemospriteSpec(String name, String source, String note, List<Panel> panel, Attack attack, Double aggro,
                          Integer servantId, List<SkillRow> skills, List<ResourceSpec> resources, Boolean healthLink,
                          Boolean outOfBounds) {
        this(name, source, note, panel, attack, aggro, servantId, skills, resources, healthLink, outOfBounds, null);
    }

    /**
     * One attribute of the panel, expressed against the summoner: {@code value = percent  x  summoner + flat}.
     *
     * <p>Either term may be absent, which is what lets the same entry shape cover "35% of the summoner's
     * speed" ({@code percent} only), "160 speed" ({@code flat} only) and "66% of the summoner's Max HP plus
     * 20" ({@code percent} and {@code flat}).
     *
     * @param attribute   the {@link com.laosun.aluminium.enums.AttributeType} name, spelled the way the rule
     *                    files spell it (e.g. {@code HEALTH}, {@code SPEED})
     * @param percent     the share of the summoner's own value ({@code 0.35} = 35%), or {@code null} for none
     * @param flat        a flat addition after the share, or {@code null} for none
     * @param source      {@code "resource:<name>"} to derive from a battle-level RESOURCE instead of an attribute, or
     *                    {@code null} for the attribute behaviour every shipped panel uses
     * @param percentFrom optional summoner-skill parameter supplying the share instead of the literal {@code percent}
     * @param flatFrom    optional summoner-skill parameter supplying the flat term instead of the literal {@code flat}
     */
    public record Panel(@SerializedName("attribute") String attribute,
                        @SerializedName("percent") Double percent,
                        @SerializedName("flat") Double flat,
                        @SerializedName("source") String source,
                        @SerializedName("by_ability") Boolean byAbility,
                        @SerializedName("percent_from") ParamRef percentFrom,
                        @SerializedName("flat_from") ParamRef flatFrom) {

        /**
         * The attribute-derived panel, which is every panel with no {@code source}.
         */
        public Panel(String attribute, Double percent, Double flat) {
            this(attribute, percent, flat, null, null, null, null);
        }

        /**
         * The resource-derived panel, with nothing said about abilities.
         */
        public Panel(String attribute, Double percent, Double flat, String source) {
            this(attribute, percent, flat, source, null, null, null);
        }
    }

    /**
     * What the memosprite does when it gets a turn: {@code base  x  percent}, {@code hits} times, in
     * {@code shape}.
     *
     * <p><b>Why this lives here and not in a rule file.</b> A memosprite's attack is not a trigger - nothing
     * in the battle fires it, a turn does - so it is not a {@code TriggerSpec}. It also cannot live on the
     * summoning character, because the numbers are stated against the memosprite: Evernight (长夜月)'s "长夜"
     * hits for "equal to 200% of '长夜''s Max HP".
     *
     * <p>⚠ <b>What "「长夜」's Max HP" means at damage time</b> (measured 2026-10-27, {@code AGENT.md} §3.7ze): it is
     * the <b>summoner's</b> Max HP, because the game's {@code ServantConfig.SyncPropertyExceptList} keeps a
     * memosprite's Max HP synced with its summoner's (only speed is excluded). The reading this javadoc used to carry -
     * "its own, which is half of hers, so reading the summoner would be 2 x too large" - had the sign backwards: the
     * engine was 2 x too <b>small</b> against the recorded fight, whose memosprite instances are exactly
     * {@code share x the summoner's panel}. Where that is decided now is {@link com.laosun.aluminium.entity.Summon#damageBase};
     * {@code base} and {@code percent} here still say which attribute the row names and what share it takes.
     *
     * <p>Note: where a document instead scales off the <em>summoner</em> (Jing Yuan (景元)'s "神君" hits for "equal to 66% of Jing Yuan (景元)'s ATK"), the panel carries the share and the
     * attack then scales off the memosprite's own ATTACK: the same number, stated the same way every other
     * inherited attribute is, and consistent with the panel's snapshot semantics.
     *
     * @param element          the {@link com.laosun.aluminium.enums.DamageElement} spelling, as the data files write
     *                         it ({@code "Ice"})
     * @param base             the {@link com.laosun.aluminium.enums.AttributeType} name the share applies to, which
     *                         must be an attribute the panel actually gives this memosprite ({@code "HEALTH"})
     * @param percent          the share of that attribute per hit ({@code 2.0} = 200%)
     * @param hits             how many segments land on each target, or {@code null} for one
     * @param shape            the {@link com.laosun.aluminium.enums.SkillEffectType} spelling ({@code "AoEAttack"}),
     *                         or {@code null} for a single target
     * @param neighbourPercent the share a <b>Blast's neighbours</b> take, or {@code null} for "the same as the main
     *                         target". Reader: 1402's 忆灵技能 1 「对敌方单体造成等同于「长夜」…110%…，对其相邻目标造成 66%」
     *                         - one figure for the aimed enemy, a smaller one for the neighbours, so a single {@code percent}
     *                         would over-hit every neighbour.
     * @param neighbourStance  the toughness the neighbours lose, or {@code null} for the same as the main target.
     *                         Reader: the same sentence's 破韧值 单体 30 / 扩散 15.
     * @param skillSlot        the memosprite data slot whose current-level row supplies the two shares, or {@code null} to
     *                         keep the literal {@code percent} / {@code neighbour_percent} fixed
     */
    public record Attack(@SerializedName("element") String element,
                         @SerializedName("base") String base,
                         @SerializedName("percent") Double percent,
                         @SerializedName("hits") Integer hits,
                         @SerializedName("shape") String shape,
                         @SerializedName("stance") Double stance,
                         @SerializedName("neighbour_percent") Double neighbourPercent,
                         @SerializedName("neighbour_stance") Double neighbourStance,
                         @SerializedName("skill_slot") Integer skillSlot) {

        /**
         * The same without a toughness value -- an attack that does not touch the bar, the default.
         */
        public Attack(String element, String base, Double percent, Integer hits, String shape) {
            this(element, base, percent, hits, shape, null, null, null, null);
        }

        /**
         * The same with only the main target's toughness value.
         */
        public Attack(String element, String base, Double percent, Integer hits, String shape, Double stance) {
            this(element, base, percent, hits, shape, stance, null, null, null);
        }
    }
}
