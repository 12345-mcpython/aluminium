package com.laosun.aluminium.trigger;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.test.support.TriggerSpecs;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Every keyword family of {@code TriggerConditionParser.parseCondition} must be claimed ABOVE the operator branch.
 *
 * <p><b>Why this guard exists.</b> The parser is one long if-chain, and the chain has exactly one order that
 * decides anything: the keyword families sit above {@code if (!containsOperator(text))}, so a spelling such as
 * {@code self has_state concerto} is claimed by its own branch instead of falling through to the operator path
 * and being reported as "not a known shorthand". Three comments in the parser say so in prose (the {@code has_state}
 * one, the {@code has_skill} one and the {@code is_ally} one); nothing enforced it, so moving a branch below the
 * operator line was a silent change to what every shipped rule means.
 *
 * <p><b>What is deliberately NOT pinned: the order among the keyword families.</b> Every family pattern carries
 * word-boundary lookarounds, which makes the families mutually exclusive on real input - measured over the whole
 * shipped corpus (573 distinct conditions across the when / target_when / prefer keys, 4404 occurrences): not one
 * is claimed by two independent families. The one condition that matches two patterns,
 * {@code target has_shield from_rule skill_shield}, matches {@code HAS_SHIELD} plus its own qualifier, and the
 * qualifier is read from the text AFTER the keyword rather than from the whole condition. So the intra-family order
 * carries no meaning, and freezing it here would only produce false alarms.
 *
 * <p><b>A note on the example that motivated this.</b> "has_added_weakness must come before has_weakness" does not
 * hold: {@code has_weakness} is not a substring of {@code has_added_weakness} at all, and both patterns carry the
 * lookarounds, so either order parses both spellings identically.
 *
 * <p><b>The four layers.</b> (1) each family is claimed by its own branch, asserted on the parse; (2) no dispatch
 * site sits below the operator branch; (3) the set of families the source dispatches equals the set this guard
 * pins, both directions, so a new branch cannot arrive unregistered; (4) no shipped condition is claimed by two
 * independent families, which is the evidence that makes (1) sufficient.
 *
 * <p><b>No new {@code inputs} line is needed in build.gradle.</b> This reads a main source file and the main
 * resources, so editing either re-runs {@code :compileJava} / {@code :processResources} and therefore {@code :test} -
 * unlike the files that sit outside the classpath and had to be declared.
 *
 * <p><b>Why the literals are unescaped by hand.</b> A Java source pattern carries doubled backslashes; taking that
 * text verbatim turns a word class into "a backslash or a w", which silently changes which conditions match and
 * makes the whole guard vacuous.
 */
public class TriggerConditionKeywordOrderTest {

    private static final Path PARSER =
            Path.of("src/main/java/com/laosun/aluminium/trigger/TriggerConditionParser.java");

    private static final Path CONTENT = Path.of("src/main/resources/game");

    private static final String METHOD = "static Condition parseCondition(";

    private static final String OPERATOR_BRANCH = "if (!containsOperator(text))";

    private static final Set<String> CONDITION_KEYS = Set.of("when", "target_when", "prefer");

    /**
     * The two patterns that qualify {@code has_shield} rather than claiming a condition of their own: they are
     * matched against the text AFTER the keyword, so they can only ever co-occur with {@code HAS_SHIELD}.
     */
    private static final Set<String> SHIELD_QUALIFIERS = Set.of("FROM_RULE", "FROM_PROVIDER");

    private static final Pattern CONSTANT_DISPATCH = Pattern.compile("(\\w+)\\.matcher\\(");

    private static final Pattern CONSTANT_DECL =
            Pattern.compile("(?:static\\s+final\\s+Pattern|final\\s+Pattern)\\s+(\\w+)\\s*=");

    private static final Pattern LEADING_KEYWORD = Pattern.compile("^([a-z_]+)");

    /**
     * One keyword family: the branch that must claim it, a condition that only it can claim, the type that parse
     * must answer with, and - where two families share a type - the field that tells them apart.
     */
    private record Family(String branch, String condition, String expectedType, String field, String expectedField) {
    }

    private static final List<Family> FAMILIES = List.of(
            new Family("INLINE_DEBUFF_CLASS", "debuff_class:control", "AppliedDebuffClass", null, null),
            new Family("INLINE_RESOURCE_CHANGED", "resource_changed:char:1513/heat", "ResourceChanged", null, null),
            new Family("STATE_ENDED_KEYWORD", "target state_ended ctrl:frozen", "StateEnded", null, null),
            new Family("STACK_ADDED_KEYWORD", "self stack_added char:1205/charge", "StackAdded", null, null),
            new Family("HAS_STATE", "actor has_state dot:burn", "HasState", null, null),
            new Family("HAS_CID", "any_ally has_cid 1511", "AnyAllyHasCid", null, null),
            new Family("HAS_ADDED_WEAKNESS", "target has_added_weakness", "HasAddedWeakness", null, null),
            new Family("HAS_WEAKNESS", "target has_weakness Fire", "HasWeakness", null, null),
            new Family("HAS_SKILL", "target has_skill ELATION_SKILL", "HasSkill", null, null),
            new Family("SAME_PATH_ALLY", "self has_same_path_ally", "HasSamePathAlly", null, null),
            new Family("HAS_COMPANION_ALLY", "has_companion_ally", "HasCompanionAlly", null, null),
            new Family("IS_COMPANION", "self is_companion", "IsCompanion", null, null),
            new Family("IS_PARTY_FIRST", "self is_party_first", "IsPartyFirst", null, null),
            new Family("IS_OTHER_ALLY", "actor is_other_ally", "IsOtherAlly", null, null),
            new Family("IS_ENEMY", "actor is_enemy", "IsEnemy", null, null),
            new Family("IS_ALLY", "actor is_ally", "IsAlly", null, null),
            new Family("IS_SUMMON", "actor is_summon", "IsSummon", null, null),
            new Family("IS_MY_SUMMON", "actor is_my_summon", "IsMySummon", null, null),
            new Family("IS_PANEL_LESS_SUMMON", "actor is_panel_less_summon", "IsPanelLessSummon", null, null),
            new Family("HAS_PATH", "target has_path elation", "HasPath", null, null),
            new Family("HAS_SHIELD", "self has_shield", "HasShield", "ruleId", ""),
            new Family("FROM_RULE", "target has_shield from_rule skill_shield", "HasShield", "ruleId", "skill_shield"),
            new Family("FROM_PROVIDER", "actor has_shield from_provider self", "HasShield", "provider", "self"),
            new Family("IS_SLOWED", "target is_slowed", "IsSlowed", null, null),
            new Family("IS_DEBUFFED", "target is_debuffed", "IsDebuffed", null, null),
            new Family("IS_CONTROLLED", "target is_controlled", "IsControlled", null, null),
            new Family("DAMAGE_TYPE_IS_KEYWORD", "damage_type_is TALENT", "DamageTypeIs", null, null),
            new Family("IS_OTHER_SAME_ELEMENT", "is_other_same_element_as_self", "IsSameElementAsSelf", "otherOnly", "true"),
            new Family("SHARES_PATH_WITH_AN_ALLY", "shares_path_with_an_ally", "SharesPathWithAnAlly", null, null),
            new Family("IS_SAME_ELEMENT", "target is_same_element_as_self", "IsSameElementAsSelf", "otherOnly", "false"),
            new Family("DEBUFF_ON", "target_debuff:SPEED", "HasDebuffOn", null, null),
            new Family("FROM_SKILL", "from_skill SKILL", "FromSkill", null, null),
            new Family("FROM_CATEGORY", "from_category ULTRA", "FromCategory", null, null)
    );

    private static List<String> parserLines() throws IOException {
        return Files.readAllLines(PARSER);
    }

    private static int methodStart(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(METHOD)) {
                return i;
            }
        }
        return -1;
    }

    private static int methodEnd(List<String> lines, int start) {
        for (int i = start + 1; i < lines.size(); i++) {
            if (lines.get(i).matches("    (?:private |public |protected )?static .*")) {
                return i;
            }
        }
        return lines.size();
    }

    private static int operatorLine(List<String> lines, int start) {
        for (int i = start; i < lines.size(); i++) {
            if (lines.get(i).contains(OPERATOR_BRANCH)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * The literal handed to {@code Pattern.compile} on this text, with Java string escapes resolved. Null when the
     * text holds no compile call.
     */
    private static String compileLiteral(String text) {
        int open = text.indexOf("Pattern.compile(");
        if (open < 0) {
            return null;
        }
        int quote = text.indexOf('"', open);
        if (quote < 0) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        for (int i = quote + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char next = text.charAt(++i);
                out.append(next == 'n' ? '\n' : next == 't' ? '\t' : next == 'r' ? '\r' : next);
            } else if (c == '"') {
                return out.toString();
            } else {
                out.append(c);
            }
        }
        return null;
    }

    /**
     * Every {@code Pattern} constant declared in the file, by name.
     */
    private static Map<String, String> constantPatterns(List<String> lines) {
        Map<String, String> out = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            Matcher decl = CONSTANT_DECL.matcher(lines.get(i));
            if (!decl.find()) {
                continue;
            }
            StringBuilder window = new StringBuilder();
            for (int j = i; j < Math.min(i + 5, lines.size()); j++) {
                window.append(lines.get(j)).append('\n');
            }
            String literal = compileLiteral(window.toString());
            if (literal != null) {
                out.put(decl.group(1), literal);
            }
        }
        return out;
    }

    /**
     * Every keyword family {@code parseCondition} dispatches, by the name this guard uses for it: the constant name,
     * or {@code INLINE_<KEYWORD>} for the two patterns compiled in place.
     */
    private static Map<String, String> dispatchedPatterns(List<String> lines) {
        int start = methodStart(lines);
        Assertions.assertTrue(start >= 0, "TriggerConditionParser no longer declares " + METHOD
                + "; this guard cannot find the method it pins");
        int end = methodEnd(lines, start);
        Map<String, String> constants = constantPatterns(lines);
        Map<String, String> out = new LinkedHashMap<>();
        for (int i = start; i < end; i++) {
            if (!lines.get(i).contains(".matcher(")) {
                continue;
            }
            Matcher named = CONSTANT_DISPATCH.matcher(lines.get(i));
            if (named.find()) {
                String literal = constants.get(named.group(1));
                Assertions.assertNotNull(literal, "the dispatched constant " + named.group(1)
                        + " has no Pattern.compile literal this guard can read");
                out.put(named.group(1), literal);
                continue;
            }
            String literal = null;
            for (int j = i; j >= Math.max(start, i - 3) && literal == null; j--) {
                literal = compileLiteral(lines.get(j));
            }
            Assertions.assertNotNull(literal, "a dispatch site on line " + (i + 1)
                    + " names no constant and carries no Pattern.compile literal");
            Matcher keyword = LEADING_KEYWORD.matcher(literal);
            Assertions.assertTrue(keyword.find(),
                    "cannot name the inline pattern on line " + (i + 1) + ": " + literal);
            out.put("INLINE_" + keyword.group(1).toUpperCase(Locale.ROOT), literal);
        }
        return out;
    }

    private static Set<String> shippedConditions() throws IOException {
        Set<String> out = new TreeSet<>();
        try (Stream<Path> files = Files.walk(CONTENT)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonElement root;
                try {
                    root = JsonParser.parseString(Files.readString(file));
                } catch (RuntimeException unreadable) {
                    continue;
                }
                collectConditions(root, out);
            }
        }
        return out;
    }

    private static void collectConditions(JsonElement element, Set<String> out) {
        if (element.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                if (CONDITION_KEYS.contains(entry.getKey()) && entry.getValue().isJsonArray()) {
                    for (JsonElement item : entry.getValue().getAsJsonArray()) {
                        if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) {
                            out.add(item.getAsString());
                        }
                    }
                }
                collectConditions(entry.getValue(), out);
            }
        } else if (element.isJsonArray()) {
            for (JsonElement item : element.getAsJsonArray()) {
                collectConditions(item, out);
            }
        }
    }

    private static Object readField(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot read " + name + " on " + target.getClass(), e);
        }
    }

    /**
     * Layer 1. Each family is claimed by its own branch, asserted on the parse rather than on the source: a branch
     * moved below the operator line turns its condition into "not a known shorthand" and fails here.
     */
    @Test
    public void everyKeywordFamilyIsClaimedByItsOwnBranch() {
        TriggerSpec spec = TriggerSpecs.rule("DEALING_DAMAGE", null);
        for (Family family : FAMILIES) {
            Object parsed;
            try {
                parsed = TriggerConditionParser.parseCondition(family.condition(), spec);
            } catch (RuntimeException thrown) {
                Assertions.fail("the condition " + family.condition() + " is no longer claimed by " + family.branch()
                        + ": " + thrown.getMessage());
                return;
            }
            Assertions.assertEquals(family.expectedType(), parsed.getClass().getSimpleName(),
                    "the condition " + family.condition() + " must be claimed by " + family.branch()
                            + " and answer " + family.expectedType());
            if (family.field() != null) {
                Assertions.assertEquals(family.expectedField(), String.valueOf(readField(parsed, family.field())),
                        "the condition " + family.condition() + " must carry " + family.field() + " = "
                                + family.expectedField() + ", which is what tells it from the family sharing its type");
            }
        }
    }

    /**
     * Layer 2. No dispatch site sits below the operator branch - the order the parser's own comments describe.
     */
    @Test
    public void noKeywordBranchSitsBelowTheOperatorBranch() throws Exception {
        List<String> lines = parserLines();
        int start = methodStart(lines);
        Assertions.assertTrue(start >= 0, "TriggerConditionParser no longer declares " + METHOD);
        int operator = operatorLine(lines, start);
        Assertions.assertTrue(operator > start, "parseCondition no longer has " + OPERATOR_BRANCH
                + "; this guard has no boundary to pin");
        int end = methodEnd(lines, start);
        Assertions.assertTrue(end > operator, "the end of the method was not found after the operator branch, so a dispatch site below it could not be seen");
        int above = 0;
        for (int i = start; i < operator; i++) {
            if (lines.get(i).contains(".matcher(")) {
                above++;
            }
        }
        int below = 0;
        for (int i = operator; i < end; i++) {
            if (lines.get(i).contains(".matcher(")) {
                below++;
            }
        }
        Assertions.assertEquals(0, below, "a keyword branch now sits BELOW the operator branch, so its conditions fall through to the operator path instead of being claimed");
        Assertions.assertTrue(above > 0, "no dispatch site was found above the operator branch; this guard is vacuous");
    }

    /**
     * Layer 3. The families the source dispatches are exactly the families this guard pins, both directions: a new
     * branch that arrives without an entry here is claimed by nothing, and an entry whose branch is gone would pin
     * a spelling the parser no longer reads.
     */
    @Test
    public void theSourceDispatchesExactlyTheFamiliesThisGuardPins() throws Exception {
        Set<String> dispatched = new TreeSet<>(dispatchedPatterns(parserLines()).keySet());
        Set<String> pinned = new TreeSet<>();
        for (Family family : FAMILIES) {
            pinned.add(family.branch());
        }
        Set<String> onlyInSource = new TreeSet<>(dispatched);
        onlyInSource.removeAll(pinned);
        Set<String> onlyInGuard = new TreeSet<>(pinned);
        onlyInGuard.removeAll(dispatched);
        Assertions.assertTrue(onlyInSource.isEmpty(),
                "these keyword families are dispatched by parseCondition but this guard pins none of them, so a reorder of them would go unseen: " + onlyInSource);
        Assertions.assertTrue(onlyInGuard.isEmpty(),
                "this guard pins families parseCondition no longer dispatches: " + onlyInGuard);
    }

    /**
     * Layer 4. No shipped condition is claimed by two independent families, which is why the order among the
     * families carries no meaning and layer 1 is enough to pin the chain.
     */
    @Test
    public void noShippedConditionIsClaimedByTwoKeywordFamilies() throws Exception {
        Map<String, Pattern> families = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : dispatchedPatterns(parserLines()).entrySet()) {
            families.put(entry.getKey(), Pattern.compile(entry.getValue(), Pattern.CASE_INSENSITIVE));
        }
        Set<String> conditions = shippedConditions();
        Assertions.assertTrue(conditions.size() >= 400, "read only " + conditions.size()
                + " distinct conditions from " + CONTENT + "; this guard would be vacuous");
        int claimed = 0;
        for (String condition : conditions) {
            Set<String> hits = new TreeSet<>();
            for (Map.Entry<String, Pattern> family : families.entrySet()) {
                if (family.getValue().matcher(condition).find()) {
                    hits.add(family.getKey());
                }
            }
            if (hits.isEmpty()) {
                continue;
            }
            claimed++;
            Set<String> independent = new TreeSet<>(hits);
            independent.removeAll(SHIELD_QUALIFIERS);
            Assertions.assertTrue(independent.size() <= 1, "the condition " + condition + " is claimed by " + hits
                    + ", so the order of those branches decides what this rule means - resolve the overlap or state which branch owns the spelling");
        }
        Assertions.assertTrue(claimed >= 150, "only " + claimed + " shipped conditions matched any keyword family; this guard would be vacuous");
    }
}
