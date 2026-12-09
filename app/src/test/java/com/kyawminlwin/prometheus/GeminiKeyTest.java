package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public final class GeminiKeyTest {
    private static final String BODY = "synthetic-test-value_0123456789012345";

    @Test
    public void acceptsAiStudioAuthenticationKeyAndTrimsClipboardWhitespace() {
        assertEquals("AQ." + BODY, ProviderKey.parsePasted("  AQ." + BODY + "\r\n"));
    }

    @Test
    public void preservesExistingKeyFormat() {
        assertEquals(BODY, ProviderKey.parsePasted(BODY));
    }

    @Test
    public void rejectsIncompleteKeysAndHeaderInjection() {
        assertThrows(IllegalArgumentException.class, () -> ProviderKey.parsePasted("AQ."));
        assertThrows(IllegalArgumentException.class, () -> ProviderKey.parsePasted("AQ." + BODY + "\r\nExtra: value"));
    }
}
