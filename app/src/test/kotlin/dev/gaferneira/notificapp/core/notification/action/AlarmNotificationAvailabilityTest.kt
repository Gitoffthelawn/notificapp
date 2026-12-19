package dev.gaferneira.notificapp.core.notification.action

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmService
import dev.gaferneira.notificapp.core.notification.action.alarm.alarmNotificationsAvailable
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlarmNotificationAvailabilityTest {
    @Test
    fun `blocked alarm channel prevents ringing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(AlarmService.CHANNEL_ID, "Alarms", NotificationManager.IMPORTANCE_NONE),
        )

        assertFalse(alarmNotificationsAvailable(context))
    }

    @Test
    fun `missing alarm channel permits first alarm`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSystemService(NotificationManager::class.java).deleteNotificationChannel(AlarmService.CHANNEL_ID)

        assertTrue(alarmNotificationsAvailable(context))
    }
}
