package `in`.rahulja.medicinekit.worker

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncRetryPolicyTest {

    @Test
    fun `transient IO failures retry up to cap`() {
        assertTrue(shouldRetrySync(runAttempt = 0))
        assertTrue(shouldRetrySync(runAttempt = 1))
        assertTrue(shouldRetrySync(runAttempt = 2))
    }

    @Test
    fun `permanent failures stop retrying at cap`() {
        assertFalse(shouldRetrySync(runAttempt = 3))
        assertFalse(shouldRetrySync(runAttempt = 10))
    }
}
