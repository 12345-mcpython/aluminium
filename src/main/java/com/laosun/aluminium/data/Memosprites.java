package com.laosun.aluminium.data;

import com.google.gson.Gson;
import com.laosun.aluminium.model.MemospriteSpec;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.SkillEffectType;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Loads memosprite panels from {@code resources/game/memosprites/<ownerCid>.json} (the memosprite half).
 *
 * <p>Same contract as {@link TriggerTables}, and for the same reasons: it is <b>hand-written</b> content
 * rather than generated data (so it does not belong in {@code Constant}), it lives outside the gitignored
 * {@code data/}, it is <b>optional per character</b> - most characters have no memosprite - and therefore a
 * <b>missing file is an ordinary state</b> while a file that exists and is wrong throws.
 *
 * <p><b>Keyed by the owner, not by the memosprite.</b> The file is named after the character who summons it
 * ({@code 1402.json} = Aglaea (阿格莱雅)'s Garmentmaker (衣匠)) because the panel is <em>stated against that character</em>: the
 * percentages mean "of the summoner's sheet". A file named after the memosprite would have to repeat the
 * owner inside it, and the two could then disagree.
 */
public final class Memosprites {

    /**
     * Directory holding the per-owner files, relative to the classpath.
     */
    public static final String DIR = "game/memosprites";

    /**
     * Where a general SERVANT's panel would live: the same panel vocabulary -- shares and flats of the OWNER's sheet --
     * as a different category, and a different damage type. The directory has never been created, so nothing reads it
     * today and the servant path answers from {@link #DIR} instead.
     */
    public static final String SERVANT_DIR = "game/servants";

    /**
     * Cached because an owner asked for twice must not hit the classpath twice. The key is the directory and
     * the owner together: the memosprite directory and the servant directory are two different questions.
     */
    private static final Map<String, MemospriteSpec> CACHE = new HashMap<>();

    private static final Gson GSON = new Gson();

    /**
     * How many times a file has actually been read (not merely asked for) - so a test can assert the lazy
     * and cached properties without reflection, the same way {@code TriggerTables.loadCount} does.
     */
    private static int loadCount;

    private Memosprites() {
    }

    /**
     * The memosprite of the given character, or {@code null} when this character has none.
     *
     * <p>{@code null} is the honest answer to "does this character summon a memosprite", and it is the same
     * shape {@code Constant.MONSTER_CONFIGS.get(...)} uses for "no such monster": the lookup answers
     * absence, and the <b>caller</b> decides whether absence is acceptable. Here it is not - a rule or a
     * call that expects a memosprite is wrong if there is none - so
     * {@code SummonFactory.memosprite} turns it into a loud failure that names the file to write.
     *
     * @param ownerCid the summoning character's id
     * @return the validated spec, or {@code null} when there is no file for this character
     * @throws IllegalStateException when a file exists but cannot be parsed into a valid spec
     */
    public static MemospriteSpec of(int ownerCid) {
        String key = cacheKey(DIR, ownerCid);
        synchronized (CACHE) {
            if (CACHE.containsKey(key)) {
                return CACHE.get(key);
            }
            MemospriteSpec loaded = load(ownerCid);
            CACHE.put(key, loaded);
            return loaded;
        }
    }

    /**
     * The same lookup against a named directory (the servant directory vs the memosprite one).
     */
    public static MemospriteSpec of(int ownerCid, String dir) {
        String key = cacheKey(dir, ownerCid);
        synchronized (CACHE) {
            if (CACHE.containsKey(key)) {
                return CACHE.get(key);
            }
            MemospriteSpec loaded = load(ownerCid, dir);
            CACHE.put(key, loaded);
            return loaded;
        }
    }

    /**
     * <b>Every</b> memosprite this character can summon, in file order.
     *
     * <p><b>Why a list.</b> 1512 知更鸟•晴歌 summons three (贝茜 / 啾米 / 派丁), each with its own panel and skills, and
     * the older one-spec-per-file shape could only ever describe the first. A file may therefore hold a single object
     * (every other character) or an <b>array</b> of objects; {@link #of(int)} keeps answering the first, so the callers
     * that never needed more are untouched.
     *
     * @param ownerCid the summoning character's id
     * @return the specs (empty when this character has no memosprite file)
     * @throws IllegalStateException when a file exists but cannot be parsed
     */
    public static java.util.List<MemospriteSpec> allOf(int ownerCid) {
        String path = resourceFor(ownerCid);
        if (path == null) {
            return java.util.List.of();
        }
        try (InputStream stream = Memosprites.class.getResourceAsStream(path)) {
            if (stream == null) {
                return java.util.List.of();
            }
            synchronized (CACHE) {
                loadCount++;
            }
            com.google.gson.JsonElement root;
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                root = com.google.gson.JsonParser.parseReader(reader);
            }
            if (root == null || root.isJsonNull()) {
                throw new IllegalStateException(
                        "Memosprite file " + path + " parsed to null (an empty file?): a file that exists "
                                + "must describe a memosprite");
            }
            java.util.List<MemospriteSpec> specs = new java.util.ArrayList<>();
            if (root.isJsonArray()) {
                for (com.google.gson.JsonElement each : root.getAsJsonArray()) {
                    specs.add(validate(GSON.fromJson(each, MemospriteSpec.class), path));
                }
            } else {
                specs.add(validate(GSON.fromJson(root, MemospriteSpec.class), path));
            }
            return java.util.List.copyOf(specs);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to read memosprite spec for cid " + ownerCid, e);
        } catch (RuntimeException e) {
            throw new IllegalStateException(
                    "Invalid memosprite spec for cid " + ownerCid + " (" + path + "): " + e.getMessage(), e);
        }
    }

    /**
     * Whether this character has a memosprite file at all (one classpath lookup, then cached via {@link #of}).
     */
    public static boolean exists(int ownerCid) {
        return of(ownerCid) != null;
    }

    /**
     * How many memosprite files have been read from the classpath. See {@link #loadCount}.
     */
    public static int loadCount() {
        synchronized (CACHE) {
            return loadCount;
        }
    }

    /**
     * Drops the cache, for tests that need to re-read a file. Not used by the engine.
     */
    public static void clearCache() {
        synchronized (CACHE) {
            CACHE.clear();
            loadCount = 0;
        }
    }

    /**
     * Validates a spec <b>at load time</b>.
     *
     * <p>Every rejection here is a wrong panel that would otherwise be discovered by playing: a memosprite
     * with no name is unnamed in every log; a panel that states neither a share nor a flat value describes
     * nothing; a typo in an attribute name silently produces a 0; a duplicate attribute makes "which wins"
     * an accident of iteration order; and a missing {@code HEALTH} or {@code SPEED} produces a unit that
     * dies to a tick or that the action bar refuses to schedule. The optional {@code attack} block is
     * checked separately by {@link #validateAttack}, which is where the "invisible zero" lives.
     *
     * @param spec   the parsed spec (may be {@code null}, which is not an error - it means "no file")
     * @param source a label for error messages (normally the resource path)
     * @return the same spec, for chaining
     * @throws IllegalArgumentException when the spec cannot describe a real unit
     */
    public static MemospriteSpec validate(MemospriteSpec spec, String source) {
        if (spec == null) {
            return null;
        }
        if (spec.name() == null || spec.name().isBlank()) {
            throw new IllegalArgumentException("Memosprite spec has no \"name\" (" + source + ")");
        }
        if (spec.panel() == null || spec.panel().isEmpty()) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' has an empty \"panel\": there is nothing to derive "
                            + "from the summoner (" + source + ")");
        }
        Set<AttributeType> seen = new HashSet<>();
        for (MemospriteSpec.Panel entry : spec.panel()) {
            AttributeType attribute = requireAttribute(entry, spec, source);
            if (!seen.add(attribute)) {
                throw new IllegalArgumentException(
                        "Memosprite '" + spec.name() + "' states \"" + entry.attribute() + "\" twice; which "
                                + "entry wins would be an accident of order (" + source + ")");
            }
            requireUsableValue(entry, attribute, spec, source);
            requireParamRef(entry.percentFrom(), "percent_from", spec, source);
            requireParamRef(entry.flatFrom(), "flat_from", spec, source);
        }
        validateTargetPreference(spec, source);
        requirePresent(seen, AttributeType.HEALTH, spec, source);
        requirePresent(seen, AttributeType.SPEED, spec, source);
        validateAttack(spec, seen, source);
        validateAggro(spec, source);
        return spec;
    }

    /*
     * Checks the optional {@code attack} block (the memosprite half). Every rejection is a wrong attack that would
     * otherwise only show up as a number in a battle log:
     *
     * <ul>
     *   <li>an unknown element - a typo would silently fall back to physical damage;</li>
     *   <li>a {@code base} the panel does not state - the value is 0 (a panel entry <b>replaces</b> the
     *       attribute, nothing is inherited), so the memosprite would hit for exactly 0. This is the one
     *       that is invisible: the attack fires, the log line prints, and the number is zero;</li>
     *   <li>a {@code base} that is a builder-only {@code *_PERCENT} key - the runtime slot is null;</li>
     *   <li>a {@code shape} that does not deal damage - "an attack that heals" is a different feature, and
     *       {@code EnemySkill} would happily run it as a single-target hit.</li>
     * </ul>
     */
    /**
     * Checks the optional {@code aggro}. Only one rejection, but it is the one that would be
     * invisible: a weight of zero or less would give the memosprite a zero share of the aggro table, i.e. the
     * enemy would simply never pick it -- which looks like "the enemy prefers other targets" rather than like a
     * data error. (Leaving the field out is the honest way to say "no document states one"; the engine then
     * answers its regular tier, 100.)
     */
    private static void validateAggro(MemospriteSpec spec, String source) {
        if (spec.aggro() != null && (!isFinite(spec.aggro()) || spec.aggro() <= 0)) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' gives \"aggro\": " + spec.aggro()
                            + ", but an aggro weight must be positive -- 0 or less takes it out of the aggro table "
                            + "entirely, so an enemy would never target it (leave the field out to mean the "
                            + "engine's regular tier) (" + source + ")");
        }
    }

    /**
     * Checks the optional automatic-target preference (1402's 「优先攻击处于【间隙织线】状态的敌人」). A blank
     * state name could never match anything and would turn a priority into a silent no-op.
     */
    private static void validateTargetPreference(MemospriteSpec spec, String source) {
        if (spec.targetPreference() == null) {
            return;
        }
        Set<String> seen = new HashSet<>();
        for (String state : spec.targetPreference()) {
            if (state == null || state.isBlank()) {
                throw new IllegalArgumentException(
                        "Memosprite '" + spec.name() + "' has a blank \"target_preference\" state name (" + source + ")");
            }
            if (!seen.add(state.trim())) {
                throw new IllegalArgumentException(
                        "Memosprite '" + spec.name() + "' repeats \"" + state + "\" in \"target_preference\" ("
                                + source + ")");
            }
        }
    }

    /**
     * A panel entry's optional reference to a summoner skill cell. Only the syntax is checked here; the summoner's
     * actual level is read when the memosprite is built (SummonFactory.panelOf).
     */
    private static void requireParamRef(MemospriteSpec.ParamRef ref, String field, MemospriteSpec spec, String source) {
        if (ref == null) {
            return;
        }
        if (ref.skill() == null || ref.skill().isBlank()) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' has \"" + field + "\" with no \"skill\" (" + source + ")");
        }
        try {
            com.laosun.aluminium.enums.SkillType.valueOf(ref.skill().trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' has \"" + field + "\" naming skill \"" + ref.skill()
                            + "\"; use a character slot such as TALENT / SKILL / COMMON (" + source + ")");
        }
        if (ref.index() == null || ref.index() < 0) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' has \"" + field + "\" with no non-negative \"index\" ("
                            + source + ")");
        }
    }

    private static void validateAttack(MemospriteSpec spec, Set<AttributeType> panel, String source) {
        MemospriteSpec.Attack attack = spec.attack();
        if (attack == null) {
            return;                                  // no attack stated: an ordinary state (see the record)
        }
        if (DamageElement.fromString(attack.element()) == null) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' attack names element '" + attack.element()
                            + "'; use a DamageElement spelling, e.g. Ice / Fire / Quantum (" + source + ")");
        }
        if (attack.base() == null || attack.base().isBlank()) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' attack has no \"base\": there is no attribute to scale "
                            + "off, so the hit would deal 0 (" + source + ")");
        }
        AttributeType base;
        try {
            base = AttributeType.fromString(attack.base());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' attack scales off unknown attribute '" + attack.base()
                            + "'; use a name from AttributeType, e.g. HEALTH / ATTACK (" + source + ")");
        }
        if (base.isPercentVariant()) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' attack scales off '" + attack.base() + "', which is a "
                            + "builder-only input key: the runtime slot is null, so the hit would fail or "
                            + "deal 0. Name the base attribute instead (" + source + ")");
        }
        if (!panel.contains(base)) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' attack scales off " + base.name() + ", but its panel "
                            + "never states " + base.name() + " — a panel entry replaces the attribute, so "
                            + "this memosprite's " + base.name() + " is 0 and every hit would deal 0. State "
                            + base.name() + " in the panel, or scale off one it does state (" + source + ")");
        }
        if (!positive(attack.percent())) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' attack gives \"percent\": " + attack.percent()
                            + ", but a share of its own " + base.name() + " must be a positive number "
                            + "(2.0 = 200%) (" + source + ")");
        }
        if (attack.skillSlot() != null) {
            if (attack.skillSlot() <= 0) {
                throw new IllegalArgumentException(
                        "Memosprite '" + spec.name() + "' attack has skill_slot " + attack.skillSlot()
                                + "; data slots are positive numbers (" + source + ")");
            }
            boolean stated = spec.skills() != null
                    && spec.skills().stream().anyMatch(row -> row != null && attack.skillSlot().equals(row.slot()));
            if (!stated) {
                throw new IllegalArgumentException(
                        "Memosprite '" + spec.name() + "' attack reads skill_slot " + attack.skillSlot()
                                + ", but its \"skills\" list never states that slot (" + source + ")");
            }
        }
        if (attack.hits() != null && attack.hits() < 1) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' attack has \"hits\": " + attack.hits()
                            + ", but a hit count below 1 means the attack never lands (" + source + ")");
        }
        if (attack.shape() != null) {
            SkillEffectType shape = SkillEffectType.fromString(attack.shape());
            if (shape == null || !shape.isDamaging()) {
                throw new IllegalArgumentException(
                        "Memosprite '" + spec.name() + "' attack has shape '" + attack.shape()
                                + "', which does not deal damage; use a damaging SkillEffectType, e.g. "
                                + "SingleAttack / AoEAttack / Blast (" + source + ")");
            }
        }
    }

    private static AttributeType requireAttribute(MemospriteSpec.Panel entry, MemospriteSpec spec,
                                                  String source) {
        if (entry == null || entry.attribute() == null || entry.attribute().isBlank()) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' has a panel entry with no \"attribute\" (" + source + ")");
        }
        AttributeType attribute;
        try {
            attribute = AttributeType.fromString(entry.attribute());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' names unknown attribute '" + entry.attribute()
                            + "'; use a name from AttributeType, e.g. HEALTH / SPEED (" + source + ")");
        }
        if (attribute.isPercentVariant()) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' names '" + entry.attribute() + "', which is a "
                            + "builder-only input key: the runtime slot is null, so deriving it would fail "
                            + "the moment the unit is built. Name the base attribute instead (" + source + ")");
        }
        return attribute;
    }

    private static void requireUsableValue(MemospriteSpec.Panel entry, AttributeType attribute,
                                           MemospriteSpec spec, String source) {
        boolean hasPercent = entry.percent() != null || entry.percentFrom() != null;
        boolean hasFlat = entry.flat() != null || entry.flatFrom() != null;
        if (!hasPercent && !hasFlat) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' entry for " + attribute.name() + " states neither "
                            + "\"percent\" (a share of the summoner) nor \"flat\": there is no value to "
                            + "derive (" + source + ")");
        }
        if (entry.percent() != null && (!isFinite(entry.percent()) || entry.percent() <= 0)) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' gives " + attribute.name() + " \"percent\": "
                            + entry.percent() + ", but a share of the summoner must be a positive number "
                            + "(0.35 = 35%) (" + source + ")");
        }
        if (entry.flat() != null && (!isFinite(entry.flat()) || entry.flat() < 0)) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' gives " + attribute.name() + " \"flat\": "
                            + entry.flat() + ", but a flat addition must be finite and not negative "
                            + "(" + source + ")");
        }
        // Note: A zero the DATA states is not the same as a value nobody stated. Measured: the game's own
        // `AvatarServantConfig.json` gives Little Ica (小伊卡) and Demiurge (德谬歌) `SpeedBase "0"` and `SpeedInherit "0"`, and their servant configs
        // keep Speed OUT of the summoner sync -- an ability moves it. `by_ability` is how a file says that, so a zero can be
        // written down instead of being silently accepted (`positive` alone would hide it).
        if ((attribute == AttributeType.HEALTH || attribute == AttributeType.SPEED)
                && !(positive(entry.percent()) || positive(entry.flat())
                        || entry.percentFrom() != null || entry.flatFrom() != null)
                && !Boolean.TRUE.equals(entry.byAbility())) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' would give " + attribute.name() + " a value of zero "
                            + "(a zero share and no flat addition): " + zeroConsequence(attribute)
                            + " (" + source + ")");
        }
    }

    private static String zeroConsequence(AttributeType attribute) {
        return attribute == AttributeType.HEALTH
                ? "a unit with 0 Max HP dies the moment anything touches it"
                : "the action bar cannot schedule a unit with 0 speed";
    }

    private static void requirePresent(Set<AttributeType> seen, AttributeType required, MemospriteSpec spec,
                                       String source) {
        if (!seen.contains(required)) {
            throw new IllegalArgumentException(
                    "Memosprite '" + spec.name() + "' does not state " + required.name()
                            + ": a panel entry replaces the attribute, so leaving it out would give the "
                            + "unit 0 — " + zeroConsequence(required) + " (" + source + ")");
        }
    }

    private static boolean positive(Double value) {
        return value != null && isFinite(value) && value > 0;
    }

    private static boolean isFinite(Double value) {
        return value != null && !value.isNaN() && !value.isInfinite();
    }

    /**
     * The cache key: the directory and the owner together, because two directories are two questions.
     *
     * @param dir      the directory the lookup reads
     * @param ownerCid the summoning character id
     * @return the key
     */
    private static String cacheKey(String dir, int ownerCid) {
        return dir + "/" + ownerCid;
    }

    private static MemospriteSpec load(int ownerCid) {
        String path = resourceFor(ownerCid);
        if (path == null) {
            return null;                        // no memosprite: an ordinary state
        }
        try (InputStream stream = Memosprites.class.getResourceAsStream(path)) {
            if (stream == null) {
                return null;
            }
            synchronized (CACHE) {
                loadCount++;
            }
            MemospriteSpec spec;
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                // A file may state ONE memosprite (every other character) or an ARRAY (1512's three). `of` is the
                // "the one" reader, so it answers the first element of an array - see `allOf` for the whole list.
                com.google.gson.JsonElement root = com.google.gson.JsonParser.parseReader(reader);
                if (root != null && root.isJsonArray() && !root.getAsJsonArray().isEmpty()) {
                    spec = GSON.fromJson(root.getAsJsonArray().get(0), MemospriteSpec.class);
                } else {
                    spec = GSON.fromJson(root, MemospriteSpec.class);
                }
            }
            if (spec == null) {
                throw new IllegalStateException(
                        "Memosprite file " + path + " parsed to null (an empty file?): a file that exists "
                                + "must describe a memosprite");
            }
            return validate(spec, path);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to read memosprite spec for cid " + ownerCid, e);
        } catch (RuntimeException e) {
            throw new IllegalStateException(
                    "Invalid memosprite spec for cid " + ownerCid + " (" + path + "): " + e.getMessage(), e);
        }
    }

    /**
     * The same load against a named directory (the servant directory vs the memosprite one).
     */
    private static MemospriteSpec load(int ownerCid, String dir) {
        String path = resourceFor(ownerCid, dir);
        if (path == null) {
            return null;                        // no memosprite: an ordinary state
        }
        try (InputStream stream = Memosprites.class.getResourceAsStream(path)) {
            if (stream == null) {
                return null;
            }
            synchronized (CACHE) {
                loadCount++;
            }
            MemospriteSpec spec;
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                // A file may state ONE memosprite (every other character) or an ARRAY (1512's three). `of` is the
                // "the one" reader, so it answers the first element of an array - see `allOf` for the whole list.
                com.google.gson.JsonElement root = com.google.gson.JsonParser.parseReader(reader);
                if (root != null && root.isJsonArray() && !root.getAsJsonArray().isEmpty()) {
                    spec = GSON.fromJson(root.getAsJsonArray().get(0), MemospriteSpec.class);
                } else {
                    spec = GSON.fromJson(root, MemospriteSpec.class);
                }
            }
            if (spec == null) {
                throw new IllegalStateException(
                        "Memosprite file " + path + " parsed to null (an empty file?): a file that exists "
                                + "must describe a memosprite");
            }
            return validate(spec, path);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to read memosprite spec for cid " + ownerCid, e);
        } catch (RuntimeException e) {
            throw new IllegalStateException(
                    "Invalid memosprite spec for cid " + ownerCid + " (" + path + "): " + e.getMessage(), e);
        }
    }

    private static String resourceFor(int ownerCid) {
        String path = "/" + DIR + "/" + ownerCid + ".json";
        return Memosprites.class.getResource(path) == null ? null : path;
    }

    /**
     * The same path rule for a named directory.
     */
    private static String resourceFor(int ownerCid, String dir) {
        String path = "/" + dir + "/" + ownerCid + ".json";
        return Memosprites.class.getResource(path) == null ? null : path;
    }

    /**
     * The attributes a panel may mention, for error messages and tests.
     */
    public static List<AttributeType> mentionedBy(MemospriteSpec spec) {
        return spec.panel().stream().map(entry -> AttributeType.fromString(entry.attribute())).toList();
    }
}
