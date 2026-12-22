package com.gamergaming.taczweaponblueprints.progression;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class PlayerGridAccessTest {
    @Test void deniedRecipeRefreshesOnGrantAndRemovalWithoutScanningEachTick() {
        var known = new HashSet<String>();
        var scans = new AtomicInteger();
        var denied = PlayerGridAccess.BookWatch.<String>capture(true,null,() -> {
            scans.incrementAndGet();
            return "compass";
        },known::contains);
        known.add("other");
        for (int tick = 0; tick < 100; tick++) assertTrue(denied.unchanged(true,known::contains));
        assertEquals(1,scans.get());
        known.add("compass");
        assertFalse(denied.unchanged(true,known::contains));
        var allowed = PlayerGridAccess.BookWatch.capture(true,"compass",() -> fail("Already matched"),known::contains);
        assertTrue(allowed.unchanged(true,known::contains));
        known.clear();
        assertFalse(allowed.unchanged(true,known::contains));
    }

    @Test void unrestrictedAndUnmatchedGridsIgnoreUnrelatedUnlocksButDetectRuleChanges() {
        var normal = PlayerGridAccess.BookWatch.capture(false,null,() -> fail("Unlimited"),key -> fail());
        var noMatch = PlayerGridAccess.BookWatch.capture(true,null,() -> null,key -> fail());
        assertTrue(normal.unchanged(false,key -> fail()));
        assertFalse(normal.unchanged(true,key -> fail()));
        assertTrue(noMatch.unchanged(true,key -> fail()));
        assertFalse(noMatch.unchanged(false,key -> fail()));
    }
}
