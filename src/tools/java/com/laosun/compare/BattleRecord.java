package com.laosun.compare;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reads the complete, ordered flow exported beside the damage events of a recording.
 *
 * <p>The damage-only projection used to make a fight look like a list of unrelated casts. The source summary,
 * full packet counts, battle seed, non-damaging skill uses, turn boundaries, enemy setup and RNG trace all matter
 * to an engine reimplementation. This class checks that the projection is complete and presents the flow in the
 * same turn order a screen would step through.
 *
 * <p>It is deliberately independent of the engine's balance/state. The recording is a corpus and an oracle, not a
 * state source: nothing here writes HP, toughness, states or damage back into a battle.
 */
public final class BattleRecord {

    private static final double TOTAL_TOLERANCE = 1e-4;

    private final JsonObject root;
    private final JsonObject source;
    private final JsonArray flow;
    private final JsonArray damages;

    private BattleRecord(JsonObject root) {
        this.root = root;
        this.source = objectOrNull(root.get("source"));
        this.flow = arrayOrEmpty(root.get("flow_events"));
        this.damages = arrayOrEmpty(root.get("damage_events"));
    }

    /**
     * Parses a capture produced by {@code derive --capture-json}.
     *
     * @param path the capture file
     * @return the record
     * @throws IOException         when the file cannot be read
     * @throws RuntimeException    when it is not a JSON object
     */
    public static BattleRecord read(Path path) throws IOException {
        return new BattleRecord(JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject());
    }

    public JsonObject root() {
        return root;
    }

    public JsonObject source() {
        return source;
    }

    public JsonArray flow() {
        return flow;
    }

    public JsonArray damages() {
        return damages;
    }

    /**
     * Counts one packet name in the preserved flow.
     *
     * @param name the raw packet name
     * @return how many such packets are in {@code flow_events}
     */
    public int count(String name) {
        int count = 0;
        for (JsonElement element : flow) {
            if (name.equals(text(element.getAsJsonObject(), "name"))) {
                count++;
            }
        }
        return count;
    }

    /**
     * One recorded player-side skill event.
     *
     * @param seq            raw packet sequence
     * @param tMs            milliseconds since recording start
     * @param turn           the game's turn number (0 is before battle)
     * @param castIndex      the game's cast index within the battle
     * @param actorTeam      Player / Enemy
     * @param actorUid       the avatar uid that caused the skill
     * @param castSlot       the game's cast slot
     * @param category       Normal / BPSkill / Ultra / Servant / Unknown ...
     * @param skillConfigId  the skill config id, or 0 when the packet carries none
     * @param skillName      the recorded display name, possibly empty
     */
    public record Use(int seq, double tMs, int turn, int castIndex, String actorTeam, long actorUid, int castSlot,
                      String category, long skillConfigId, String skillName) {
    }

    /**
     * One recorded {@code OnTurnBegin}.
     *
     * @param ordinal     the 1-based order of this begin packet
     * @param seq         raw packet sequence
     * @param tMs         milliseconds since recording start
     * @param actionValue the action value the game reported
     * @param ownerTeam   owner team, or null for an unowned action
     * @param ownerUid    owner uid, or 0 for an unowned action
     */
    public record Turn(int ordinal, int seq, double tMs, double actionValue, String ownerTeam, long ownerUid) {

        public boolean owned() {
            return ownerTeam != null;
        }

        public String owner() {
            return owned() ? ownerTeam + "/" + ownerUid : "-";
        }
    }

    /**
     * All preserved OnUseSkill packets, in packet order. Turn 0 is pre-battle setup. Its cast indices overlap the
     * in-battle index space, so they must never be joined to damage by cast index alone.
     *
     * @return the skill uses
     */
    public List<Use> skillUses() {
        List<Use> out = new ArrayList<>();
        for (JsonElement element : flow) {
            JsonObject event = element.getAsJsonObject();
            if (!"OnUseSkill".equals(text(event, "name"))) {
                continue;
            }
            JsonObject p = event.getAsJsonObject("payload");
            JsonObject avatar = p.getAsJsonObject("avatar");
            JsonObject skill = p.getAsJsonObject("skill");
            out.add(new Use((int) number(event, "seq"), number(event, "t_ms"),
                    (int) number(p, "turn"), (int) number(p, "cast_index"),
                    text(avatar, "team"), (long) number(avatar, "uid"), (int) number(p, "skill_slot"),
                    text(p, "cast_category"), (long) number(skill, "skill_config_id"), text(skill, "name")));
        }
        return out;
    }

    /**
     * All recorded turn starts, numbered in packet order. The raw stream's begin/end count need not be equal, so this
     * list is not paired with turn ends by index.
     *
     * @return the turn starts
     */
    public List<Turn> turns() {
        List<Turn> out = new ArrayList<>();
        for (JsonElement element : flow) {
            JsonObject event = element.getAsJsonObject();
            if (!"OnTurnBegin".equals(text(event, "name"))) {
                continue;
            }
            JsonObject p = event.getAsJsonObject("payload");
            JsonObject owner = objectOrNull(p.get("turn_owner"));
            out.add(new Turn(out.size() + 1, (int) number(event, "seq"), number(event, "t_ms"),
                    number(p, "action_value"), owner == null ? null : text(owner, "team"),
                    owner == null ? 0 : (long) number(owner, "uid")));
        }
        return out;
    }

    /**
     * Damage events grouped by turn and cast index. Both numbers are needed: the turn-zero setup indices collide with
     * the in-battle indices, while damage belongs only to an in-battle cast.
     *
     * @return turn/cast key to the damage payloads
     */
    public Map<String, List<JsonObject>> damageByCast() {
        Map<String, List<JsonObject>> out = new LinkedHashMap<>();
        for (JsonElement element : damages) {
            JsonObject damage = element.getAsJsonObject();
            String key = damageKey((int) number(damage, "turn"), (int) number(damage, "cast_index"));
            out.computeIfAbsent(key, ignored -> new ArrayList<>()).add(damage);
        }
        return out;
    }

    public static String damageKey(int turn, int castIndex) {
        return turn + ":" + castIndex;
    }

    /**
     * Checks recording completeness and the joins the reimplementation relies on.
     *
     * @return concrete problems; empty means valid
     */
    public List<String> validate() {
        List<String> problems = new ArrayList<>();
        if (source == null) {
            problems.add("source is missing; this capture predates the complete export");
            return problems;
        }
        JsonObject manifest = objectOrNull(source.get("manifest"));
        if (manifest == null) {
            problems.add("source.manifest is missing; recording completeness cannot be checked");
        } else {
            if (!bool(manifest, "complete")) {
                problems.add("source manifest is not complete");
            }
            if (bool(manifest, "stopped_by_user")) {
                problems.add("source manifest says stopped_by_user");
            }
            if (bool(manifest, "interrupted")) {
                problems.add("source manifest says interrupted");
            }
            if (number(manifest, "dropped") != 0) {
                problems.add("source manifest reports dropped=" + number(manifest, "dropped"));
            }
            if (manifest.has("packet_count") && (long) number(manifest, "packet_count") != (long) number(source, "event_count")) {
                problems.add("manifest packet_count " + (long) number(manifest, "packet_count")
                        + " != source event_count " + (long) number(source, "event_count"));
            }
            if (manifest.has("damage_count") && (long) number(manifest, "damage_count") != damages.size()) {
                problems.add("manifest damage_count " + (long) number(manifest, "damage_count")
                        + " != exported damage events " + damages.size());
            }
        }

        long eventCount = (long) number(source, "event_count");
        long firstSeq = (long) number(source, "first_seq");
        long lastSeq = (long) number(source, "last_seq");
        if (eventCount <= 0) {
            problems.add("source event_count is not positive");
        }
        if (firstSeq <= 0 || lastSeq < firstSeq || lastSeq - firstSeq + 1 != eventCount) {
            problems.add("source sequence range " + firstSeq + ".." + lastSeq
                    + " does not cover event_count " + eventCount);
        }
        JsonObject counts = objectOrNull(source.get("event_counts"));
        if (counts == null) {
            problems.add("source.event_counts is missing");
        } else {
            long summed = 0;
            for (Map.Entry<String, JsonElement> entry : counts.entrySet()) {
                summed += entry.getValue().getAsLong();
            }
            if (summed != eventCount) {
                problems.add("source event_counts sum " + summed + " != event_count " + eventCount);
            }
        }

        Map<String, Integer> actualFlow = new LinkedHashMap<>();
        long previousSeq = -1;
        for (JsonElement element : flow) {
            JsonObject event = element.getAsJsonObject();
            String name = text(event, "name");
            actualFlow.merge(name, 1, Integer::sum);
            if ("OnDamage".equals(name) || "OnStatChange".equals(name)) {
                problems.add("flow_events contains " + name + ", which belongs to another section");
            }
            long seq = (long) number(event, "seq");
            if (seq <= previousSeq) {
                problems.add("flow_events sequence is not strictly increasing at seq " + seq);
            }
            previousSeq = seq;
            if (seq < firstSeq || seq > lastSeq) {
                problems.add("flow event seq " + seq + " is outside the source range");
            }
        }
        if (counts != null) {
            for (Map.Entry<String, Integer> entry : actualFlow.entrySet()) {
                long declared = (long) number(counts, entry.getKey());
                if (declared != entry.getValue()) {
                    problems.add("flow " + entry.getKey() + " count " + entry.getValue() + " != source " + declared);
                }
            }
            for (Map.Entry<String, JsonElement> entry : counts.entrySet()) {
                String name = entry.getKey();
                if (!"OnDamage".equals(name) && !"OnStatChange".equals(name)
                        && actualFlow.getOrDefault(name, 0) != entry.getValue().getAsLong()) {
                    problems.add("source " + name + " count " + entry.getValue().getAsLong()
                            + " is not represented in flow_events");
                }
            }
        }
        if (counts != null && (long) number(counts, "OnDamage") != damages.size()) {
            problems.add("flow export declares " + (long) number(counts, "OnDamage")
                    + " OnDamage but exported " + damages.size());
        }
        for (String required : List.of("OnBattleBegin", "OnBattleEnd", "OnSetBattleLineup", "OnUseSkill")) {
            if (count(required) == 0) {
                problems.add("flow_events has no " + required);
            }
        }
        if (count("OnBattleBegin") > 1 || count("OnBattleEnd") != 1) {
            problems.add("battle lifecycle packets are not unique");
        }

        List<Use> uses = skillUses();
        int maxTurn = 0;
        Set<String> useKeys = new LinkedHashSet<>();
        for (Use use : uses) {
            if (use.turn() < 0) {
                problems.add("skill seq " + use.seq() + " has negative turn " + use.turn());
            }
            maxTurn = Math.max(maxTurn, use.turn());
            if (use.turn() > 0) {
                useKeys.add(use.turn() + ":" + use.castIndex() + ":" + use.actorUid());
            }
        }
        int turnBegins = turns().size();
        if (maxTurn > turnBegins) {
            problems.add("skill turn " + maxTurn + " exceeds turn begins " + turnBegins);
        }

        Map<String, List<JsonObject>> groups = damageByCast();
        JointDamage joint = joinDamage(groups, uses);
        if (!joint.unmatched.isEmpty()) {
            problems.add("damage events have no matching in-battle OnUseSkill: " + joint.unmatched);
        }
        if (!joint.turnMismatches.isEmpty()) {
            problems.add("damage / OnUseSkill turn mismatches: " + joint.turnMismatches);
        }
        if (!joint.actorMismatches.isEmpty()) {
            problems.add("damage / OnUseSkill actor mismatches: " + joint.actorMismatches);
        }
        if (!useKeys.isEmpty() && joint.matchedCasts == 0) {
            problems.add("no damage group joined an in-battle skill use");
        }

        JsonObject end = lastPayload("OnBattleEnd");
        if (end != null) {
            int ends = count("OnTurnEnd");
            if (end.has("turn_count") && (int) number(end, "turn_count") != ends) {
                problems.add("OnBattleEnd turn_count " + (int) number(end, "turn_count")
                        + " != OnTurnEnd packets " + ends);
            }
            JsonArray history = arrayOrEmpty(end.get("turn_history"));
            if (history.size() != (int) number(end, "turn_count")) {
                problems.add("turn_history size " + history.size() + " != turn_count " + (int) number(end, "turn_count"));
            }
            double sum = 0;
            for (JsonElement element : damages) {
                sum += number(element.getAsJsonObject(), "damage");
            }
            double declared = number(end, "total_damage");
            if (Math.abs(sum - declared) > Math.max(TOTAL_TOLERANCE, Math.abs(declared) * 1e-9)) {
                problems.add(String.format(Locale.ROOT, "damage sum %.6f != OnBattleEnd total_damage %.6f",
                        sum, declared));
            }
        }

        JsonObject seed = lastPayload("OnBattleSeed");
        if (manifest != null && manifest.has("battle_seed")) {
            long expected = (long) number(manifest, "battle_seed");
            if (seed == null) {
                problems.add("manifest has battle_seed but flow_events has no OnBattleSeed");
            } else if ((long) number(seed, "seed") != expected) {
                problems.add("manifest battle_seed " + expected + " != OnBattleSeed " + (long) number(seed, "seed"));
            }
            if (seed != null && manifest.has("rng_counter")
                    && (long) number(manifest, "rng_counter") != (long) number(seed, "counter")) {
                problems.add("manifest rng_counter != OnBattleSeed counter");
            }
        } else if (seed != null) {
            problems.add("OnBattleSeed is present but manifest.battle_seed is missing");
        }
        if (count("OnRngDraw") > 0 && seed == null) {
            problems.add("RNG trace is present without an OnBattleSeed");
        }
        return problems;
    }

    private static final class JointDamage {
        private final Set<String> unmatched = new LinkedHashSet<>();
        private final Set<String> turnMismatches = new LinkedHashSet<>();
        private final Set<String> actorMismatches = new LinkedHashSet<>();
        private int matchedCasts;
    }

    private static JointDamage joinDamage(Map<String, List<JsonObject>> groups, List<Use> uses) {
        Map<String, List<Use>> byKey = new LinkedHashMap<>();
        for (Use use : uses) {
            if (use.turn() > 0) {
                byKey.computeIfAbsent(use.turn() + ":" + use.castIndex(), ignored -> new ArrayList<>()).add(use);
            }
        }
        JointDamage out = new JointDamage();
        for (Map.Entry<String, List<JsonObject>> group : groups.entrySet()) {
            List<Use> candidates = byKey.get(group.getKey());
            if (candidates == null || candidates.isEmpty()) {
                out.unmatched.add(group.getKey());
                continue;
            }
            boolean matched = false;
            for (JsonObject damage : group.getValue()) {
                long uid = (long) number(objectOrEmpty(damage.get("attacker")), "uid");
                boolean found = false;
                for (Use use : candidates) {
                    if (use.actorUid() == uid) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    out.actorMismatches.add(group.getKey() + " damage actor " + uid);
                } else {
                    matched = true;
                }
            }
            if (matched) {
                out.matchedCasts++;
            }
        }
        return out;
    }

    private JsonObject lastPayload(String name) {
        JsonObject found = null;
        for (JsonElement element : flow) {
            JsonObject event = element.getAsJsonObject();
            if (name.equals(text(event, "name"))) {
                found = objectOrNull(event.get("payload"));
            }
        }
        return found;
    }

    private JsonObject sourceOrEmpty() {
        return source == null ? new JsonObject() : source;
    }

    /**
     * {@code battle-record <capture.json> [--timeline] [--check]}.
     *
     * @param args the command line
     * @return 0 when the record is complete and internally consistent, 1 when it is not, 2 when it cannot be read
     */
    public static int run(String... args) {
        Path path = null;
        boolean timeline = false;
        boolean check = false;
        for (String arg : args) {
            if ("battle-record".equals(arg)) {
                continue;
            }
            if ("--timeline".equals(arg)) {
                timeline = true;
            } else if ("--check".equals(arg)) {
                check = true;
            } else if (!arg.startsWith("--") && path == null) {
                path = Path.of(arg);
            }
        }
        if (path == null) {
            System.out.println("usage: battle-record <capture.json> [--timeline] [--check]");
            return 2;
        }
        BattleRecord record;
        try {
            record = read(path);
        } catch (IOException | RuntimeException e) {
            System.out.println("battle-record: cannot read " + path + " (" + e.getMessage() + ")");
            return 2;
        }
        List<String> problems = record.validate();
        System.out.println("battle record: " + path.getFileName());
        JsonObject source = record.source();
        JsonObject manifest = source == null ? null : objectOrNull(source.get("manifest"));
        if (manifest != null) {
            System.out.printf(Locale.ROOT, "source: id=%s format=%s plugin=%s complete=%s seed=%s counter=%s%n",
                    text(manifest, "id"), text(manifest, "format"), text(manifest, "plugin_version"),
                    bool(manifest, "complete"), manifest.has("battle_seed") ? text(manifest, "battle_seed") : "-",
                    manifest.has("rng_counter") ? text(manifest, "rng_counter") : "-");
        }
        JsonObject counts = objectOrNull(record.sourceOrEmpty().get("event_counts"));
        System.out.printf(Locale.ROOT,
                "packets: %d (%d..%d) ; flow events: %d ; damage events: %d ; stat changes: %d%n",
                (long) number(record.sourceOrEmpty(), "event_count"),
                (long) number(record.sourceOrEmpty(), "first_seq"),
                (long) number(record.sourceOrEmpty(), "last_seq"),
                record.flow.size(), record.damages.size(), (long) number(counts, "OnStatChange"));
        List<Use> uses = record.skillUses();
        List<Turn> turns = record.turns();
        int preBattle = 0;
        for (Use use : uses) {
            if (use.turn() == 0) {
                preBattle++;
            }
        }
        System.out.printf(Locale.ROOT,
                "flow: skill uses %d (%d pre-battle) ; turn begins %d ; turn ends %d ; enemy inits %d%n",
                uses.size(), preBattle, turns.size(), record.count("OnTurnEnd"), record.count("OnInitializeEnemy"));
        System.out.printf(Locale.ROOT, "rng: seed events %d ; draws %d ; crits %d ; decisions %d%n",
                record.count("OnBattleSeed"), record.count("OnRngDraw"), record.count("OnCritRoll"),
                record.count("OnRngDecision"));
        if (problems.isEmpty()) {
            System.out.println("validation: PASS");
        } else {
            System.out.println("validation: FAIL (" + problems.size() + ")");
            for (String problem : problems) {
                System.out.println("  - " + problem);
            }
        }
        if (timeline && problems.isEmpty()) {
            record.printTimeline(uses, turns);
        }
        if (!timeline && !check && problems.isEmpty()) {
            System.out.println("use --timeline to print the reconstructed battle flow");
        }
        return problems.isEmpty() ? 0 : 1;
    }

    private void printTimeline(List<Use> uses, List<Turn> turns) {
        Map<String, List<JsonObject>> groups = damageByCast();
        Map<Integer, List<Use>> byTurn = new LinkedHashMap<>();
        for (Use use : uses) {
            byTurn.computeIfAbsent(use.turn(), ignored -> new ArrayList<>()).add(use);
        }
        System.out.println();
        System.out.println("PRE-BATTLE");
        printUses(byTurn.getOrDefault(0, List.of()), groups);
        for (Turn turn : turns) {
            System.out.printf(Locale.ROOT, "%nTURN %d owner=%s actionValue=%.6f%n", turn.ordinal(), turn.owner(),
                    turn.actionValue());
            List<Use> own = byTurn.getOrDefault(turn.ordinal(), List.of());
            if (own.isEmpty()) {
                System.out.println("  (no captured OnUseSkill)");
            } else {
                printUses(own, groups);
            }
        }
        List<Use> beyond = new ArrayList<>();
        for (Use use : uses) {
            if (use.turn() > turns.size()) {
                beyond.add(use);
            }
        }
        if (!beyond.isEmpty()) {
            System.out.println();
            System.out.println("AFTER RECORDED TURNS");
            printUses(beyond, groups);
        }
        JsonObject end = lastPayload("OnBattleEnd");
        if (end != null) {
            System.out.printf(Locale.ROOT, "%nEND totalDamage=%.6f turns=%d cycle=%s wave=%s%n",
                    number(end, "total_damage"), (int) number(end, "turn_count"), text(end, "cycle"), text(end, "wave"));
        }
    }

    private void printUses(List<Use> uses, Map<String, List<JsonObject>> groups) {
        for (Use use : uses) {
            System.out.printf(Locale.ROOT, "  seq %d cast %d actor %s/%d slot %d %s skill %d %s%n",
                    use.seq(), use.castIndex(), use.actorTeam(), use.actorUid(), use.castSlot(), use.category(),
                    use.skillConfigId(), use.skillName());
            List<JsonObject> hits = groups.get(damageKey(use.turn(), use.castIndex()));
            if (hits == null || hits.isEmpty()) {
                System.out.println("    no damage event");
                continue;
            }
            double total = 0;
            Set<Long> targets = new LinkedHashSet<>();
            Map<String, Integer> kinds = new LinkedHashMap<>();
            for (JsonObject hit : hits) {
                total += number(hit, "damage");
                JsonObject target = objectOrNull(hit.get("target"));
                if (target != null) {
                    targets.add((long) number(target, "uid"));
                }
                kinds.merge(text(hit, "type"), 1, Integer::sum);
            }
            System.out.printf(Locale.ROOT, "    damage %.4f in %d hit(s), %d target(s), %s%n",
                    total, hits.size(), targets.size(), kinds);
        }
    }

    private static JsonObject objectOrNull(JsonElement element) {
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static JsonObject objectOrEmpty(JsonElement element) {
        JsonObject object = objectOrNull(element);
        return object == null ? new JsonObject() : object;
    }

    private static JsonArray arrayOrEmpty(JsonElement element) {
        return element != null && element.isJsonArray() ? element.getAsJsonArray() : new JsonArray();
    }

    private static double number(JsonObject object, String key) {
        if (object == null) {
            return 0;
        }
        JsonElement value = object.get(key);
        try {
            return value == null || value.isJsonNull() ? 0 : value.getAsDouble();
        } catch (RuntimeException notANumber) {
            return 0;
        }
    }

    private static String text(JsonObject object, String key) {
        if (object == null) {
            return null;
        }
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private static boolean bool(JsonObject object, String key) {
        if (object == null) {
            return false;
        }
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsBoolean();
    }
}
