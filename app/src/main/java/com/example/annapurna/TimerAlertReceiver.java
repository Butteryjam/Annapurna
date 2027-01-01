// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

/**
 * Delivers background-safe cooking countdown timer alerts even if the user leaves the app.
 *
 * <p>Every recipe gets its own alarm and notification identity. PendingIntent
 * identity ignores extras, so the recipe id rides in the intent data URI;
 * notifications share one id but carry a per recipe tag. Without this, a
 * second recipe timer would replace the first recipe alarm and notification,
 * and pausing one recipe would cancel the other recipe alert.
 */
public class TimerAlertReceiver extends BroadcastReceiver {

    public static final String EXTRA_RECIPE_NAME = "timer_recipe_name";
    public static final String EXTRA_RECIPE_ID = "timer_recipe_id";

    static final int NOTIFICATION_ID = 4001;
    private static final int ALARM_REQUEST_CODE = 4002;

    static Uri timerUri(int recipeId) {
        return Uri.parse("annapurna://timer/" + recipeId);
    }

    static String notificationTag(int recipeId) {
        return "timer_recipe_" + recipeId;
    }

    @Override
    public void onReceive(Context rawContext, Intent intent) {
        Context context = LanguageHelper.localizedContext(rawContext);
        if (context == null) return;
        ensureNotificationChannel(context);

        String rawRecipeName = intent != null ? intent.getStringExtra(EXTRA_RECIPE_NAME) : null;
        String recipeName = (rawRecipeName == null || rawRecipeName.trim().isEmpty())
                ? context.getString(R.string.app_name)
                : rawRecipeName;
        int recipeId = intent != null ? intent.getIntExtra(EXTRA_RECIPE_ID, -1) : -1;

        Intent openIntent;
        if (recipeId > 0) {
            openIntent = new Intent(context, RecipeDetailActivity.class);
            openIntent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, recipeId);
            CookingSessionStore.Session session = CookingSessionStore.load(context);
            if (session != null && session.recipeId == recipeId) {
                openIntent.putExtra(RecipeDetailActivity.EXTRA_COOKING_SESSION, session.id);
            }
            openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        } else {
            openIntent = new Intent(context, MainActivity.class);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        }
        // PendingIntent identity ignores extras, so the data URI keeps each
        // recipe tap target separate from every other recipe.
        openIntent.setData(timerUri(recipeId));

        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                ALARM_REQUEST_CODE,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, AnnapurnaApp.CHANNEL_ID_TIMER)
                .setSmallIcon(R.drawable.ic_timer)
                .setContentTitle(context.getString(R.string.timer_notification_title))
                .setContentText(context.getString(R.string.timer_notification_body, recipeName))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(contentIntent);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(context).notify(
                    notificationTag(recipeId), NOTIFICATION_ID, builder.build());
        }
    }

    public static void ensureNotificationChannel(Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(AnnapurnaApp.CHANNEL_ID_TIMER) != null) return;

        NotificationChannel channel = new NotificationChannel(
                AnnapurnaApp.CHANNEL_ID_TIMER,
                context.getString(AnnapurnaApp.CHANNEL_NAME_TIMER),
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription(context.getString(R.string.notification_channel_timer_desc));
        channel.enableVibration(true);
        nm.createNotificationChannel(channel);
    }

    public static void scheduleCountdownAlert(
            Context context,
            long triggerAtElapsedRealtimeMs,
            int recipeId,
            String recipeName
    ) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        ensureNotificationChannel(appContext);

        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        cancelLegacyAlert(appContext, alarmManager);

        Intent intent = new Intent(appContext, TimerAlertReceiver.class);
        intent.setData(timerUri(recipeId));
        intent.putExtra(EXTRA_RECIPE_ID, recipeId);
        intent.putExtra(EXTRA_RECIPE_NAME, recipeName != null ? recipeName : "");

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                appContext,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAtElapsedRealtimeMs,
                pendingIntent
        );
    }

    /** Cancels only the given recipe alarm and notification, leaving other recipes alone. */
    public static void cancelCountdownAlert(Context context, int recipeId) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            // Reconstruct the exact identity used when scheduling: same
            // component and data URI. Extras are not part of the identity.
            Intent intent = new Intent(appContext, TimerAlertReceiver.class);
            intent.setData(timerUri(recipeId));
            PendingIntent existing = PendingIntent.getBroadcast(
                    appContext,
                    ALARM_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
            );
            if (existing != null) {
                alarmManager.cancel(existing);
                existing.cancel();
            }
            cancelLegacyAlert(appContext, alarmManager);
        }
        NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(notificationTag(recipeId), NOTIFICATION_ID);
            nm.cancel(NOTIFICATION_ID);
        }
    }

    /**
     * Migration cleanup for builds that used one shared identity for every
     * recipe: an alarm PendingIntent with no data URI and an untagged
     * notification. Either could belong to any recipe, so both are dropped
     * whenever a per recipe alert is scheduled or cancelled.
     */
    private static void cancelLegacyAlert(Context appContext, AlarmManager alarmManager) {
        Intent intent = new Intent(appContext, TimerAlertReceiver.class);
        PendingIntent legacy = PendingIntent.getBroadcast(
                appContext,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
        );
        if (legacy != null) {
            alarmManager.cancel(legacy);
            legacy.cancel();
        }
        NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(NOTIFICATION_ID);
        }
    }
}
