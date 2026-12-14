package com.laosun.aluminium.test.content.memosprites;

import com.laosun.aluminium.data.Memosprites;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Two directories are two questions, so they are two cache entries.
 *
 * <p><b>What this catches.</b> The loader caches by owner so a second lookup does not hit the classpath twice. The
 * two-argument lookup takes the directory as an argument, so the directory has to take part in the key: keyed by the
 * owner alone, whichever lookup ran first decided the answer for the other. A miss in one directory then hid the file
 * in the other, and a hit in one directory answered the other.
 */
public class MemospriteDirectoryCacheTest {

    /** The owner of {@code game/memosprites/1402.json}. */
    private static final int OWNER = 1402;

    /** A directory that does not exist, so a lookup against it always answers none. */
    private static final String ABSENT = "a-directory-that-does-not-exist";

    @Test
    public void aMissInOneDirectoryDoesNotHideTheFileInTheOther() {
        Memosprites.clearCache();
        Assertions.assertNull(Memosprites.of(OWNER, ABSENT), "precondition: that directory holds nothing");
        Assertions.assertNotNull(Memosprites.of(OWNER),
                "the memosprite lookup is a different question and must still find the file");
    }

    @Test
    public void aHitInOneDirectoryDoesNotAnswerTheOther() {
        Memosprites.clearCache();
        Assertions.assertNotNull(Memosprites.of(OWNER), "precondition: the memosprite file loads");
        Assertions.assertNull(Memosprites.of(OWNER, ABSENT),
                "the other directory must not be answered with a memosprite spec");
    }
}
