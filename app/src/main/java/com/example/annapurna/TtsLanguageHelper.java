// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Read aloud language support for issue 124. When Hindi is the selected app
 * language, cooking steps are spoken with a Hindi India voice, Hindi number
 * and unit wording, and a clear fallback message when no Hindi voice exists
 * on the device instead of silently reading Hindi text with English sounds.
 */
public final class TtsLanguageHelper {

    /** Shared preference key written by the language switcher. */
    public static final String KEY_APP_LANGUAGE = "app_language";
    public static final String LANGUAGE_SYSTEM = "system";
    public static final String LANGUAGE_ENGLISH = "en";
    public static final String LANGUAGE_HINDI = "hi";
    public static final String LANGUAGE_MARATHI = "mr";

    public static final Locale LOCALE_HINDI_INDIA = new Locale("hi", "IN");
    public static final Locale LOCALE_MARATHI_INDIA = new Locale("mr", "IN");
    public static final Locale LOCALE_ENGLISH_INDIA = new Locale("en", "IN");

    private TtsLanguageHelper() {}

    /** Selected language code, defaulting to following the system. */
    public static String getSelectedLanguage(Context context) {
        String value = ThemeHelper.getPrefs(context)
                .getString(KEY_APP_LANGUAGE, LANGUAGE_SYSTEM);
        return normalizeLanguageCode(value);
    }

    public static String normalizeLanguageCode(String value) {
        if (value == null) return LANGUAGE_SYSTEM;
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (v.startsWith("hi")) return LANGUAGE_HINDI;
        if (v.startsWith("mr")) return LANGUAGE_MARATHI;
        if (v.startsWith("en")) return LANGUAGE_ENGLISH;
        return LANGUAGE_SYSTEM;
    }

    /** Locale read aloud should use for a selected language code. */
    public static Locale resolveLocale(String selectedLanguage, Locale systemLocale) {
        switch (normalizeLanguageCode(selectedLanguage)) {
            case LANGUAGE_HINDI:
                return LOCALE_HINDI_INDIA;
            case LANGUAGE_MARATHI:
                return LOCALE_MARATHI_INDIA;
            case LANGUAGE_ENGLISH:
                return LOCALE_ENGLISH_INDIA;
            default:
                return systemLocale != null ? systemLocale : Locale.getDefault();
        }
    }

    public static boolean isHindiSelected(Context context) {
        return LANGUAGE_HINDI.equals(getSelectedLanguage(context));
    }

    /** Ordered locales to try, best first, never repeating a language. */
    public static List<Locale> fallbackChain(Locale preferred) {
        List<Locale> chain = new ArrayList<>();
        if (preferred != null) chain.add(preferred);
        // Same language without a country often succeeds when hi IN data is
        // missing but a generic Hindi voice is installed.
        if (preferred != null && !preferred.getCountry().isEmpty()) {
            chain.add(new Locale(preferred.getLanguage()));
        }
        chain.add(LOCALE_ENGLISH_INDIA);
        chain.add(Locale.ENGLISH);
        return chain;
    }

    /**
     * Picks the best installed voice for a locale. Exact country match wins,
     * then same language, preferring offline voices so cooking mode keeps
     * working without a network, and higher quality voices after that.
     * Returns null when no voice speaks the language at all.
     */
    public static Voice pickVoice(Set<Voice> voices, Locale locale) {
        if (voices == null || locale == null) return null;
        Voice best = null;
        int bestScore = -1;
        for (Voice voice : voices) {
            int score = voiceScore(voice.getLocale(), locale,
                    voice.isNetworkConnectionRequired(), voice.getQuality());
            if (score > bestScore) {
                bestScore = score;
                best = voice;
            }
        }
        return bestScore >= 0 ? best : null;
    }

    static int voiceScore(Locale voiceLocale, Locale wanted,
                          boolean networkRequired, int quality) {
        if (voiceLocale == null || wanted == null) return -1;
        if (!voiceLocale.getLanguage().equals(wanted.getLanguage())) return -1;
        int score = 100;
        if (voiceLocale.getCountry().equals(wanted.getCountry())) score += 50;
        if (!networkRequired) score += 20;
        score += Math.max(0, Math.min(quality, 500)) / 100;
        return score;
    }

    public static boolean isLanguageUsable(int setLanguageResult) {
        return setLanguageResult != TextToSpeech.LANG_MISSING_DATA
                && setLanguageResult != TextToSpeech.LANG_NOT_SUPPORTED;
    }

    // Each row contains the input, its Hindi reading and its Marathi reading.
    // Match temperatures before the standalone degree symbol.
    private static final String[][] SPEECH_SYMBOLS = {
            {"½", "आधा", "अर्धा"},
            {"¼", "एक चौथाई", "पाव"},
            {"¾", "तीन चौथाई", "पाऊण"},
            {"⅓", "एक तिहाई", "एक तृतीयांश"},
            {"°C", " डिग्री सेल्सियस", " अंश सेल्सिअस"},
            {"°F", " डिग्री फ़ारेनहाइट", " अंश फॅरेनहाइट"},
            {"°", " डिग्री", " अंश"},
    };

    private static final String[][] SPEECH_UNITS = {
            {"tablespoons", "बड़े चम्मच", "मोठे चमचे"},
            {"tablespoon|tbsp", "बड़ा चम्मच", "मोठा चमचा"},
            {"teaspoons", "छोटे चम्मच", "छोटे चमचे"},
            {"teaspoon|tsp", "छोटा चम्मच", "छोटा चमचा"},
            {"kilograms?|kg", "किलोग्राम", "किलोग्रॅम"},
            {"grams?|gm|g", "ग्राम", "ग्रॅम"},
            {"millilitres|milliliters|ml", "मिलीलीटर", "मिलिलिटर"},
            {"litres|liters|l", "लीटर", "लिटर"},
            {"minutes", "मिनट", "मिनिटे"},
            {"minute", "मिनट", "मिनिट"},
            {"seconds?", "सेकंड", "सेकंद"},
            {"hours", "घंटे", "तास"},
            {"hour", "घंटा", "तास"},
            {"cups?", "कप", "कप"},
    };

    /** Expand cooking symbols and English units, leaving digits for the selected voice. */
    public static String normalizeForSpeech(String text, Locale locale) {
        if (text == null) return "";
        String out = text.trim();
        if (locale == null) return out;
        int column;
        switch (locale.getLanguage()) {
            case LANGUAGE_HINDI:
                column = 1;
                break;
            case LANGUAGE_MARATHI:
                column = 2;
                break;
            default:
                return out;
        }
        for (String[] symbol : SPEECH_SYMBOLS) {
            out = out.replace(symbol[0], symbol[column]);
        }
        for (String[] unit : SPEECH_UNITS) {
            out = out.replaceAll("(?i)(?<![A-Za-z])(?:" + unit[0] + ")(?![A-Za-z])", unit[column]);
        }
        return out.replaceAll("\\s+", " ").trim();
    }

    /** Spoken step with a localised step announcement in front. */
    public static String spokenStep(String stepIndicator, String stepText, Locale locale) {
        String body = normalizeForSpeech(stepText, locale);
        if (stepIndicator == null || stepIndicator.trim().isEmpty()) return body;
        return stepIndicator.trim() + ". " + body;
    }

    /** Spoken announcement for completing a cooking step. */
    public static String formatStepCompletionAnnouncement(int stepNumber, int totalSteps, Locale locale) {
        if (locale != null && "hi".equals(locale.getLanguage())) {
            return "कदम " + stepNumber + " पूर्ण हुआ।";
        }
        return "Step " + stepNumber + " completed.";
    }

    /**
     * Spoken announcement for completing a cooking step, from a localised
     * string-resource template (e.g. R.string.tts_step_completed). Positional
     * placeholders let each language order step/total naturally (Hindi puts
     * the total first). Returns "" for a missing template so callers can skip
     * speaking instead of crashing.
     */
    public static String formatStepCompletionAnnouncement(String template,
                                                          int stepNumber, int totalSteps) {
        if (template == null || template.trim().isEmpty()) return "";
        return String.format(Locale.ROOT, template, stepNumber, totalSteps);
    }

    /** Spoken announcement when every cooking step is complete. */
    public static String formatAllStepsCompletedAnnouncement(String template, int totalSteps) {
        if (template == null || template.trim().isEmpty()) return "";
        return String.format(Locale.ROOT, template, totalSteps);
    }
}
