// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlarmManager;
import org.robolectric.shadows.ShadowNotificationManager;

@RunWith(RobolectricTestRunner.class)
@Config(application = TodayMealWidgetProviderTest.WidgetApp.class, sdk = 35)
public class PantryExpiryReceiverTest {
    private static final String ACTION = "com.example.annapurna.TEST_PANTRY_EXPIRY";
    private TodayMealWidgetProviderTest.WidgetApp app;
    private PantryExpiryReceiver receiver;

    @Before
    public void setUp() {
        app = (TodayMealWidgetProviderTest.WidgetApp) RuntimeEnvironment.getApplication();
        ThemeHelper.getPrefs(app).edit().clear().commit();
        ThemeHelper.setPantryExpiryNotificationsEnabled(app, true);
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        app.getSystemService(NotificationManager.class).cancelAll();
        receiver = new PantryExpiryReceiver();
        ContextCompat.registerReceiver(app, receiver, new IntentFilter(ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        app.disk.execute(() -> {
            PantryDao dao = AppDatabase.getInstance(app).pantryDao();
            dao.deleteAllPantryItems();
            dao.insertPantryItem(new PantryItemEntity("Milk", "1L", System.currentTimeMillis()));
        });
        app.disk.runAll();
    }

    @After
    public void tearDown() {
        app.unregisterReceiver(receiver);
    }

    private ShadowNotificationManager notifications() {
        return shadowOf(app.getSystemService(NotificationManager.class));
    }

    private void sendAlarm() {
        app.sendBroadcast(new Intent(ACTION).setPackage(app.getPackageName()));
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void broadcastDefersWorkAndPostsOnlyOneNotification() {
        sendAlarm();
        assertTrue(notifications().getAllNotifications().isEmpty());
        assertEquals(1, app.disk.runAll());
        assertEquals(1, notifications().getAllNotifications().size());
        sendAlarm();
        assertEquals(1, app.disk.runAll());
        assertEquals(1, notifications().getAllNotifications().size());
    }

    @Test
    public void disabledNotificationsAreRespectedByReceiver() {
        ThemeHelper.setPantryExpiryNotificationsEnabled(app, false);
        sendAlarm();
        assertEquals(1, app.disk.runAll());
        assertTrue(notifications().getAllNotifications().isEmpty());
    }

    @Test
    public void receiverWithEmptyPantryDoesNotPostNotification() {
        app.disk.execute(() -> AppDatabase.getInstance(app).pantryDao().deleteAllPantryItems());
        app.disk.runAll();
        sendAlarm();
        assertEquals(1, app.disk.runAll());
        assertTrue(notifications().getAllNotifications().isEmpty());
    }

    @Test
    public void schedulingIsIdempotentAndDisablingCancelsTheAlarm() {
        ShadowAlarmManager alarms = shadowOf(app.getSystemService(AlarmManager.class));
        PantryExpiryNotifier.schedulePeriodicCheck(app);
        PantryExpiryNotifier.schedulePeriodicCheck(app);
        assertEquals(1, alarms.getScheduledAlarms().size());
        assertEquals(AlarmManager.RTC_WAKEUP, alarms.getNextScheduledAlarm().getType());

        ThemeHelper.setPantryExpiryNotificationsEnabled(app, false);
        PantryExpiryNotifier.schedulePeriodicCheck(app);
        assertTrue(alarms.getScheduledAlarms().isEmpty());
    }

    @Test
    public void nullContextIsIgnored() {
        receiver.onReceive(null, new Intent(ACTION));
        assertEquals(0, app.disk.runAll());
    }
}
