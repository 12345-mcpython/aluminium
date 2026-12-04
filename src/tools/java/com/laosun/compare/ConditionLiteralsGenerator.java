package com.laosun.compare;

import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.utils.CharacterFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Recomputes the condition golden files from the engine's own compiled trigger tables.
 *
 * <p><b>Why this exists.</b> {@code CharacterConditionLiteralsTest} pinned 382 character rules' conditions as Java
 * literals and {@code ConeConditionCoverageTest} pinned 8 cone rules, so changing one rule's {@code when} meant
 * rewriting hundreds of lines by hand. The literals now live in a golden file; the two guards assert that the file
 * still matches what the engine produces, and this class is what refreshes it.
 *
 * <p><b>The keys stay a human decision.</b> Which rules are pinned is not derived from anything: it is the set a
 * mutation sweep was caught on, accumulated over time. This class only fills in their conditions. To pin a new rule,
 * add a line with an empty condition list and run {@code gradlew regenerateConditions}.
 *
 * <p>Line format: {@code <cid or cone id> <event> <rule id or id prefix> | <condition> ;; <condition>}. A rule with
 * no condition ends at the bar.
 */
public final class ConditionLiteralsGenerator {

    /** The level every guard in this family builds its characters at. */
    public static final int LEVEL = 80;

    /** The wearer the cone lines are read on, exactly as ConeConditionCoverageTest did. */
    public static final int WEARER = 1210;

    public static final Path CHARACTER_FILE =
            Path.of("src", "test", "resources", "golden", "character-condition-literals.txt");
    public static final Path CONE_FILE =
            Path.of("src", "test", "resources", "golden", "cone-condition-literals.txt");

    private ConditionLiteralsGenerator() {
    }

    /**
     * The golden line for one character rule, recomputed from the compiled table.
     *
     * @param cid   the character id
     * @param event the {@link TriggerEvent} the rule is registered on
     * @param id    the rule id, matched exactly
     * @return {@code <cid> <event> <id> | <conditions>}
     * @throws IllegalStateException when the table does not hold exactly one such rule
     */
    public static String characterLine(int cid, String event, String id) {
        var rules = CharacterFactory.create(cid, LEVEL).getTriggerTable().rulesFor(TriggerEvent.valueOf(event))
                .stream().filter(rule -> rule.id().equals(id)).toList();
        if (rules.size() != 1) {
            throw new IllegalStateException(cid + " " + id + " on " + event
                    + ": expected exactly 1 rule, found " + rules.size());
        }
        var pinned = rules.getFirst();
        return cid + " " + event + " " + id + " | "
                + String.join(" ;; ", pinned.conditions().stream().map(condition -> condition.source()).toList());
    }

    /**
     * The golden line for one cone rule, recomputed from the compiled table of the fixed wearer.
     *
     * @param cone     the cone id
     * @param event    the {@link TriggerEvent} the rule is registered on
     * @param idPrefix the rule id prefix, matched with {@code startsWith}
     * @return {@code <cone> <event> <idPrefix> | <conditions>}
     * @throws IllegalStateException when the table does not hold exactly one such rule
     */
    public static String coneLine(int cone, String event, String idPrefix) {
        var rules = CharacterFactory.create(WEARER, LEVEL, true, Weapon.build(cone, LEVEL))
                .getTriggerTable().rulesFor(TriggerEvent.valueOf(event))
                .stream().filter(rule -> rule.id().startsWith(idPrefix)).toList();
        if (rules.size() != 1) {
            throw new IllegalStateException(cone + " " + idPrefix + " on " + event
                    + ": expected exactly 1 rule, found " + rules.size());
        }
        var pinned = rules.getFirst();
        return cone + " " + event + " " + idPrefix + " | "
                + String.join(" ;; ", pinned.conditions().stream().map(condition -> condition.source()).toList());
    }

    /** The three key tokens in front of the bar. */
    public static String[] keyOf(String line) {
        int bar = line.indexOf(" | ");
        return (bar < 0 ? line : line.substring(0, bar)).trim().split(" ");
    }

    public static void main(String[] args) throws IOException {
        int characters = rewrite(CHARACTER_FILE, false);
        int cones = rewrite(CONE_FILE, true);
        System.out.println("regenerated " + characters + " character lines and " + cones + " cone lines");
    }

    private static int rewrite(Path file, boolean cone) throws IOException {
        List<String> out = new ArrayList<>();
        int written = 0;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) {
                out.add(line);
                continue;
            }
            String[] key = keyOf(line);
            if (key.length != 3) {
                throw new IllegalStateException("a golden line does not have three key tokens: " + line);
            }
            out.add(cone
                    ? coneLine(Integer.parseInt(key[0]), key[1], key[2])
                    : characterLine(Integer.parseInt(key[0]), key[1], key[2]));
            written++;
        }
        Files.writeString(file, String.join("\n", out) + "\n", StandardCharsets.UTF_8);
        return written;
    }
}
