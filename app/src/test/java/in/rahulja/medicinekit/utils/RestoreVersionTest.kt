package `in`.rahulja.medicinekit.utils

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RestoreVersionTest {

    @Test
    fun `schema 38 and newer restorable`() {
        assertTrue(isSupportedRestoreVersion(38))
        assertTrue(isSupportedRestoreVersion(40))
    }

    @Test
    fun `pre-38 rejected - destructive fallback would wipe restored data`() {
        assertFalse(isSupportedRestoreVersion(37))
        assertFalse(isSupportedRestoreVersion(9))
        assertFalse(isSupportedRestoreVersion(0))
    }
}
