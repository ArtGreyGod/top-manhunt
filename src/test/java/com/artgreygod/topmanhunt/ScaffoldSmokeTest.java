package com.artgreygod.topmanhunt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScaffoldSmokeTest {
    @Test
    void modMetadataConstantsAreValid() {
        assertEquals("top-manhunt", TopManhuntMod.MOD_ID);
        assertTrue(TopManhuntMod.PROTOCOL_VERSION >= 1);
    }
}
