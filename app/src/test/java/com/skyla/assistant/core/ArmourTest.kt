package com.skyla.assistant.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArmourTest {
    @Test fun acceptOnlyBluetoothCommunicationTypes() {
        assertTrue(ArmourPolicy.bluetooth(7))
        assertTrue(ArmourPolicy.bluetooth(26))
        for (type in listOf(1, 2, 3, 8, 15, 27)) assertFalse(ArmourPolicy.bluetooth(type))
    }

    @Test fun waitForConfirmationAndFallbackOnTimeout() {
        org.junit.Assert.assertEquals(ArmourPolicy.Step.WAIT, ArmourPolicy.step(400, false, false, false))
        org.junit.Assert.assertEquals(ArmourPolicy.Step.READY, ArmourPolicy.step(500, false, true, false))
        org.junit.Assert.assertEquals(ArmourPolicy.Step.WAIT, ArmourPolicy.step(3200, true, true, false))
        org.junit.Assert.assertEquals(ArmourPolicy.Step.FALLBACK, ArmourPolicy.step(3000, false, false, false))
    }

    @Test fun endOnCallDisconnectOrDeadline() {
        val end = ArmourPolicy.Step.END
        org.junit.Assert.assertEquals(end, ArmourPolicy.step(100, false, true, true))
        org.junit.Assert.assertEquals(end, ArmourPolicy.step(4000, true, true, true))
        org.junit.Assert.assertEquals(end, ArmourPolicy.step(4000, true, false, false))
        org.junit.Assert.assertEquals(end, ArmourPolicy.step(90000, true, true, false))
    }

    @Test fun sharingRequiresConsentAndLocalStatus() {
        for (kind in listOf("time", "date", "battery")) {
            assertTrue(Armour.shareable(kind, "reply", true))
            assertFalse(Armour.shareable(kind, "reply", false))
            assertFalse(Armour.shareable(kind, "  ", true))
        }
        for (kind in listOf("notifications", "weather", "messages", "time ", "")) {
            assertFalse(Armour.shareable(kind, "reply", true))
        }
    }
}
