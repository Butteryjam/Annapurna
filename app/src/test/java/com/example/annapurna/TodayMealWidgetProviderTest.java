// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.util.concurrent.PausedExecutorService;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAppWidgetManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

@RunWith(RobolectricTestRunner.class)
@Config(application = TodayMealWidgetProviderTest.WidgetApp.class, sdk = 35)
public class TodayMealWidgetProviderTest {
    public static class WidgetApp extends AnnapurnaApp {
        final PausedExecutorService disk = new PausedExecutorService();

        @Override
        public void onCreate() {
            // Skip unrelated startup work.
        }

        @Override
        public PausedExecutorService getDiskIOExecutor() {
            return disk;
        }
    }

    @Test
    public void hindiUsesSharedExecutorAndLocalizedLabels() {
        checkWidget("hi", "आज का भोजन", "दोपहर");
    }

    @Test
    public void marathiUsesSharedExecutorAndLocalizedLabels() {
        checkWidget("mr", "आजचे जेवण", "दुपार");
    }

    @Test
    public void refreshDoesNotBroadcastWhenNoWidgetsAreInstalled() {
        WidgetApp app = (WidgetApp) RuntimeEnvironment.getApplication();
        int before = shadowOf(app).getBroadcastIntents().size();
        TodayMealWidgetProvider.sendRefreshBroadcast(app);
        assertEquals(before, shadowOf(app).getBroadcastIntents().size());
    }

    @Test
    public void refreshTargetsEveryInstalledWidget() {
        WidgetApp app = (WidgetApp) RuntimeEnvironment.getApplication();
        ShadowAppWidgetManager widgets = shadowOf(AppWidgetManager.getInstance(app));
        int first = widgets.createWidget(TodayMealWidgetProvider.class, R.layout.widget_today_meals);
        int second = widgets.createWidget(TodayMealWidgetProvider.class, R.layout.widget_today_meals);
        app.disk.runAll();

        TodayMealWidgetProvider.sendRefreshBroadcast(app);
        java.util.List<Intent> broadcasts = shadowOf(app).getBroadcastIntents();
        Intent update = broadcasts.get(broadcasts.size() - 1);
        assertEquals(AppWidgetManager.ACTION_APPWIDGET_UPDATE, update.getAction());
        assertEquals(TodayMealWidgetProvider.class.getName(), update.getComponent().getClassName());
        int[] ids = update.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS);
        java.util.Arrays.sort(ids);
        int[] expected = {first, second};
        java.util.Arrays.sort(expected);
        assertArrayEquals(expected, ids);
    }

    private void checkWidget(String language, String title, String lunch) {
        WidgetApp app = (WidgetApp) RuntimeEnvironment.getApplication();
        LanguageHelper.saveAndApplyLanguage(app, language);
        ShadowAppWidgetManager widgets = shadowOf(AppWidgetManager.getInstance(app));
        int id = widgets.createWidget(TodayMealWidgetProvider.class, R.layout.widget_today_meals);

        assertEquals(1, app.disk.runAll());
        View widget = widgets.getViewFor(id);
        TextView heading = widget.findViewById(R.id.tvWidgetTitle);
        TextView meal = widget.findViewById(R.id.tvWidgetLunch);
        String day = new SimpleDateFormat("EEEE", Locale.forLanguageTag(language)).format(new Date());
        assertEquals(title + " (" + day + ")", heading.getText().toString());
        assertTrue(meal.getText().toString().startsWith(lunch + ": "));
    }
}
