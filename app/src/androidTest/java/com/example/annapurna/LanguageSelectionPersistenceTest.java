// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;

/**
 * Instrumented test proving the selected app language persists after
 * {@link SettingsActivity} is recreated.
 *
 * <p>Selecting a language calls {@link LanguageHelper#saveAndApplyLanguage},
 * which persists the choice to {@code SharedPreferences} and calls
 * {@link AppCompatDelegate#setApplicationLocales}, recreating the activity.
 */
@RunWith(AndroidJUnit4.class)
public class LanguageSelectionPersistenceTest {

    @Before
    public void setUp() {
        UiTestSetup.grantNotificationPermission();
        resetLanguage();
    }

    @After
    public void tearDown() {
        resetLanguage();
    }

    @Test
    public void languageSelectionsPersistAfterRecreation() {
        try (ActivityScenario<SettingsActivity> scenario =
                ActivityScenario.launch(SettingsActivity.class)) {
            selectAndVerifyAfterRecreation(
                    scenario, R.id.rbLanguageHindi, LanguageHelper.LANGUAGE_HINDI, "हिंदी");
            selectAndVerifyAfterRecreation(
                    scenario, R.id.rbLanguageMarathi, LanguageHelper.LANGUAGE_MARATHI, "मराठी");
        }
    }

    private void selectAndVerifyAfterRecreation(
            ActivityScenario<SettingsActivity> scenario,
            int radioButtonId,
            String language,
            String visibleLanguageName) {
        onView(withId(radioButtonId)).perform(click());
        onView(withId(radioButtonId)).check(matches(withText(visibleLanguageName)));

        scenario.recreate();

        onView(withId(android.R.id.content)).check(matches(isDisplayed()));
        assertEquals(language,
                LanguageHelper.getSavedLanguage(ApplicationProvider.getApplicationContext()));
        onView(withId(radioButtonId)).check(matches(isChecked()));
        onView(withId(radioButtonId)).check(matches(withText(visibleLanguageName)));
    }

    private void resetLanguage() {
        Context context = ApplicationProvider.getApplicationContext();
        LanguageHelper.saveAndApplyLanguage(context, LanguageHelper.LANGUAGE_SYSTEM);
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList());
    }
}
