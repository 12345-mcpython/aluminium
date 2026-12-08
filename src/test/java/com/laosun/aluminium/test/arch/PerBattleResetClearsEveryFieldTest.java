package com.laosun.aluminium.test.arch;


import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The per-battle reset a combatant runs at the start of a battle must clear EVERY field of the state holders it
 * reaches - not a subset.
 *
 * <p><b>Why this is worth a ratchet.</b> The same gap has now shipped twice. {@code RuleAmendments} cleared five
 * of its eight maps until 2026-12-03 ("a second battle on the same {@code Character} kept them while the other
 * five were cleared", measured by the 1013 trace judge). {@code SkillBonuses} then cleared two of its four maps:
 * the extra hit segments and the raised row share survived into a second battle. Both times the reset method's
 * own name said what it cleared ({@code clearLevels}), and both times the leak was invisible until a judge
 * happened to reuse one combatant across two battles.
 *
 * <p><b>What it reads.</b> The list of state holders is DERIVED, not written down: it is whatever
 * {@code CanHit.resetTriggerLimits()} calls a no-arg reset on. For each of those, the reset method must clear
 * every collection field the class declares. A field that must survive on purpose says so on its own
 * declaration line with {@code // reset-exempt: <reason>}, and the reason must not be blank.
 *
 * <p><b>Scope.</b> Source-level, like the other architecture guards here: it reads the declarations, not the
 * runtime state, so it cannot be satisfied by a field that happens to be empty.
 */
public class PerBattleResetClearsEveryFieldTest {

    private static final Path CAN_HIT =
            Path.of("src", "main", "java", "com", "laosun", "aluminium", "entity", "CanHit.java");
    private static final Path STATE_DIR =
            Path.of("src", "main", "java", "com", "laosun", "aluminium", "state");
    private static final String RESET_METHOD = "resetTriggerLimits";

    /**
     * A floor on how many holders the reset reaches, so an emptied or narrowed reset cannot make this case vacuous.
     */
    private static final int FEWEST_HOLDERS = 5;

    /**
     * {@code private final Map<...> name = new HashMap<>();} and the Set / List / Collection shapes.
     */
    private static final Pattern COLLECTION_FIELD = Pattern.compile(
            "^\\s*private final (?:java\\.util\\.)?(?:Map|Set|List|Collection)<[^;]*?>\\s+(\\w+)\\s*=");

    /**
     * {@code <field>.<method>();} - the calls the reset makes.
     */
    private static final Pattern RESET_CALL = Pattern.compile("(\\w+)\\.(\\w+)\\(\\);");

    /**
     * The opt-out a field that must survive carries on its own declaration line. The reason is captured
     * greedily up to the end of the line, blank or not, so an exemption with no reason is seen and rejected
     * rather than silently not matching.
     */
    private static final Pattern EXEMPT = Pattern.compile("reset-exempt:(.*)$");

    @Test
    public void everyStateTheBattleStartResetReachesIsClearedCompletely() throws IOException {
        String canHit = Files.readString(CAN_HIT, StandardCharsets.UTF_8);
        String resetBody = bodyOf(canHit, RESET_METHOD);
        Assertions.assertNotNull(resetBody,
                "CanHit must still declare the no-arg " + RESET_METHOD + "() this case derives its work from");

        Map<String, String> holders = new LinkedHashMap<>();
        for (Matcher call = RESET_CALL.matcher(resetBody); call.find(); ) {
            holders.put(call.group(1), call.group(2));
        }
        Assertions.assertTrue(holders.size() >= FEWEST_HOLDERS,
                "the battle-start reset must still reach at least " + FEWEST_HOLDERS
                        + " state holders, found " + holders.keySet());

        List<String> gaps = new ArrayList<>();
        for (Map.Entry<String, String> holder : holders.entrySet()) {
            String type = declaredTypeOf(canHit, holder.getKey());
            Assertions.assertNotNull(type, "CanHit must declare the field " + holder.getKey());
            Path source = STATE_DIR.resolve(type + ".java");
            Assertions.assertTrue(Files.exists(source),
                    holder.getKey() + " is declared as " + type + ", so a state class must sit at " + source);

            String state = Files.readString(source, StandardCharsets.UTF_8);
            String clearBody = bodyOf(state, holder.getValue());
            Assertions.assertNotNull(clearBody,
                    type + " must declare the no-arg " + holder.getValue() + "() that the reset calls");
            gaps.addAll(fieldsNotClearedBy(type, holder.getValue(), state, clearBody));
        }

        Assertions.assertEquals(List.of(), gaps,
                "a per-battle state holder is only partly cleared, so a second battle inherits the rest: "
                        + "clear the field, or say on its declaration line why it must survive");
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /**
     * Every collection field {@code state} declares that {@code clearBody} does not empty.
     *
     * @param type      the simple name of the state class, for the message
     * @param method    the reset method's name
     * @param state     the class's source
     * @param clearBody that method's body
     * @return one entry per field left behind; empty when the reset is complete
     */
    private static List<String> fieldsNotClearedBy(String type, String method, String state, String clearBody) {
        List<String> gaps = new ArrayList<>();
        int declared = 0;
        for (String line : state.lines().toList()) {
            Matcher field = COLLECTION_FIELD.matcher(line);
            if (!field.find()) {
                continue;
            }
            declared++;
            String name = field.group(1);
            Matcher exempt = EXEMPT.matcher(line);
            if (exempt.find()) {
                Assertions.assertFalse(exempt.group(1).isBlank(),
                        type + "." + name + " is marked reset-exempt but gives no reason");
                continue;
            }
            if (!clearBody.contains(name + ".clear()")) {
                gaps.add(type + "." + name + " survives " + method + "()");
            }
        }
        Assertions.assertTrue(declared > 0,
                type + " declares no collection field at all, so this case has nothing to check on it");
        return gaps;
    }

    /**
     * The simple type name of a {@code private final} field declared in {@code source}.
     *
     * @param source the declaring compilation unit
     * @param field  the field's name
     * @return the type's simple name, or {@code null} when the field is not declared there
     */
    private static String declaredTypeOf(String source, String field) {
        Pattern declaration = Pattern.compile(
                "private final ([\\w.]+)(?:<[^;]*>)?\\s+" + Pattern.quote(field) + "\\s*=");
        Matcher matcher = declaration.matcher(source);
        if (!matcher.find()) {
            return null;
        }
        String qualified = matcher.group(1);
        return qualified.substring(qualified.lastIndexOf('.') + 1);
    }

    /**
     * The body of a no-arg method, brace-matched.
     *
     * @param source the compilation unit
     * @param method the method's name
     * @return its body, or {@code null} when no no-arg declaration of that name exists
     */
    private static String bodyOf(String source, String method) {
        Pattern declaration = Pattern.compile(
                "(?m)^\\s*(?:public|protected|private)\\s+[\\w<>\\[\\], ?]+\\s+" + Pattern.quote(method)
                        + "\\s*\\(\\s*\\)\\s*\\{");
        Matcher matcher = declaration.matcher(source);
        if (!matcher.find()) {
            return null;
        }
        int depth = 0;
        for (int at = matcher.end() - 1; at < source.length(); at++) {
            char c = source.charAt(at);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(matcher.end(), at);
                }
            }
        }
        return null;
    }
}
