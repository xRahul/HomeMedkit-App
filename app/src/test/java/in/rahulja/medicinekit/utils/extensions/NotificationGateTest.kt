package `in`.rahulja.medicinekit.utils.extensions

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NotificationGateTest {

    @Test
    fun `pre-33 devices always allowed - permission does not exist`() {
        assertTrue(shouldPostNotification(sdkInt = 28, granted = false))
        assertTrue(shouldPostNotification(sdkInt = 32, granted = false))
    }

    @Test
    fun `33+ requires permission granted`() {
        assertFalse(shouldPostNotification(sdkInt = 33, granted = false))
        assertTrue(shouldPostNotification(sdkInt = 33, granted = true))
        assertFalse(shouldPostNotification(sdkInt = 35, granted = false))
    }
}
