package com.berlin2100.recallkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies that the generated BuildConfig matches the RecallKit project identity.
 */
class AppIdentityTest {

    @Test
    fun applicationIdMatchesProjectIdentity() {
        assertEquals("com.berlin2100.recallkit", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun debugUnitTestRunsAgainstDebugBuildType() {
        assertEquals("debug", BuildConfig.BUILD_TYPE)
        assertTrue(BuildConfig.DEBUG)
    }
}
