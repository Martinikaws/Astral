package app.myspoti.spotify

import app.myspoti.api.JamAvailability
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class JamAvailabilityTest {
    @Test fun `the web player's no blocks only an account known to be free`() {
        for (status in listOf("DISABLED", "RESTRICTED")) {
            assertEquals(JamAvailability.UNKNOWN, jamAvailability(status, true))
            assertEquals(JamAvailability.UNKNOWN, jamAvailability(status, null))
            assertEquals(JamAvailability.RESTRICTED, jamAvailability(status, false))
        }
    }

    @Test fun `supported and unknown responses retain their behavior`() {
        assertEquals(JamAvailability.AVAILABLE, jamAvailability("AVAILABLE", null))
        assertEquals(JamAvailability.AVAILABLE, jamAvailability("ENABLED", null))
        assertEquals(JamAvailability.UNKNOWN, jamAvailability(null, null))
    }
}
