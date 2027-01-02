// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** One active overlay. All reads and mutations run on the main thread, including receivers. */
final class CookingSessionStore {
    private static final String TAG = "CookingSession";
    static final String PREFS = "active_cooking_session";
    private static final int VERSION = 1;

    static final class Time {
        final long wall;
        final long elapsed;
        final int boot;

        Time(long wall, long elapsed, int boot) {
            this.wall = wall;
            this.elapsed = elapsed;
            this.boot = boot;
        }

        static Time now(Context context) {
            int boot = -1;
            try {
                boot = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
            } catch (SecurityException ignored) {
                // Fall back to wall time when a device restricts access to this setting.
            }
            return new Time(System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot);
        }
    }

    static final class Session {
        final String id;
        final int recipeId;
        final String recipeName;
        final int recipeRevision;
        final int step;
        final int servings;
        final boolean metric;
        final boolean keepScreenOn;
        final Set<Integer> checked = new HashSet<>();
        final CookingTimerController.TimerState timer = new CookingTimerController.TimerState();

        private Session(SharedPreferences prefs, Time now) {
            id = prefs.getString("id", null);
            recipeId = prefs.getInt("recipe", -1);
            recipeName = prefs.getString("name", null);
            recipeRevision = prefs.getInt("revision", 0);
            step = prefs.getInt("step", -1);
            servings = prefs.getInt("servings", -1);
            metric = prefs.getBoolean("metric", false);
            keepScreenOn = prefs.getBoolean("keepScreenOn", true);
            Set<String> indices = prefs.getStringSet("checked", null);
            if (prefs.getInt("version", -1) != VERSION || id == null || id.isEmpty()
                    || recipeId <= 0 || recipeName == null || step < 0 || indices == null
                    || servings < RecipeDetailHelper.MIN_SERVINGS) {
                throw new IllegalArgumentException("Invalid cooking session");
            }
            for (String index : indices) {
                int value = Integer.parseInt(index);
                if (value < 0) throw new IllegalArgumentException("Invalid ingredient");
                checked.add(value);
            }

            restoreTimer(prefs, now);
        }

        private void restoreTimer(SharedPreferences prefs, Time now) {
            boolean running = prefs.getBoolean("running", false);
            boolean countdown = prefs.getBoolean("countdown", false);
            long remaining = prefs.getLong("remaining", -1);
            long stopwatch = prefs.getLong("stopwatch", -1);
            long wall = prefs.getLong("wall", -1);
            long elapsed = prefs.getLong("elapsed", -1);
            long end = prefs.getLong("end", -1);
            int boot = prefs.getInt("boot", -1);
            if (remaining < 0 || remaining > 600 * 60_000L || stopwatch < 0
                    || elapsed < 0 || wall < 0 || end < 0 || (remaining > 0 && !countdown)
                    || (countdown && running && (remaining == 0 || end - wall != remaining))
                    || !prefs.contains("running") || !prefs.contains("countdown")) {
                throw new IllegalArgumentException("Invalid cooking timer");
            }

            // elapsedRealtime includes sleep and ignores clock edits. Across boots only the
            // epoch deadline survives. A rollback must never increase the saved duration.
            boolean sameBoot = boot >= 0 && boot == now.boot && now.elapsed >= elapsed;
            if (running && countdown) {
                long left = sameBoot ? remaining - (now.elapsed - elapsed) : end - now.wall;
                remaining = Math.max(0L, Math.min(remaining, left));
            } else if (running) {
                long away = sameBoot ? now.elapsed - elapsed : Math.max(0L, now.wall - wall);
                stopwatch = Math.addExact(stopwatch, away);
            }
            timer.restoreSession(countdown, running, stopwatch, remaining, now.elapsed);
        }

        boolean matches(RecipeEntity recipe) {
            if (recipe == null || recipeId != recipe.getId() || recipeRevision != revision(recipe)
                    || servings > Math.max(recipe.getServings(), RecipeDetailHelper.MAX_SERVINGS)) {
                return false;
            }
            int steps = RecipeScalerUtil.parseInstructionSteps(
                    recipe.getInstructions(), recipe.getCookingNotes()).size();
            int ingredients = RecipeScalerUtil.parseIngredientLines(recipe.getIngredients()).size();
            return step < Math.max(1, steps) && checked.stream().allMatch(index -> index < ingredients);
        }
    }

    private CookingSessionStore() {
    }

    // Ignore unrelated updates such as a favorite toggle or a new video playback position.
    private static int revision(RecipeEntity recipe) {
        return Objects.hash(recipe.getName(), recipe.getIngredients(), recipe.getInstructions(),
                recipe.getCookingNotes(), recipe.getServings());
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Session load(Context context) {
        return load(context, Time.now(context));
    }

    static Session load(Context context, Time now) {
        SharedPreferences prefs = prefs(context);
        if (!prefs.contains("id")) return null;
        try {
            return new Session(prefs, now);
        } catch (ClassCastException | IllegalArgumentException | ArithmeticException e) {
            prefs.edit().clear().apply();
            AppLog.warn(TAG, "Discarding invalid cooking session", e);
            return null;
        }
    }

    /** A null owner starts a new session. Late callbacks can never revive a cleared one. */
    static String save(Context context, String owner, RecipeEntity recipe, int step, int servings,
                       boolean metric, boolean keepScreenOn, Set<Integer> checked,
                       CookingTimerController.TimerState timer, Time now) {
        SharedPreferences prefs = prefs(context);
        if (owner != null && !owner.equals(prefs.getString("id", null))) return null;
        String id = owner != null ? owner : UUID.randomUUID().toString();
        Set<String> indices = new HashSet<>();
        for (int index : checked) indices.add(Integer.toString(index));

        // Include the fraction of a second since the last UI tick. A delayed handler
        // must not extend the deadline just because another field was edited.
        long delta = timer.isRunning() ? Math.max(0L, now.elapsed - timer.getLastTickElapsedMs()) : 0L;
        long remaining = Math.max(0L, timer.getCountdownRemainingSeconds() * 1000L - delta);
        long stopwatch = timer.getSecondsElapsed() * 1000L + (timer.isCountdownMode() ? 0L : delta);
        boolean countdown = timer.isCountdownMode() || timer.isFinished();
        boolean running = timer.isRunning() && (!countdown || remaining > 0);
        long end = running && countdown ? now.wall + remaining : 0L;
        prefs.edit().putInt("version", VERSION).putString("id", id)
                .putInt("recipe", recipe.getId()).putString("name", recipe.getName())
                .putInt("revision", revision(recipe)).putInt("step", step)
                .putInt("servings", servings).putBoolean("metric", metric)
                .putBoolean("keepScreenOn", keepScreenOn).putStringSet("checked", indices)
                .putLong("wall", now.wall).putLong("elapsed", now.elapsed).putInt("boot", now.boot)
                .putBoolean("countdown", countdown).putBoolean("running", running)
                .putLong("stopwatch", stopwatch).putLong("remaining", remaining)
                .putLong("end", end).apply();
        return id;
    }

    static void clear(Context context, String owner) {
        clear(context, owner, true);
    }

    static void clearPreservingTimer(Context context, String owner) {
        clear(context, owner, false);
    }

    private static void clear(Context context, String owner, boolean cancelCountdownAlert) {
        SharedPreferences prefs = prefs(context);
        if (owner == null || !owner.equals(prefs.getString("id", null))) return;
        // Capture the stored recipe before clearing, so only its own timer
        // alert is cancelled and other recipes keep theirs.
        int recipeId = prefs.getInt("recipe", -1);
        prefs.edit().clear().apply();
        if (cancelCountdownAlert) TimerAlertReceiver.cancelCountdownAlert(context, recipeId);
    }
}
