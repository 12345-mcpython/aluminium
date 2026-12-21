package com.laosun.compare;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.model.Skill;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

/**
 * Derives a {@code DamageScenario} from one recorded battle ({@code veritas} capture), so the comparison against the
 * original game can be regenerated instead of hand-written.
 *
 * <p><b>Why this exists.</b> The five scenarios under {@code scenarios/} used to be typed by hand out of a capture and a
 * document. That is how they were lost with the capture set: a hand-written file cannot be rebuilt, and re-typing it is
 * exactly the "a wrong number with nothing to report" the project refuses. The recording carries everything the scenario
 * needs - the panel of the caster at the instant of the hit ({@code zones.attacker_*}), the target's
 * ({@code OnInitializeEnemy} + {@code zones.target_*}), which slot was cast ({@code skill_id}, resolved against
 * {@link Constant#SKILLS}) and the settled number ({@code damage}) - so the file can be produced rather than recalled.
 *
 * <h2>What it states, and what it deliberately does not</h2>
 * The derived {@code expect} carries <b>one</b> row, {@code final} - the number the game settled. The capture states
 * every zone of its own formula ({@code zones.damage_percentage}, {@code all_damage_reduce},
 * {@code target_defence_effective}…), but their names are the game's and their meaning is not one-to-one with this
 * engine's {@code Damage.breakdown()}: mapping them by "whichever spelling makes the row agree" would turn the judge into
 * a mirror of the thing it judges. So the rest is left out, the comparator prints it as <b>not compared</b>, and a
 * divergent zone shows up in the table for a reader rather than being silently claimed as checked.
 *
 * <p>The caster's own kit is <b>suppressed</b> ({@code suppressContent}): a capture's number already contains every
 * modifier the fight had, and a stand-in character's traces would add boosts the capture does not have. The panel is
 * stated outright instead, taken from the hit itself.
 *
 * <h2>Which captures it refuses</h2>
 * A battle that was stopped, dropped packets or ended before {@code OnBattleEnd} cannot be evidence: the manifest says so
 * ({@code complete} / {@code stopped_by_user} / {@code interrupted} / {@code dropped}) and the run is refused with the
 * reason. {@code interrupted} means the player left before the last wave - the recording is complete, but the fight is a
 * window of one, which is what the old replay plan had to declare as unreproducible.
 *
 * <h2>Usage</h2>
 * <pre>
 *   gradlew run --args="derive C:/Users/me/AppData/Local/veritas/captures/20261112_162249_288"
 *   gradlew run --args="derive &lt;capture&gt; --out scenarios --max 4 --types Basic,Skill,Ultimate"
 * </pre>
 */
public final class CaptureDerive {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Damage kinds whose settlement this engine models as an ordinary skill hit; {@code Servant}/{@code Additional}. */
    private static final List<String> DEFAULT_TYPES = List.of("Basic", "Skill", "Ultimate");

    private CaptureDerive() {
    }

    /**
     * Entry point for {@code Main}.
     *
     * @param args the command line, {@code args[0] == "derive"}, {@code args[1]} a capture directory
     * @return 0 when at least one scenario was written, 2 when the arguments or the capture are unusable
     */
    public static int run(String... args) {
        if (args.length < 2) {
            System.out.println("derive: needs a capture directory, for example");
            System.out.println("  gradlew run --args=\"derive <capture-dir> [--out scenarios] [--max 4] [--types Basic,Skill]\"");
            return 2;
        }
        Path capture = Path.of(args[1]);
        Path out = Path.of("scenarios");
        Path captureJson = null;
        Path replayArchive = null;
        int max = 4;
        List<String> types = DEFAULT_TYPES;
        for (int i = 2; i < args.length; i++) {
            switch (args[i]) {
                case "--out" -> out = Path.of(args[++i]);
                case "--max" -> max = Integer.parseInt(args[++i]);
                case "--types" -> types = List.of(args[++i].split(","));
                case "--capture-json" -> captureJson = Path.of(args[++i]);
                case "--replay-plan" -> replayArchive = Path.of(args[++i]);
                default -> {
                    System.out.println("derive: unknown option " + args[i]);
                    return 2;
                }
            }
        }
        if (captureJson != null) {
            return toCaptureJson(capture, captureJson);
        }
        if (replayArchive != null) {
            return toReplayPlan(capture, replayArchive, out);
        }
        return derive(capture, out, max, types);
    }

    /**
     * Reads one capture and writes its scenarios.
     *
     * @param capture the capture directory (or its {@code events.jsonl.gz})
     * @param out     where the scenario files are written
     * @param max     how many scenarios to write at most
     * @param types   which damage kinds to accept
     * @return 0 when at least one scenario was written, 2 otherwise
     */
    public static int derive(Path capture, Path out, int max, List<String> types) {
        Path events = capture.resolve("events.jsonl.gz");
        if (Files.isDirectory(capture)) {
            Path manifest = capture.resolve("manifest.json");
            String refusal = refusalOf(manifest);
            if (refusal != null) {
                System.out.println("derive: refusing " + capture.getFileName() + ": " + refusal);
                return 2;
            }
        } else {
            events = capture;
        }
        if (!Files.isRegularFile(events)) {
            System.out.println("derive: " + capture + " has no events.jsonl.gz");
            return 2;
        }

        Recording recording;
        try {
            recording = Recording.read(events);
        } catch (IOException e) {
            System.out.println("derive: cannot read " + events.toAbsolutePath() + " (" + e.getMessage() + ")");
            return 2;
        }
        if (!recording.sawBegin || !recording.sawEnd) {
            System.out.println("derive: refusing " + events.getFileName() + ": the stream has no "
                    + (recording.sawBegin ? "OnBattleEnd" : "OnBattleBegin")
                    + " (a battle nobody recorded the start/end of is a window, not a fight)");
            return 2;
        }

        String captureId = capture.getFileName().toString().replace(".jsonl.gz", "");
        Map<Integer, Integer> castOrdinals = new LinkedHashMap<>();
        List<String> written = new ArrayList<>();
        try {
            Files.createDirectories(out);
        } catch (IOException e) {
            System.out.println("derive: cannot create " + out.toAbsolutePath() + " (" + e.getMessage() + ")");
            return 2;
        }
        for (JsonObject hit : recording.damages) {
            if (written.size() >= max) {
                break;
            }
            String type = text(hit, "type");
            if (type == null || !types.contains(type)) {
                continue;
            }
            if (number(hit, "shield_absorbed") > 0 || number(hit, "overkill_damage") > 0) {
                continue;                 // the dealt number is clipped: it is not the settled number
            }
            if (!"Avatar".equals(text(hit, "attacker_kind"))) {
                continue;
            }
            JsonObject zones = hit.getAsJsonObject("zones");
            if (zones == null) {
                continue;
            }
            String slot = slotNameOf(number(hit, "skill_id"), number(hit, "attacker.uid"));
            if (slot == null) {
                continue;
            }
            int castIndex = (int) number(hit, "cast_index");
            int ordinal = castOrdinals.merge(castIndex, 1, Integer::sum) - 1;

            DamageScenario scenario = scenario(recording, hit, zones, captureId, slot, ordinal, type);
            Path file = out.resolve(fileName(captureId, hit, slot));
            try {
                Files.writeString(file, GSON.toJson(scenario) + System.lineSeparator(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                System.out.println("derive: cannot write " + file.toAbsolutePath() + " (" + e.getMessage() + ")");
                return 2;
            }
            written.add(file.getFileName() + "  final=" + number(hit, "damage"));
        }
        if (written.isEmpty()) {
            System.out.println("derive: no " + types + " hit in " + captureId + " qualifies");
            return 2;
        }
        System.out.println("derive: wrote " + written.size() + " scenario(s) under " + out.toAbsolutePath());
        written.forEach(line -> System.out.println("  " + line));
        System.out.println("Run `gradlew run --args=\"compare scenarios/<file>\"` for the zone-by-zone table.");
        return 0;
    }


    /**
     * Writes the flat capture form {@code compare-capture} reads: {@code {"damage_events": [<every OnDamage payload>]}}.
     *
     * <p>This is the input {@link CaptureComparator} was built for - it recomputes each hit through the engine from the
     * payload's own numbers, so the recording needs no interpretation here, only extraction. {@link #derive} is the other
     * output shape: one {@code DamageScenario} per hit, for the single-scenario comparator.
     *
     * @param capture the capture directory (or its {@code events.jsonl.gz})
     * @param out     the file to write
     * @return 0 when the file was written, 2 otherwise
     */
    public static int toCaptureJson(Path capture, Path out) {
        Path events = Files.isDirectory(capture) ? capture.resolve("events.jsonl.gz") : capture;
        if (Files.isDirectory(capture)) {
            String refusal = refusalOf(capture.resolve("manifest.json"));
            if (refusal != null) {
                System.out.println("derive: refusing " + capture.getFileName() + ": " + refusal);
                return 2;
            }
        }
        if (!Files.isRegularFile(events)) {
            System.out.println("derive: " + capture + " has no events.jsonl.gz");
            return 2;
        }
        Recording recording;
        try {
            recording = Recording.read(events);
        } catch (IOException e) {
            System.out.println("derive: cannot read " + events.toAbsolutePath() + " (" + e.getMessage() + ")");
            return 2;
        }
        if (!recording.sawBegin || !recording.sawEnd) {
            System.out.println("derive: refusing " + events.getFileName()
                    + ": the stream has no " + (recording.sawBegin ? "OnBattleEnd" : "OnBattleBegin"));
            return 2;
        }
        JsonObject root = new JsonObject();
        JsonArray list = new JsonArray();
        recording.damages.forEach(list::add);
        root.add("damage_events", list);
        // The replay derives each enemy's panel from this map (BattleReplay#deriveEnemies). `properties` is the payload's
        // own `base_stats.properties` unchanged: MaxHP / Defence / Speed / Level / MaxStance and the resistances it states.
        JsonObject enemies = new JsonObject();
        recording.enemyPayloads.forEach((uid, payload) -> {
            // `BattleReplay#deriveEnemies` reads `properties` at the unit's top level, while the packet nests it under
            // `base_stats` - so the unit is re-shaped here rather than renamed at the reader.
            JsonObject unit = new JsonObject();
            unit.addProperty("name", text(payload, "name"));
            JsonElement stats = payload.get("base_stats");
            JsonElement properties = stats == null || !stats.isJsonObject()
                    ? null
                    : stats.getAsJsonObject().get("properties");
            unit.add("properties", properties == null ? new JsonObject() : properties);
            enemies.add(String.valueOf(uid), unit);
        });
        // An enemy that appears in the damage stream but never in `OnInitializeEnemy` (a summon, or a unit that was
        // already on the field when the recording started) still has its panel stated - in each hit's zones. Synthesising it
        // from those numbers is what makes the replay drivable; inventing a panel would not be.
        for (JsonElement damageEvent : recording.damages) {
            JsonObject hit = damageEvent.getAsJsonObject();
            int uid = (int) number(hit, "target.uid");
            String key = String.valueOf(uid);
            if (enemies.has(key)) {
                continue;
            }
            JsonObject zones = hit.getAsJsonObject("zones");
            if (zones == null) {
                continue;
            }
            JsonObject properties = new JsonObject();
            properties.addProperty("MaxHP", number(zones, "target_max_hp"));
            properties.addProperty("Defence", number(zones, "target_defence"));
            properties.addProperty("Level", number(zones, "target_level"));
            JsonElement toughness = hit.get("target_toughness_max");
            properties.addProperty("MaxStance", toughness == null ? 0 : number(hit, "target_toughness_max"));
            JsonElement resistances = zones.get("resistance");
            if (resistances != null && resistances.isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : resistances.getAsJsonObject().entrySet()) {
                    String name = entry.getKey();
                    properties.addProperty(java.lang.Character.toUpperCase(name.charAt(0)) + name.substring(1) + "Resistance",
                            entry.getValue().getAsDouble());
                }
            }
            JsonObject unit = new JsonObject();
            unit.addProperty("name", "enemy " + uid + " (never initialized in this recording)");
            unit.add("properties", properties);
            enemies.add(key, unit);
        }
        root.add("enemies", enemies);
        // The old export kept only what the damage comparator needed. That made a real recording look as if it had
        // no turns, no non-damaging casts, no enemy setup and no RNG stream. Preserve every non-stat event in its
        // original order, plus the source summary, so replay/validation tools read the recording instead of a
        // damage-only projection. `OnStatChange` remains in the raw archive: it is by far the largest stream and the
        // replay must not turn it into a state dump it feeds back to the engine.
        JsonObject source = new JsonObject();
        if (Files.isDirectory(capture) && Files.isRegularFile(capture.resolve("manifest.json"))) {
            try (Reader reader = Files.newBufferedReader(capture.resolve("manifest.json"), StandardCharsets.UTF_8)) {
                source.add("manifest", JsonParser.parseReader(reader));
            } catch (IOException | RuntimeException e) {
                System.out.println("derive: cannot read the capture manifest (" + e.getMessage() + ")");
                return 2;
            }
        }
        source.addProperty("event_count", recording.eventCount);
        source.addProperty("first_seq", recording.firstSeq);
        source.addProperty("last_seq", recording.lastSeq);
        source.add("event_counts", recording.eventCounts);
        root.add("source", source);
        root.add("flow_events", recording.flowEvents);
        try {
            Path parent = out.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(out, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.out.println("derive: cannot write " + out.toAbsolutePath() + " (" + e.getMessage() + ")");
            return 2;
        }
        System.out.println("derive: wrote " + recording.damages.size() + " damage events and "
                + recording.flowEvents.size() + " flow events to " + out);
        System.out.println("Now run: gradlew run --args=\"compare-capture " + out + "\"");
        return 0;
    }


    /**
     * Writes a replay plan: {@code {name, capture, note, party}} - and nothing else, because {@code replay --derive} reads the
     * cast table and the enemy panels off the payload itself.
     *
     * <p><b>The party is the one part the payload cannot supply.</b> A recording says which characters were on the field
     * ({@code OnSetBattleLineup}) and what their panel was, but not their 星魂 rank, their light cone, or their relics - those
     * are the account's, and the replay derives the panel from them precisely so the derivation itself is judged. They come
     * from a {@code reliquary_archiver} export ({@code archive_output-*.json}): level and eidolon from {@code characters},
     * the worn cone from {@code light_cones} by {@code location}.
     *
     * @param capture the capture directory (or its {@code events.jsonl.gz})
     * @param archive the account export
     * @param out     the plan file to write
     * @return 0 when the file was written, 2 otherwise
     */
    public static int toReplayPlan(Path capture, Path archive, Path out) {
        Path events = Files.isDirectory(capture) ? capture.resolve("events.jsonl.gz") : capture;
        if (Files.isDirectory(capture)) {
            String refusal = refusalOf(capture.resolve("manifest.json"));
            if (refusal != null) {
                System.out.println("derive: refusing " + capture.getFileName() + ": " + refusal);
                return 2;
            }
        }
        Recording recording;
        JsonObject dump;
        try {
            recording = Recording.read(events);
            dump = JsonParser.parseString(Files.readString(archive, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            System.out.println("derive: cannot read the inputs: " + e.getMessage());
            return 2;
        }
        if (recording.lineup.isEmpty()) {
            System.out.println("derive: " + events.getFileName() + " never states OnSetBattleLineup, so the party is unknown");
            return 2;
        }
        Map<Integer, JsonObject> characters = byId(dump.getAsJsonArray("characters"));
        Map<Integer, JsonObject> cones = new LinkedHashMap<>();
        JsonArray lightCones = dump.getAsJsonArray("light_cones");
        if (lightCones != null) {
            for (JsonElement element : lightCones) {
                JsonObject cone = element.getAsJsonObject();
                String location = text(cone, "location");
                if (location != null && !location.isBlank()) {
                    cones.put(Integer.parseInt(location), cone);
                }
            }
        }
        List<String> notes = new ArrayList<>();
        JsonArray party = new JsonArray();
        for (int cid : recording.lineup) {
            JsonObject character = characters.get(cid);
            if (character == null) {
                notes.add("cid " + cid + " is not in the archive (no level/eidolon/cone to state)");
                continue;
            }
            JsonObject member = new JsonObject();
            member.addProperty("owner", cid);
            member.addProperty("cid", cid);
            member.addProperty("level", (int) number(character, "level"));
            member.addProperty("eidolon", (int) number(character, "eidolon"));
            member.addProperty("memosprite", Files.isRegularFile(
                    Path.of("src/main/resources/game/memosprites/" + cid + ".json")));
            JsonObject cone = cones.get(cid);
            if (cone != null) {
                JsonObject worn = new JsonObject();
                worn.addProperty("id", (int) number(cone, "id"));
                worn.addProperty("level", (int) number(cone, "level"));
                worn.addProperty("rank", (int) number(cone, "superimposition"));
                member.add("cone", worn);
            }
            party.add(member);
        }
        if (party.isEmpty()) {
            System.out.println("derive: none of the party is in " + archive.getFileName() + " side");
            return 2;
        }
        JsonObject plan = new JsonObject();
        plan.addProperty("name", capture.getFileName() + " — the captured fight, cast by cast (derived)");
        // The capture file `derive --capture-json` writes beside this plan: `capture-<capture id>.json`.
        String captureId = capture.getFileName().toString().replace(".jsonl.gz", "");
        Path captureFile = out.toAbsolutePath().getParent() == null
                ? Path.of("capture-" + captureId + ".json")
                : out.toAbsolutePath().getParent().resolve("capture-" + captureId + ".json");
        plan.addProperty("capture", captureFile.toString());
        plan.addProperty("note", "Derived by `derive --replay-plan`: the party comes from " + archive.getFileName()
                + " (level / eidolon / worn light cone), everything else is read off the payload by `replay --derive`."
                + String.join(" ", notes));
        plan.add("party", party);
        try {
            Path parent = out.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(out, GSON.toJson(plan) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.out.println("derive: cannot write " + out.toAbsolutePath() + " (" + e.getMessage() + ")");
            return 2;
        }
        System.out.println("derive: wrote a plan for " + party.size() + " member(s) to " + out);
        System.out.println("Now run: gradlew run --args=\"replay " + out + " --derive --strict\"");
        if (!notes.isEmpty()) {
            System.out.println("  note: " + String.join(" ", notes));
        }
        return 0;
    }

    private static Map<Integer, JsonObject> byId(JsonArray array) {
        Map<Integer, JsonObject> index = new LinkedHashMap<>();
        if (array == null) {
            return index;
        }
        for (JsonElement element : array) {
            index.put(Integer.parseInt(text(element.getAsJsonObject(), "id")), element.getAsJsonObject());
        }
        return index;
    }

    // ------------------------------------------------------------------ the scenario itself

    private static DamageScenario scenario(Recording recording, JsonObject hit, JsonObject zones, String captureId,
            String slot, int ordinal, String type) {
        DamageScenario scenario = new DamageScenario();
        int enemyUid = (int) number(hit, "target.uid");
        String enemy = recording.monsterNames.getOrDefault(enemyUid, "uid " + enemyUid);
        Integer monsterId = recording.monsterIds.get(enemyUid);
        scenario.setName(captureId + " · " + text(hit, "attacker.uid") + " " + slot + " Lv" + (int) number(hit, "skill_level")
                + " → " + enemy + " · " + type + " #" + (int) number(hit, "event_index"));
        scenario.setNote("Derived by `derive` from " + captureId + " (event_index " + (int) number(hit, "event_index")
                + ", cast_index " + (int) number(hit, "cast_index") + "). `expect` carries ONLY `final`: the capture states"
                + " every zone of its own formula, but those names are not one-to-one with this engine's breakdown, so the"
                + " rest is reported as not-compared rather than mapped by trial. The caster's kit is suppressed and the"
                + " panel is stated outright, both taken from this hit.");

        DamageScenario.Attacker attacker = new DamageScenario.Attacker();
        attacker.setCid((int) number(hit, "attacker.uid"));
        attacker.setLevel(level(recording, hit));
        attacker.setEidolon(0);
        attacker.setSkill(slot);
        attacker.setSkillLevel((int) number(hit, "skill_level"));
        attacker.setSuppressContent(Boolean.TRUE);
        Map<String, Double> attributes = new TreeMap<>();
        attributes.put("attack", number(zones, "attacker_attack"));
        attributes.put("defence", number(zones, "attacker_defence"));
        attributes.put("health", number(zones, "attacker_max_hp"));
        attributes.put("crit_chance", number(zones, "critical_chance"));
        attributes.put("crit_attack", number(zones, "critical_damage"));
        attacker.setAttributes(attributes);
        scenario.setAttacker(attacker);

        DamageScenario.Target target = new DamageScenario.Target();
        target.setMonsterId(monsterId);
        target.setLevel((int) number(zones, "target_level"));
        Map<String, Double> targetAttributes = new TreeMap<>();
        targetAttributes.put("health", number(zones, "target_max_hp"));
        targetAttributes.put("defence", number(zones, "target_defence"));
        target.setAttributes(targetAttributes);
        target.setBroken(number(hit, "target_toughness_current") == 0
                && number(hit, "target_toughness_max") > 0);
        scenario.setTarget(target);

        double damage = number(hit, "damage");
        scenario.setCrit(Boolean.TRUE.equals(boolAt(zones, "is_critical")));
        scenario.setInstance(ordinal);
        scenario.setInstances(1);
        Map<String, Double> expect = new LinkedHashMap<>();
        expect.put("final", damage);
        scenario.setExpect(expect);
        return scenario;
    }


    /**
     * The character's level: the hit's own {@code zones.level} when it states one, otherwise the level the party's
     * {@code OnStatChange} snapshots reported (the capture reports it as a property, not on every hit).
     */
    private static int level(Recording recording, JsonObject hit) {
        double stated = number(hit.getAsJsonObject("zones"), "level");
        if (stated > 0) {
            return (int) stated;
        }
        Integer level = recording.levels.get((int) number(hit, "attacker.uid"));
        return level == null ? 80 : level;
    }

    private static String fileName(String captureId, JsonObject hit, String slot) {
        return "capture-" + captureId + "-" + (int) number(hit, "event_index") + "-" + slot.toLowerCase() + ".json";
    }


    /**
     * The data slot a captured {@code skill_id} belongs to, as a {@link SkillType} name - or {@code null} when the id is
     * not in this character's table (a memosprite's skill, an enemy's, a summon's).
     *
     * <p>Resolved through {@link Constant#SKILLS} rather than from the capture's own {@code skill_slot}: that field is the
     * game's <b>cast</b> slot (1 = basic…), not the data slot this engine keys skills by, and the two disagree exactly where
     * it matters (an Elation skill is cast from slot 1 but lives at data slot 20).
     */
    static String slotNameOf(double skillId, double cid) {
        Map<Integer, Skill> rows = Constant.SKILLS.get((int) cid);
        if (rows == null) {
            return null;
        }
        for (Map.Entry<Integer, Skill> entry : rows.entrySet()) {
            if (entry.getValue() != null && entry.getValue().skillID() == (int) skillId) {
                int slot = entry.getKey();
                for (Map.Entry<SkillType, Integer> mapped : Constant.SKILL_SLOT.entrySet()) {
                    if (mapped.getValue() == slot) {
                        return mapped.getKey().name();
                    }
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ the recording

    private static String refusalOf(Path manifest) {
        if (!Files.isRegularFile(manifest)) {
            return "there is no manifest.json (a raw event stream cannot be checked for completeness)";
        }
        JsonObject meta;
        try (Reader reader = Files.newBufferedReader(manifest, StandardCharsets.UTF_8)) {
            meta = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            return "its manifest.json cannot be read (" + e.getMessage() + ")";
        }
        if (boolAt(meta, "complete") != Boolean.TRUE) {
            return "the manifest says complete=" + meta.get("complete") + " (the recording was cut short, or packets were"
                    + " dropped: dropped=" + meta.get("dropped") + ")";
        }
        if (boolAt(meta, "stopped_by_user") == Boolean.TRUE) {
            return "the user stopped the recording";
        }
        if (boolAt(meta, "interrupted") == Boolean.TRUE) {
            return "interrupted=true: the player left before the last wave, so this is a window of a fight";
        }
        return null;
    }

    /**
     * One capture, reduced to what a scenario needs.
     */
    private static final class Recording {

        private final List<JsonObject> damages = new ArrayList<>();
        /** Every non-stat, non-damage packet, unchanged, so the complete flow survives the scenario export. */
        private final JsonArray flowEvents = new JsonArray();
        /** How many rows the raw stream carried, by packet name. */
        private final JsonObject eventCounts = new JsonObject();
        private int eventCount;
        private long firstSeq;
        private long lastSeq;
        private boolean sawBegin;
        private boolean sawEnd;

        /** The party's cids, in the order the fight listed them. */
        private final List<Integer> lineup = new ArrayList<>();
        /** {@code uid → the enemy's own payload}, for the replay's derived enemy table. */
        private final Map<Integer, JsonObject> enemyPayloads = new LinkedHashMap<>();

        /** {@code uid → monster id}: a hit names the enemy by uid, a scenario by the config id. */
        private final Map<Integer, Integer> monsterIds = new LinkedHashMap<>();
        /** {@code uid → the name the fight printed}, for the scenario's title. */
        private final Map<Integer, String> monsterNames = new LinkedHashMap<>();
        /** {@code uid → level}, from {@code OnStatChange}'s {@code Level} property. */
        private final Map<Integer, Integer> levels = new LinkedHashMap<>();

        private static Recording read(Path events) throws IOException {
            Recording recording = new Recording();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    new GZIPInputStream(Files.newInputStream(events)), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) {
                        continue;
                    }
                    JsonObject row;
                    try {
                        row = JsonParser.parseString(line).getAsJsonObject();
                    } catch (RuntimeException malformed) {
                        continue;
                    }
                    String name = text(row, "name");
                    recording.eventCount++;
                    JsonElement seq = row.get("seq");
                    if (seq != null && seq.isJsonPrimitive()) {
                        long number = seq.getAsLong();
                        if (recording.firstSeq == 0 || number < recording.firstSeq) {
                            recording.firstSeq = number;
                        }
                        if (number > recording.lastSeq) {
                            recording.lastSeq = number;
                        }
                    }
                    if (name != null) {
                        int seen = recording.eventCounts.has(name)
                                ? recording.eventCounts.get(name).getAsInt() : 0;
                        recording.eventCounts.addProperty(name, seen + 1);
                        if (!"OnDamage".equals(name) && !"OnStatChange".equals(name)) {
                            recording.flowEvents.add(row);
                        }
                    }
                    JsonElement payload = row.get("payload");
                    if (name == null || payload == null || !payload.isJsonObject()) {
                        continue;
                    }
                    switch (name) {
                        case "OnBattleBegin" -> recording.sawBegin = true;
                        case "OnBattleEnd" -> recording.sawEnd = true;
                        case "OnDamage" -> recording.damages.add(payload.getAsJsonObject());
                        case "OnSetBattleLineup" -> {
                            JsonArray avatars = payload.getAsJsonObject().getAsJsonArray("avatars");
                            if (avatars != null) {
                                for (JsonElement avatar : avatars) {
                                    recording.lineup.add((int) number(avatar.getAsJsonObject(), "id"));
                                }
                            }
                        }
                        case "OnStatChange" -> {
                            JsonElement entity = payload.getAsJsonObject().get("entity");
                            JsonElement property = payload.getAsJsonObject().get("property");
                            if (entity != null && entity.isJsonObject() && property != null && property.isJsonObject()
                                    && "Level".equals(text(property.getAsJsonObject(), "type"))) {
                                recording.levels.put((int) number(entity.getAsJsonObject(), "uid"),
                                        (int) number(property.getAsJsonObject(), "value"));
                            }
                        }
                        case "OnInitializeEnemy" -> {
                            JsonObject enemy = payload.getAsJsonObject().getAsJsonObject("enemy");
                            if (enemy != null) {
                                recording.monsterIds.put((int) number(enemy, "uid"), (int) number(enemy, "id"));
                                recording.monsterNames.put((int) number(enemy, "uid"), text(enemy, "name"));
                                recording.enemyPayloads.put((int) number(enemy, "uid"), enemy);
                            }
                        }
                        default -> {
                        }
                    }
                }
            }
            return recording;
        }
    }

    // ------------------------------------------------------------------ JSON helpers

    /** The number at {@code path} ({@code a.b} reaches one object deep), or 0 when absent. */
    static double number(JsonObject object, String path) {
        JsonElement element = at(object, path);
        try {
            return element == null || element.isJsonNull() ? 0 : element.getAsDouble();
        } catch (RuntimeException notANumber) {
            return 0;
        }
    }

    private static String text(JsonObject object, String path) {
        JsonElement element = at(object, path);
        return element == null || element.isJsonNull() ? null : element.getAsString();
    }

    private static Boolean boolAt(JsonObject object, String path) {
        JsonElement element = at(object, path);
        return element == null || element.isJsonNull() ? null : element.getAsBoolean();
    }

    private static JsonElement at(JsonObject object, String path) {
        JsonElement current = object;
        for (String part : path.split("\\.")) {
            if (current == null || !current.isJsonObject()) {
                return null;
            }
            current = current.getAsJsonObject().get(part);
        }
        return current;
    }

    /** Unused today, kept out of the public surface on purpose; a reminder that arrays are readable if a field needs one. */
    @SuppressWarnings("unused")
    private static JsonArray array(JsonObject object, String path) {
        JsonElement element = at(object, path);
        return element == null || !element.isJsonArray() ? new JsonArray() : element.getAsJsonArray();
    }
}
