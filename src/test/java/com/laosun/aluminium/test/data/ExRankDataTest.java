package com.laosun.aluminium.test.data;

import com.laosun.aluminium.data.ExRanks;
import com.laosun.aluminium.utils.CharacterFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The generated 奇缘星魂 table exists separately from ordinary Eidolons, carries all three
 * 4.7 rows with their text/parameters/costs, and cannot be worn by a character that has none.
 */
public class ExRankDataTest {

    @Test
    public void theThreeExRanksAreReadFromTheirOwnTable() {
        Assertions.assertEquals(3, ExRanks.all().size());
        Assertions.assertEquals(120401, ExRanks.of(1204).rankId());
        Assertions.assertEquals(121301, ExRanks.of(1213).rankId());
        Assertions.assertEquals(130801, ExRanks.of(1308).rankId());
        Assertions.assertEquals("万钧入盏，风静灯明", ExRanks.of(1204).name().chinese());
        Assertions.assertEquals("沧溟间，月落潮平", ExRanks.of(1213).name().chinese());
        Assertions.assertEquals("虚隙一顾…枯骨眠霜", ExRanks.of(1308).name().chinese());
        Assertions.assertEquals(List.of(1.0, 2.4, 6.0, 12.0, 4.0, 20.0), ExRanks.of(1204).param());
        Assertions.assertEquals(List.of(5.0, 5.0, 1.0, 2.4, 1.0, 3.0), ExRanks.of(1213).param());
        Assertions.assertEquals(List.of(3.0, 1.0, 1.0, 0.8), ExRanks.of(1308).param());
        Assertions.assertEquals(131204, ExRanks.of(1204).costItemId());
        Assertions.assertEquals(131213, ExRanks.of(1213).costItemId());
        Assertions.assertEquals(131308, ExRanks.of(1308).costItemId());
        Assertions.assertEquals("Avatar_JingYuan_00_ExRank01", ExRanks.of(1204).abilities().getFirst());
    }

    @Test
    public void equippingAnExRankThatDoesNotExistIsRefused() {
        Assertions.assertFalse(ExRanks.exists(1001));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> CharacterFactory.create(1001, 80, true, null, null, 0, true),
                "a character without a 奇缘星魂 row cannot silently equip nothing");
    }
}
