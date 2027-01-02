// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.SystemClock;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlarmManager;
import org.robolectric.shadows.ShadowNotificationManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class TimerAlertReceiverTest {

    private Application app;
    private NotificationManager notificationManager;
    private ShadowNotificationManager shadowNm;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        ThemeHelper.getPrefs(app).edit().clear().commit();
        notificationManager = app.getSystemService(NotificationManager.class);
        notificationManager.cancelAll();
        shadowNm = Shadows.shadowOf(notificationManager);
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
    }

    @Test
    public void ensureNotificationChannel_createsHighImportanceChannel() {
        TimerAlertReceiver.ensureNotificationChannel(app);
        NotificationChannel channel = notificationManager.getNotificationChannel(AnnapurnaApp.CHANNEL_ID_TIMER);
        assertNotNull(channel);
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.getImportance());
    }

    @Test
    public void onReceive_withRecipeId_postsNotificationTargetingDetail() {
        Intent intent = new Intent(app, TimerAlertReceiver.class);
        intent.putExtra(TimerAlertReceiver.EXTRA_RECIPE_ID, 42);
        intent.putExtra(TimerAlertReceiver.EXTRA_RECIPE_NAME, "Dal Tadka");

        new TimerAlertReceiver().onReceive(app, intent);

        assertEquals(1, shadowNm.getAllNotifications().size());
        Notification n = shadowNm.getAllNotifications().get(0);
        String text = n.extras.getString(Notification.EXTRA_TEXT, "");
        assertTrue(text.contains("Dal Tadka"));
        PendingIntent contentIntent = n.contentIntent;
        assertNotNull(contentIntent);
        Intent target = Shadows.shadowOf(contentIntent).getSavedIntent();
        assertNotNull(target.getComponent());
        assertEquals(RecipeDetailActivity.class.getName(), target.getComponent().getClassName());
        assertEquals(42, target.getIntExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, -1));
    }

    @Test
    public void onReceive_withBlankNameAndInvalidId_fallsBackToAppNameAndMain() {
        Intent intent = new Intent(app, TimerAlertReceiver.class);
        intent.putExtra(TimerAlertReceiver.EXTRA_RECIPE_ID, -1);
        intent.putExtra(TimerAlertReceiver.EXTRA_RECIPE_NAME, "   ");

        new TimerAlertReceiver().onReceive(app, intent);

        assertEquals(1, shadowNm.getAllNotifications().size());
        Notification n = shadowNm.getAllNotifications().get(0);
        String text = n.extras.getString(Notification.EXTRA_TEXT, "");
        assertTrue(text.contains(app.getString(R.string.app_name)));
        Intent target = Shadows.shadowOf(n.contentIntent).getSavedIntent();
        assertNotNull(target.getComponent());
        assertEquals(MainActivity.class.getName(), target.getComponent().getClassName());
    }

    @Test
    public void onReceive_withMissingName_fallsBackToAppName() {
        Intent intent = new Intent(app, TimerAlertReceiver.class);
        intent.putExtra(TimerAlertReceiver.EXTRA_RECIPE_ID, 42);

        new TimerAlertReceiver().onReceive(app, intent);

        assertEquals(1, shadowNm.getAllNotifications().size());
        Notification n = shadowNm.getAllNotifications().get(0);
        assertEquals(
                app.getString(R.string.timer_notification_body, app.getString(R.string.app_name)),
                n.extras.getString(Notification.EXTRA_TEXT, ""));
    }

    @Test
    public void onReceive_withoutPermission_skipsPostingNotification() {
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
        new TimerAlertReceiver().onReceive(app, new Intent(app, TimerAlertReceiver.class));
        assertTrue(shadowNm.getAllNotifications().isEmpty());
    }

    @Test
    public void cancelCountdownAlert_clearsPostedNotification() {
        TimerAlertReceiver.scheduleCountdownAlert(app, SystemClock.elapsedRealtime() + 60_000L, 1, "Poha");
        receiveTimerAlert(1, "Poha");
        assertEquals(1, shadowNm.getAllNotifications().size());

        TimerAlertReceiver.cancelCountdownAlert(app, 1);
        assertTrue(shadowNm.getAllNotifications().isEmpty());
        assertTrue(scheduledAlarms().isEmpty());
    }

    @Test
    public void schedule_twoRecipes_distinctAlarmsAndCancelOneLeavesOther() {
        long now = SystemClock.elapsedRealtime();
        TimerAlertReceiver.scheduleCountdownAlert(app, now + 60_000L, 1, "Poha");
        TimerAlertReceiver.scheduleCountdownAlert(app, now + 120_000L, 2, "Dal Tadka");

        List<ShadowAlarmManager.ScheduledAlarm> alarms = scheduledAlarms();
        assertEquals(2, alarms.size());
        assertEquals(Set.of("annapurna://timer/1", "annapurna://timer/2"), alarmDataUris(alarms));
        for (ShadowAlarmManager.ScheduledAlarm alarm : alarms) {
            Intent saved = Shadows.shadowOf(alarm.operation).getSavedIntent();
            assertEquals("annapurna://timer/" + saved.getIntExtra(TimerAlertReceiver.EXTRA_RECIPE_ID, -1),
                    saved.getDataString());
        }

        TimerAlertReceiver.cancelCountdownAlert(app, 1);

        alarms = scheduledAlarms();
        assertEquals(1, alarms.size());
        assertEquals(Set.of("annapurna://timer/2"), alarmDataUris(alarms));
        assertEquals(now + 120_000L, alarms.get(0).getTriggerAtMs());
    }

    @Test
    public void schedule_sameRecipeAgain_replacesOnlyItsOwnAlarm() {
        long now = SystemClock.elapsedRealtime();
        TimerAlertReceiver.scheduleCountdownAlert(app, now + 60_000L, 1, "Poha");
        TimerAlertReceiver.scheduleCountdownAlert(app, now + 120_000L, 2, "Dal Tadka");
        TimerAlertReceiver.scheduleCountdownAlert(app, now + 180_000L, 1, "Poha");

        List<ShadowAlarmManager.ScheduledAlarm> alarms = scheduledAlarms();
        assertEquals(2, alarms.size());
        for (ShadowAlarmManager.ScheduledAlarm alarm : alarms) {
            Intent saved = Shadows.shadowOf(alarm.operation).getSavedIntent();
            long expected = "annapurna://timer/1".equals(saved.getDataString())
                    ? now + 180_000L : now + 120_000L;
            assertEquals(expected, alarm.getTriggerAtMs());
        }
    }

    @Test
    public void onReceive_twoRecipes_distinctNotificationTagsAndCancelOneLeavesOther() {
        receiveTimerAlert(1, "Poha");
        receiveTimerAlert(2, "Dal Tadka");

        assertEquals(2, shadowNm.getAllNotifications().size());
        Notification first = shadowNm.getNotification(
                TimerAlertReceiver.notificationTag(1), TimerAlertReceiver.NOTIFICATION_ID);
        Notification second = shadowNm.getNotification(
                TimerAlertReceiver.notificationTag(2), TimerAlertReceiver.NOTIFICATION_ID);
        assertNotNull(first);
        assertNotNull(second);
        assertEquals("annapurna://timer/1",
                Shadows.shadowOf(first.contentIntent).getSavedIntent().getDataString());
        assertEquals("annapurna://timer/2",
                Shadows.shadowOf(second.contentIntent).getSavedIntent().getDataString());

        TimerAlertReceiver.cancelCountdownAlert(app, 1);

        assertEquals(1, shadowNm.getAllNotifications().size());
        assertNull(shadowNm.getNotification(
                TimerAlertReceiver.notificationTag(1), TimerAlertReceiver.NOTIFICATION_ID));
        assertNotNull(shadowNm.getNotification(
                TimerAlertReceiver.notificationTag(2), TimerAlertReceiver.NOTIFICATION_ID));
    }

    @Test
    public void scheduleAndCancel_removeLegacySharedAlarmAndUntaggedNotification() {
        postLegacyAlert();
        TimerAlertReceiver.scheduleCountdownAlert(
                app, SystemClock.elapsedRealtime() + 60_000L, 1, "Poha");
        assertEquals(Set.of("annapurna://timer/1"), alarmDataUris(scheduledAlarms()));
        assertTrue(shadowNm.getAllNotifications().isEmpty());

        postLegacyAlert();
        TimerAlertReceiver.cancelCountdownAlert(app, 2);
        // The per recipe alarm for recipe 1 survives; only the legacy one goes.
        assertEquals(Set.of("annapurna://timer/1"), alarmDataUris(scheduledAlarms()));
        assertTrue(shadowNm.getAllNotifications().isEmpty());
    }

    private void receiveTimerAlert(int recipeId, String recipeName) {
        Intent intent = new Intent(app, TimerAlertReceiver.class);
        intent.setData(TimerAlertReceiver.timerUri(recipeId));
        intent.putExtra(TimerAlertReceiver.EXTRA_RECIPE_ID, recipeId);
        intent.putExtra(TimerAlertReceiver.EXTRA_RECIPE_NAME, recipeName);
        new TimerAlertReceiver().onReceive(app, intent);
    }

    /** Recreates the pre fix shared identity: no data URI alarm, untagged notification. */
    private void postLegacyAlert() {
        AlarmManager alarmManager = app.getSystemService(AlarmManager.class);
        PendingIntent legacy = PendingIntent.getBroadcast(
                app, 4002, new Intent(app, TimerAlertReceiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 30_000L, legacy);
        notificationManager.notify(TimerAlertReceiver.NOTIFICATION_ID,
                new Notification.Builder(app, AnnapurnaApp.CHANNEL_ID_TIMER)
                        .setSmallIcon(R.drawable.ic_timer)
                        .setContentTitle("Timer Done!")
                        .build());
    }

    private List<ShadowAlarmManager.ScheduledAlarm> scheduledAlarms() {
        return Shadows.shadowOf(app.getSystemService(AlarmManager.class)).getScheduledAlarms();
    }

    private Set<String> alarmDataUris(List<ShadowAlarmManager.ScheduledAlarm> alarms) {
        Set<String> uris = new HashSet<>();
        for (ShadowAlarmManager.ScheduledAlarm alarm : alarms) {
            uris.add(Shadows.shadowOf(alarm.operation).getSavedIntent().getDataString());
        }
        return uris;
    }
}
