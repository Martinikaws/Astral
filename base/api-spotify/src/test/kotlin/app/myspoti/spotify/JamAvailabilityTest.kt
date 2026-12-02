package app.myspoti.spotify

import app.myspoti.api.JamAvailability
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class JamAvailabilityTest {
    @Test fun `a verified Premium account can ask Spotify to create a Jam when the player is disabled`() {
        assertEquals(JamAvailability.UNKNOWN, jamAvailability("DISABLED", true))
        assertEquals(JamAvailability.RESTRICTED, jamAvailability("DISABLED", false))
        assertEquals(JamAvailability.RESTRICTED, jamAvailability("DISABLED", null))
    }

    @Test fun `an explicit Spotify restriction is never overridden`() {
        for (premium in listOf(true, false, null)) {
            assertEquals(JamAvailability.RESTRICTED, jamAvailability("RESTRICTED", premium))
        }
    }

    @Test fun `supported and unknown responses retain their behavior`() {
        assertEquals(JamAvailability.AVAILABLE, jamAvailability("AVAILABLE", null))
        assertEquals(JamAvailability.AVAILABLE, jamAvailability("ENABLED", null))
        assertEquals(JamAvailability.UNKNOWN, jamAvailability(null, null))
    }
}
