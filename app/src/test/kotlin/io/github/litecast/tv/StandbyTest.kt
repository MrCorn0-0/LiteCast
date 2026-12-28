package io.github.litecast.tv

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.opengl.EGL14
import android.opengl.EGLSurface
import android.media.AudioManager
import android.os.Looper
import io.github.jqssun.airplay.Prefs
import io.github.jqssun.airplay.service.AirPlayService
import io.github.litecast.LiteCast
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.util.ReflectionHelpers
import java.util.concurrent.TimeUnit

/** The receiver goes away with the screen and comes back with it. AirPlay itself is stubbed; DLNA is real. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class StandbyTest {
    class NoAirPlay : AirPlayService() {
        override fun startAirplay(effectiveName: String) = Unit
    }

    private val app get() = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

    @Before fun setup() {
        // Robolectric stubs EGL's native class initializer; VideoPipeline needs the non-null sentinel.
        ReflectionHelpers.setStaticField(EGL14::class.java, "EGL_NO_SURFACE",
            ReflectionHelpers.callConstructor<EGLSurface>(EGLSurface::class.java,
                ReflectionHelpers.ClassParameter.from(java.lang.Long.TYPE, 0L)))
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        shadowOf(app.getSystemService(UiModeManager::class.java)).currentModeType = Configuration.UI_MODE_TYPE_TELEVISION
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
    }

    private fun screen(on: Boolean) {
        app.sendBroadcast(Intent(if (on) Intent.ACTION_SCREEN_ON else Intent.ACTION_SCREEN_OFF))
        shadowOf(Looper.getMainLooper()).idleFor(6, TimeUnit.SECONDS)
    }

    private fun hdmi(on: Boolean, seconds: Long = 6) {
        app.sendBroadcast(Intent(AudioManager.ACTION_HDMI_AUDIO_PLUG).putExtra(AudioManager.EXTRA_AUDIO_PLUG_STATE, if (on) 1 else 0))
        shadowOf(Looper.getMainLooper()).idleFor(seconds, TimeUnit.SECONDS)
    }

    private fun receiver(test: AirPlayService.() -> Unit) {
        val controller = Robolectric.buildService(NoAirPlay::class.java).create()
        try {
            controller.get().startServer()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(controller.get().isReceiverActive)
            controller.get().test()
        } finally {
            controller.destroy()
        }
    }

    @Test fun screenOffStopsReceivingAndScreenOnBringsItBack() = receiver {
        screen(false)
        assertFalse(isReceiverActive)
        assertTrue("the setting itself is not changed", prefs.getBoolean(LiteCast.PREF_RECEIVER_ENABLED, false))
        screen(true)
        assertTrue(isReceiverActive)
    }

    @Test fun switchingOffOnlyTheTelevisionStopsReceivingToo() = receiver {
        hdmi(true)
        assertTrue(isReceiverActive)
        hdmi(false)
        assertFalse(isReceiverActive)
        hdmi(true)
        assertTrue(isReceiverActive)
    }

    @Test fun aShortHdmiDropIsIgnored() = receiver {
        val server = serverState.value
        hdmi(false, seconds = 2)
        assertTrue(isReceiverActive)
        hdmi(true)
        assertTrue(isReceiverActive)
        assertTrue(server == serverState.value)
    }

    @Test fun aCastInProgressEndsWithTheTelevision() = receiver {
        onConnectionInit()
        shadowOf(Looper.getMainLooper()).idle()
        hdmi(false, seconds = 2)
        assertTrue(isReceiverActive)
        hdmi(false)
        assertFalse(isReceiverActive)
        assertTrue(connectionCount.value == 0)
    }

    @Test fun musicEndsTheScreensaver() = receiver {
        ShadowPowerManager.clearWakeLocks()
        onAudioFormat(2, 352, usingScreen = false, audioId = 1)
        onConnectionInit()
        onProgress(0, 0, 44_100L * 60)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(ShadowPowerManager.getLatestWakeLock() != null)
    }

    @Test fun aReceiverTurnedOffByHandStaysOff() = receiver {
        stopServer()
        screen(false)
        screen(true)
        assertFalse(isReceiverActive)
    }
}
