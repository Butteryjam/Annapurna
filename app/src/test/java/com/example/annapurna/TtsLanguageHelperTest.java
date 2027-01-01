// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TtsLanguageHelperTest {

    @Test
    public void hindiSelectionResolvesToHindiIndia() {
        assertEquals(new Locale("hi", "IN"),
                TtsLanguageHelper.resolveLocale("hi", Locale.US));
        assertEquals(new Locale("hi", "IN"),
                TtsLanguageHelper.resolveLocale("hi-IN", Locale.US));
        assertEquals(new Locale("mr", "IN"),
                TtsLanguageHelper.resolveLocale("mr", Locale.US));
        assertEquals(Locale.US,
                TtsLanguageHelper.resolveLocale("system", Locale.US));
        assertEquals("system", TtsLanguageHelper.normalizeLanguageCode(null));
        assertEquals("system", TtsLanguageHelper.normalizeLanguageCode("fr"));
    }

    @Test
    public void fallbackChainTriesHindiBeforeEnglish() {
        List<Locale> chain = TtsLanguageHelper.fallbackChain(new Locale("hi", "IN"));
        assertEquals("hi", chain.get(0).getLanguage());
        assertEquals("IN", chain.get(0).getCountry());
        assertEquals("hi", chain.get(1).getLanguage());
        assertEquals("en", chain.get(chain.size() - 1).getLanguage());
    }

    @Test
    public void voiceScorePrefersExactOfflineHindiVoice() {
        int exactOffline = TtsLanguageHelper.voiceScore(
                new Locale("hi", "IN"), new Locale("hi", "IN"), false, 300);
        int exactOnline = TtsLanguageHelper.voiceScore(
                new Locale("hi", "IN"), new Locale("hi", "IN"), true, 500);
        int genericHindi = TtsLanguageHelper.voiceScore(
                new Locale("hi"), new Locale("hi", "IN"), false, 300);
        int english = TtsLanguageHelper.voiceScore(
                Locale.ENGLISH, new Locale("hi", "IN"), false, 500);
        assertTrue(exactOffline > exactOnline);
        assertTrue(exactOnline > genericHindi);
        assertEquals(-1, english);
    }

    @Test
    public void hindiSpeechExpandsUnitsFractionsAndTemperature() {
        String spoken = TtsLanguageHelper.normalizeForSpeech(
                "Add ½ tsp salt, 2 tbsp oil, 200 g paneer and cook 5 minutes at 180°C",
                new Locale("hi", "IN"));
        assertTrue(spoken.contains("आधा छोटा चम्मच"));
        assertTrue(spoken.contains("2 बड़ा चम्मच"));
        assertTrue(spoken.contains("200 ग्राम"));
        assertTrue(spoken.contains("5 मिनट"));
        assertTrue(spoken.contains("180 डिग्री सेल्सियस"));
    }

    @Test
    public void marathiSpeechExpandsFractionsInMixedLanguageSteps() {
        assertEquals("अर्धा छोटा चमचा मीठ, पाव कप दूध, पाऊण कप पाणी आणि एक तृतीयांश कप साखर",
                TtsLanguageHelper.normalizeForSpeech(
                        "½ tsp मीठ, ¼ cup दूध, ¾ cup पाणी आणि ⅓ cup साखर",
                        new Locale("mr", "IN")));
    }

    @Test
    public void marathiSpeechExpandsTemperaturesAndDurations() {
        assertEquals("180 अंश सेल्सिअस किंवा 350 अंश फॅरेनहाइट तापमानावर 5 मिनिटे बेक करा",
                TtsLanguageHelper.normalizeForSpeech(
                        "180°C किंवा 350 °F तापमानावर 5 minutes बेक करा", new Locale("mr")));
        assertEquals("90 अंश", TtsLanguageHelper.normalizeForSpeech("90°", new Locale("mr")));
    }

    @Test
    public void marathiSpeechMatchesWholeUnitsIgnoringCase() {
        assertEquals("1 मोठा चमचा तेल, 2 किलोग्रॅम पीठ, 50 ग्रॅम साखर, 100 मिलिलिटर दूध, 2 कप पाणी",
                TtsLanguageHelper.normalizeForSpeech(
                        "1 Tbsp तेल, 2 kg पीठ, 50 g साखर, 100 mL दूध, 2 cups पाणी",
                        new Locale("mr", "IN")));
        assertEquals("Mix ginger, oil and cupcakes",
                TtsLanguageHelper.normalizeForSpeech(
                        "Mix ginger, oil and cupcakes", new Locale("mr", "IN")));
    }

    @Test
    public void otherLocalesKeepFractionsUnitsAndTemperatures() {
        String step = "Add ½ tsp salt and bake at 180°C";
        assertEquals(step, TtsLanguageHelper.normalizeForSpeech(step, Locale.ENGLISH));
        assertEquals(step, TtsLanguageHelper.normalizeForSpeech(step, Locale.FRENCH));
        assertEquals(step, TtsLanguageHelper.normalizeForSpeech(step, null));
    }

    @Test
    public void hindiTextPassesThroughAndEnglishIsUntouched() {
        assertEquals("नमक डालें और 2 मिनट पकाएँ",
                TtsLanguageHelper.normalizeForSpeech(
                        "नमक डालें और 2 मिनट पकाएँ", new Locale("hi", "IN")));
        assertEquals("Add 1 tsp salt",
                TtsLanguageHelper.normalizeForSpeech("Add 1 tsp salt", Locale.ENGLISH));
        assertEquals("कुल 5 चरणों में से चरण 2. नमक डालें",
                TtsLanguageHelper.spokenStep("कुल 5 चरणों में से चरण 2", "नमक डालें",
                        new Locale("hi", "IN")));
    }

    @Test
    public void stepCompletionAnnouncementUsesLocalisedTemplate() {
        assertEquals("Step 2 of 5 completed.",
                TtsLanguageHelper.formatStepCompletionAnnouncement(
                        "Step %1$d of %2$d completed.", 2, 5));
        // Hindi puts the total first; positional placeholders must reorder.
        assertEquals("कुल 5 चरणों में से चरण 2 पूरा हुआ।",
                TtsLanguageHelper.formatStepCompletionAnnouncement(
                        "कुल %2$d चरणों में से चरण %1$d पूरा हुआ।", 2, 5));
        assertEquals("", TtsLanguageHelper.formatStepCompletionAnnouncement(null, 2, 5));
        assertEquals("", TtsLanguageHelper.formatStepCompletionAnnouncement("  ", 2, 5));
    }

    @Test
    public void allStepsCompletedAnnouncementUsesLocalisedTemplate() {
        assertEquals("All 5 steps completed. Enjoy your meal!",
                TtsLanguageHelper.formatAllStepsCompletedAnnouncement(
                        "All %1$d steps completed. Enjoy your meal!", 5));
        assertEquals("सभी 5 चरण पूरे हो गए। भोजन का आनंद लें!",
                TtsLanguageHelper.formatAllStepsCompletedAnnouncement(
                        "सभी %1$d चरण पूरे हो गए। भोजन का आनंद लें!", 5));
        assertEquals("", TtsLanguageHelper.formatAllStepsCompletedAnnouncement(null, 5));
    }
}
