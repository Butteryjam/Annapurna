// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class HindiSettingsBackupStringsTest {

    private static final String[] SETTINGS_AND_BACKUP_PREFIXES = {
            "title_settings", "settings_", "btn_export_json", "btn_import_json",
            "dialog_export_format_", "option_export_zip", "option_export_json",
            "toast_export_", "dialog_import_failed_", "dialog_backup_reminder_",
            "action_backup_", "backup_reminder_", "notification_channel_backup_",
            "update_available_"
    };

    private static Context hindiContext() {
        Application app = RuntimeEnvironment.getApplication();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.setLocale(new Locale("hi"));
        return app.createConfigurationContext(config);
    }

    private static boolean hasDevanagari(String text) {
        return text.codePoints()
                .anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.DEVANAGARI);
    }

    @Test
    public void settingsAndBackupStringsAreHindi() throws Exception {
        Context hindi = hindiContext();
        List<String> notHindi = new ArrayList<>();
        int checked = 0;
        for (Field field : R.string.class.getFields()) {
            for (String prefix : SETTINGS_AND_BACKUP_PREFIXES) {
                if (!field.getName().startsWith(prefix)) continue;
                checked++;
                if (!hasDevanagari(hindi.getString(field.getInt(null)))) {
                    notHindi.add(field.getName());
                }
                break;
            }
        }
        assertTrue("No settings or backup strings were checked", checked > 0);
        assertEquals("Not in Hindi", new ArrayList<String>(), notHindi);
    }

    @Test
    public void storageBreakdownIsHindiWithSizes() {
        String summary = new ReliabilityAndStorageUtil.StorageBreakdown(
                1024L * 1024L, 2L * 1024L * 1024L, 0L).summaryText(hindiContext());

        assertEquals("थंबनेल: 1.00 MB\nवीडियो: 2.00 MB\nकैश: 0.00 MB\nकुल: 3.00 MB", summary);
    }
}
