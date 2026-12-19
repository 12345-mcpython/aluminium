package com.laosun.aluminium.entity;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.Camp;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillEffectType;
import com.laosun.aluminium.enums.SkillType;

import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.model.MemospriteSpec;
import com.laosun.aluminium.data.Memosprites;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Summon;
import com.laosun.aluminium.enums.*;
import com.laosun.aluminium.utils.AttributeBuilder;

/**
 * Builds a {@link Summon} from <b>real monster data</b>.
 *
 * <pre>
 * SummonFactory.create(1002040, 90, 1, Camp.ENEMY)
 *    to monster_config[1002040]  x  monster_template_config[1002040]  x  hard_level_group[1][90]
 *    to Summon (attributes / level / skill)
 * </pre>
 *
 * <p><b>Why it is a separate factory and not a method on {@link EnemyFactory}.</b> The two produce
 * different types, and the difference is the point: from the same resolved data an {@code EnemyFactory}
 * fills in the monster-only columns (resistances, weaknesses, toughness, phase table) and a
 * {@code SummonFactory} does not, because a {@link Summon} has nowhere to put them. The lookup and the
 * scaling <b>are</b> shared ({@link EnemyFactory#resolve}), so the parts that must agree - which config,
 * which template, what it scales to, and how a missing id is reported - cannot drift.
 *
 * <p>Note: Deviates from the roadmap's original wording ({@code utils/SummonFactory}): it lives next to
 * {@code EnemyFactory} because it needs the package-private {@code resolve} / {@code statSheet} /
 * {@code enemySkillFor} helpers, and duplicating those in {@code utils} is exactly how two copies of the
 * stat rules start to differ.
 *
 * <p>A summon's camp is <b>passed in</b> rather than assumed: the same data builds an enemy minion or, one
 * day, a friendly memosprite. What the caller may <em>place</em> is a separate question, and
 * {@code Battle.summon} answers it.
 */
public final class SummonFactory {

    private SummonFactory() {
    }

    /**
     * Builds a summon from "monster id + level + level group".
     *
     * @param monsterId      a key of {@code monster_config.json} - the <b>summon's</b> own id, not its
     *                       master's (e.g. 1002040 Silvermane Guard (银鬃近卫) for Silvermane Lieutenant (银鬃尉官) 1003010)
     * @param level          the stage level (the same one the rest of the battle uses)
     * @param hardLevelGroup the stage's hard level group; explicit, because a monster's own
     *                       {@code hard_level_group} is almost always 1 and the stage is what decides
     *                       difficulty - so there is nothing here to infer it from
     * @param camp           who the summon fights for (normally its master's camp)
     * @return a summon with a real stat sheet and an installed skill
     * @throws IllegalArgumentException if the id / level-group level is unknown (loudly, by the same
     *                                  messages {@code EnemyFactory.create} uses - a summon id that names
     *                                  no monster is a data error, not something to skip)
     */
    public static Summon create(int monsterId, int level, int hardLevelGroup, Camp camp) {
        return create(GameData.DEFAULT, monsterId, level, hardLevelGroup, camp);
    }

    /**
     * Builds a summon from a chosen data pack.
     *
     * @param data           the data pack
     * @param monsterId      the summon's own monster id
     * @param level          the stage level
     * @param hardLevelGroup the stage's hard level group
     * @param camp           who the summon fights for
     * @return the summon
     */
    public static Summon create(GameData data, int monsterId, int level, int hardLevelGroup, Camp camp) {
        if (camp == null) {
            throw new IllegalArgumentException("A summon must have a camp (summon " + monsterId + ")");
        }
        EnemyFactory.Resolved resolved = EnemyFactory.resolve(data, monsterId, level, hardLevelGroup);

        Summon summon = new Summon(displayName(resolved), camp,
                EnemyFactory.statSheet(resolved.stats()).build());
        summon.setLevel(level);                                  // enters the defence zone like anything else
        // The summon acts with its *own* monster data, so a summon whose id has an entry in
        // enemy_skills.json uses it; everything else falls back to the ordinary default attack.
        summon.setSkill(SkillType.COMMON, EnemyFactory.enemySkillFor(data, monsterId, resolved.template()));
        return summon;
    }

    /**
     * Registers the resources a summon's SPEC declares on the summon itself.
     *
     * <p>A resource is only usable where it is declared, and a summon has nowhere else to declare one: `GAIN_RESOURCE{target: "summon"}` is accepted by the loader and then
     * silently grants nothing (measured -- which is why 1141526's [故事] cannot land).
     */
    private static void declareResources(Summon summon, MemospriteSpec spec) {
        if (spec.resources() == null) {
            return;
        }
        for (com.laosun.aluminium.model.ResourceSpec declared : spec.resources()) {
            if (declared == null || declared.id() == null || declared.id().isBlank()) {
                throw new IllegalStateException(
                        "a memosprite spec declares a resource without an id; the id is what a rule names");
            }
            if (declared.max() == null) {
                throw new IllegalStateException("the memosprite resource '" + declared.id()
                        + "' states no \"max\"; a resource needs a cap (Integer.MAX_VALUE means \"the data states none\")");
            }
            summon.getResources().register(declared.id(), declared.max(),
                    declared.initial() == null ? 0 : declared.initial(),
                    declared.overflow() == null ? 0 : declared.overflow());
        }
    }

    /**
     * Installs the skills a spec states on the summon.
     *
     * <p>One helper for BOTH paths: both make the same unit, so which one a caller uses must not decide whether the memosprite has any skills of its own
     * (measured: `skillsByDataSlot()` is empty on a path that does not install them).
     *
     * <p>Each stated row becomes a real `Skill`, just like a character's, so `SkillEffects.forSkill`, `SkillExecutor.canDeliver` and every op that takes a skill work on a memosprite's skill
     * with no special case.
     */
    private static void installSpecSkills(Summon summon, MemospriteSpec spec, Character master) {
        if (spec.skills() == null || spec.skills().isEmpty()) {
            return;
        }
        int servantCid = spec.servantId() == null ? master.getCid() : spec.servantId();
        for (MemospriteSpec.SkillRow row : spec.skills()) {
            if (row == null || row.slot() == null) {
                continue;
            }
            int level = row.level() == null ? 1 : row.level();
            summon.setSkillAt(row.slot(),
                    new com.laosun.aluminium.skill.DefaultSkill(servantCid, row.slot(), level));
        }
    }

    private static String displayName(EnemyFactory.Resolved resolved) {
        return resolved.config().name() == null
                ? "Summon#" + resolved.monsterId()
                : resolved.config().name().chinese();
    }

    /**
     * Builds a character's <b>memosprite</b> (忆灵) with a panel derived from its summoner.
     *
     * <pre>
     * SummonFactory.memosprite(Aglaea (阿格莱雅) at level 80)
     *    to memosprites/1402.json HEALTH = 0.66 x her Max HP + 20, SPEED = 0.35 x her SPD
     *    to Summon (Camp.PLAYER)
     * </pre>
     *
     * <p><b>A second data path, deliberately in the same class.</b> The monster path above reads
     * {@code monster_config.json} and takes a level group; this one reads the <b>summoner's own sheet</b> and
     * takes nothing but the summoner. They share only the return type - but "the one place that constructs a
     * {@link Summon}" is worth keeping, because a summon built anywhere else is a summon whose master link,
     * camp and panel were decided somewhere nobody looks.
     *
     * <p>Note: <b>The panel is read from the summoner's <em>resolved</em> sheet</b> ({@code getAttribute(...)}),
     * which is what the documents mean by "equal to Aglaea (阿格莱雅)'s Max HP": the number her relics, light cone, traces
     * and buffs have already produced. A memosprite therefore follows its summoner's equipment without any of
     * it being repeated here.
     *
     * <p>Only what the spec states is set. Everything else stays at the builder's default of 0 - see
     * {@link com.laosun.aluminium.model.MemospriteSpec} for why that is the honest choice and which gaps it
     * leaves.
     *
     * @param master the summoning character (a {@link Character}: the spec is keyed by its cid)
     * @return the memosprite, with a panel derived from {@code master} and, when the spec states one, its
     * attack installed
     * @throws IllegalArgumentException when the character has no memosprite spec - a loud failure naming the
     *                                  file to write, rather than an unnamed 0-HP unit
     */
    public static Summon memosprite(Character master) {
        if (master == null) {
            throw new IllegalArgumentException("A memosprite needs a summoner");
        }
        MemospriteSpec spec = Memosprites.of(master.getCid());
        if (spec == null) {
            throw new IllegalArgumentException(
                    "Character " + master.getName() + " (" + master.getCid() + ") has no memosprite spec: "
                            + "add resources/" + Memosprites.DIR + "/" + master.getCid() + ".json describing "
                            + "its name and how its panel derives from the summoner");
        }
        return memosprite(master, spec);
    }

    /**
     * The same, for a panel that derives from a battle-level RESOURCE (see {@link #panelOf}).
     */
    public static Summon memosprite(Character master, java.util.function.ToIntFunction<String> resourceValue) {
        MemospriteSpec spec = Memosprites.of(master.getCid());
        if (spec == null) {
            // The same text as the 1-arg overload: a caller must not be able to tell which entry point it used
            // from the message alone (SummonOpTest pins the wording).
            throw new IllegalArgumentException(
                    "Character " + master.getName() + " (" + master.getCid() + ") has no memosprite spec: "
                            + "add resources/" + Memosprites.DIR + "/" + master.getCid() + ".json describing "
                            + "its name and how its panel derives from the summoner");
        }
        return memosprite(master, spec, resourceValue);
    }

    public static Summon servant(Character master) {
        if (master == null) {
            throw new IllegalArgumentException("A memosprite needs a summoner");
        }
        // The servant directory has never existed: this reads the memosprite directory, as it always has.
        MemospriteSpec spec = Memosprites.of(master.getCid());
        if (spec == null) {
            throw new IllegalArgumentException(
                    "Character " + master.getName() + " (" + master.getCid() + ") has no memosprite spec: "
                            + "add resources/" + Memosprites.DIR + "/" + master.getCid() + ".json describing "
                            + "its name and how its panel derives from the summoner");
        }
        return servant(master, spec);
    }

    /**
     * The same, for a panel that derives from a battle-level RESOURCE (see {@link #panelOf}).
     */
    public static Summon servant(Character master, java.util.function.ToIntFunction<String> resourceValue) {
        // The servant directory has never existed: this reads the memosprite directory, as it always has.
        MemospriteSpec spec = Memosprites.of(master.getCid());
        if (spec == null) {
            // The same text as the 1-arg overload (SummonOpTest pins the wording).
            throw new IllegalArgumentException(
                    "Character " + master.getName() + " (" + master.getCid() + ") has no memosprite spec: "
                            + "add resources/" + Memosprites.DIR + "/" + master.getCid() + ".json describing "
                            + "its name and how its panel derives from the summoner");
        }
        return servant(master, spec, resourceValue);
    }

    /**
     * The panel every summon shares: each entry is a share of the <b>master's attribute</b> plus a flat term
     * -- or, when it names {@code resource:<name>}, a share of a <b>battle-level resource</b>
     * (140/1415's dead dragon).
     *
     * <p>Note: The resource reader is handed in rather than reached for: resources live on the battle, and this
     * derivation was deliberately split out to be exercised on its own. A {@code resource:} panel with no reader
     * is refused loudly -- deriving 0 would be a number that looks plausible and is wrong.
     */
    private static AttributeBuilder panelOf(Character master, MemospriteSpec spec,
                                            java.util.function.ToIntFunction<String> resourceValue) {
        AttributeBuilder panel = new AttributeBuilder();
        for (MemospriteSpec.Panel entry : spec.panel()) {
            AttributeType attribute = AttributeType.fromString(entry.attribute());
            double share = entry.percentFrom() != null
                    ? parameterOf(master, entry.percentFrom(), spec)
                    : (entry.percent() == null ? 0 : entry.percent());
            double flat = entry.flatFrom() != null
                    ? parameterOf(master, entry.flatFrom(), spec)
                    : (entry.flat() == null ? 0 : entry.flat());
            double value;
            if (entry.source() != null && entry.source().startsWith("attr:")) {
                // "equal to X% of the summoner's Max HP": a share of ANOTHER of the
                // master's attributes. The plain branch below reads `master.getAttribute(attribute)` -- the
                // SAME attribute the entry names -- which is why the Jing Yuan (景元)-style trick ("神君" = 66% of his
                // ATTACK, carried in the ATTACK slot) works but "40% of the summoner's Max HP" does not.
                String other = entry.source().substring("attr:".length()).trim();
                value = share * master.getAttribute(AttributeType.fromString(other)).get() + flat;
            } else if (entry.source() != null && entry.source().startsWith("resource:")) {
                String name = entry.source().substring("resource:".length()).trim();
                if (resourceValue == null) {
                    throw new IllegalStateException(
                            "the panel of \"" + spec.name() + "\" derives from resource \"" + name
                                    + "\", but no resource reader was handed in: use the overload that takes one "
                                    + "(a missing reader would silently derive 0)");
                }
                value = share * resourceValue.applyAsInt(name) + flat;
            } else {
                value = share * master.getAttribute(attribute).get() + flat;
            }
            // The builder's own convention for the two kinds of attribute (see AttributeBuilder): a base
            // attribute is set outright, and a ratio attribute -- whose base is literally 0 -- is given a
            // percentage-point modifier, which is exactly `ModifyAttr`'s rule for the same situation.
            if (attribute.isPercent) {
                panel.addPercentPoint(attribute, value, DoubleValue.Modifier.ModifierSource.BASE);
            } else {
                panel.setBase(attribute, value);
            }
        }
        return panel;
    }

    /**
     * Reads one cell of the summoner's current skill row (the {@code Panel.percentFrom} / {@code Panel.flatFrom}
     * references). Reader: 1402's memosprite Max HP is 66% of Aglaea's Max HP + 720 at Talent Lv10 and
     * 70.4% + 828 at Talent Lv12, so E5's 「天赋等级+2」 must move the memosprite's panel.
     */
    private static double parameterOf(Character master, MemospriteSpec.ParamRef ref, MemospriteSpec spec) {
        SkillType slot = SkillType.valueOf(ref.skill().trim().toUpperCase(java.util.Locale.ROOT));
        var skill = master.getSkills().get(slot);
        if (skill == null || skill.getData() == null || !skill.getData().isLoaded()) {
            throw new IllegalStateException(
                    "Memosprite '" + spec.name() + "' panel reads " + slot + ":" + ref.index()
                            + " from its summoner, but that skill is not loaded on " + master.getName());
        }
        var rows = skill.getData().getSkills();
        int row = master.skillLevel(skill) - 1;
        if (row < 0 || row >= rows.size()) {
            throw new IllegalStateException(
                    "Memosprite '" + spec.name() + "' panel reads " + slot + " at level " + master.skillLevel(skill)
                            + ", outside that skill's " + rows.size() + " parameter rows");
        }
        var values = rows.get(row);
        if (ref.index() >= values.size()) {
            throw new IllegalStateException(
                    "Memosprite '" + spec.name() + "' panel reads " + slot + ":" + ref.index()
                            + ", outside its parameter row (size " + values.size() + ")");
        }
        return values.get(ref.index());
    }

    /*
     * Builds a memosprite from an already-loaded spec.
     *
     * <p>Split out so the panel derivation can be exercised on its own - including the ratio-attribute
     * spelling, which no shipped spec uses yet but the builder supports. Without this seam that branch could
     * only be reached by inventing a memosprite in the shipped data, which is exactly the kind of fabricated
     * content this project refuses.
     *
     * @param master the summoning character, whose resolved sheet the panel is derived from
     * @param spec   the validated spec
     * @return the memosprite, with its attack installed when the spec states one
     */
    /**
     * The same, for a panel that derives from a battle-level RESOURCE (see {@link #panelOf}).
     */
    public static Summon memosprite(Character master, MemospriteSpec spec, java.util.function.ToIntFunction<String> resourceValue) {
        return memospriteWith(master, spec, resourceValue);
    }

    public static Summon memosprite(Character master, MemospriteSpec spec) {
        return memospriteWith(master, spec, null);
    }

    /**
     * Builds a summon that <b>has no panel of its own</b>: it inherits the summoner's attributes (the game's 「非忆灵召唤物」 - 神君,
     * 浮元, 阿哈 - "uses the character's own stats").
     *
     * <p><b>Why the third path.</b> The monster path reads `monster_config`, the memosprite path reads a `MemospriteSpec`; both
     * answer "what numbers does this unit have" from data that a document does not give for these entities. The documents say
     * the opposite - 神君 hits "for 66% of Jing Yuan's ATK", 浮元 "uses 灵砂's own attributes" - so the honest panel is the
     * summoner's own, and any share is applied where the sentence states it (an ATTACK row), not here.
     *
     * @param master the character it belongs to
     * @param name   the entity's name as the document spells it ({@code 神君})
     * @return the summon, on the player's side, with the summoner's attributes
     */
    public static Summon panelLess(Character master, String name) {
        return panelLess(master, name, null);
    }

    /**
     * The same, with the entity own SPEED stated in points.
     *
     * @param master the character it belongs to
     * @param name   the entity name as the document spells it
     * @param speed  its own speed in points, or {@code null} to keep the summoner share
     * @return the summon
     */
    public static Summon panelLess(Character master, String name, Double speed) {
        if (master == null) {
            throw new IllegalArgumentException("A panel-less summon needs a summoner");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("A panel-less summon needs the name the document spells");
        }
        // A SNAPSHOT: each attribute is read OFF the summoner at this moment and stored on the summon own sheet. Sharing the
        // DoubleValue instances was tried first and is wrong - a buff placed on the summon then lands on the shared object and
        // shows up on the character too (measured 2026-11-08: 阿哈's buff doubled 爻光's resistance penetration, 0.1 -> 0.2).
        AttributeBuilder panel = new AttributeBuilder();
        for (AttributeType type : AttributeType.values()) {
            DoubleValue own = master.getAttribute(type);
            panel.setBase(type, own == null ? 0 : own.get());
        }
        if (speed != null) {
            panel.setBase(AttributeType.SPEED, speed);
        }
        Summon summon = new Summon(name.trim(), Camp.PLAYER, panel.build());
        summon.setLevel(master.getLevel());
        summon.setPanelLess(true);
        return summon;
    }

    private static Summon memospriteWith(Character master, MemospriteSpec spec, java.util.function.ToIntFunction<String> resourceValue) {
        if (master == null) {
            throw new IllegalArgumentException("A memosprite needs a summoner");
        }
        if (spec == null) {
            throw new IllegalArgumentException("A memosprite needs a spec");
        }
        // Validated here too, not only on the load path: this overload is the seam a test uses, and a bad
        // spec handed to it must fail the same way a bad file does -- otherwise the checks in
        // Memosprites.validate could be bypassed by the one caller that is easiest to get wrong.
        Memosprites.validate(spec, "SummonFactory.memosprite(master, spec)");
        AttributeBuilder panel = panelOf(master, spec, resourceValue);
        Summon summon = new Summon(spec.name(), Camp.PLAYER, panel.build());
        summon.setHealthLink(Boolean.TRUE.equals(spec.healthLink()));
        summon.setUntargetable(Boolean.TRUE.equals(spec.outOfBounds()));
        summon.setLevel(master.getLevel());
        declareResources(summon, spec);
        if (spec.aggro() != null) {
            // The servant's own aggro (仇恨) ("ServantID 11413 - 仇恨: 125"). Only stated when a document states it:
            // Battle.aggroOf answers its regular tier for anything left at 0, which is a different claim from
            // "the document says 100".
            summon.setAggro((int) Math.round(spec.aggro()));
        }
        installSpecSkills(summon, spec, master);
        // The attack reads the memosprite's current skill row, so its data skills must be installed first.
        if (spec.attack() != null) {
            summon.setSkill(SkillType.COMMON, attackOf(spec, master, summon));
        }
        if (spec.targetPreference() != null) {
            summon.setPreferredTargetStates(java.util.List.copyOf(spec.targetPreference()));
        }
        return summon;
    }

    /**
     * The same, for a panel that derives from a battle-level RESOURCE (see {@link #panelOf}).
     */
    public static Summon servant(Character master, MemospriteSpec spec, java.util.function.ToIntFunction<String> resourceValue) {
        return servantWith(master, spec, resourceValue);
    }

    public static Summon servant(Character master, MemospriteSpec spec) {
        return servantWith(master, spec, null);
    }

    private static Summon servantWith(Character master, MemospriteSpec spec, java.util.function.ToIntFunction<String> resourceValue) {
        if (master == null) {
            throw new IllegalArgumentException("A memosprite needs a summoner");
        }
        if (spec == null) {
            throw new IllegalArgumentException("A memosprite needs a spec");
        }
        // Validated here too, not only on the load path: this overload is the seam a test uses, and a bad
        // spec handed to it must fail the same way a bad file does -- otherwise the checks in
        // Memosprites.validate could be bypassed by the one caller that is easiest to get wrong.
        Memosprites.validate(spec, "SummonFactory.servant(master, spec)");
        AttributeBuilder panel = panelOf(master, spec, resourceValue);
        Summon summon = new Summon(spec.name(), Camp.PLAYER, panel.build());
        summon.setHealthLink(Boolean.TRUE.equals(spec.healthLink()));
        summon.setUntargetable(Boolean.TRUE.equals(spec.outOfBounds()));
        summon.setLevel(master.getLevel());
        declareResources(summon, spec);
        if (spec.aggro() != null) {
            // The servant's own aggro (仇恨) ("ServantID 11413 - 仇恨: 125"). Only stated when a document states it:
            // Battle.aggroOf answers its regular tier for anything left at 0, which is a different claim from
            // "the document says 100".
            summon.setAggro((int) Math.round(spec.aggro()));
        }
        // A memosprite skill is a `Skill`: each stated row becomes a real skill, addressed by (ServantID, slot) exactly
        // like a character's -- so `SkillEffects.forSkill`, `SkillExecutor.canDeliver` and every op that takes a skill work
        // on a memosprite's skill with no special case.
        installSpecSkills(summon, spec, master);
        if (spec.attack() != null) {
            summon.setSkill(SkillType.COMMON, attackOf(spec, master, summon, DamageType.NORMAL));
        }
        if (spec.targetPreference() != null) {
            summon.setPreferredTargetStates(java.util.List.copyOf(spec.targetPreference()));
        }
        return summon;
    }

    /*
     * Compiles the spec's {@code attack} block into the skill the memosprite acts with.
     *
     * <p>Note: The spec was validated immediately above, so an unknown element / base / shape cannot reach this
     * point; the lookups are the plain {@code fromString} ones rather than a second set of checks, because
     * two copies of a rule is how the copies start to differ. (They would not agree on the failure mode
     * either: {@code DamageElement.fromString} and {@code SkillEffectType.fromString} answer {@code null} for
     * an unknown name, which the {@code EnemySkill} constructor turns into its documented default, while
     * {@code AttributeType.fromString} throws.)
     *
     * <p>The damage base is {@code base  x  percent} of the <b>memosprite's own</b> attribute, read fresh on
     * every hit (see {@code EnemySkill.strike}), so a buff that lands on the memosprite mid-battle is
     * reflected - the panel decides what it starts with, not what it is worth.
     */
    /**
     * A memosprite's attack is memory damage; the two-argument form is what a servant uses.
     */
    private static EnemySkill attackOf(MemospriteSpec spec, Character master, Summon summon) {
        return attackOf(spec, master, summon, DamageType.MEMORY);
    }

    private static EnemySkill attackOf(MemospriteSpec spec, Character master, Summon summon, DamageType type) {
        MemospriteSpec.Attack attack = spec.attack();
        double percent = attack.percent();
        Double neighbour = attack.neighbourPercent();
        if (attack.skillSlot() != null) {
            percent = memospriteShare(spec, attack.skillSlot(), 0, master, summon);
            if (neighbour != null) {
                neighbour = memospriteShare(spec, attack.skillSlot(), 1, master, summon);
            }
        }
        return new EnemySkill(
                DamageElement.fromString(attack.element()),
                percent,
                attack.hits() == null ? 1 : attack.hits(),
                // Note: `type` is memosprite damage (忆灵伤害, GLOSSARY.md), and a memosprite's own skill is exactly that -- not NORMAL.
                // The type is declared in the table (its javadoc notes only some constants are in use);
                // labelling it here is what lets a rule scope a bonus to memosprite damage, and it is the game's own word.
                type,
                SkillEffectType.fromString(attack.shape()),
                AttributeType.fromString(attack.base()),
                attack.stance() == null ? 0 : attack.stance(),
                neighbour,
                attack.neighbourStance());
    }

    /**
     * Reads a memosprite's attack share from its own skill row at the base level plus the summoner's
     * {@code memospriteSkillLevelBonus} (星魂 5's 「忆灵技等级+1」 for 1402's attack). The master is passed explicitly:
     * the factory runs before {@code SummonService} links it, so {@code summon.skillLevel} cannot see the raise yet.
     */
    private static double memospriteShare(MemospriteSpec spec, int dataSlot, int index,
                                          Character master, Summon summon) {
        var skill = summon.skillAt(dataSlot);
        if (skill == null || skill.getData() == null || !skill.getData().isLoaded()) {
            throw new IllegalStateException(
                    "Memosprite '" + spec.name() + "' attack reads skill slot " + dataSlot
                            + ", but that skill row is not loaded");
        }
        int baseLevel = spec.skills() == null ? skill.getLevel()
                : spec.skills().stream()
                .filter(row -> row != null && row.slot() != null && row.slot() == dataSlot)
                .map(row -> row.level() == null ? 1 : row.level())
                .findFirst().orElse(skill.getLevel());
        int bonus = master == null ? 0 : master.memospriteSkillLevelBonus(dataSlot);
        var rows = skill.getData().getSkills();
        int row = Math.min(baseLevel + bonus, rows.size()) - 1;
        if (row < 0) {
            throw new IllegalStateException(
                    "Memosprite '" + spec.name() + "' attack skill slot " + dataSlot + " has no parameter rows");
        }
        var values = rows.get(row);
        if (index >= values.size()) {
            throw new IllegalStateException(
                    "Memosprite '" + spec.name() + "' attack reads skill slot " + dataSlot + ":" + index
                            + ", outside its parameter row (size " + values.size() + ")");
        }
        return values.get(index);
    }
}