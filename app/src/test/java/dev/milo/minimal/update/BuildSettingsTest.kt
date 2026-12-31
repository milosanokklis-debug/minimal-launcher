package dev.milo.minimal.update

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import dev.milo.minimal.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BuildSettingsTest {
    @Test
    fun aDefaultBuildAsksGitHubForUpdates() {
        assertEquals(
            "https://api.github.com/repos/milosanokklis-debug/minimal-launcher/releases/latest",
            BuildConfig.UPDATE_URL,
        )
    }

    @Test
    fun aDefaultBuildAllowsNoCleartextTraffic() {
        val flags = ApplicationProvider.getApplicationContext<Context>().applicationInfo.flags

        assertEquals(0, flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC)
    }
}
