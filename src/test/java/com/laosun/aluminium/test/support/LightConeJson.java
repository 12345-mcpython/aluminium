package com.laosun.aluminium.test.support;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * The light-cone JSON a judge reads when the clause it pins is a SHAPE rather than a behaviour: the rule's {@code when},
 * an effect's {@code percent}, a {@code max_stacks} - things that are invisible in a panel.
 *
 * <p><b>Why this is a shared helper, measured.</b> 19 of the 29 {@code LightConeAuditBatch*} judges carried their own private
 * reader, and the same two bodies - "the rule with this id in the cone's rank-1 array" and "how many rules that array
 * holds" - were written out 12 and 8 times respectively. A reader copied per file is a reader that drifts per file, so the
 * shapes live here once and the judges call them.
 *
 * <p><b>What this class does NOT do.</b> It does not interpret what it reads. A judge that wants "the actor condition" out
 * of a rule's {@code when} array still walks that array itself, because what counts as the actor condition is that judge's
 * premise.
 */
public final class LightConeJson {

    private LightConeJson() {
    }

    /**
     * Any classpath resource as a JSON object.
     */
    public static JsonObject read(String path) {
        try (InputStream stream = LightConeJson.class.getResourceAsStream(path)) {
            Assertions.assertNotNull(stream, "missing resource " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /**
     * The whole cone file.
     */
    public static JsonObject root(int cone) {
        try (InputStream stream = LightConeJson.class.getResourceAsStream("/game/light_cones/" + cone + ".json")) {
            Assertions.assertNotNull(stream, "missing cone " + cone);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /**
     * The cone's rank-1 rule array.
     */
    public static JsonArray all(int cone) {
        return root(cone).getAsJsonArray("1");
    }

    /**
     * How many rules the cone's rank-1 array holds.
     */
    public static int rules(int cone) {
        return all(cone).size();
    }

    /**
     * The same count, under the name the judges that only ever asked for a count used.
     */
    public static int ruleCount(int cone) {
        return rules(cone);
    }

    /**
     * The rank-1 rule carrying this id.
     */
    public static JsonObject rule(int cone, String id) {
        for (JsonElement each : all(cone)) {
            JsonObject candidate = each.getAsJsonObject();
            if (id.equals(candidate.get("id").getAsString())) {
                return candidate;
            }
        }
        throw new AssertionError("no rule " + id);
    }

    /**
     * The rule carrying this id, in the array this level names - for a judge that reads a rank other than 1.
     */
    public static JsonObject read(int cone, String level, String id) {
        String path = "/game/light_cones/" + cone + ".json";
        try (InputStream stream = LightConeJson.class.getResourceAsStream(path)) {
            Assertions.assertNotNull(stream, "missing resource " + path);
            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement each : root.getAsJsonArray(level)) {
                JsonObject candidate = each.getAsJsonObject();
                if (id.equals(candidate.get("id").getAsString())) {
                    return candidate;
                }
            }
            throw new AssertionError("no rule " + id + " in " + path);
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /**
     * The first effect of the cone's first rank-1 rule.
     */
    public static JsonObject effect(int cone) {
        return all(cone).get(0).getAsJsonObject().getAsJsonArray("do").get(0).getAsJsonObject();
    }

    /**
     * One effect, by index, of the rank-1 rule carrying this id.
     */
    public static JsonObject effect(int cone, String id, int index) {
        return rule(cone, id).getAsJsonArray("do").get(index).getAsJsonObject();
    }
}
