package com.laosun.aluminium.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * {@code performance_order} at LOAD time: the 参演编号 a character file may declare in its header, and the shapes the
 * loader refuses rather than reads as a number.
 *
 * <p><b>Why the refusal half is the load-bearing one.</b> The two condition variables
 * ({@code self_performance_order} / {@code actor_performance_order}) answer {@code NaN} for a unit that declares
 * none, so that 「参演编号小于绯英的队友」 cannot be satisfied by a unit with no number at all. That convention only
 * works if 「no number」 has exactly ONE spelling - absence - and every other shape is refused loudly here. A file
 * that wrote {@code 0} would otherwise read as "no number" while looking like a declared one, and a fraction
 * ({@code 146.5}) would put a unit before another in an order the game never printed.
 *
 * <p>The reader is package-visible on purpose: this judge lives in {@code com.laosun.aluminium.data} so it can pin
 * the refusal without widening the loader's public surface.
 */
public class PerformanceOrderDeclarationTest {

    private static final int CID = 1505;

    private static JsonObject root(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    @Test
    public void aDeclaredNumberIsRead() {
        Assertions.assertEquals(146, TriggerTables.performanceOrderOf(root("{\"performance_order\": 146}"), CID),
                "a declared 参演编号 is the number the file states");
    }

    @Test
    public void aFileThatStatesNoneReadsZero() {
        Assertions.assertEquals(0, TriggerTables.performanceOrderOf(root("{}"), CID),
                "a file that declares no number reads 0 (= none), which the conditions read as NaN");
        Assertions.assertEquals(0, TriggerTables.performanceOrderOf(root("{\"performance_order\": null}"), CID),
                "an explicit null is the same absence");
    }

    @Test
    public void aNumberThatIsNotANumberIsRefused() {
        IllegalArgumentException error = Assertions.assertThrows(IllegalArgumentException.class,
                () -> TriggerTables.performanceOrderOf(root("{\"performance_order\": \"146\"}"), CID));
        System.out.println("[performance-order] string refused: " + error.getMessage());
        Assertions.assertTrue(error.getMessage().contains("must be a whole number"),
                "the message says the shape is wrong, not that the number is out of range");
    }

    @Test
    public void zeroIsRefusedBecauseItWouldReadAsNoNumber() {
        IllegalArgumentException error = Assertions.assertThrows(IllegalArgumentException.class,
                () -> TriggerTables.performanceOrderOf(root("{\"performance_order\": 0}"), CID));
        System.out.println("[performance-order] zero refused: " + error.getMessage());
        Assertions.assertTrue(error.getMessage().contains("positive whole number"),
                "0 is refused: it is the loader's own spelling of \"no number\", so a file stating it would be read as absent");
    }

    @Test
    public void aNegativeNumberIsRefused() {
        IllegalArgumentException error = Assertions.assertThrows(IllegalArgumentException.class,
                () -> TriggerTables.performanceOrderOf(root("{\"performance_order\": -3}"), CID));
        Assertions.assertTrue(error.getMessage().contains("positive whole number"),
                "a negative order would be before everybody");
    }

    @Test
    public void aFractionIsRefused() {
        IllegalArgumentException error = Assertions.assertThrows(IllegalArgumentException.class,
                () -> TriggerTables.performanceOrderOf(root("{\"performance_order\": 146.5}"), CID));
        Assertions.assertTrue(error.getMessage().contains("positive whole number"),
                "the corpus prints whole numbers only; a fraction is an order nobody can be before");
    }

    /**
     * The same reader, through the public {@link TriggerTables#performanceOrder(int)}: a character whose file declares
     * no number answers 0.
     *
     * <p>⚠ Deliberately NOT the shipped Elation numbers (1505's 146 and friends): those are a fact about CONTENT and are
     * pinned by {@code EvanesciaPerformanceOrderTest}, so this judge stays true of the loader alone.
     */
    @Test
    public void aCharacterWhoseFileDeclaresNoneAnswersZero() {
        Assertions.assertEquals(0, TriggerTables.performanceOrder(1102),
                "a character that is not an Elation one declares none, and 0 is the loader's one spelling of \"none\"");
    }
}
