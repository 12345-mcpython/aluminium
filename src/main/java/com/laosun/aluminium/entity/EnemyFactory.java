package com.laosun.aluminium.entity;

import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.data.EliteGroups;
import com.laosun.aluminium.data.EnemyKits;
import com.laosun.aluminium.data.GluttonyRules;
import com.laosun.aluminium.data.MonsterPhaseHp;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.DamageType;
import com.laosun.aluminium.enums.SkillEffectType;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.model.EnemySkillData;
import com.laosun.aluminium.model.EnemyKit;
import com.laosun.aluminium.model.EliteGroup;
import com.laosun.aluminium.model.HardLevelGroup;
import com.laosun.aluminium.model.MonsterConfig;
import com.laosun.aluminium.model.MonsterTemplate;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.utils.AttributeBuilder;
import com.laosun.aluminium.utils.MapUtils;
import com.laosun.aluminium.data.TriggerTables;
import com.laosun.aluminium.trigger.TriggerTable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.laosun.aluminium.enums.AttributeType.*;

/**
 * Builds an {@link Enemy} with a correct stat sheet from real monster data.
 *
 * <pre>
 * EnemyFactory.create(1002011, 90, 1)
 *    to monster_config[1002011]  x  monster_template_config[1002011]  x  hard_level_group[1][90]
 *    to Enemy (attributes / level / resistance / weaknesses / toughness)
 * </pre>
 *
 * <p>This stage does numbers only: weaknesses and toughness merely move data onto the
 * {@code Enemy}; toughness reduction and weakness break happen in the battle. Debuff immunity
 * ({@code debuff_resistance}), the phase table and the summon roster are all wired up here.
 *
 * <p>Both the level and the level group come from the stage ({@code StageConfig}), so they are
 * passed in by the caller.
 *
 * <p><b>Why the lookup is a separate step.</b> The same monster data also builds
 * {@link com.laosun.aluminium.entity.Summon}s ({@code SummonFactory}), which need exactly "which config,
 * which template, what does it scale to" and none of the {@link Enemy}-only fields. {@link #resolve} is
 * that shared half, so the two factories cannot drift apart on the scaling rules or the error messages.
 */
public final class EnemyFactory {

    private EnemyFactory() {
    }

    /**
     * A monster id resolved to everything that can be known about it before a combatant exists.
     *
     * @param monsterId the instance id (kept so error messages and skills can name it)
     * @param config    the per-instance data
     * @param template  the template
     * @param stats     the scaled stat sheet
     */
    record Resolved(int monsterId, MonsterConfig config, MonsterTemplate template, EnemyStats stats) {
    }

    /**
     * Looks the monster up and scales it, without deciding what kind of combatant to build.
     *
     * @param monsterId      a key of {@code monster_config.json}, e.g. 1002011 (Ice Edge (冰锋))
     * @param level          the stage level
     * @param hardLevelGroup the stage's hard level group (a monster's own {@code hard_level_group}
     *                       is usually just 1; what really decides difficulty is the stage)
     * @return the resolved data
     * @throws IllegalArgumentException if the instance / template / level-group level does not exist
     */
    static Resolved resolve(int monsterId, int level, int hardLevelGroup) {
        return resolve(GameData.DEFAULT, monsterId, level, hardLevelGroup);
    }

    /**
     * The same lookup against a chosen data pack.
     *
     * @param data           the data pack
     * @param monsterId      the instance id
     * @param level          the stage level
     * @param hardLevelGroup the stage's hard level group
     * @return the resolved data
     */
    static Resolved resolve(GameData data, int monsterId, int level, int hardLevelGroup) {
        MonsterConfig config = data.monsterConfigs().get(monsterId);
        if (config == null) {
            throw new IllegalArgumentException("Unknown monster: " + monsterId);
        }
        MonsterTemplate template = data.monsterTemplates().get(config.templateId());
        if (template == null) {
            throw new IllegalArgumentException("Unknown monster template: " + config.templateId()
                    + " (monster " + monsterId + ")");
        }
        HardLevelGroup group = data.hardLevelGroups().getOrDefault(hardLevelGroup, Map.of()).get(level);
        if (group == null) {
            throw new IllegalArgumentException("No hard level group " + hardLevelGroup + " at level " + level);
        }
        return new Resolved(monsterId, config, template, EnemyScaler.scale(template, config, group));
    }

    /**
     * Builds an enemy from "instance id + level + level group".
     *
     * @param monsterId      a key of {@code monster_config.json}, e.g. 1002011 (Ice Edge 冰锋)
     * @param level          the stage level
     * @param hardLevelGroup the stage's hard level group (a monster's own {@code hard_level_group}
     *                       is usually just 1; what really decides difficulty is the stage)
     * @return an enemy with a correct stat sheet (HP is the final max HP)
     * @throws IllegalArgumentException if the instance / template / level-group level does not exist
     */
    public static Enemy create(int monsterId, int level, int hardLevelGroup) {
        return create(GameData.DEFAULT, monsterId, level, hardLevelGroup);
    }

    /**
     * Builds an enemy at the given elite group against the default data pack.
     *
     * @param monsterId      the instance id
     * @param level          the stage level
     * @param hardLevelGroup the stage's hard level group
     * @param elite          the wave's elite group multipliers
     * @return the enemy
     */
    public static Enemy create(int monsterId, int level, int hardLevelGroup, EliteGroup elite) {
        return create(GameData.DEFAULT, monsterId, level, hardLevelGroup, elite);
    }

    /**
     * Builds an enemy from a chosen data pack.
     *
     * @param data           the data pack
     * @param monsterId      the instance id
     * @param level          the stage level
     * @param hardLevelGroup the stage's hard level group
     * @return the enemy
     */
    public static Enemy create(GameData data, int monsterId, int level, int hardLevelGroup) {
        return create(data, monsterId, level, hardLevelGroup, EliteGroups.NONE);
    }

    /**
     * Builds an enemy with the elite-group multipliers of its wave and the monster's phase HP bars.
     *
     * <p>Each bar's ceiling is {@code HPBase x level group x instance ratio x elite group x its
     * PhaseMaxHPRatio}; the first one is where the enemy starts, and draining it opens the next at its own
     * ceiling (the damage does not carry over). A monster without phase data has the ordinary single pool.
     *
     * @param data           the data pack
     * @param monsterId      the instance id
     * @param level          the stage level
     * @param hardLevelGroup the stage's hard level group
     * @param elite          the wave's elite group multipliers
     * @return the enemy
     */
    public static Enemy create(GameData data, int monsterId, int level, int hardLevelGroup, EliteGroup elite) {
        Resolved resolved = resolve(data, monsterId, level, hardLevelGroup);
        MonsterConfig config = resolved.config();
        MonsterTemplate template = resolved.template();
        HardLevelGroup group = data.hardLevelGroups().getOrDefault(hardLevelGroup, Map.of()).get(level);
        EnemyStats base = EnemyScaler.scale(template, config, group,
                elite == null ? EliteGroups.NONE : elite);
        List<Double> phaseRatios = MonsterPhaseHp.ratios(monsterId);
        List<Double> hpBars = phaseRatios.stream().map(ratio -> base.hp() * ratio).toList();
        EnemyStats stats = new EnemyStats(hpBars.getFirst(), base.attack(), base.defence(), base.speed(),
                base.stance(), base.effectHitRate(), base.effectResistance());

        Enemy enemy = new Enemy(displayName(config, monsterId), statSheet(stats).build());
        if (hpBars.size() > 1) {
            enemy.installHpBars(hpBars);
        }
        enemy.setLevel(level);                                  // level enters the defence zone
        enemy.setDamageResist(config.damageResistance());       // the resistance zone takes effect directly
        enemy.setDebuffResist(config.debuffResistance());        // specific debuff resistance
        enemy.setStanceWeak(MapUtils.orderedSet(config.stanceWeak()));   // weaknesses (used by the toughness-reduction check)
        enemy.setStance(stats.stance());
        enemy.setMaxStance(stats.stance());
        enemy.setStanceCount(template.stanceCount());
        enemy.setStanceType(template.stanceType());
        enemy.setSummonIds(List.copyOf(config.summonIds()));    // what this monster may bring in
        EnemyKit kit = EnemyKits.of(monsterId);
        if (!kit.isEmpty()) {
            Map<Integer, EnemySkill> byId = new LinkedHashMap<>();
            for (EnemySkillData row : kit.moves()) {
                byId.put(row.id(), skillOf(row, template));
            }
            List<EnemySkill> rotation = kit.rotation().stream().map(byId::get).toList();
            enemy.setActionRotation(rotation);
            enemy.setActionMoves(Map.copyOf(byId));
            enemy.setActionModes(kit.modes());
            enemy.setExtraActionsPerTurn(kit.extraActionsPerTurn());
            enemy.setSkill(SkillType.COMMON, rotation.getFirst());
        } else {
            enemy.setSkill(SkillType.COMMON, enemySkillFor(data, monsterId, template));
        }
        TriggerTable mechanics = TriggerTables.enemy(monsterId);
        enemy.setTriggerTable(mechanics);
        for (var spec : mechanics.resources()) {
            enemy.getResources().register(spec.id(), spec.max(), spec.initial(),
                    spec.overflow() == null ? 0 : spec.overflow());
        }
        GluttonyRules.Unique unique = GluttonyRules.unique(monsterId);
        if (unique != null) {
            enemy.installGluttony(unique.params(), unique.phase());
        }
        return enemy;
    }

    /**
     * The base attribute sheet every monster-derived combatant shares.
     *
     * <p>Shared with {@code SummonFactory} so that "which attributes a monster's data fills in" has one
     * answer: a summon has its own HP/ATK/DEF/SPD and effect hit/resistance like any other unit, and only
     * the monster-<em>only</em> columns (resistances, weaknesses, toughness, phase table) are left out.
     */
    static AttributeBuilder statSheet(EnemyStats stats) {
        return new AttributeBuilder()
                .setBase(HEALTH, stats.hp())
                .setBase(ATTACK, stats.attack())
                .setBase(DEFENCE, stats.defence())
                .setBase(SPEED, stats.speed())
                .setBase(EFFECT_RESISTANCE, stats.effectResistance())
                // Effect hit rate MUST land in the stat sheet, otherwise the enemy's hit rate is always 0 (EnemyStats computes it but nobody used it)
                .setBase(EFFECT_HIT_RATE, stats.effectHitRate());
    }

    /**
     * Builds the skill an enemy acts with.
     *
     * <p>The skill comes from {@code enemy_skills.json} ({@link GameData#enemySkills()}).
     * That table covers only the few monsters used for the demo; other monsters have no entry -
     * in that case it falls back to a default basic attack: multiplier 1.0, single hit, element
     * taken from the monster's own {@code stance_type}. That way "any monster can hit people" and
     * it will not just stand there doing nothing because there is no data.
     *
     * <p>Element resolution order: the table's {@code element} to the monster's own
     * {@code stance_type} to physical ({@code stance_type} may also be null; the data really does
     * contain such entries).
     *
     * <p>Note: The multipliers are guesses, see {@link com.laosun.aluminium.model.EnemySkillData}.
     *
     * @param monsterId the monster the data is keyed by (a summon passes its own id, not its master's)
     * @param template  the monster's template, for the element fallback
     * @return the skill, never {@code null}
     */
    static Skill enemySkillFor(int monsterId, MonsterTemplate template) {
        return enemySkillFor(GameData.DEFAULT, monsterId, template);
    }

    /**
     * The same skill lookup against a chosen data pack.
     *
     * @param data      the data pack
     * @param monsterId the monster id
     * @param template  the monster template
     * @return the skill
     */
    static Skill enemySkillFor(GameData data, int monsterId, MonsterTemplate template) {
        EnemySkillData dataRow = data.enemySkills().get(monsterId);
        if (dataRow == null) {
            DamageElement element = template.stanceType() == null ? DamageElement.PHYSICAL : template.stanceType();
            return new EnemySkill(element, 1.0, 1, DamageType.NORMAL);
        }
        return skillOf(dataRow, template);
    }

    /**
     * Builds one runtime skill from a data row.
     *
     * <p>The element falls back to the monster's toughness element when the row does not name
     * one. The damage type, hit count, shape and blast-neighbour share are the row's own values.
     */
    private static EnemySkill skillOf(EnemySkillData dataRow, MonsterTemplate template) {
        DamageElement element = dataRow == null ? null : dataRow.element();
        if (element == null) {
            element = template.stanceType() == null ? null : template.stanceType();
        }
        if (element == null) {
            element = DamageElement.PHYSICAL;
        }
        DamageType type = dataRow == null || dataRow.damageType() == null
                ? DamageType.NORMAL
                : DamageType.fromString(dataRow.damageType());
        double multiplier = dataRow == null ? 1.0 : dataRow.multiplier();
        int hits = dataRow == null ? 1 : dataRow.hits();
        SkillEffectType effect = dataRow == null || dataRow.effect() == null
                ? SkillEffectType.SINGLE_ATTACK
                : SkillEffectType.fromString(dataRow.effect());
        EnemySkill skill = new EnemySkill(element, multiplier, hits, type, effect, ATTACK, 0,
                dataRow.neighbourMultiplier(), null, dataRow.sweep(), dataRow.packetMultipliers());
        skill.setSourceId(dataRow.id());
        skill.setNonDamaging(Boolean.TRUE.equals(dataRow.nonDamaging()));
        return skill;
    }

    private static String displayName(MonsterConfig config, int monsterId) {
        return config.name() == null ? "Monster#" + monsterId : config.name().chinese();
    }
}
