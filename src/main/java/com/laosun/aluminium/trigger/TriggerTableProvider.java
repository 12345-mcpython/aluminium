package com.laosun.aluminium.trigger;

/**
 * Supplies a character's trigger table.
 *
 * <p>The production implementation is the classpath loader; a test or a different content pack can
 * supply its own without touching the static cache in {@code TriggerTables}.
 */
@FunctionalInterface
public interface TriggerTableProvider {

    /**
     * @param cid the character id
     * @return the table, never {@code null}
     */
    TriggerTable of(int cid);

    /**
     * The slot → base level map the character's file declares (「文档的数字引的是第几行」).
     *
     * <p>A {@code default} on purpose: a provider that only knows rules (a test fixture, a different content pack) keeps
     * compiling, and "no levels declared" is the same answer as "every slot at level 1" for a character with no file.
     *
     * @param cid the character id
     * @return the declared levels by slot, never {@code null}
     */
    default java.util.Map<com.laosun.aluminium.enums.SkillType, Integer> skillLevels(int cid) {
        return java.util.Map.of();
    }
}
