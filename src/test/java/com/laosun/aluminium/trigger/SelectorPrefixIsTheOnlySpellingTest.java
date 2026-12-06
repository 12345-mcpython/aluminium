package com.laosun.aluminium.trigger;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * {@link SelectorPrefix} is the only place a trigger prefix is spelled in <b>code</b>.
 *
 * <p><b>Why this exists.</b> Gathering the thirty declarations into one table removed the second copy of each
 * value, and the remaining copy was not in a declaration at all: measured while doing it, twenty-eight raw
 * literals across five files still spelled the same values in {@code startsWith} / {@code substring} /
 * concatenation positions. Every one of those is a place a renamed prefix would keep working with the OLD
 * spelling - a silent mismatch, not a compile error. This guard is what turns the cleanup into a constraint.
 *
 * <p><b>What counts as a violation.</b> A string literal in {@code src/main/java}, outside {@code SelectorPrefix}
 * itself, whose content <b>equals</b> a prefix value or <b>starts with</b> one. Equal is the bare
 * {@code "self_stacks:"}; starts-with is the {@code "self_attr:" + name} shape and the literal that carries a
 * parameter behind it.
 *
 * <p><b>What deliberately does not count.</b> Comments and Javadoc are stripped before the scan, so a
 * {@code {@code self_attr:ATTACK}} example in a doc comment is documentation, not a second spelling. A literal
 * that merely QUOTES a spelling in the middle of an error message ({@code "a scale is \"self_attr:...\""}) is
 * prose and is left alone as well: it is not parsed, so a stale one is a documentation defect rather than a
 * wrong number. Measured when this guard was written, that prose is the larger half of what remains.
 *
 * <p><b>Why the floor exists.</b> Both sides are read from the same table, so an emptied
 * {@code SelectorPrefix} would leave the scan comparing nothing against nothing.
 */
public class SelectorPrefixIsTheOnlySpellingTest {

    private static final Path MAIN = Path.of("src", "main", "java");
    private static final String TABLE = "SelectorPrefix.java";
    /** The table holds thirty today; a floor well under that still catches an emptied or halved table. */
    private static final int FEWEST_PREFIXES = 25;

    @Test
    public void noCodeLiteralSpellsAPrefix() throws IOException {
        Map<String, String> values = prefixValues();
        List<String> problems = new ArrayList<>();
        int literals = 0;
        try (Stream<Path> paths = Files.walk(MAIN)) {
            for (Path path : paths.filter(candidate -> candidate.toString().endsWith(".java")).sorted().toList()) {
                if (path.getFileName().toString().equals(TABLE)) {
                    continue;
                }
                for (String literal : codeLiterals(Files.readString(path, StandardCharsets.UTF_8))) {
                    literals++;
                    for (Map.Entry<String, String> entry : values.entrySet()) {
                        String value = entry.getValue();
                        if (literal.equals(value) || literal.startsWith(value)) {
                            problems.add(MAIN.relativize(path) + " spells \"" + value + "\" as a literal ("
                                    + entry.getKey() + "): \"" + literal + "\"");
                        }
                    }
                }
            }
        }
        System.out.println("[selector-prefix] prefixes=" + values.size() + " codeLiterals=" + literals);
        Assertions.assertTrue(problems.isEmpty(),
                "a prefix must be read from SelectorPrefix, never re-spelled in code:\n  "
                        + String.join("\n  ", problems));
    }

    @Test
    public void theTableStillDeclaresThePrefixes() {
        Map<String, String> values = prefixValues();
        Assertions.assertTrue(values.size() >= FEWEST_PREFIXES,
                "SelectorPrefix declares only " + values.size() + " prefixes: " + new TreeSet<>(values.keySet()));
        Assertions.assertEquals(values.size(), new TreeSet<>(values.values()).size(),
                "two constants hold the same value, so one of them is dead: " + values);
    }

    // ==================================================================

    /** @return constant name to value, read from the table itself so this guard holds no second list */
    private static Map<String, String> prefixValues() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Field field : SelectorPrefix.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class
                    || !field.getName().endsWith("_PREFIX")) {
                continue;
            }
            field.setAccessible(true);
            try {
                out.put(field.getName(), (String) field.get(null));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("cannot read " + field.getName(), e);
            }
        }
        return out;
    }

    /**
     * Every double-quoted literal in the source, with line comments, block comments and character literals
     * removed first - so a spelling inside Javadoc or a {@code //} note is not mistaken for code.
     *
     * <p>Escapes are kept as written rather than decoded: no prefix value contains a backslash, so a literal
     * that spelled one through an escape would slip past, and nobody writes a prefix that way. The project
     * uses no text blocks, so a triple quote cannot confuse the scan.
     *
     * @return the raw content of each literal, in source order
     */
    private static List<String> codeLiterals(String source) {
        List<String> out = new ArrayList<>();
        int i = 0;
        int n = source.length();
        while (i < n) {
            char c = source.charAt(i);
            if (c == '/' && i + 1 < n && source.charAt(i + 1) == '/') {
                while (i < n && source.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && i + 1 < n && source.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < n && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) {
                    i++;
                }
                i += 2;
            } else if (c == '"') {
                i++;
                StringBuilder body = new StringBuilder();
                while (i < n && source.charAt(i) != '"') {
                    if (source.charAt(i) == '\\' && i + 1 < n) {
                        body.append(source.charAt(i)).append(source.charAt(i + 1));
                        i += 2;
                    } else {
                        body.append(source.charAt(i));
                        i++;
                    }
                }
                i++;
                out.add(body.toString());
            } else if (c == '\'') {
                i++;
                while (i < n && source.charAt(i) != '\'') {
                    if (source.charAt(i) == '\\' && i + 1 < n) {
                        i++;
                    }
                    i++;
                }
                i++;
            } else {
                i++;
            }
        }
        return out;
    }
}
