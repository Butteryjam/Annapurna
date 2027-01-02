// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlarmManager;
import org.robolectric.shadows.ShadowNotificationManager;
import org.robolectric.shadows.ShadowPendingIntent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class BackupReminderReceiverTest {

    private Application app;
    private NotificationManager nm;
    private ShadowNotificationManager shadowNm;
    private ShadowAlarmManager shadowAlarmManager;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        ThemeHelper.getPrefs(app).edit().clear().commit();
        nm = app.getSystemService(NotificationManager.class);
        nm.cancelAll();
        shadowNm = Shadows.shadowOf(nm);
        shadowAlarmManager = Shadows.shadowOf(app.getSystemService(AlarmManager.class));
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
    }

    @Test
    public void ensureNotificationChannel_createsDefaultImportanceChannel() {
        BackupReminderReceiver.ensureNotificationChannel(app);
        NotificationChannel channel = nm.getNotificationChannel(BackupReminderReceiver.CHANNEL_ID);
        assertNotNull(channel);
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.getImportance());
    }

    @Test
    public void schedule_whenDisabled_doesNotArmAlarm() {
        BackupReminderHelper.setEnabled(app, false);
        BackupReminderReceiver.schedule(app);
        assertNull(shadowAlarmManager.getNextScheduledAlarm());
    }

    @Test
    public void schedule_whenEnabled_armsFutureAlarm() {
        BackupReminderHelper.setEnabled(app, true);
        BackupReminderReceiver.schedule(app);
        assertNotNull(shadowAlarmManager.getNextScheduledAlarm());
    }

    @Test
    public void setEnabled_whenTurnedOff_cancelsArmedAlarm() {
        BackupReminderHelper.setEnabled(app, true);
        assertNotNull(shadowAlarmManager.peekNextScheduledAlarm());

        BackupReminderHelper.setEnabled(app, false);
        assertNull(shadowAlarmManager.peekNextScheduledAlarm());
    }

    @Test
    public void showNotification_postsReminderTargetingSettings() {
        BackupReminderReceiver.showNotification(app);
        assertEquals(1, shadowNm.getAllNotifications().size());
        Intent target = Shadows.shadowOf(shadowNm.getAllNotifications().get(0).contentIntent).getSavedIntent();
        assertNotNull(target.getComponent());
        assertEquals(SettingsActivity.class.getName(), target.getComponent().getClassName());
    }

    @Test
    public void showNotification_offersSnoozeThatBroadcastsToReceiver() {
        BackupReminderReceiver.showNotification(app);

        Notification.Action[] actions = shadowNm.getAllNotifications().get(0).actions;
        assertEquals(1, actions.length);
        assertEquals(app.getString(R.string.action_backup_reminder_snooze),
                actions[0].title.toString());
        ShadowPendingIntent pending = Shadows.shadowOf(actions[0].actionIntent);
        assertTrue(pending.isBroadcastIntent());
        assertEquals(BackupReminderReceiver.ACTION_SNOOZE, pending.getSavedIntent().getAction());
        assertEquals(BackupReminderReceiver.class.getName(),
                pending.getSavedIntent().getComponent().getClassName());
    }

    @Test
    public void onReceive_snooze_dismissesMarksShownAndRearmsWithoutOpeningApp() {
        makeReminderDue();
        BackupReminderReceiver.showNotification(app);
        long before = System.currentTimeMillis();

        new BackupReminderReceiver().onReceive(app, new Intent(app, BackupReminderReceiver.class)
                .setAction(BackupReminderReceiver.ACTION_SNOOZE));

        assertTrue(shadowNm.getAllNotifications().isEmpty());
        long shownAt = BackupReminderHelper.getLastShownAtMs(app);
        assertTrue(shownAt >= before);
        ShadowAlarmManager.ScheduledAlarm next = shadowAlarmManager.peekNextScheduledAlarm();
        assertNotNull(next);
        assertEquals(shownAt + BackupReminderHelper.SNOOZE_MS, next.getTriggerAtMs());
        assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void onReceive_whenNotDue_doesNotPostNotification() {
        BackupReminderHelper.setEnabled(app, true);
        new BackupReminderReceiver().onReceive(app, new Intent(app, BackupReminderReceiver.class));
        assertTrue(shadowNm.getAllNotifications().isEmpty());
    }

    @Test
    public void onReceive_whenNotDue_armsNextAlarm() {
        BackupReminderHelper.setEnabled(app, true);
        // Take out the alarm that setEnabled armed, as if it had just fired.
        assertNotNull(shadowAlarmManager.getNextScheduledAlarm());
        assertNull(shadowAlarmManager.peekNextScheduledAlarm());

        new BackupReminderReceiver().onReceive(app, new Intent(app, BackupReminderReceiver.class));

        assertNotNull(shadowAlarmManager.peekNextScheduledAlarm());
    }

    @Test
    public void onReceive_whenDue_postsReminderMarksShownAndRearms() {
        makeReminderDue();

        new BackupReminderReceiver().onReceive(app, new Intent(app, BackupReminderReceiver.class));

        assertEquals(1, shadowNm.getAllNotifications().size());
        long shownAt = BackupReminderHelper.getLastShownAtMs(app);
        assertTrue(shownAt > 0L);
        ShadowAlarmManager.ScheduledAlarm next = shadowAlarmManager.peekNextScheduledAlarm();
        assertNotNull(next);
        assertEquals(shownAt + BackupReminderHelper.SNOOZE_MS, next.getTriggerAtMs());
    }

    @Test
    public void onReceive_whenDueWithoutPermission_doesNotPostOrMarkShown() {
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
        makeReminderDue();

        new BackupReminderReceiver().onReceive(app, new Intent(app, BackupReminderReceiver.class));

        assertTrue(shadowNm.getAllNotifications().isEmpty());
        assertEquals(0L, BackupReminderHelper.getLastShownAtMs(app));
    }

    /** Turns reminders on with a last backup one day older than the default interval. */
    private void makeReminderDue() {
        long daysAgo = BackupReminderHelper.DEFAULT_INTERVAL_DAYS + 1L;
        ThemeHelper.getPrefs(app).edit()
                .putLong(BackupReminderHelper.KEY_LAST_BACKUP_AT_MS,
                        System.currentTimeMillis() - daysAgo * BackupReminderHelper.DAY_MS)
                .commit();
        BackupReminderHelper.setEnabled(app, true);
    }
}
