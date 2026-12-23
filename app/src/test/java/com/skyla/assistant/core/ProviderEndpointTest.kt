package com.skyla.assistant.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderEndpointTest {
    @Test fun consentIsRequiredForTheExactActiveEndpoint() {
        val first = "https://api.example.org/v1"
        val second = "https://api.example.org/v2"
        assertTrue(ProviderEndpoint.mayShareScreen(first, first, true, true))
        assertFalse(ProviderEndpoint.mayShareScreen(first, first, true, false))
        assertFalse(ProviderEndpoint.mayShareScreen(first, first, false, true))
        assertFalse(ProviderEndpoint.mayShareScreen(first, second, true, true))
        assertFalse(ProviderEndpoint.mayShareScreen("http://host", "http://host", true, true))
    }

    @Test fun permitsHttpsProviderPaths() {
        for (url in listOf("https://api.groq.com/openai/v1", "https://example.org:8443/v1")) {
            assertTrue(url, ProviderEndpoint.valid(url))
        }
    }

    @Test fun rejectsUnsafeAndMalformedEndpoints() {
        for (url in listOf("", "http://example.org", "https:///missing", "https://bad host",
            "https://user:pass@example.org", "https://example.org?key=secret",
            "https://example.org#fragment", "https://example.org:65536")) {
            assertFalse(url, ProviderEndpoint.valid(url))
        }
    }
}
