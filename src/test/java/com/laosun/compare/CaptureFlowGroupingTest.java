package com.laosun.compare;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The cast_index payload fixes three grouping mistakes the old adjacency grouping could not survive:
 * one cast whose game attack-type label alternates (Ultimate / Elation) must stay one cast row; a
 * Follow-Up instance is rule-delivered and not a cast of its own; and a True companion belongs to the
 * cast_index that delivered it, not to the oldest pending hit of some earlier cast.
 */
public class CaptureFlowGroupingTest {

    @Test
    public void oneCastWhoseAttackTypeAlternatesStaysOneCastRow() {
        JsonArray events = new JsonArray();
        events.add(event(7, 1505, "Ultimate", 3, 150503, 10, 1, 100));
        events.add(event(7, 1505, "Elation", 14, 150503, 20, 1, 100));
        events.add(event(7, 1505, "Ultimate", 3, 150503, 30, 1, 100));
        events.add(event(7, 1505, "Follow-Up", 9, 150503, 5, 1, 100));

        List<CaptureFlow.Cast> flow = CaptureFlow.group(events);
        List<CaptureFlow.Cast> casts = flow.stream().filter(c -> "cast".equals(c.classification())).toList();
        Assertions.assertEquals(1, casts.size(),
                "Ultimate / Elation / Ultimate are one skill row of one cast, not three casts named the same");
        Assertions.assertEquals(7, casts.get(0).index());
        Assertions.assertEquals("Ultimate", casts.get(0).kind(), "the first label names the cast");
        Assertions.assertEquals(3, casts.get(0).hits(), "all three own hits are counted in the cast row");

        Assertions.assertEquals(1, flow.stream().filter(c -> "derived".equals(c.classification())).count(),
                "the Follow-Up instance is rule-delivered damage, not a second cast of the same index");
        Assertions.assertEquals(4, flow.stream().mapToInt(CaptureFlow.Cast::covered).sum(),
                "every event is accounted for exactly once");
    }

    @Test
    public void aTrueCompanionIsPairedWithinItsOwnCastIndex() {
        JsonArray events = new JsonArray();
        events.add(event(14, 1505, "Technique", 7, 150507, 100, 1, 100));
        events.add(event(5, 1511, "Elation", 14, 151120, 10, 1, 100));
        events.add(event(5, 1511, "True", 13, 151120, 50, 1, 100));
        events.add(event(14, 1505, "True", 13, 150507, 7, 1, 100));

        List<CaptureFlow.Cast> flow = CaptureFlow.group(events);
        CaptureFlow.Cast technique = flow.stream().filter(c -> c.index() == 14 && "cast".equals(c.classification()))
                .findFirst().orElseThrow();
        CaptureFlow.Cast elation = flow.stream().filter(c -> c.index() == 5 && "cast".equals(c.classification()))
                .findFirst().orElseThrow();

        Assertions.assertEquals(7, technique.companion(), 1e-9,
                "cast 14's True rider is its own, not the earlier cast's");
        Assertions.assertEquals(50, elation.companion(), 1e-9,
                "cast 5's True rider belongs to cast 5 although cast 14 was recorded first");
        Assertions.assertEquals(4, flow.stream().mapToInt(CaptureFlow.Cast::covered).sum());
    }

    private static JsonObject event(int cast, long actor, String type, int attackType, long skillId,
                                    double raw, long targetUid, double targetMaxHp) {
        JsonObject attacker = new JsonObject();
        attacker.addProperty("uid", actor);
        JsonObject target = new JsonObject();
        target.addProperty("uid", targetUid);
        JsonObject zones = new JsonObject();
        zones.addProperty("attack_type", attackType);
        zones.addProperty("raw_damage_before_modifiers", raw);
        zones.addProperty("target_max_hp", targetMaxHp);
        JsonObject event = new JsonObject();
        event.addProperty("cast_index", cast);
        event.addProperty("type", type);
        event.addProperty("skill_id", skillId);
        event.addProperty("skill_level", 10);
        event.addProperty("damage", raw);
        event.add("attacker", attacker);
        event.add("target", target);
        event.add("zones", zones);
        return event;
    }
}
