// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class SmartGeneratedTextLocalizerTest {

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences(ThemeHelper.PREF_NAME, Context.MODE_PRIVATE)
                .edit().clear().commit();
    }

    @Test
    public void hindiModeLocalizesGeneratedSmartToolBody() {
        LanguageHelper.saveAndApplyLanguage(context, LanguageHelper.LANGUAGE_HINDI);
        Context hindi = LanguageHelper.localizedContext(context);
        String out = SmartGeneratedTextLocalizer.localize(hindi,
                "Prep bottlenecks:\n* None detected. Ready to cook anytime.");
        assertTrue(out.contains("तैयारी की अड़चनें:"));
        assertFalse(out.contains("None detected"));
    }

    @Test
    public void hindiModeLocalizesTemplateAndKeepsNumbers() {
        LanguageHelper.saveAndApplyLanguage(context, LanguageHelper.LANGUAGE_HINDI);
        Context hindi = LanguageHelper.localizedContext(context);
        String out = SmartGeneratedTextLocalizer.localize(hindi,
                "Satiety 72/100 (Balanced). Protein 18g, fiber 6g, net carbs ~40g.");
        assertTrue(out.contains("72/100"));
        assertTrue(out.contains("18g"));
        assertFalse(out.contains("Satiety"));
        assertFalse(out.contains("Protein"));
    }

    @Test
    public void englishModeLeavesGeneratedBodyUnchanged() {
        LanguageHelper.saveAndApplyLanguage(context, LanguageHelper.LANGUAGE_ENGLISH);
        Context english = LanguageHelper.localizedContext(context);
        String body = "Prep bottlenecks:\n* None detected. Ready to cook anytime.";
        assertEquals(body, SmartGeneratedTextLocalizer.localize(english, body));
    }
}
