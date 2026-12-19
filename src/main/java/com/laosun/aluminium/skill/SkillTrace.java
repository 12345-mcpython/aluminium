package com.laosun.aluminium.skill;

import com.laosun.aluminium.model.DoubleValue;
import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.utils.AttributeBuilder;

import java.util.*;

import static com.laosun.aluminium.content.Constant.PERCENT_TO_BASE;

/**
 * A node in a character's skill trace tree (a trace node).
 *
 * <p>Each trace node may grant an attribute bonus. The tree is built from raw
 * {@link com.laosun.aluminium.model.SkillTraceData} beans with parent-child relationships
 * determined by {@code prevTrace} references. The tree is constructed once per character
 * and cached for subsequent use.
 *
 * <p>Supported operations:
 * <ul>
 *   <li>{@link #init(int)} - builds (or returns cached) the trace tree for a character</li>
 *   <li>{@link #sumAttributes(List)} - DFS-sums all attribute bonuses in the tree</li>
 *   <li>{@link #appendTo(List, AttributeBuilder)} - applies summed bonuses as modifiers</li>
 *   <li>{@link #printTree(List)} - prints the tree structure for debugging</li>
 * </ul>
 */
public final class SkillTrace {
    /**
     * Exported enhanced trace rows keep the raw table's {@code EnhancedID = 1} generation: their ids are the original
     * ids plus 10,000,000. The largest original trace id in {@code skill_traces.json} is below this floor.
     */
    private static final int ENHANCED_TRACE_ID_FLOOR = 10_000_000;

    /**
     * Cache of built trace trees, keyed by character ID.
     */
    private static final Map<Integer, List<SkillTrace>> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Unique trace ID within the character's tree.
     */
    public int traceId;
    /**
     * Type string (e.g. "atk", "hp", "def").
     */
    public String traceType;
    /**
     * Optional attribute bonus granted by this node.
     */
    public com.laosun.aluminium.model.SkillTraceData.Attribute attribute;
    /**
     * Whether this node is a root (has no parent).
     */
    public boolean root = false;
    /**
     * Child nodes in the tree.
     */
    public List<SkillTrace> children;
    /**
     * Parent node, or null if this is a root.
     */
    public SkillTrace parent;

    public SkillTrace() {
        this.children = new ArrayList<>();
    }

    /**
     * Builds (or returns from cache) the trace tree for a character.
     *
     * <p>The tree is constructed from the raw bean data loaded in
     * {@link GameData#skillTraces()}. Nodes with no prerequisites become roots.
     * Results are cached per character ID since the tree never changes.
     *
     * @param cid the character ID
     * @return the list of root trace nodes, or an empty list if none found
     */
    public static List<SkillTrace> init(int cid) {
        return CACHE.computeIfAbsent(cid, unused -> buildTree(GameData.DEFAULT.skillTraces(), cid));
    }

    /**
     * Builds the trace tree from a chosen trace table (no static cache).
     *
     * @param traces the trace table
     * @param cid    the character id
     * @return the root nodes, or an empty list
     */
    public static List<SkillTrace> init(Map<Integer, List<com.laosun.aluminium.model.SkillTraceData>> traces, int cid) {
        return buildTree(traces, cid);
    }

    private static List<SkillTrace> buildTree(
            Map<Integer, List<com.laosun.aluminium.model.SkillTraceData>> traces, int cid) {
        List<com.laosun.aluminium.model.SkillTraceData> beanList = traces.get(cid);
        if (beanList == null || beanList.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        // The exported trace table keeps BOTH the original and the enhanced copy of every node for a character who
        // has a current (强化后) version. The raw table marks the latter with EnhancedID = 1 and its exported ids are
        // the original id + 10_000_000; the project models the current version, so when both sets are present only
        // the enhanced set is active. Summing both would double every stat node (and for 1004 would grant both the
        // original ATK% rows and the enhanced Effect Hit Rate rows at once).
        boolean hasEnhancedCopy = beanList.stream()
                .anyMatch(bean -> bean.traceId() >= ENHANCED_TRACE_ID_FLOOR);
        if (hasEnhancedCopy) {
            beanList = beanList.stream()
                    .filter(bean -> bean.traceId() >= ENHANCED_TRACE_ID_FLOOR)
                    .toList();
        }

        java.util.Map<Integer, SkillTrace> nodeMap = new java.util.HashMap<>();

        for (com.laosun.aluminium.model.SkillTraceData bean : beanList) {
            SkillTrace node = new SkillTrace();
            node.traceId = bean.traceId();
            node.traceType = bean.traceType();
            node.attribute = bean.attribute();
            node.root = false;
            node.parent = null;
            nodeMap.put(node.traceId, node);
        }

        for (com.laosun.aluminium.model.SkillTraceData bean : beanList) {
            int traceId = bean.traceId();
            SkillTrace node = nodeMap.get(traceId);
            List<Integer> preIds = bean.prevTrace();

            if (preIds == null || preIds.isEmpty()) {
                node.root = true;
            } else {
                int parentId = preIds.getFirst();
                SkillTrace parent = nodeMap.get(parentId);
                if (parent != null) {
                    parent.children.add(node);
                    node.parent = parent;
                    node.root = false;
                } else {
                    node.root = true;
                }
            }
        }

        java.util.List<SkillTrace> roots = new java.util.ArrayList<>();
        for (SkillTrace node : nodeMap.values()) {
            if (node.root) {
                roots.add(node);
            }
        }
        return roots;
    }

    /**
     * Prints the trace tree to stdout.
     *
     * @param roots the root nodes to print
     */
    public static void printTree(List<SkillTrace> roots) {
        if (roots == null || roots.isEmpty()) {
            System.out.println("(NO TRACES)");
            return;
        }
        for (int i = 0; i < roots.size(); i++) {
            if (i > 0) System.out.println();
            System.out.print(roots.get(i).toTreeString());
        }
    }

    /**
     * Sums all attribute bonuses across the entire trace tree (DFS traversal).
     *
     * @param roots the root nodes to traverse
     * @return a map from attribute type to total bonus value
     */
    public static Map<AttributeType, Double> sumAttributes(List<SkillTrace> roots) {
        Map<AttributeType, Double> total = new HashMap<>();
        if (roots == null || roots.isEmpty()) {
            return total;
        }

        Deque<SkillTrace> stack = new ArrayDeque<>(roots);

        while (!stack.isEmpty()) {
            SkillTrace node = stack.pop();
            if (node.attribute != null) {
                AttributeType type = node.attribute.name();
                double value = node.attribute.value();
                total.merge(type, value, Double::sum);
            }
            if (node.children != null && !node.children.isEmpty()) {
                stack.addAll(node.children);
            }
        }
        return total;
    }

    /**
     * Sums all trace attributes and appends them as modifiers to the builder.
     *
     * @param roots   the root nodes to traverse
     * @param builder the attribute builder to append to
     */
    public static void appendTo(List<SkillTrace> roots, AttributeBuilder builder) {
        Map<AttributeType, Double> total = sumAttributes(roots);
        for (Map.Entry<AttributeType, Double> entry : total.entrySet()) {
            if (PERCENT_TO_BASE.containsKey(entry.getKey())) {
                builder.addPercent(entry.getKey(), entry.getValue(), DoubleValue.Modifier.ModifierSource.SKILL_TRACE);
            } else {
                if (entry.getKey().isPercent) {
                    builder.addPercentPoint(entry.getKey(), entry.getValue(), DoubleValue.Modifier.ModifierSource.SKILL_TRACE);
                } else {
                    builder.addPure(entry.getKey(), entry.getValue(), DoubleValue.Modifier.ModifierSource.SKILL_TRACE);
                }
            }
        }
    }

    @Override
    public String toString() {
        Integer parentId = (parent != null) ? parent.traceId : null;
        return String.format("SkillTrace{id=%d, type='%s', attr=%s, root=%s, parentId=%s, childrenCount=%d}",
                traceId, traceType, attribute, root, parentId, children != null ? children.size() : 0);
    }

    /**
     * Returns a formatted tree representation (ASCII art).
     *
     * @return multi-line tree string
     */
    public String toTreeString() {
        return toTreeString("", true);
    }

    private String toTreeString(String prefix, boolean isTail) {
        StringBuilder sb = new StringBuilder();
        sb.append(prefix)
                .append(isTail ? "|___" : "|---")
                .append("[").append(traceId).append("]")
                .append(" (").append(traceType).append(")")
                .append(root ? " [ROOT]" : "")
                .append("\n");

        if (children != null && !children.isEmpty()) {
            for (int i = 0; i < children.size(); i++) {
                SkillTrace child = children.get(i);
                boolean lastChild = (i == children.size() - 1);
                sb.append(child.toTreeString(prefix + (isTail ? "    " : "│   "), lastChild));
            }
        }
        return sb.toString();
    }

}
