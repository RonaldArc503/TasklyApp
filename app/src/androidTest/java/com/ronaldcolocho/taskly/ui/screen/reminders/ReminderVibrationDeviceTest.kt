package com.ronaldcolocho.taskly.ui.screen.reminders

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderVibrationDeviceTest {
    @Suppress("DEPRECATION")
    @Test fun alarmClosesAndReleasesFeedbackOnBack() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, ReminderAlarmActivity::class.java)
            .putExtra("REMINDER_ID", "audit-alarm-${System.nanoTime()}")
            .putExtra("REMINDER_TITLE", "Prueba de auditoría")
            .putExtra("REMINDER_DUE_DATE", System.currentTimeMillis())
        ActivityScenario.launch<ReminderAlarmActivity>(intent).use { scenario ->
            scenario.onActivity { it.onBackPressed() }
            val deadline = android.os.SystemClock.uptimeMillis() + 5_000
            while (scenario.state != Lifecycle.State.DESTROYED && android.os.SystemClock.uptimeMillis() < deadline) {
                android.os.SystemClock.sleep(20)
            }
            assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        }
    }

    @Test fun reminderCanUseTheDevicesVibrator() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vibrator = context.getSystemService(Vibrator::class.java)
        assumeTrue(vibrator?.hasVibrator() == true)
        try {
            vibrator!!.vibrate(VibrationEffect.createOneShot(1, 1))
            assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(Manifest.permission.VIBRATE))
        } finally {
            runCatching { vibrator?.cancel() }
        }
    }
}
