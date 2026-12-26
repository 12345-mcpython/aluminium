package com.laosun.aluminium.entity;

import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.data.TriggerTables;
import com.laosun.aluminium.enums.Camp;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.Path;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.equipment.ExtraBasicPromote;
import com.laosun.aluminium.equipment.RelicSuit;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.exceptions.CharacterException;
import com.laosun.aluminium.model.CharacterData;
import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.model.SkillTraceData;
import com.laosun.aluminium.model.Translate;
import com.laosun.aluminium.skill.DefaultSkill;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.skill.SkillTrace;
import com.laosun.aluminium.trigger.TriggerTable;
import com.laosun.aluminium.utils.AttributeBuilder;
import com.laosun.aluminium.utils.CharacterDataProvider;
import com.laosun.aluminium.utils.ConstantCharacterDataProvider;
import com.laosun.aluminium.utils.LevelPromotionCalc;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.laosun.aluminium.enums.AttributeType.*;
import static com.laosun.aluminium.model.DoubleValue.Modifier.ModifierSource.BASE;

/**
 * A player-controlled character with full combat stats.
 *
 * <p>Characters are built via the {@link Builder} pattern. The builder:
 * <ol>
 *   <li>Loads base character data from the data source</li>
 *   <li>Applies level/promotion scaling to HP, ATK, DEF</li>
 *   <li>Accumulates base stats, weapon stats, relic suit attributes,
 *   skill point bonuses, and extra promotion bonuses into an
 *   {@link AttributeBuilder}</li>
 *   <li>Produces a final {@link DoubleValue} array indexed by {@code AttributeType.ordinal()}</li>
 * </ol>
 *
 * <p>Usage:
 * <pre>{@code
 * Character character = Character.builder()
 *     .cid(1409)
 *     .level(80)
 *     .relicSuit(mySuit)
 *     .weapon(myWeapon)
 *     .extraValue(myPromote)
 *     .build();
 * }</pre>
 */
@Getter
@Setter
@ToString(callSuper = true)
public class Character extends CanHit {
    /**
     * Character id (the key of {@code character_data.json}).
     *
     * <p>Why it exists: skill data is looked up by {@code cid} ({@code Constant.SKILLS.get(cid)}),
     * and the overworld basic attack / technique are attached only at battle start
     * (see {@code Battle#startBattle}) - by that moment the assembly point is long gone,
     * so the character has to remember its own id.
     */
    private int cid;

    /**
     * This character's mechanics, as data.
     *
     * <p>Never {@code null}: an unregistered character holds {@link TriggerTable#EMPTY}. That way
     * the interpreter treats "no mechanics" as a no-op instead of every call site null-checking, and
     * "not registered yet" stays an ordinary state rather than an error.
     */
    private TriggerTable triggerTable = TriggerTable.EMPTY;

    /**
     * The Ultimate attack rows the character file declares in {@code ultra_modes}, constructed at the Ultimate's
     * current level. The primary ULTRA row is a mode selector rather than the attack itself for these characters;
     * the player (a {@link com.laosun.aluminium.battle.SkillPolicy}) chooses one of these rows.
     */
    @Override
    public List<Skill> ultraModes() {
        Skill base = getSkills().get(SkillType.ULTRA);
        if (base == null || getTriggerTable() == null) {
            return List.of();
        }
        List<Integer> slots = getTriggerTable().getUltraModes();
        if (slots.isEmpty()) {
            return List.of();
        }
        int level = skillLevel(base);
        return slots.stream().map(slot -> base.atSlot(slot, level)).toList();
    }

    /**
     * The relic suit equipped on this character.
     */
    private RelicSuit relicSuit;
    /**
     * The weapon (light cone) equipped on this character.
     *
     * <p>Note: <b>Set this through the builder, not through {@code setWeapon}.</b> The stat-sheet
     * pipeline consumes the weapon while {@code Builder#build()} runs (the calculator takes it as an
     * input), so assigning it to an <b>already-built</b> character changes this field but leaves the
     * sheet stale - the cone would appear equipped while contributing nothing. Use
     * {@code Character.builder().weapon(...)} or
     * {@link com.laosun.aluminium.utils.CharacterFactory#create(int, int, boolean, Weapon)}.
     *
     * <p>The Lombok setter stays only because the field is exposed through {@code @Setter}; it has no
     * caller in the project, and this note is the guard rail (the mistake is invisible at runtime,
     * so it cannot be left to "someone will notice").
     */
    private Weapon weapon;

    private EnumMap<SkillType, Integer> skillLevel;

    /**
     * Path (命途): determines the base aggro value, and thereby the probability that an enemy
     * selects this character. Parsed from {@code mt} in {@code character_data.json}; {@link Path#OTHER}
     * when the data is missing.
     */
    private Path path = Path.OTHER;

    /**
     * This character's own aggro value ({@code aggro} in {@code character_data.json}).
     *
     * <p>It is the game multiplier itself (Preservation 150 / Destruction 125 / others 100 /
     * Hunt - Erudition 5), so {@code Battle.aggroOf} prefers it and {@code path} only serves as the
     * fallback when that data is absent. {@code 0} = no data.
     */
    private int aggro;

    /**
     * Attack element: comes from {@code attribute} in {@code character_data.json}.
     *
     * <p>Note: That field is all lowercase ({@code "thunder"}), while {@code element} in
     * {@code skills.json} is capitalized ({@code "Thunder"}) - so parsing goes through
     * {@link DamageElement#fromString} (case-insensitive).
     *
     * <p>{@code null} = no data (this is the case for the placeholder characters made by
     * {@code fromAttributes}). A placeholder having no element is a faithful reflection of the data;
     * do not give it a fake element as a fallback.
     */
    private DamageElement element;

    /**
     * How many Eidolon ranks (星魂) are active on this character: {@code 0}-{@code Constant.EIDOLON_MAX_RANK}.
     *
     * <p><b>It is a construction-time property, like the relic suit.</b> The assembly point decides which ranks
     * are active and hands the number over; a trigger rule that belongs to an Eidolon says so with
     * {@code min_eidolon}, and the interpreter compares the two. So the engine never looks an Eidolon up by cid
     * - the mechanics stay in {@code resources/game/characters/<cid>.json}, the same as talents and traces.
     *
     * <p>Which is also why {@code eidolons.json} is <b>reference material</b> rather than a loaded table: its
     * names, descriptions and parameters are what a rule's {@code source} and {@code note} cite, exactly like the
     * trace text, and nothing in the engine needs to read it at battle time.
     */
    private int eidolonRank;

    /**
     * Whether the character's 奇缘星魂 (EX rank) is equipped for this assembly.
     *
     * <p>Independent of {@link #eidolonRank}: an EX rank exists even at zero ordinary Eidolons.
     * The flag is construction-time configuration like the relic suit; the mechanics themselves
     * live in {@code game/ex_ranks/<cid>.json} and are merged only when this is {@code true}.
     */
    private boolean exRank;

    /**
     * 参演编号 (Participant ID): the number printed beside every Elation skill, which decides in which order the
     * Elation characters cast inside 「阿哈时刻」 - the smaller the earlier.
     *
     * <p>It is a fact about the DATA, like {@link #cid} or the skill levels, so it is read from the character's own
     * file header ({@code performance_order}) when the character is built - not something the engine looks up by
     * cid, and not a rule.
     *
     * <p>{@code 0} = the file declares none (1511 阿哈 「无视参演编号」, and every character that is not an Elation
     * one), which the condition variables read as {@code NaN} so a comparison fails rather than comparing against
     * a silent zero.
     */
    private int performanceOrder;

    protected Character(Translate name, DoubleValue[] attributes) {
        super(name.english(), Camp.PLAYER, attributes);
    }

    /**
     * Copy construction
     *
     * @param other what you want to copy
     */
    public Character(Character other) {
        super(other);
        this.relicSuit = other.relicSuit != null ? other.relicSuit.clone() : null;
        this.weapon = other.weapon != null ? other.weapon.clone() : null;
        this.skillLevel = other.skillLevel != null ? other.skillLevel.clone() : null;
        this.path = other.path;
        this.aggro = other.aggro;
        this.element = other.element;
        this.cid = other.cid;
        // Configuration, not battle state: a copy is the same character, so it keeps its Eidolon ranks (the
        // `CanHit` copy constructor deliberately resets the per-battle things, and this is not one of them).
        this.eidolonRank = other.eidolonRank;
        this.exRank = other.exRank;
        // Configuration, not battle state: a copy is the same character, so it keeps its 参演编号.
        this.performanceOrder = other.performanceOrder;
        this.triggerTable = other.triggerTable;
    }

    /**
     * Creates a character directly from pre-computed attributes.
     *
     * <p>Note: <b>For tests / placeholders only; new code MUST NOT use it</b>.
     * The characters it makes have no element, no path differences, an energy cap of 0, and skills that are
     * all {@link DefaultSkill} placeholders - for a real character use
     * {@link com.laosun.aluminium.utils.CharacterFactory#create(int, int)}.
     */
    public static Character fromAttributes(Translate name, DoubleValue[] attributes) {
        Character c = new Character(name, attributes);
        c.relicSuit = new RelicSuit();
        c.weapon = new Weapon(0, 1, new Translate("EMPTY", "EMPTY"), "", 0, 0, 0, null, List.of());
        return c;
    }

    /**
     * Build a placeholder character straight from attribute values (tests only).
     *
     * <p>Note: <b>New code MUST NOT use it</b>: the character it makes has no element, no path
     * differences, an energy cap of 0 (cannot cast an ultimate), and skills that are all
     * {@link DefaultSkill} placeholders.
     * For a real character use {@link com.laosun.aluminium.utils.CharacterFactory#create(int, int)}.
     */
    public static Character fromAttributes(String name, double health, double defence, double attack, double speed) {
        AttributeBuilder attributeBuilder = new AttributeBuilder();
        attributeBuilder.setBase(HEALTH, health);
        attributeBuilder.setBase(DEFENCE, defence);
        attributeBuilder.setBase(ATTACK, attack);
        attributeBuilder.setBase(SPEED, speed);
        // CONSTRUCT TEST SKILL
        EnumMap<SkillType, Integer> skillLevel = new EnumMap<>(SkillType.class);
        EnumMap<SkillType, Skill> skills = new EnumMap<>(SkillType.class);
        Arrays.stream(SkillType.values()).forEach(t -> skillLevel.put(t, 1));
        for (Map.Entry<SkillType, Integer> entry : skillLevel.entrySet()) {
            SkillType type = entry.getKey();
            int level = entry.getValue();
            int skillId = 1;
            skills.put(type, new DefaultSkill(1001, skillId, level));
        }
        // END
        Character character = new Character(new Translate(name, name), attributeBuilder.build());
        character.setSkillLevel(skillLevel);
        character.setSkills(skills);
        return character;
    }

    /**
     * Creates a new builder for constructing a character.
     *
     * @return a fresh builder instance
     */
    public static Builder builder() {
        return new Builder();
    }


    /**
     * Fluent builder for constructing a {@link com.laosun.aluminium.entity.Character} with full combat stats.
     */
    public static class Builder {
        private int cid;
        private int level = 1;
        private int eidolonRank;
        private boolean exRank;
        private RelicSuit relicSuit = new RelicSuit();
        private Weapon weapon = new Weapon(0, 1, new Translate("EMPTY", "EMPTY"), "", 0, 0, 0, null, List.of());
        private boolean isPromote = false;
        private ExtraBasicPromote extraBasicPromote = new ExtraBasicPromote();
        private CharacterDataProvider characterDataProvider = new ConstantCharacterDataProvider();
        /**
         * The trace table; {@code null} = {@link Constant#SKILL_TRACES}.
         */
        private Map<Integer, List<SkillTraceData>> skillTraces;
        /**
         * The skill table; {@code null} = {@link Constant#SKILLS}.
         */
        private Map<Integer, Map<Integer, com.laosun.aluminium.model.Skill>> skills;
        /**
         * An explicitly specified path; {@code null} = derive it from {@code mt} in the character data
         * (the default route).
         */
        private Path path;

        /**
         * The character's trigger table; defaults to the empty table, which means
         * "no mechanics registered" -- an ordinary state, not an error.
         */
        private TriggerTable triggerTable = TriggerTable.EMPTY;

        private final EnumMap<SkillType, Integer> skillLevel = new EnumMap<>(SkillType.class);

        /**
         * The slots whose level the CALLER stated. The data's {@code skill_levels} fills only the rest, so an explicit
         * {@link #skillLevel(SkillType, int)} (a test pinning a row, a variant assembly) is never overwritten by it.
         */
        private final java.util.Set<SkillType> explicitLevels = new java.util.HashSet<>();

        /**
         * Where a slot's BASE level comes from - 「文档的数字引的是第几行」.
         *
         * <p>A supplier rather than a map, and a field rather than a hard call: the default reads the character's own file
         * through {@code TriggerTables}, which is what makes the levels apply on every assembly path (the factory, the
         * replay harness, a test that builds with {@code builder()}). A test can replace it.
         */
        private java.util.function.IntFunction<java.util.Map<SkillType, Integer>> skillLevels =
                TriggerTables::skillLevels;


        private final EnumMap<SkillType, Skill> customSkills = new EnumMap<>(SkillType.class);

        // init default skill level for 1
        {
            Arrays.stream(SkillType.values()).forEach(t -> skillLevel.put(t, 1));
        }

        /**
         * Marks the character as promoted (ascended) at their current level.
         */
        public Builder isPromote() {
            this.isPromote = true;
            return this;
        }

        /**
         * Sets the character ID.
         *
         * @param cid the game character ID
         */
        public Builder cid(int cid) {
            this.cid = cid;
            return this;
        }

        public Builder skillLevel(SkillType skillType) {
            skillLevel.put(skillType, skillLevel.get(skillType) + 1);
            return this;
        }

        /**
         * Sets a slot's BASE level: 「文档的数字引的是第几行」, a fact about the data rather than a battle event.
         *
         * <p>Distinct from {@link #skillLevel(SkillType)}, which raises the current value by one - the spelling 星魂 3/5 use
         * ({@code RAISE_SKILL_LEVEL}).
         *
         * @param skillType the slot
         * @param level     the base level, at least 1
         * @return this builder
         */
        public Builder skillLevel(SkillType skillType, int level) {
            skillLevel.put(skillType, level);
            explicitLevels.add(skillType);
            return this;
        }

        public Builder skill(SkillType skillType, Skill skill) {
            customSkills.put(skillType, skill);
            return this;
        }

        /**
         * Sets extra flat/percentage bonuses (from traces, handguards, etc.).
         */
        public Builder extraValue(ExtraBasicPromote extraBasicPromote) {
            this.extraBasicPromote = extraBasicPromote;
            return this;
        }

        /**
         * Equips a relic suit on this character.
         */
        public Builder relicSuit(RelicSuit relicSuit) {
            this.relicSuit = relicSuit;
            return this;
        }

        /**
         * Equips a weapon on this character.
         */
        public Builder weapon(Weapon weapon) {
            this.weapon = weapon;
            return this;
        }

        /**
         * Sets the character level.
         *
         * @param level character level (1-80)
         */
        public Builder level(int level) {
            this.level = level;
            return this;
        }

        /**
         * Explicitly specify the path (by default it is derived from {@code mt} in the character data;
         * normally there is no need to call this).
         */
        public Builder path(Path path) {
            this.path = path;
            return this;
        }

        /**
         * Sets a custom data provider for character base stats (for testing).
         */
        public Builder characterDataProvider(CharacterDataProvider characterDataProvider) {
            this.characterDataProvider = characterDataProvider;
            return this;
        }

        /**
         * Supplies the trace table used while building the panel.
         *
         * @param skillTraces the trace table; {@code null} = {@link Constant#SKILL_TRACES}
         * @return this builder
         */
        public Builder skillTraces(Map<Integer, List<SkillTraceData>> skillTraces) {
            this.skillTraces = skillTraces;
            return this;
        }

        /**
         * Supplies the skill table used by the skill slots.
         *
         * @param skills the table; {@code null} = {@link Constant#SKILLS}
         * @return this builder
         */
        public Builder skills(Map<Integer, Map<Integer, com.laosun.aluminium.model.Skill>> skills) {
            this.skills = skills;
            return this;
        }

        /**
         * Attaches the character's trigger table.
         *
         * <p>This is the assembly point for character mechanics: whoever builds the character (the
         * factories, or a test) decides which table it gets. The engine never looks a table up by
         * cid -- which is what keeps `Battle` free of character branches.
         *
         * @param triggerTable the table; {@code null} becomes the empty table
         */
        public Builder triggerTable(TriggerTable triggerTable) {
            this.triggerTable = triggerTable == null ? TriggerTable.EMPTY : triggerTable;
            return this;
        }

        /**
         * How many Eidolon ranks are active, {@code 0}-{@code Constant.EIDOLON_MAX_RANK}.
         *
         * <p>Not validated here: {@code CharacterFactory.create} is the assembly point and refuses a rank
         * outside the range, so a hand-built character through this builder is the only way to set a nonsense
         * value - and that is a test's business rather than the engine's.
         */
        public Builder eidolonRank(int rank) {
            this.eidolonRank = rank;
            return this;
        }

        /**
         * Equips or removes the character's 奇缘星魂 for this assembly.
         *
         * @param equipped whether the EX rank is equipped
         * @return this builder
         */
        public Builder exRank(boolean equipped) {
            this.exRank = equipped;
            return this;
        }

        /**
         * Replaces where the base levels come from (tests and unusual assemblies).
         *
         * @param provider cid → slot → level
         * @return this builder
         */
        public Builder skillLevels(java.util.function.IntFunction<java.util.Map<SkillType, Integer>> provider) {
            this.skillLevels = provider;
            return this;
        }

        /**
         * Applies the declared base levels, refusing one the slot's own table cannot express.
         *
         * <p>Runs inside {@code build()} on purpose: the base level is a property of the character, not of the battle, so it
         * must be right the first time a skill row is read - a rule compiling its parameters, a panel passive, a replay's
         * pre-zone base. It used to be a {@code BATTLE_START} rule, which left the base at 1 until the battle started.
         *
         * <p>A level past the last row is refused rather than clamped: the run-time clamp would silently answer a different
         * row than the file quotes - "a wrong number with nothing to report".
         */
        private void applyDeclaredLevels() {
            java.util.Map<SkillType, Integer> declared = cid <= 0 || skillLevels == null
                    ? java.util.Map.of()
                    : skillLevels.apply(cid);
            if (declared == null || declared.isEmpty()) {
                return;
            }
            Map<Integer, com.laosun.aluminium.model.Skill> rows = skills == null ? null : skills.get(cid);
            for (Map.Entry<SkillType, Integer> entry : declared.entrySet()) {
                SkillType slot = entry.getKey();
                if (explicitLevels.contains(slot)) {
                    continue;            // the caller stated this slot; the file only fills the slots nobody named
                }
                int level = entry.getValue() == null ? 0 : entry.getValue();
                if (level < 1) {
                    throw new IllegalStateException(
                            "character " + cid + " declares a skill level of " + level + " for " + slot
                                    + "; a slot level is at least 1");
                }
                Integer slotNumber = Constant.SKILL_SLOT.get(slot);
                com.laosun.aluminium.model.Skill row = rows == null || slotNumber == null
                        ? null
                        : rows.get(slotNumber);
                int rowCount = row == null || row.paramList() == null ? 0 : row.paramList().size();
                if (rowCount > 0 && level > rowCount) {
                    throw new IllegalStateException(
                            "character " + cid + " declares skill_levels." + slot + " = " + level
                                    + ", but that slot's table has only " + rowCount + " rows");
                }
                skillLevel.put(slot, level);
            }
        }


        /**
         * Builds the character with all accumulated configuration.
         *
         * @return the fully computed character
         * @throws CharacterException if the character ID is zero or not found
         */
        public Character build() {
            applyDeclaredLevels();
            CharacterData characterData = validateAndGet(cid);
            double rate = LevelPromotionCalc.calcCharacterRate(level, isPromote);
            AttributeBuilder calcData = new Calculator(characterData, weapon, relicSuit, extraBasicPromote).calculate(rate);
            SkillTrace.appendTo(SkillTrace.init(skillTraces == null ? Constant.SKILL_TRACES : skillTraces, cid),
                    calcData);
            Character character = new Character(characterData.name(), calcData.build());
            character.relicSuit = relicSuit;
            character.weapon = weapon;
            EnumMap<SkillType, Skill> skills = new EnumMap<>(SkillType.class);
            for (Map.Entry<SkillType, Integer> entry : skillLevel.entrySet()) {
                SkillType type = entry.getKey();
                int level = entry.getValue();
                // every slot resolves its own skill_id (previously it was always 1, so all six
                // slots had the basic attack's data).
                // Only equip the "always-on character" slots: the overworld basic attack (6) / technique
                // are overworld skills attached by Battle.startBattle(); the summon slot belongs to memosprites,
                // so neither is equipped here.
                if (!type.isIntrinsic()) {
                    continue;
                }
                Integer slot = Constant.SKILL_SLOT.get(type);
                if (slot == null) {
                    continue;
                }
                skills.put(type, new DefaultSkill(cid, slot, level, this.skills));
            }
            skills.putAll(customSkills);
            character.setSkills(skills);
            character.setSkillLevel(skillLevel);
            character.setLevel(level);
            character.setCid(cid);
            // path and aggro come from the character data (mt = path string, aggro = the game multiplier itself)
            character.setPath(this.path != null ? this.path : Path.fromMt(characterData.mt()));
            character.setAggro(Math.max(characterData.aggro(), 0));
            // the element likewise comes from the character data (attribute is all lowercase; for the
            // parsing convention see DamageElement#fromString)
            character.setElement(DamageElement.fromString(characterData.attribute()));
            // the energy cap follows the data. A null MUST stay 0 (= no energy bar); it must NOT fall
            // back to 100 - 140 Castorice (遐蝶) is the only null in the whole data set, and a fallback would conjure
            // an energy bar for her out of thin air.
            character.setMaxEnergy(characterData.maxEnergy() != null ? characterData.maxEnergy() : 0);
            // the character's mechanics as data. Always non-null -- an unregistered character
            // has the empty table, which is normal (the trigger interpreter treats it as a no-op and
            // Battle never has to null-check).
            character.setTriggerTable(triggerTable);
            validateUltraModes(character);
            character.setEidolonRank(eidolonRank);
            character.setExRank(exRank);
            // 参演编号 comes from the character's own file header, on every assembly path (the factory, the replay
            // harness, a test that builds with builder()) - the same reason the slot levels are read here.
            character.setPerformanceOrder(cid <= 0
                    ? 0
                    : com.laosun.aluminium.data.TriggerTables.performanceOrder(cid));
            return character;
        }

        /**
         * Refuses an {@code ultra_modes} declaration whose rows are not Ultra attacks (or include the primary
         * Ultimate slot): a declaration that names the wrong row would turn the player's mode choice into a
         * silent wrong cast.
         */
        private static void validateUltraModes(Character character) {
            List<Integer> slots = character.getTriggerTable().getUltraModes();
            if (slots.isEmpty()) {
                return;
            }
            Skill base = character.getSkills().get(SkillType.ULTRA);
            if (base == null || base.getData() == null || !base.getData().isLoaded()
                    || isNotUltraAttack(base)) {
                throw new IllegalArgumentException(
                        "ultra_modes is declared but the character has no loaded Ultra row for its primary Ultimate"
                                + " (cid " + character.getCid() + ")");
            }
            for (int slot : slots) {
                if (slot == base.getSkillSlot()) {
                    throw new IllegalArgumentException(
                            "ultra_modes names the primary Ultimate slot " + slot + " (cid " + character.getCid()
                                    + ")");
                }
                Skill mode;
                try {
                    mode = base.atSlot(slot);
                } catch (RuntimeException unsupported) {
                    throw new IllegalArgumentException(
                            "ultra_modes names slot " + slot + ", but the primary Ultimate cannot resolve that row"
                                    + " (cid " + character.getCid() + ")", unsupported);
                }
                if (mode == null || mode.getData() == null || !mode.getData().isLoaded() || isNotUltraAttack(mode)) {
                    throw new IllegalArgumentException(
                            "ultra_modes names slot " + slot + ", which is not a loaded Ultra attack row (cid "
                                    + character.getCid() + ")");
                }
            }
        }

        private static boolean isNotUltraAttack(Skill skill) {
            return skill == null || skill.getData() == null
                    || !"Ultra".equalsIgnoreCase(skill.getData().getSkillType());
        }

        private CharacterData validateAndGet(int cid) {
            if (cid == 0) {
                throw new CharacterException("cid can't be null or 0");
            }
            CharacterData cd = characterDataProvider.get(cid);
            if (cd == null) {
                throw new CharacterException.CharacterNotFoundException(String.format("Character '%s' not found", cid));
            }
            return cd;
        }
    }

    /**
     * Internal calculator that orchestrates the attribute computation pipeline.
     */
    @AllArgsConstructor
    private static class Calculator {
        private CharacterData characterData;
        private Weapon weapon;
        private RelicSuit relicSuit;
        private ExtraBasicPromote extraBasicPromote;

        /**
         * Executes the full calculation pipeline.
         *
         * @param rate the level scaling multiplier
         * @return the populated attribute builder ready for final commit
         */
        private AttributeBuilder calculate(double rate) {
            AttributeBuilder atb = new AttributeBuilder();
            atb.setBase(HEALTH, characterData.health() * rate)
                    .setBase(ATTACK, characterData.attack() * rate)
                    .setBase(DEFENCE, characterData.defence() * rate)
                    .setBase(SPEED, characterData.speed());
            atb.addBase(HEALTH, weapon.getHealth())
                    .addBase(DEFENCE, weapon.getDefence())
                    .addBase(ATTACK, weapon.getAttack());
            relicSuit.appendTo(atb);
            weapon.appendTo(atb);
            extraBasicPromote.appendTo(atb);
            atb.addPercentPoint(CRIT_CHANCE, characterData.critChance(), BASE);
            atb.addPercentPoint(CRIT_ATTACK, characterData.critAttack(), BASE);
            return atb;
        }
    }
}
