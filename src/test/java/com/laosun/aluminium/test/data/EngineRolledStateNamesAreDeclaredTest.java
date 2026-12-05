package com.laosun.aluminium.test.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laosun.aluminium.buff.BuffManager;
import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.enums.DamageElement;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The engine rolls a small closed set of state names by itself - the control states, the four DOT states and the
 * weakness-break marker - and no content file has to spell any of them, so {@link StateNameRegistryTest} can never
 * see them. That walk proves the other direction only: whatever the CONTENT uses is declared. A state the engine
 * attaches and no rule reads (measured: {@code ctrl:entangled}, put on the field by a quantum break and referenced
 * by nothing) is invisible to it, and stays invisible however long the content grows.
 *
 * <p>This guard closes that direction. Every name the engine can attach must already be a {@code battle} identity
 * in {@code game/state_names.json}, because being the declaration site for every identity the battle model can
 * put on the field is the table's entire purpose; a missing engine name is a hole the registry cannot report,
 * since nothing in the content would ever come to ask for it.
 *
 * <p><b>Why the vocabulary is read from the engine instead of written down here.</b> A literal list would pin
 * today's spellings and then go stale silently: a fifth control state added to {@link Constant#CONTROL_STATES}
 * would still pass, and the registry would keep missing it. Reading the public constants makes the test fail at
 * the moment the engine grows a name.
 *
 * <p><b>Why a floor is needed.</b> Both sides of the comparison are read from code, so an emptied
 * {@code CONTROL_STATES} would leave the declared-set assertion comparing nothing against nothing. The floor pins
 * that the engine still rolls at least four controls, at least four distinct DOT names and the break marker.
 */
public class EngineRolledStateNamesAreDeclaredTest {

    private static final Path REGISTRY = Path.of("src", "main", "resources", "game", "state_names.json");

    /**
     * The engine's own minimum: four controls (frozen / entangled / imprisoned / sublimated), four DOT names
     * (burn / shock / bleed / wind shear) and the weakness-break marker.
     */
    private static final int FEWEST_CONTROLS = 4;
    private static final int FEWEST_DOTS = 4;
    private static final int FEWEST_NAMES = 9;

    @Test
    public void everyStateNameTheEngineCanAttachIsDeclared() throws IOException {
        Map<String, List<String>> ownersByName = ownersByName();
        List<String> problems = new ArrayList<>();
        for (String name : vocabulary()) {
            List<String> owners = ownersByName.get(name);
            if (owners == null) {
                problems.add(name + ": the engine can attach it, but " + REGISTRY + " declares no entry for it");
            } else if (owners.size() > 1) {
                problems.add(name + ": declared " + owners.size() + " times, under owners " + owners);
            } else if (!"battle".equals(owners.get(0))) {
                problems.add(name + ": declared with owner \"" + owners.get(0)
                        + "\", but the engine owns it, so the owner must be \"battle\"");
            }
        }
        System.out.println("[engine-states] names=" + vocabulary().size()
                + " controls=" + Constant.CONTROL_STATES.size() + " dots=" + dotNames().size());
        Assertions.assertTrue(problems.isEmpty(),
                "every state name the engine rolls must be exactly one battle identity in " + REGISTRY + ":\n  "
                        + String.join("\n  ", problems));
    }

    @Test
    public void everyRolledNameIsAnsweredByTheEnginesOwnCheck() {
        List<String> problems = new ArrayList<>();
        for (String name : rolledNames()) {
            if (!BuffManager.isRolledStateName(name)) {
                problems.add(name + ": reachable through the engine's state tables, but isRolledStateName says no");
            }
        }
        Assertions.assertTrue(problems.isEmpty(),
                "the names the engine's tables can produce and the names its rolled-state check accepts must agree:\n  "
                        + String.join("\n  ", problems));
    }

    @Test
    public void theEngineStillRollsTheStatesTheFloorExpects() {
        int controls = Constant.CONTROL_STATES.size();
        int dots = dotNames().size();
        int names = vocabulary().size();
        Assertions.assertTrue(controls >= FEWEST_CONTROLS,
                "the engine must still roll at least " + FEWEST_CONTROLS + " control states, found " + controls);
        Assertions.assertTrue(dots >= FEWEST_DOTS,
                "the engine must still name at least " + FEWEST_DOTS + " DOT states, found " + dots);
        Assertions.assertTrue(names >= FEWEST_NAMES,
                "the engine must still roll at least " + FEWEST_NAMES + " state names, found " + names);
    }

    // ==================================================================

    /**
     * The names the engine itself rolls: the control states it can attach through a break or a skill, and the DOT
     * names it derives from an element. The break marker is added by {@link #vocabulary()} and is deliberately
     * absent here, because it is not a rolled state - no counter counts weakness breaks.
     *
     * @return control names followed by DOT names, in the order the engine's tables spell them
     */
    private static Set<String> rolledNames() {
        Set<String> names = new LinkedHashSet<>(Constant.CONTROL_STATES.keySet());
        names.addAll(dotNames());
        return names;
    }

    /**
     * The DOT names reachable through {@link BuffManager#dotStateName}, which is the only public way in: the
     * element-to-name table itself is private, so the names are collected by asking every element in turn.
     *
     * @return the distinct non-null DOT names, in enum order
     */
    private static Set<String> dotNames() {
        Set<String> names = new LinkedHashSet<>();
        for (DamageElement element : DamageElement.values()) {
            String name = BuffManager.dotStateName(element);
            if (name != null) {
                names.add(name);
            }
        }
        return names;
    }

    /** @return every state name the engine can put on the field, including the break marker */
    private static Set<String> vocabulary() {
        Set<String> names = new LinkedHashSet<>(rolledNames());
        names.add(BuffManager.BROKEN_STATE);
        return names;
    }

    /** @return declared name -> the owners that claim it, for every entry of the registry */
    private static Map<String, List<String>> ownersByName() throws IOException {
        Assertions.assertTrue(Files.isRegularFile(REGISTRY), "missing file: " + REGISTRY.toAbsolutePath());
        JsonObject root = JsonParser.parseString(Files.readString(REGISTRY, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray array = root.getAsJsonArray("entries");
        Assertions.assertNotNull(array, "state_names.json must carry an \"entries\" array");
        Map<String, List<String>> owners = new TreeMap<>();
        for (JsonElement element : array) {
            JsonObject entry = element.getAsJsonObject();
            owners.computeIfAbsent(entry.get("name").getAsString(), ignored -> new ArrayList<>())
                    .add(entry.has("owner") ? entry.get("owner").getAsString() : "");
        }
        return owners;
    }
}
