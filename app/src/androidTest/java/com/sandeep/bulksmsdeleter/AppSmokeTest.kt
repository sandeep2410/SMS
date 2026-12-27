package com.sandeep.bulksmsdeleter

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented smoke test template for Android Studio / Firebase Test Lab devices.
 * Note: requires test dependencies (`androidx.test:core`, `androidx.test.ext:junit`) if executed on device.
 */
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {
    @Test
    fun appContextUsesExpectedPackage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("com.sandeep.bulksmsdeleter", context.packageName)
        assertFalse(FeatureFlags.MULTI_DEVICE_SYNC)
    }
}
