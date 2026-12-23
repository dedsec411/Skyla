package com.skyla.assistant.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkylaLogTest {
    @Test fun diagnosticsOmitExceptionMessages() {
        SkylaLog.clear()
        try {
            SkylaLog.error("AI", IllegalArgumentException("private request and secret token"))
            val log = SkylaLog.dump()
            assertTrue(log.contains("IllegalArgumentException"))
            assertFalse(log.contains("private request"))
            assertFalse(log.contains("secret token"))
        } finally {
            SkylaLog.clear()
        }
    }
}
